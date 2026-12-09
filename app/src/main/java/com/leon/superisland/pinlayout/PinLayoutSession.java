package com.leon.superisland.pinlayout;

import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import com.leon.superisland.module.RuntimeSettings;
import com.leon.superisland.settings.PinLayoutConfig;
import java.lang.reflect.Field;

/**
 * 一个普通 PIN 页的布局叠加状态。
 *
 * <p>系统每次布局都会重写容器高度、宽度、行边距与指纹底部留白，因此这里只在系统写完之后叠加
 * 增量，并始终记住系统基准值；关闭自定义布局或切到横屏、分屏时写回基准值。</p>
 *
 * <p>四个参数互不影响：</p>
 * <ul>
 *   <li>行间距只改 row1~row3 的 bottomMargin，并把实际生效的增量补回容器高度，行高保持不变；</li>
 *   <li>纵向位置只改指纹底部留白（必要时补少量 translationY），不压缩行高；</li>
 *   <li>左右边距只改容器宽度，负数向两侧拓宽、正数向中间收拢；</li>
 *   <li>按钮半径以固定基准短边计算，与前三项完全无关。</li>
 * </ul>
 *
 * <p>可选的“提示文字跟随键盘”只改 {@code mBouncerMessageAreaTitle} 的 topMargin；系统进场与返回动画
 * 每帧都会覆写提示文字的 translationY，因此不能用 translationY 表达位移。</p>
 */
final class PinLayoutSession {
    private static final int MIN_CONTAINER_HEIGHT_DP = 260;
    private static final float MAX_CONTAINER_RATIO = .78f;
    private static final int MIN_VISIBLE_WIDTH_DP = 180;
    /** 底部留白耗尽后允许的最大额外下沉，避免底部功能栏被手势条覆盖。 */
    private static final int MAX_SINK_DP = 28;
    /** 提示文字向上跟随的顶部安全边距（相对可见区域顶边），避开状态栏与超级岛。 */
    private static final int TOP_SAFE_DP = 48;
    /** 提示文字与密码圆点行之间保留的最小间距。 */
    private static final int PROMPT_GAP_DP = 12;

    private final View page;
    private final PinLayoutTargets targets;
    private final Value containerHeight = new Value();
    private final Value containerWidth = new Value();
    private final Value[] rowBottom = {new Value(), new Value(), new Value(), new Value()};
    /** 提示文字主行的 topMargin；副行会自动跟随，不需要单独记录。 */
    private final Value promptTop = new Value();

    /** 纵向位置：只记录一次系统基准，之后按差值分配。 */
    private boolean baselineCaptured;
    private int baseFodHeight;
    private int baseContainerBottom;
    private float baseTranslationY;

    private ViewGroup[] rows;
    private View fodSpaceView;
    private PinLayoutConfig.Snapshot applied = PinLayoutConfig.DEFAULT;
    private boolean appliedNow;

    PinLayoutSession(View page, PinLayoutTargets targets) {
        this.page = page;
        this.targets = targets;
    }

    /** 系统写入基准值之后叠加当前设置。 */
    void apply() {
        if (page.getClass() != targets.page) return;
        PinLayoutConfig.Snapshot snapshot = RuntimeSettings.pinLayoutSnapshot();
        if (!eligible(snapshot)) {
            restore();
            return;
        }
        try {
            if (!discover()) return;
            ViewGroup container = (ViewGroup) targets.container.get(page);
            if (container == null) return;
            captureBaseline(container);
            int spacingDelta = applyRowSpacing(snapshot);
            boolean changed = applyContainerHeight(container, spacingDelta);
            changed |= applyContainerWidth(container, snapshot);
            int[] vertical = applyVerticalPosition(container, snapshot);
            // 容器高度变矮时顶边下移，与纵向位置一起构成提示文字的跟随位移。
            int heightShift = containerHeight.active
                    ? containerHeight.base - containerHeight.applied : 0;
            changed |= applyPromptPosition(container, snapshot, vertical[0] + heightShift,
                    vertical[1], vertical[2], vertical[3]);
            boolean snapshotChanged = !snapshot.equals(applied) || !appliedNow;
            if (changed || snapshotChanged) page.post(page::requestLayout);
            if (snapshotChanged) {
                RuntimeSettings.persistInfo("SuperIsland", "PIN_LAYOUT 页面已应用 enabled="
                        + snapshot.enabled + " follow=" + snapshot.followPrompt
                        + " rowSpacing=" + snapshot.rowSpacingDeltaDp + "dp heightDelta="
                        + snapshot.keyboardHeightDeltaDp + "dp promptDelta="
                        + snapshot.promptHeightDeltaDp + "dp");
            }
            applied = snapshot;
            appliedNow = true;
        } catch (Throwable ignored) {
            // 单个页面叠加失败时保持系统的下一次布局，不阻断解锁。
        }
    }

    /** 关闭或离开普通竖屏时写回系统基准值。 */
    void restore() {
        applied = PinLayoutConfig.DEFAULT;
        if (!appliedNow) return;
        appliedNow = false;
        RuntimeSettings.persistInfo("SuperIsland", "PIN_LAYOUT 页面已恢复原生布局");
        try {
            ViewGroup container = (ViewGroup) targets.container.get(page);
            if (container != null && container.getLayoutParams() != null) {
                ViewGroup.LayoutParams params = container.getLayoutParams();
                boolean changed = false;
                int height = restoreValue(containerHeight, params.height);
                if (height != params.height) { params.height = height; changed = true; }
                int width = restoreValue(containerWidth, params.width);
                if (width != params.width) { params.width = width; changed = true; }
                if (params instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
                    int bottom = baseContainerBottom;
                    if (margins.bottomMargin != bottom) { margins.bottomMargin = bottom; changed = true; }
                }
                if (changed) container.setLayoutParams(params);
                if (Math.abs(container.getTranslationY() - baseTranslationY) > .01f) {
                    container.setTranslationY(baseTranslationY);
                }
            }
            if (fodSpaceView != null && fodSpaceView.getLayoutParams() != null) {
                ViewGroup.LayoutParams params = fodSpaceView.getLayoutParams();
                if (params.height != baseFodHeight) {
                    params.height = baseFodHeight;
                    fodSpaceView.setLayoutParams(params);
                }
            }
            if (rows != null) {
                for (int i = 0; i < rows.length; i++) restoreRowBottom(rows[i], i);
            }
            restorePromptTop();
            page.post(page::requestLayout);
        } catch (Throwable ignored) {
            // 恢复失败交给系统下一次布局自愈。
        }
    }

    /** 原生键盘的按压波纹半径；柔光玻璃开启时由玻璃层自己负责。 */
    void ripple(View key) {
        if (!targets.ripple || key.getClass() != targets.key) return;
        PinLayoutConfig.Snapshot snapshot = RuntimeSettings.pinLayoutSnapshot();
        if (!eligible(snapshot) || RuntimeSettings.pinGlassEnabled()) return;
        try {
            Object from = targets.pressedFrom.get(key);
            Object to = targets.pressedTo.get(key);
            Object released = targets.released.get(key);
            Object alpha = targets.rippleAlpha.get(null);
            Object outerProperty = targets.outerRadius.get(null);
            Object innerProperty = targets.innerRadius.get(null);
            if (from == null || to == null || released == null
                    || alpha == null || outerProperty == null || innerProperty == null) return;
            // 固定基准短边，行间距、纵向位置与左右边距都不会改变半径。
            float base = PinLayoutConfig.BASE_BUTTON_DIAMETER_DP
                    * key.getResources().getDisplayMetrics().density;
            float scale = snapshot.buttonRadiusScale();
            float pressed = base / 2f * scale;
            float outer = base * 1.2f / 2f * scale;
            rebuild(from, alpha, outerProperty, innerProperty, 0f, outer, 0f);
            rebuild(to, alpha, outerProperty, innerProperty, 1f, pressed, 0f);
            rebuild(released, alpha, outerProperty, innerProperty, 0f, outer, outer);
        } catch (Throwable ignored) {
            // 动画状态异常只影响按键高光，不影响输入。
        }
    }

    /** 先清空再按原系统的三组状态重建，避免多次 add 累加到失真。 */
    private void rebuild(Object state, Object alpha, Object outerProperty, Object innerProperty,
                         float alphaValue, float outer, float inner) throws ReflectiveOperationException {
        targets.rippleClear.invoke(state);
        targets.rippleAdd.invoke(state, alpha, alphaValue, new long[0]);
        targets.rippleAdd.invoke(state, outerProperty, outer, new long[0]);
        targets.rippleAdd.invoke(state, innerProperty, inner, new long[0]);
    }

    private boolean eligible(PinLayoutConfig.Snapshot snapshot) {
        if (!snapshot.enabled || !RuntimeSettings.moduleEnabled()) return false;
        if (page.getResources().getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT) {
            return false;
        }
        try {
            return !targets.smallLandscape.getBoolean(page) && !targets.splitBouncer.getBoolean(page);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 采集四行数字键、指纹留白与容器宽度回退值。 */
    private boolean discover() {
        if (rows != null) return true;
        ViewGroup container;
        try {
            container = (ViewGroup) targets.container.get(page);
        } catch (IllegalAccessException error) {
            return false;
        }
        if (container == null) return false;
        boolean[] seen = new boolean[10];
        ViewGroup[] ordered = new ViewGroup[4];
        if (!collect(container, seen, ordered)) return false;
        for (int digit = 0; digit <= 9; digit++) if (!seen[digit]) return false;
        for (int row = 0; row < 4; row++) if (ordered[row] == null) return false;
        rows = ordered;
        fodSpaceView = readFodSpace();
        return true;
    }

    private View readFodSpace() {
        if (targets.bottomSpace == null) return null;
        try {
            Object value = targets.bottomSpace.get(page);
            return value instanceof View ? (View) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 1-3 归第 1 行、4-6 归第 2 行、7-9 归第 3 行、0 归第 4 行。 */
    private boolean collect(View view, boolean[] seen, ViewGroup[] ordered) {
        if (view.getClass() == targets.key) {
            try {
                int digit = targets.digit.getInt(view);
                if (digit < 0 || digit > 9 || seen[digit]) return false;
                seen[digit] = true;
                View parent = view.getParent() instanceof View ? (View) view.getParent() : null;
                if (!(parent instanceof ViewGroup)) return false;
                int row = digit == 0 ? 3 : (digit - 1) / 3;
                if (ordered[row] == null) ordered[row] = (ViewGroup) parent;
                else if (ordered[row] != parent) return false;
            } catch (Throwable error) {
                return false;
            }
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (!collect(group.getChildAt(i), seen, ordered)) return false;
            }
        }
        return true;
    }

    /** 第一次生效时抓一份干净的基准，之后所有计算都以它为准。 */
    private void captureBaseline(ViewGroup container) {
        if (baselineCaptured) return;
        baselineCaptured = true;
        baseTranslationY = container.getTranslationY();
        ViewGroup.LayoutParams params = container.getLayoutParams();
        baseContainerBottom = params instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) params).bottomMargin : 0;
        baseFodHeight = fodSpaceView != null && fodSpaceView.getLayoutParams() != null
                ? fodSpaceView.getLayoutParams().height : 0;
    }

    /** 行间距只作用于 row1~row3，返回实际生效的像素增量用于高度补偿。 */
    private int applyRowSpacing(PinLayoutConfig.Snapshot snapshot) {
        float density = page.getResources().getDisplayMetrics().density;
        int spacing = Math.round(snapshot.rowSpacingDeltaDp * density);
        int totalDelta = 0;
        for (int i = 0; i < 3; i++) {
            ViewGroup row = rows[i];
            ViewGroup.LayoutParams raw = row.getLayoutParams();
            if (!(raw instanceof ViewGroup.MarginLayoutParams)) continue;
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) raw;
            int value = applyValue(rowBottom[i], params.bottomMargin, spacing, 0, Integer.MAX_VALUE);
            totalDelta += value - rowBottom[i].base;
            if (value != params.bottomMargin) {
                params.bottomMargin = value;
                row.setLayoutParams(params);
            }
        }
        // row4 的间距由系统按指纹位置计算，原样保留。
        return totalDelta;
    }

    /** 行间距多占的高度补回容器，保证每行高度（也就是按钮基准）不变。 */
    private boolean applyContainerHeight(ViewGroup container, int spacingDelta) {
        ViewGroup.LayoutParams params = container.getLayoutParams();
        if (params == null) return false;
        float density = page.getResources().getDisplayMetrics().density;
        int min = Math.round(MIN_CONTAINER_HEIGHT_DP * density);
        int max = maxContainerHeight(density);
        int value = applyValue(containerHeight, params.height, spacingDelta, min, max);
        if (value != params.height) {
            params.height = value;
            container.setLayoutParams(params);
            return true;
        }
        return false;
    }

    /** 左右边距改的是容器宽度：负数向两侧拓宽，正数向中间收拢。 */
    private boolean applyContainerWidth(ViewGroup container, PinLayoutConfig.Snapshot snapshot) {
        ViewGroup.LayoutParams params = container.getLayoutParams();
        if (params == null) return false;
        float density = page.getResources().getDisplayMetrics().density;
        int min = Math.round(MIN_VISIBLE_WIDTH_DP * density);
        int max = Math.max(min, windowWidth());
        int delta = -2 * Math.round(snapshot.horizontalMarginDp * density);
        int value = applyValue(containerWidth, params.width, delta, min, max);
        if (value != params.width) {
            params.width = value;
            container.setLayoutParams(params);
            return true;
        }
        return false;
    }

    /**
     * 纵向位置通过指纹底部留白实现：留白变大键盘上移、变小下沉。
     * 留白归零后若还要继续下沉，最多再补 {@link #MAX_SINK_DP} 的 translationY。
     *
     * @return {@code {纵向位移, 指纹留白, 容器底部间距, 额外下沉}}；位移正值向下。
     */
    private int[] applyVerticalPosition(ViewGroup container, PinLayoutConfig.Snapshot snapshot) {
        float density = page.getResources().getDisplayMetrics().density;
        int delta = Math.round(snapshot.keyboardHeightDeltaDp * density);
        int totalBase = Math.max(0, baseFodHeight) + Math.max(0, baseContainerBottom);
        int desired = totalBase + delta;
        int sink = 0;
        if (desired < 0) {
            sink = Math.min(-desired, Math.round(MAX_SINK_DP * density));
            desired = 0;
        }
        int fodTarget = Math.min(Math.max(0, baseFodHeight), desired);
        int bottomTarget = desired - fodTarget;
        if (fodSpaceView != null && fodSpaceView.getLayoutParams() != null) {
            ViewGroup.LayoutParams params = fodSpaceView.getLayoutParams();
            if (params.height != fodTarget) {
                params.height = fodTarget;
                fodSpaceView.setLayoutParams(params);
            }
        } else {
            fodTarget = 0;
            bottomTarget = desired;
        }
        ViewGroup.LayoutParams raw = container.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) raw;
            if (params.bottomMargin != bottomTarget) {
                params.bottomMargin = bottomTarget;
                container.setLayoutParams(params);
            }
        }
        float target = baseTranslationY + sink;
        if (Math.abs(container.getTranslationY() - target) > .01f) {
            container.setTranslationY(target);
        }
        return new int[]{totalBase - desired + sink, fodTarget, bottomTarget, sink};
    }

    /**
     * 提示文字定位：只改主提示的 topMargin，副提示在同一个垂直容器里会一起移动。
     *
     * <p>系统进场/返回动画每帧都会把提示文字的 translationY 写成动画值并在结束时归零，
     * 因此这里不能用 translationY 表达位移；topMargin 不会被系统布局方法重写。</p>
     *
     * <p>位移由两部分叠加：跟随开关带来的键盘同步位移，以及用户手动设置的
     * “提示文字高度增量”（正值上移、负值下移）。手动增量不依赖跟随开关。</p>
     *
     * @param shift       {@code pin_container} 顶边相对系统基准的位移，正值向下。
     * @param fodTarget   实际生效的指纹底部留白。
     * @param bottomTarget 实际生效的容器底部间距。
     * @param sink        留白耗尽后的额外下沉。
     * @return 是否修改了布局参数。
     */
    private boolean applyPromptPosition(ViewGroup container, PinLayoutConfig.Snapshot snapshot,
                                        int shift, int fodTarget, int bottomTarget, int sink) {
        View title = readView(targets.promptTitle);
        if (title == null || !(title.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
            return false;
        }
        ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) title.getLayoutParams();
        if (!snapshot.followPrompt && snapshot.promptHeightDeltaDp == 0) return restorePromptTop();

        float density = page.getResources().getDisplayMetrics().density;
        // 正值上移等价于减少 topMargin，与“软键盘高度增量”的方向保持一致。
        int followShift = snapshot.followPrompt ? shift : 0;
        int manualShift = -Math.round(snapshot.promptHeightDeltaDp * density);
        int totalShift = followShift + manualShift;
        int base = promptTop.active && margins.topMargin == promptTop.applied
                ? promptTop.base : margins.topMargin;
        // 向上限幅：不压到状态栏与超级岛，也不与人脸解锁图标重叠。
        int min;
        View face = readView(targets.faceView);
        View header = readView(targets.headerView);
        if (face != null && face.getVisibility() == View.VISIBLE) {
            min = Math.min(base, 0);
        } else if (header != null && header.getHeight() > 0) {
            // 头部容器里的人脸图标不可见时，只允许借用安全边距以上的空白。
            int safe = Math.round(TOP_SAFE_DP * density);
            min = Math.min(base, safe - header.getHeight());
        } else {
            min = Math.min(base, 0);
        }
        // 向下限幅：与密码圆点行保留最小间距，避免提示文字盖住 row0。
        int max = Integer.MAX_VALUE;
        ViewGroup.LayoutParams containerParams = container.getLayoutParams();
        int containerPx = containerParams == null ? 0 : containerParams.height;
        if (page.getHeight() > 0 && title.getHeight() > 0 && containerPx > 0) {
            int headerBottom = header != null && header.getHeight() > 0
                    ? header.getBottom() : title.getTop() - margins.topMargin;
            int blockHeight = Math.max(title.getHeight(), promptBottomPx(title) - title.getTop());
            int targetContainerTop = page.getHeight() - fodTarget - bottomTarget
                    + Math.round(baseTranslationY) + sink - containerPx;
            int gap = Math.round(PROMPT_GAP_DP * density);
            int computedMax = targetContainerTop - gap - blockHeight - headerBottom;
            max = Math.max(min, Math.max(base, computedMax));
        }
        int value = applyValue(promptTop, margins.topMargin, totalShift, min, max);
        if (value == margins.topMargin) return false;
        margins.topMargin = value;
        title.setLayoutParams(margins);
        return true;
    }

    /** 关闭跟随或回退时把主提示的 topMargin 写回系统基准。 */
    private boolean restorePromptTop() {
        View title = readView(targets.promptTitle);
        if (title == null || !(title.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
            return false;
        }
        if (!promptTop.active) return false;
        ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) title.getLayoutParams();
        int value = restoreValue(promptTop, margins.topMargin);
        if (value == margins.topMargin) return false;
        margins.topMargin = value;
        title.setLayoutParams(margins);
        return true;
    }

    private View readView(Field field) {
        if (field == null) return null;
        try {
            Object value = field.get(page);
            return value instanceof View ? (View) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 主提示到副提示底边的像素高度，用于向下限幅。 */
    private int promptBottomPx(View title) {
        int bottom = title.getBottom();
        View message = readView(targets.promptMessage);
        if (message != null && message.getBottom() > bottom && message.getVisibility() != View.GONE) {
            bottom = message.getBottom();
            if (message.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                bottom += Math.max(0, ((ViewGroup.MarginLayoutParams) message.getLayoutParams()).bottomMargin);
            }
        }
        return bottom;
    }


    /** 容器高度最多占到屏幕的 78%，为锁屏时间与提示区留出空间。 */
    private int maxContainerHeight(float density) {
        int pageHeight = page.getHeight();
        if (pageHeight > 0) {
            return Math.max(Math.round(MIN_CONTAINER_HEIGHT_DP * density),
                    Math.round(pageHeight * MAX_CONTAINER_RATIO));
        }
        return Math.round(720 * density);
    }

    private int windowWidth() {
        int width = page.getWidth();
        return width > 0 ? width : page.getResources().getDisplayMetrics().widthPixels;
    }

    private void restoreRowBottom(ViewGroup row, int index) {
        ViewGroup.LayoutParams raw = row.getLayoutParams();
        if (!(raw instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) raw;
        int value = restoreValue(rowBottom[index], params.bottomMargin);
        if (value != params.bottomMargin) {
            params.bottomMargin = value;
            row.setLayoutParams(params);
        }
    }

    /** 只有当前值仍是上次写入值时才复用记录的基准，避免多次叠加。 */
    private static int applyValue(Value state, int current, int delta, int min, int max) {
        if (!state.active || current != state.applied) state.base = current;
        long target = (long) state.base + delta;
        int clamped = (int) Math.max(min, Math.min(max, target));
        state.applied = clamped;
        state.active = true;
        return state.applied;
    }

    private static int restoreValue(Value state, int current) {
        if (!state.active) return current;
        state.active = false;
        return current == state.applied ? state.base : current;
    }

    private static final class Value {
        int base;
        int applied;
        boolean active;
    }
}

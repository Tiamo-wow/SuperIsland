package com.leon.superisland.pinglass;

import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.TextView;
import com.leon.superisland.module.RuntimeSettings;
import com.leon.superisland.settings.PinLayoutConfig;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

/** 一个普通 PIN 页的显示层、动画及原始状态。 */
final class PinGlassSession implements View.OnAttachStateChangeListener,
        android.view.ViewTreeObserver.OnWindowFocusChangeListener {
    static final class SpacingNotReady extends IllegalStateException { }
    private final View page;
    private final PinGlassTargets targets;
    private final ArrayList<Key> keys = new ArrayList<>();
    private final Map<ViewGroup, Row> rows = new IdentityHashMap<>();
    private final Map<Key, ArrayList<Key>> activePresses = new IdentityHashMap<>();
    private View password;
    private final PinGlassOffset passwordOffset = new PinGlassOffset();
    private final int orientation;
    private PinLayoutConfig.Snapshot layout;
    private boolean closed;

    PinGlassSession(View page, PinGlassTargets targets) {
        this.page = page;
        this.targets = targets;
        orientation = page.getResources().getConfiguration().orientation;
        layout = RuntimeSettings.pinLayoutSnapshot();
    }

    void apply() throws Exception {
        ArrayList<ViewGroup> found = new ArrayList<>();
        collect(page, found);
        if (found.size() != 10) throw new IllegalStateException("PIN 结构不完整");
        boolean[] seen = new boolean[10];
        password = (View) targets.row.get(page);
        if (password == null) throw new IllegalStateException("密码行不存在");
        for (ViewGroup view : found) {
            int digit = targets.digit.getInt(view);
            if (digit < 0 || digit > 9 || seen[digit] || view.getWidth() <= 0 || view.getHeight() <= 0) {
                throw new IllegalStateException("PIN 按键结构尚未就绪");
            }
            seen[digit] = true;
            ViewParent parent = view.getParent();
            if (!(parent instanceof ViewGroup)) throw new IllegalStateException("PIN 按键行不存在");
            ViewGroup row = (ViewGroup) parent;
            // 始终记录真实的行偏移；自定义布局开启时由 Row.refresh 决定是否应用。
            int offset = digit == 0 ? 0 : digit <= 3 ? -60 : digit <= 6 ? -40 : -20;
            Row previous = rows.get(row);
            if (previous != null && previous.offsetDp != offset) {
                throw new IllegalStateException("PIN 按键行不匹配");
            }
            if (previous == null) rows.put(row, new Row(row, offset));
            TextView number = (TextView) targets.digitText.get(view);
            TextView letters = (TextView) targets.letters.get(view);
            if (number == null || letters == null || !targets.ripple.isInstance(view.getBackground())) {
                throw new IllegalStateException("PIN 原始外观不匹配");
            }
            keys.add(new Key(view, number, letters));
        }
        if (rows.size() != 4) throw new IllegalStateException("PIN 按键行数不匹配");
        // 自定义布局下行距可任意调整，重叠检测只在默认布局下保留。
        if (!layout.enabled) verifySpacing();
        try {
            page.addOnAttachStateChangeListener(this);
            page.getViewTreeObserver().addOnWindowFocusChangeListener(this);
            for (Key key : keys) key.apply();
            for (Row row : rows.values()) row.apply();
            applyPasswordOffset(false);
        } catch (Exception | Error error) {
            close();
            throw error;
        }
    }

    private void collect(View view, ArrayList<ViewGroup> found) {
        if (view.getClass() == targets.key) found.add((ViewGroup) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), found);
        }
    }

    private void verifySpacing() {
        for (int i = 0; i < keys.size(); i++) {
            View first = keys.get(i).view;
            float[] a = staticPosition(first);
            float ax = a[0] + first.getWidth() / 2f, ay = a[1] + first.getHeight() / 2f;
            float ar = Math.min(first.getWidth(), first.getHeight()) * .55f;
            for (int j = i + 1; j < keys.size(); j++) {
                View second = keys.get(j).view;
                float[] b = staticPosition(second);
                float dx = ax - b[0] - second.getWidth() / 2f;
                float dy = ay - b[1] - second.getHeight() / 2f;
                float minimum = ar + Math.min(second.getWidth(), second.getHeight()) * .55f;
                if (dx * dx + dy * dy < minimum * minimum) {
                    throw new SpacingNotReady();
                }
            }
        }
    }

    private float[] staticPosition(View view) {
        float x = 0, y = 0;
        View current = view;
        while (current != page) {
            x += current.getLeft();
            y += current.getTop();
            if (current instanceof ViewGroup) {
                Row row = rows.get((ViewGroup) current);
                if (row != null && orientation == Configuration.ORIENTATION_PORTRAIT) {
                    y += row.offsetDp * page.getResources().getDisplayMetrics().density;
                }
            }
            ViewParent parent = current.getParent();
            if (!(parent instanceof View)) throw new IllegalStateException("PIN 层级已变化");
            current = (View) parent;
        }
        return new float[]{x, y};
    }

    boolean matchesConfiguration() {
        return !closed && orientation == page.getResources().getConfiguration().orientation;
    }

    void layout(View view) {
        syncLayoutMode();
        for (Key key : keys) if (key.view == view) key.layout();
        applyPasswordOffset(false);
    }

    /** 自定义布局开关或半径变化时，已存在的页面也要重新贴合。 */
    void syncLayoutMode() {
        if (closed) return;
        PinLayoutConfig.Snapshot current = RuntimeSettings.pinLayoutSnapshot();
        if (current.equals(layout)) return;
        layout = current;
        // 行偏移只重算一次，避免每个按键都重复设置同一行。
        for (Row row : rows.values()) {
            row.refresh();
            row.view.setTranslationY(row.applied);
        }
        for (Key key : keys) {
            key.applyTextSize();
            key.layout();
        }
        applyPasswordOffset(false);
    }

    /**
     * 自定义布局下以固定基准短边计算直径，行间距、纵向位置与左右边距都不会改变按钮大小；
     * 关闭时仍按按键实际短边乘 1.1，保持现版观感。
     */
    private int overlayDiameter(View key) {
        if (!layout.enabled) {
            return Math.round(Math.min(key.getWidth(), key.getHeight()) * 1.1f);
        }
        float base = PinLayoutConfig.BASE_BUTTON_DIAMETER_DP
                * key.getResources().getDisplayMetrics().density;
        return Math.round(base * layout.buttonRadiusScale());
    }

    private float effectiveTextScale() {
        return layout.enabled ? layout.glassTextScale() : 1.2f;
    }

    void applyPasswordOffset(boolean frameUpdated) {
        if (closed || password == null) return;
        // 自定义布局开启时密码行不再额外上移，避免与布局引擎叠加。
        if (layout.enabled) {
            float current = password.getTranslationY();
            float restored = passwordOffset.restore(current);
            if (Math.abs(restored - current) > .01f) password.setTranslationY(restored);
            return;
        }
        float current = password.getTranslationY();
        float offset = orientation == Configuration.ORIENTATION_PORTRAIT
                ? -76f * page.getResources().getDisplayMetrics().density : 0f;
        password.setTranslationY(passwordOffset.apply(current, offset, frameUpdated));
    }

    void touch(View target, int action) {
        if (closed) return;
        Key source = null;
        for (Key key : keys) if (key.view == target) source = key;
        if (source == null) return;
        if (action == MotionEvent.ACTION_DOWN) {
            releaseSource(source);
            ArrayList<Key> affected = new ArrayList<>();
            activePresses.put(source, affected);
            int[] origin = new int[2];
            source.view.getLocationOnScreen(origin);
            for (Key key : keys) {
                int[] location = new int[2];
                key.view.getLocationOnScreen(location);
                float dx = location[0] + key.view.getWidth() / 2f - origin[0] - source.view.getWidth() / 2f;
                float dy = location[1] + key.view.getHeight() / 2f - origin[1] - source.view.getHeight() / 2f;
                float width = Math.max(key.view.getWidth(), source.view.getWidth());
                float height = Math.max(key.view.getHeight(), source.view.getHeight());
                if (key == source || (Math.abs(dx) <= width * 1.6f && Math.abs(dy) <= height * 1.6f)) {
                    GradientDrawable.Orientation direction = Math.abs(dx) > Math.abs(dy)
                            ? (dx > 0 ? GradientDrawable.Orientation.LEFT_RIGHT : GradientDrawable.Orientation.RIGHT_LEFT)
                            : (dy > 0 ? GradientDrawable.Orientation.TOP_BOTTOM : GradientDrawable.Orientation.BOTTOM_TOP);
                    affected.add(key);
                    key.pressCount++;
                    if (key.pressCount == 1 || key == source) key.highlight.press(direction, key == source);
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            releaseSource(source);
        }
    }

    private void releaseSource(Key source) {
        ArrayList<Key> affected = activePresses.remove(source);
        if (affected == null) return;
        for (Key key : affected) {
            if (key.pressCount > 0) key.pressCount--;
            if (key.pressCount == 0) key.highlight.release();
        }
    }

    void clearHighlights() {
        activePresses.clear();
        for (Key key : keys) {
            key.pressCount = 0;
            if (key.highlight != null) key.highlight.clear();
        }
    }

    void close() {
        if (closed) return;
        closed = true;
        safely(() -> page.removeOnAttachStateChangeListener(this));
        safely(() -> {
            if (page.getViewTreeObserver().isAlive()) page.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
        });
        safely(this::clearHighlights);
        for (Key key : keys) safely(key::restore);
        for (Row row : rows.values()) safely(row::restore);
        safely(() -> {
            float current = password.getTranslationY();
            password.setTranslationY(passwordOffset.restore(current));
        });
    }

    private static void safely(Runnable action) {
        try { action.run(); }
        catch (Throwable error) { android.util.Log.w("SuperIsland", "PIN_GLASS 恢复视图失败", error); }
    }

    @Override public void onViewAttachedToWindow(View view) { }
    @Override public void onViewDetachedFromWindow(View view) { close(); }
    @Override public void onWindowFocusChanged(boolean hasFocus) { if (!hasFocus) clearHighlights(); }

    private final class Row {
        final ViewGroup view;
        final float base;
        final boolean clip;
        final int offsetDp;
        float applied;
        Row(ViewGroup view, int offsetDp) {
            this.view = view; this.offsetDp = offsetDp;
            base = view.getTranslationY(); clip = view.getClipChildren();
            applied = base;
            refresh();
        }
        /** 自定义布局下行偏移为 0，只为放宽裁切保留 clip 处理。 */
        void refresh() {
            applied = layout.enabled ? base : base + (orientation == Configuration.ORIENTATION_PORTRAIT
                    ? offsetDp * page.getResources().getDisplayMetrics().density : 0f);
        }
        void apply() {
            view.setClipChildren(false);
            refresh();
            view.setTranslationY(applied);
        }
        void restore() {
            view.setClipChildren(clip);
            if (Math.abs(view.getTranslationY() - applied) < .01f) view.setTranslationY(base);
        }
    }

    private final class Key {
        final ViewGroup view;
        final TextView number, letters;
        final Drawable background;
        final float numberSize, lettersSize;
        final boolean clip, paddingClip;
        ImageView overlay;
        PinGlassHighlight highlight;
        int pressCount;
        Key(ViewGroup view, TextView number, TextView letters) {
            this.view = view; this.number = number; this.letters = letters;
            background = view.getBackground(); numberSize = number.getTextSize(); lettersSize = letters.getTextSize();
            clip = view.getClipChildren(); paddingClip = view.getClipToPadding();
        }
        void apply() throws Exception {
            overlay = new ImageView(view.getContext());
            overlay.setClickable(false); overlay.setFocusable(false);
            overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            GradientDrawable image = new GradientDrawable();
            image.setColor(0x01ffffff);
            overlay.setImageDrawable(image);
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL); shape.setColor(0x00000000);
            overlay.setBackground(shape); overlay.setClipToOutline(true);
            view.addView(overlay, 0, new ViewGroup.LayoutParams(-1, -1));
            targets.material.apply(overlay);
            highlight = new PinGlassHighlight(overlay);
            view.setClipChildren(false); view.setClipToPadding(false);
            view.setBackground(null);
            applyTextSize();
            layout();
        }
        private void applyTextSize() {
            number.setTextSize(TypedValue.COMPLEX_UNIT_PX, numberSize * effectiveTextScale());
            letters.setTextSize(TypedValue.COMPLEX_UNIT_PX, lettersSize * effectiveTextScale());
        }
        void layout() {
            if (overlay == null) return;
            int size = overlayDiameter(view);
            int x = (view.getWidth() - size) / 2, y = (view.getHeight() - size) / 2;
            int spec = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY);
            overlay.measure(spec, spec); overlay.layout(x, y, x + size, y + size);
        }
        void restore() {
            safely(() -> { if (highlight != null) highlight.clear(); });
            safely(() -> { if (overlay != null) view.removeView(overlay); });
            safely(() -> number.setTextSize(TypedValue.COMPLEX_UNIT_PX, numberSize));
            safely(() -> letters.setTextSize(TypedValue.COMPLEX_UNIT_PX, lettersSize));
            safely(() -> view.setClipChildren(clip));
            safely(() -> view.setClipToPadding(paddingClip));
            safely(() -> view.setBackground(background));
            safely(() -> {
              try {
                background.setAlpha(Math.round(targets.alpha.getFloat(view) * 255f));
                targets.drawableInner.setFloat(background, targets.inner.getFloat(view));
                targets.drawableOuter.setFloat(background, targets.outer.getFloat(view));
                background.setState(view.getDrawableState());
                background.invalidateSelf();
              } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
            });
        }
    }
}

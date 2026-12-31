package miui.systemui.dynamicisland.faceisland;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewOverlay;
import android.view.ViewParent;
import android.view.WindowInsets;

import com.leon.superisland.borderglow.IslandBorderGlowPainter;
import com.leon.superisland.borderglow.SuperIslandBorderTransition;
import com.leon.superisland.module.RuntimeSettings;
import com.leon.superisland.settings.BorderGlowConfig;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 全局接管所有系统超级岛的彩色边框光影。
 * 通过挂接 DynamicIslandBackgroundView.onDraw 绘制外柔光，并用该视图的 ViewOverlay
 * 绘制贴边细描边，不替换原背景 Drawable，兼容退场接管与展开大通知卡片。
 */
public final class SuperIslandBorderGlowController {
    private static final long CONFIG_REFRESH_MS = 250L;
    private static final long DISPLAY_CHECK_INTERVAL_MS = 500L;

    private static final Map<View, TrackedView> TRACKED =
            new WeakHashMap<View, TrackedView>();
    private static final Map<Class<?>, ChildReflect> CHILD_REFLECT_CACHE =
            new WeakHashMap<Class<?>, ChildReflect>();

    private static final IslandBorderGlowPainter PAINTER = new IslandBorderGlowPainter();
    private static final RectF DRAW_RECT = new RectF();
    private static final Rect TEMP_OUTLINE_RECT = new Rect();
    private static final Outline TEMP_OUTLINE = new Outline();
    private static final float[] CUTOUT_BUFFER = new float[2];

    private static volatile BorderGlowConfig.Snapshot cachedSnapshot =
            BorderGlowConfig.Snapshot.defaultSnapshot();
    private static volatile long lastConfigReadMs = 0L;
    private static volatile long lastDisplayCheckMs = 0L;
    private static volatile boolean cachedDisplayOn = true;

    private static boolean fieldsResolved;
    private static Field fieldActualLeft;
    private static Field fieldActualTop;
    private static Field fieldActualRight;
    private static Field fieldActualBottom;
    private static Field fieldStokeWidth;
    private static Field fieldBackgroundAlpha;
    private static Field fieldDrawable;

    private static boolean tickerScheduled;
    private static final Choreographer.FrameCallback FLOW_TICK = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            tickerScheduled = false;
            stepFlow();
        }
    };

    private SuperIslandBorderGlowController() {
    }

    /** 在 DynamicIslandBackgroundView.onDraw 执行后绘制外柔光并同步上层细描边状态。 */
    public static void afterOnDraw(Object rawView, Object rawCanvas) {
        if (!(rawView instanceof View) || !(rawCanvas instanceof Canvas)) return;
        View view = (View) rawView;
        Canvas canvas = (Canvas) rawCanvas;
        BorderGlowConfig.Snapshot snapshot = refreshSnapshotIfNeeded();
        if (!snapshot.superEnabled) {
            cleanupView(view);
            return;
        }
        if (!isDisplayOnThrottled(view)) {
            pauseView(view);
            return;
        }
        if (!view.isShown() || view.getWindowVisibility() != View.VISIBLE) {
            pauseView(view);
            return;
        }

        if (!ensureFields(view)) {
            return;
        }

        TrackedView tracked = trackView(view);
        FrameState state = computeFrameState(view, tracked, snapshot, false);
        if (state == null) {
            tracked.updateHidden();
            syncOverlayState(view, tracked, false);
            maybeManageTicker(snapshot);
            return;
        }

        float density = view.getResources().getDisplayMetrics().density;
        float phaseDeg = state.style.flowEnabled
                ? IslandBorderGlowPainter.phaseDegrees(SystemClock.uptimeMillis())
                : 0f;
        DRAW_RECT.set(state.left, state.top, state.right, state.bottom);

        if (!state.suppressedByExpanded) {
            PAINTER.drawOuterGlow(canvas, DRAW_RECT, state.radius, state.style,
                    phaseDeg, state.alpha, density);
        }
        tracked.update(state, phaseDeg, density, snapshot.superEnabled);
        syncOverlayState(view, tracked, !state.suppressedByExpanded);
        maybeManageTicker(snapshot);
    }

    public static void afterVisibilityChanged(Object rawView, boolean visible) {
        if (!(rawView instanceof View)) return;
        View view = (View) rawView;
        if (!visible) {
            pauseView(view);
        } else {
            BorderGlowConfig.Snapshot snapshot = refreshSnapshotIfNeeded();
            maybeManageTicker(snapshot);
        }
    }

    public static void afterAlphaChanged(Object rawView, float alpha) {
        if (!(rawView instanceof View)) return;
        View view = (View) rawView;
        if (alpha <= 0.01f) {
            pauseView(view);
        } else {
            BorderGlowConfig.Snapshot snapshot = refreshSnapshotIfNeeded();
            maybeManageTicker(snapshot);
        }
    }

    public static void onModuleDisabled(Object rawView) {
        if (!(rawView instanceof View)) return;
        cleanupView((View) rawView);
        maybeManageTicker(BorderGlowConfig.Snapshot.defaultSnapshot());
    }

    private static TrackedView trackView(final View view) {
        TrackedView tracked = TRACKED.get(view);
        if (tracked == null) {
            tracked = new TrackedView(view);
            TRACKED.put(view, tracked);
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    BorderGlowConfig.Snapshot snapshot = refreshSnapshotIfNeeded();
                    maybeManageTicker(snapshot);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    cleanupView(v);
                    maybeManageTicker(refreshSnapshotIfNeeded());
                }
            });
        }
        return tracked;
    }

    private static void cleanupView(View view) {
        TrackedView tracked = TRACKED.remove(view);
        if (tracked == null) return;
        tracked.timeEnvelope.reset();
        tracked.attachedOverlay = false;
        tracked.active = false;
        tracked.removeOverlay(view);
    }

    private static void pauseView(View view) {
        TrackedView tracked = TRACKED.get(view);
        if (tracked == null) return;
        tracked.timeEnvelope.reset();
        tracked.active = false;
        tracked.hidden = true;
        syncOverlayState(view, tracked, false);
    }

    private static void syncOverlayState(View view, TrackedView tracked, boolean visible) {
        ViewOverlay overlay;
        try {
            overlay = view.getOverlay();
        } catch (Throwable ignored) {
            return;
        }
        if (overlay == null) return;
        if (!visible) {
            tracked.rimDrawable.setVisible(false, false);
            if (tracked.attachedOverlay) {
                tracked.removeOverlay(view);
            }
            return;
        }
        if (!tracked.attachedOverlay) {
            overlay.add(tracked.rimDrawable);
            tracked.attachedOverlay = true;
        }
        if (view.getWidth() > 0 && view.getHeight() > 0) {
            tracked.rimDrawable.setBounds(0, 0, view.getWidth(), view.getHeight());
        }
        tracked.rimDrawable.setVisible(true, false);
        tracked.rimDrawable.invalidateSelf();
    }

    private static void maybeManageTicker(BorderGlowConfig.Snapshot snapshot) {
        if (!snapshot.superEnabled && !snapshot.expandedCardEnabled) {
            stopTicker();
            Iterator<Map.Entry<View, TrackedView>> it = TRACKED.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<View, TrackedView> entry = it.next();
                entry.getValue().removeOverlay(entry.getKey());
                it.remove();
            }
            return;
        }
        boolean anyActive = false;
        for (TrackedView tracked : trackedValues()) {
            if (tracked != null && tracked.active && tracked.isAttached()
                    && ((tracked.style != null && tracked.style.flowEnabled)
                            || tracked.timeEnvelope.isAnimating())) {
                anyActive = true;
                break;
            }
        }
        if (!anyActive) {
            stopTicker();
            return;
        }
        if (!tickerScheduled && cachedDisplayOn) {
            Choreographer.getInstance().postFrameCallback(FLOW_TICK);
            tickerScheduled = true;
        }
    }

    private static void stopTicker() {
        if (!tickerScheduled) return;
        tickerScheduled = false;
        try {
            Choreographer.getInstance().removeFrameCallback(FLOW_TICK);
        } catch (Throwable ignored) {
        }
    }

    private static List<TrackedView> trackedValues() {
        return new ArrayList<TrackedView>(TRACKED.values());
    }

    private static void stepFlow() {
        BorderGlowConfig.Snapshot snapshot = refreshSnapshotIfNeeded();
        if (!snapshot.superEnabled && !snapshot.expandedCardEnabled) {
            maybeManageTicker(snapshot);
            return;
        }
        boolean anyDisplaySample = false;
        boolean anyActive = false;
        float phaseDeg = IslandBorderGlowPainter.phaseDegrees(SystemClock.uptimeMillis());
        for (TrackedView tracked : trackedValues()) {
            if (!tracked.active || !tracked.isAttached()) continue;
            boolean flowOn = tracked.style != null && tracked.style.flowEnabled;
            boolean needDrive = flowOn || tracked.timeEnvelope.isAnimating();
            if (!needDrive) continue;
            View view = tracked.viewRef.get();
            if (view == null) continue;
            if (!anyDisplaySample) {
                anyDisplaySample = true;
                if (!isDisplayOnFresh(view)) {
                    pauseView(view);
                    continue;
                }
            }
            if (!view.isShown() || view.getWindowVisibility() != View.VISIBLE) {
                pauseView(view);
                continue;
            }
            tracked.phaseDeg = phaseDeg;
            tracked.rimDrawable.invalidateSelf();
            view.invalidate();
            anyActive = true;
        }
        if (anyActive) {
            Choreographer.getInstance().postFrameCallback(FLOW_TICK);
            tickerScheduled = true;
        } else {
            tickerScheduled = false;
        }
    }

    private static FrameState computeFrameState(View view, TrackedView tracked,
            BorderGlowConfig.Snapshot snapshot, boolean forOverlay) {
        try {
            int left = fieldActualLeft.getInt(view);
            int top = fieldActualTop.getInt(view);
            int right = fieldActualRight.getInt(view);
            int bottom = fieldActualBottom.getInt(view);
            float bgAlpha = fieldBackgroundAlpha != null
                    ? fieldBackgroundAlpha.getFloat(view) : 1.0f;
            Object drawableObj = fieldDrawable != null ? fieldDrawable.get(view) : null;
            float nativeAlpha = computeNativeAlpha(view, bgAlpha, drawableObj);

            if (right <= left + 2 || bottom <= top + 2) {
                tracked.timeEnvelope.reset();
                return null;
            }
            if (!(drawableObj instanceof Drawable)) {
                tracked.timeEnvelope.reset();
                return null;
            }
            Drawable drawable = (Drawable) drawableObj;
            if (drawable instanceof ColorDrawable && ((ColorDrawable) drawable).getColor() == 0) {
                // 退场接管占位透明色，跳过绘制。
                tracked.timeEnvelope.reset();
                return null;
            }
            if (nativeAlpha <= 0.01f) {
                tracked.timeEnvelope.reset();
                return null;
            }

            float l = left;
            float t = top;
            float r = right;
            float b = bottom;
            if (r <= l + 2 || b <= t + 2) {
                tracked.timeEnvelope.reset();
                return null;
            }

            View child = tracked.resolveContentChild(view);
            float radius = readCornerRadius(view, child);
            float maxRadius = Math.min(r - l, b - t) * 0.5f;
            if (radius <= 0f || radius > maxRadius * 2f) {
                radius = Math.min(maxRadius, 22f * view.getResources().getDisplayMetrics().density);
            }
            radius = Math.max(0f, Math.min(radius, maxRadius));

            boolean ownExpanded = isExpandedShowing(child);
            boolean anyExpanded = anyExpandedViewShowing(view, tracked, ownExpanded);
            boolean suppressed = anyExpanded && !ownExpanded;
            boolean hiddenState = isHiddenOrDeletedState(child);
            boolean enabledForThis = ownExpanded
                    ? snapshot.expandedCardEnabled : snapshot.superEnabled;
            if (!enabledForThis) {
                tracked.timeEnvelope.reset();
                return null;
            }
            BorderGlowConfig.Style style = ownExpanded
                    ? snapshot.effectiveExpandedCardStyle() : snapshot.effectiveSuperStyle();

            float density = view.getResources().getDisplayMetrics().density;
            resolveCutoutMetrics(view, CUTOUT_BUFFER);
            float geometryAlpha = SuperIslandBorderTransition.geometryAlpha(
                    l, t, r, b, density, ownExpanded, hiddenState,
                    CUTOUT_BUFFER[0], CUTOUT_BUFFER[1]);
            if (geometryAlpha <= 0.001f) {
                tracked.timeEnvelope.reset();
            }
            boolean targetVisible = !suppressed && !hiddenState
                    && geometryAlpha > 0.001f && nativeAlpha > 0.01f;
            long nowMs = SystemClock.uptimeMillis();
            if (isAppTransitionState(child)) {
                tracked.lastAppTransitionMs = nowMs;
            }
            boolean fastHandoff = !ownExpanded
                    && tracked.lastAppTransitionMs > 0L
                    && (nowMs - tracked.lastAppTransitionMs) <= 600L;
            float timeAlpha = fastHandoff
                    ? tracked.timeEnvelope.step(targetVisible, nowMs,
                            SuperIslandBorderTransition.FAST_HANDOFF_FADE_IN_MS)
                    : tracked.timeEnvelope.step(targetVisible, nowMs);
            float finalAlpha = nativeAlpha * geometryAlpha * timeAlpha;
            if (finalAlpha <= 0.005f && !tracked.timeEnvelope.isAnimating()) {
                return null;
            }

            return new FrameState(l, t, r, b, radius, finalAlpha, style, suppressed);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static float computeNativeAlpha(View view, float bgAlpha, Object drawableObj) {
        float alpha = Math.max(0f, Math.min(1f, bgAlpha));
        if (drawableObj instanceof Drawable) {
            float drawableAlpha = ((Drawable) drawableObj).getAlpha() / 255f;
            alpha = Math.min(alpha, Math.max(0f, Math.min(1f, drawableAlpha)));
        }
        View current = view;
        int depth = 0;
        while (current != null && depth < 5) {
            alpha *= Math.max(0f, Math.min(1f, current.getAlpha()));
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
            depth++;
        }
        return Math.max(0f, Math.min(1f, alpha));
    }

    private static void resolveCutoutMetrics(View view, float[] out) {
        out[0] = view.getWidth() * 0.5f;
        out[1] = 0f;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                WindowInsets insets = view.getRootWindowInsets();
                if (insets != null) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        Rect topRect = cutout.getBoundingRectTop();
                        if (topRect != null && topRect.width() > 0) {
                            int[] rootLoc = new int[2];
                            View root = view.getRootView();
                            if (root != null) root.getLocationOnScreen(rootLoc);
                            int[] viewLoc = new int[2];
                            view.getLocationOnScreen(viewLoc);
                            float cutoutCenterWindow = (topRect.left + topRect.right) * 0.5f;
                            out[0] = cutoutCenterWindow - (viewLoc[0] - rootLoc[0]);
                            out[1] = topRect.width();
                            return;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static float readCornerRadius(View backgroundView, View contentChild) {
        if (contentChild != null) {
            try {
                ViewOutlineProvider provider = contentChild.getOutlineProvider();
                if (provider != null) {
                    TEMP_OUTLINE.setEmpty();
                    provider.getOutline(contentChild, TEMP_OUTLINE);
                    if (TEMP_OUTLINE.getRect(TEMP_OUTLINE_RECT) && TEMP_OUTLINE_RECT.height() > 0) {
                        float r = TEMP_OUTLINE.getRadius();
                        if (r > 0f) return r;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            int resId = backgroundView.getResources().getIdentifier(
                    "island_radius", "dimen", backgroundView.getContext().getPackageName());
            if (resId != 0) {
                return backgroundView.getResources().getDimension(resId);
            }
        } catch (Throwable ignored) {
        }
        return 0f;
    }

    private static boolean isExpandedShowing(View contentChild) {
        if (contentChild == null) return false;
        try {
            ChildReflect reflect = resolveChildReflect(contentChild.getClass());
            if (reflect.isExpandedShowingMethod != null) {
                Object result = reflect.isExpandedShowingMethod.invoke(contentChild);
                if (result instanceof Boolean) return (Boolean) result;
            }
            if (reflect.isExpandedMethod != null) {
                Object result = reflect.isExpandedMethod.invoke(contentChild);
                if (result instanceof Boolean && (Boolean) result) {
                    return true;
                }
            }
            if (reflect.stateField != null) {
                Object state = reflect.stateField.get(contentChild);
                if (state != null && state.getClass().getSimpleName().contains("Expanded")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isHiddenOrDeletedState(View contentChild) {
        if (contentChild == null) return false;
        try {
            ChildReflect reflect = resolveChildReflect(contentChild.getClass());
            if (reflect.stateField != null) {
                Object state = reflect.stateField.get(contentChild);
                if (state != null) {
                    String name = state.getClass().getSimpleName();
                    if (name.contains("Hidden") || name.contains("Deleted")) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isAppTransitionState(View contentChild) {
        if (contentChild == null) return false;
        try {
            ChildReflect reflect = resolveChildReflect(contentChild.getClass());
            if (reflect.stateField != null) {
                Object state = reflect.stateField.get(contentChild);
                if (state != null) {
                    String name = state.getClass().getSimpleName();
                    if (name.contains("AppExpanded") || name.contains("MiniWindowExpanded")) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean anyExpandedViewShowing(View currentView, TrackedView currentTracked,
            boolean currentExpanded) {
        if (currentExpanded) return true;
        for (TrackedView tracked : trackedValues()) {
            if (tracked == currentTracked) continue;
            View other = tracked.viewRef.get();
            if (other == null || other == currentView) continue;
            if (!other.isShown() || other.getWindowVisibility() != View.VISIBLE) continue;
            float alpha = readEffectiveAlpha(other);
            if (alpha <= 0.05f) continue;
            View child = tracked.resolveContentChild(other);
            if (isExpandedShowing(child)) {
                return true;
            }
        }
        return false;
    }

    private static float readEffectiveAlpha(View view) {
        try {
            if (!fieldsResolved) ensureFields(view);
            float bgAlpha = fieldBackgroundAlpha != null ? fieldBackgroundAlpha.getFloat(view) : 1f;
            return Math.max(0f, Math.min(1f, bgAlpha * view.getAlpha()));
        } catch (Throwable ignored) {
            return view.getAlpha();
        }
    }

    private static boolean ensureFields(View view) {
        if (fieldsResolved) return true;
        synchronized (SuperIslandBorderGlowController.class) {
            if (fieldsResolved) return true;
            Class<?> type = view.getClass();
            fieldActualLeft = findField(type, "actualLeft");
            fieldActualTop = findField(type, "actualTop");
            fieldActualRight = findField(type, "actualWidth");
            fieldActualBottom = findField(type, "actualHeight");
            fieldStokeWidth = findField(type, "stokeWidth");
            fieldBackgroundAlpha = findField(type, "backgroundAlpha");
            fieldDrawable = findField(type, "drawable");
            boolean ok = fieldActualLeft != null && fieldActualTop != null
                    && fieldActualRight != null && fieldActualBottom != null;
            fieldsResolved = ok;
            return ok;
        }
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field f = current.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private static ChildReflect resolveChildReflect(Class<?> type) {
        ChildReflect cached = CHILD_REFLECT_CACHE.get(type);
        if (cached != null) return cached;
        synchronized (CHILD_REFLECT_CACHE) {
            cached = CHILD_REFLECT_CACHE.get(type);
            if (cached != null) return cached;
            Method expandedShowing = findMethod0(type, "isExpandedShowing");
            Method expanded = findMethod0(type, "isExpanded");
            Field state = findField(type, "state");
            cached = new ChildReflect(expandedShowing, expanded, state);
            CHILD_REFLECT_CACHE.put(type, cached);
            return cached;
        }
    }

    private static Method findMethod0(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Method m = current.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static BorderGlowConfig.Snapshot refreshSnapshotIfNeeded() {
        long now = SystemClock.uptimeMillis();
        if (now - lastConfigReadMs >= CONFIG_REFRESH_MS || lastConfigReadMs == 0L) {
            lastConfigReadMs = now;
            try {
                cachedSnapshot = RuntimeSettings.borderGlowSnapshot();
            } catch (Throwable ignored) {
            }
        }
        return cachedSnapshot;
    }

    private static boolean isDisplayOnThrottled(View view) {
        long now = SystemClock.uptimeMillis();
        if (now - lastDisplayCheckMs < DISPLAY_CHECK_INTERVAL_MS && lastDisplayCheckMs != 0L) {
            return cachedDisplayOn;
        }
        return isDisplayOnFresh(view);
    }

    private static boolean isDisplayOnFresh(View view) {
        lastDisplayCheckMs = SystemClock.uptimeMillis();
        try {
            DisplayManager dm = (DisplayManager) view.getContext()
                    .getSystemService(DisplayManager.class);
            if (dm == null) dm = (DisplayManager) view.getContext().getSystemService("display");
            if (dm != null) {
                Display display = dm.getDisplay(Display.DEFAULT_DISPLAY);
                if (display != null) {
                    int state = display.getState();
                    cachedDisplayOn = state == Display.STATE_ON;
                    return cachedDisplayOn;
                }
            }
        } catch (Throwable ignored) {
        }
        cachedDisplayOn = view.isShown() && view.getWindowVisibility() == View.VISIBLE;
        return cachedDisplayOn;
    }

    private static final class FrameState {
        final float left, top, right, bottom, radius, alpha;
        final BorderGlowConfig.Style style;
        final boolean suppressedByExpanded;

        FrameState(float left, float top, float right, float bottom, float radius,
                float alpha, BorderGlowConfig.Style style, boolean suppressedByExpanded) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.radius = radius;
            this.alpha = alpha;
            this.style = style;
            this.suppressedByExpanded = suppressedByExpanded;
        }
    }

    private static final class ChildReflect {
        final Method isExpandedShowingMethod;
        final Method isExpandedMethod;
        final Field stateField;

        ChildReflect(Method isExpandedShowingMethod, Method isExpandedMethod, Field stateField) {
            this.isExpandedShowingMethod = isExpandedShowingMethod;
            this.isExpandedMethod = isExpandedMethod;
            this.stateField = stateField;
        }
    }

    private static final class TrackedView {
        final WeakReference<View> viewRef;
        final RimOverlayDrawable rimDrawable;
        final SuperIslandBorderTransition.TimeEnvelope timeEnvelope =
                new SuperIslandBorderTransition.TimeEnvelope();
        long lastAppTransitionMs = 0L;
        WeakReference<View> contentChildRef;
        boolean attachedOverlay;
        boolean active;
        boolean hidden;
        float left, top, right, bottom, radius, alpha, phaseDeg, density;
        BorderGlowConfig.Style style;

        TrackedView(View view) {
            viewRef = new WeakReference<View>(view);
            rimDrawable = new RimOverlayDrawable(this);
        }

        boolean isAttached() {
            View v = viewRef.get();
            return v != null && v.isAttachedToWindow();
        }

        void update(FrameState state, float phaseDeg, float density, boolean enabled) {
            this.left = state.left;
            this.top = state.top;
            this.right = state.right;
            this.bottom = state.bottom;
            this.radius = state.radius;
            this.alpha = state.alpha;
            this.style = state.style;
            this.phaseDeg = phaseDeg;
            this.density = density;
            this.active = enabled && !state.suppressedByExpanded;
            this.hidden = false;
        }

        void updateHidden() {
            this.active = false;
            this.hidden = true;
        }

        View resolveContentChild(View parent) {
            View cached = contentChildRef != null ? contentChildRef.get() : null;
            if (cached != null && cached.getParent() == parent) return cached;
            if (!(parent instanceof ViewGroup)) return null;
            ViewGroup group = (ViewGroup) parent;
            View found = null;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child == null) continue;
                String name = child.getClass().getName();
                if (name.endsWith("DynamicIslandBaseContentView")
                        || name.contains("DynamicIslandContentView")) {
                    found = child;
                    break;
                }
                if (found == null) found = child;
            }
            if (found != null) {
                contentChildRef = new WeakReference<View>(found);
            }
            return found;
        }

        void removeOverlay(View view) {
            if (!attachedOverlay) return;
            attachedOverlay = false;
            try {
                ViewOverlay overlay = view.getOverlay();
                if (overlay != null) overlay.remove(rimDrawable);
            } catch (Throwable ignored) {
            }
        }
    }

    private static final class RimOverlayDrawable extends Drawable {
        private final TrackedView tracked;
        private final RectF drawRect = new RectF();

        RimOverlayDrawable(TrackedView tracked) {
            this.tracked = tracked;
        }

        @Override
        public void draw(Canvas canvas) {
            if (canvas == null) return;
            BorderGlowConfig.Snapshot snapshot = refreshSnapshotIfNeeded();
            if (!snapshot.superEnabled && !snapshot.expandedCardEnabled) return;
            TrackedView t = tracked;
            if (!t.active || t.hidden || t.style == null || t.alpha <= 0.005f) return;
            View view = t.viewRef.get();
            if (view == null || !view.isShown() || view.getWindowVisibility() != View.VISIBLE) {
                return;
            }
            float phaseDeg = t.style.flowEnabled
                    ? IslandBorderGlowPainter.phaseDegrees(SystemClock.uptimeMillis())
                    : 0f;
            drawRect.set(t.left, t.top, t.right, t.bottom);
            PAINTER.drawCrispRim(canvas, drawRect, t.radius, t.style,
                    phaseDeg, t.alpha, t.density > 0f ? t.density : 3f);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}

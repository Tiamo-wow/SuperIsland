package com.android.systemui.faceisland;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.hardware.display.DisplayManager;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewOverlay;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import com.leon.superisland.borderglow.IslandBorderGlowPainter;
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
 * 仅针对顶部弹出的悬浮通知横幅（Heads-Up Notification）叠加彩色边框光影。
 * 通过 NotificationBackgroundView.onDraw 触发，严格校验主背景与祖先 ExpandableNotificationRow.isPinned()，
 * 不会影响下拉通知栏列表与锁屏常驻通知卡片；通过宿主父容器未裁剪 Overlay 绘制外柔光与贴边细描边。
 */
public final class HeadsUpNotificationBorderGlowController {
    private static final long CONFIG_REFRESH_MS = 250L;
    private static final long DISPLAY_CHECK_INTERVAL_MS = 500L;

    private static final Map<View, TrackedView> TRACKED = new WeakHashMap<View, TrackedView>();
    private static final Map<Class<?>, RowReflect> ROW_REFLECT_CACHE =
            new WeakHashMap<Class<?>, RowReflect>();
    private static final Map<Class<?>, Field> EXT_CLIP_CACHE =
            new WeakHashMap<Class<?>, Field>();

    private static final IslandBorderGlowPainter PAINTER = new IslandBorderGlowPainter();
    private static final Rect BG_BOUNDS = new Rect();
    private static final Rect OUTLINE_RECT = new Rect();
    private static final Outline TEMP_OUTLINE = new Outline();

    private static volatile BorderGlowConfig.Snapshot cachedSnapshot =
            BorderGlowConfig.Snapshot.defaultSnapshot();
    private static volatile long lastConfigReadMs = 0L;
    private static volatile long lastDisplayCheckMs = 0L;
    private static volatile boolean cachedDisplayOn = true;

    private static boolean fieldsResolved;
    private static Field fieldClipTop;
    private static Field fieldClipBottom;
    private static Field fieldTopOverlap;
    private static Field fieldBottomOverlap;
    private static Field fieldDrawableAlpha;
    private static Field fieldBackground;
    private static Field fieldInjector;
    private static Method methodGetActualWidth;
    private static Method methodGetActualHeight;
    private static Method methodGetCornerRadii;

    private static boolean tickerScheduled;
    private static final Choreographer.FrameCallback FLOW_TICK = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            tickerScheduled = false;
            stepFlow();
        }
    };

    private HeadsUpNotificationBorderGlowController() {
    }

    /** 在 NotificationBackgroundView.onDraw 执行后判断是否为顶部悬浮通知并通过未裁剪 Overlay 绘制光影。 */
    public static void afterOnDraw(Object rawView, Object rawCanvas) {
        if (!(rawView instanceof View)) return;
        View view = (View) rawView;
        BorderGlowConfig.Snapshot snapshot = refreshSnapshotIfNeeded();
        if (!snapshot.headsUpEnabled) {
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
        if (!ensureFields(view)) return;

        TrackedView tracked = trackView(view);
        View row = tracked.resolveRow(view);
        if (row == null || isChildInGroup(row) || !isPrimaryBackground(row, view)
                || !isPinnedHeadsUp(row) || !row.isShown()) {
            pauseView(view);
            return;
        }
        cleanupOtherForRow(view, row);

        FrameState state = computeState(view, row, snapshot);
        if (state == null) {
            pauseView(view);
            return;
        }

        float phaseDeg = state.style.flowEnabled
                ? IslandBorderGlowPainter.phaseDegrees(SystemClock.uptimeMillis())
                : 0f;

        tracked.update(state, row, phaseDeg, state.density);
        View overlayHost = attachOverlayIfNeeded(row, tracked);
        if (overlayHost != null) {
            tracked.overlayDrawable.invalidateSelf();
            overlayHost.invalidate();
        }
        maybeManageTicker(snapshot);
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
                    maybeManageTicker(refreshSnapshotIfNeeded());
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

    private static void cleanupOtherForRow(View keepView, View row) {
        List<TrackedView> snapshot = trackedValues();
        for (TrackedView other : snapshot) {
            if (other == null) continue;
            View otherView = other.viewRef.get();
            if (otherView == null || otherView == keepView) continue;
            View otherRow = other.rowRef != null ? other.rowRef.get() : null;
            if (otherRow == row || !other.isAttached()) {
                pauseView(otherView);
            }
        }
    }

    private static void cleanupView(View view) {
        TrackedView tracked = TRACKED.remove(view);
        if (tracked == null) return;
        tracked.removeOverlay();
        tracked.active = false;
    }

    private static void pauseView(View view) {
        TrackedView tracked = TRACKED.get(view);
        if (tracked == null) return;
        tracked.active = false;
        tracked.removeOverlay();
    }

    private static View resolveOverlayHost(View row) {
        View parent = row.getParent() instanceof View ? (View) row.getParent() : null;
        if (parent != null && parent != row
                && parent.getWidth() >= row.getWidth()
                && parent.getHeight() > row.getHeight()) {
            return parent;
        }
        return null;
    }

    private static View attachOverlayIfNeeded(View row, TrackedView tracked) {
        View host = resolveOverlayHost(row);
        if (host != null && tracked.overlayHostRef != null
                && tracked.overlayHostRef.get() == host && tracked.attachedOverlay) {
            updateOverlayBounds(host, tracked);
            tracked.ensurePreDrawListener(host);
            tracked.overlayDrawable.setVisible(true, false);
            return host;
        }
        tracked.removeOverlay();
        View targetHost = host != null ? host : row;
        try {
            ViewOverlay overlay = targetHost == row ? row.getOverlay() : targetHost.getOverlay();
            if (overlay != null) {
                updateOverlayBounds(targetHost, tracked);
                overlay.add(tracked.overlayDrawable);
                tracked.overlayHostRef = new WeakReference<View>(targetHost);
                tracked.usesLargeHost = (host != null);
                tracked.attachedOverlay = true;
                tracked.overlayDrawable.setVisible(true, false);
                tracked.ensurePreDrawListener(targetHost);
                return targetHost;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void updateOverlayBounds(View host, TrackedView tracked) {
        if (host.getWidth() > 0 && host.getHeight() > 0) {
            tracked.overlayDrawable.setBounds(0, 0, host.getWidth(), host.getHeight());
        }
    }

    private static void maybeManageTicker(BorderGlowConfig.Snapshot snapshot) {
        if (!snapshot.headsUpEnabled) {
            stopTicker();
            Iterator<Map.Entry<View, TrackedView>> it = TRACKED.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<View, TrackedView> entry = it.next();
                entry.getValue().removeOverlay();
                it.remove();
            }
            return;
        }
        BorderGlowConfig.Style style = snapshot.effectiveHeadsUpStyle();
        boolean anyFlow = false;
        if (style.flowEnabled) {
            for (TrackedView tracked : trackedValues()) {
                if (tracked != null && tracked.active && tracked.isAttached()) {
                    anyFlow = true;
                    break;
                }
            }
        }
        if (!anyFlow) {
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
        if (!snapshot.headsUpEnabled) {
            maybeManageTicker(snapshot);
            return;
        }
        BorderGlowConfig.Style style = snapshot.effectiveHeadsUpStyle();
        if (!style.flowEnabled) return;
        boolean anyDisplaySample = false;
        boolean anyActive = false;
        for (TrackedView tracked : trackedValues()) {
            if (!tracked.active || !tracked.isAttached()) continue;
            View view = tracked.viewRef.get();
            View row = tracked.rowRef != null ? tracked.rowRef.get() : null;
            if (view == null || row == null) continue;
            if (!anyDisplaySample) {
                anyDisplaySample = true;
                if (!isDisplayOnFresh(view)) {
                    pauseView(view);
                    continue;
                }
            }
            if (!view.isShown() || !row.isShown() || isChildInGroup(row)
                    || !isPrimaryBackground(row, view) || !isPinnedHeadsUp(row)) {
                pauseView(view);
                continue;
            }
            tracked.phaseDeg = IslandBorderGlowPainter.phaseDegrees(SystemClock.uptimeMillis());
            View host = tracked.overlayHostRef != null ? tracked.overlayHostRef.get() : null;
            tracked.overlayDrawable.invalidateSelf();
            if (host != null) host.invalidate();
            anyActive = true;
        }
        if (anyActive) {
            Choreographer.getInstance().postFrameCallback(FLOW_TICK);
            tickerScheduled = true;
        } else {
            tickerScheduled = false;
        }
    }

    private static FrameState computeState(View view, View row, BorderGlowConfig.Snapshot snapshot) {
        try {
            if (isChildInGroup(row) || !isPrimaryBackground(row, view)) return null;
            int bgW = view.getWidth();
            int bgH = view.getHeight();
            if (bgW <= 2 || bgH <= 2) return null;
            int actualW = methodGetActualWidth != null
                    ? number(methodGetActualWidth.invoke(view), bgW) : bgW;
            int actualH = methodGetActualHeight != null
                    ? number(methodGetActualHeight.invoke(view), bgH) : bgH;
            if (actualW <= 2 || actualH <= 2) return null;

            int clipTop = fieldClipTop != null ? fieldClipTop.getInt(view) : 0;
            int clipBottom = fieldClipBottom != null ? fieldClipBottom.getInt(view) : 0;
            int topOverlap = fieldTopOverlap != null ? fieldTopOverlap.getInt(view) : 0;
            int bottomOverlap = fieldBottomOverlap != null ? fieldBottomOverlap.getInt(view) : 0;
            int drawableAlpha = fieldDrawableAlpha != null ? fieldDrawableAlpha.getInt(view) : 255;
            int extClipBottom = readExtClipBottom(view);

            Drawable bgDrawable = fieldBackground != null ? (Drawable) fieldBackground.get(view) : null;
            int bgAlpha = bgDrawable != null ? bgDrawable.getAlpha() : 255;
            float drawableAlphaFactor = (Math.max(0, Math.min(255, drawableAlpha)) / 255f)
                    * (Math.max(0, Math.min(255, bgAlpha)) / 255f);
            float alpha = drawableAlphaFactor * chainAlpha(view, row);
            if (alpha <= 0.01f) return null;

            float left = 0f;
            float top = Math.max(clipTop, topOverlap);
            float right = Math.min(actualW, bgW);
            int bottomClip = Math.max(Math.max(clipBottom, extClipBottom), bottomOverlap);
            float bottom = Math.min(actualH, bgH) - bottomClip;

            BG_BOUNDS.setEmpty();
            if (bgDrawable != null) {
                BG_BOUNDS.set(bgDrawable.getBounds());
                if (BG_BOUNDS.width() > 2 && BG_BOUNDS.height() > 2) {
                    left = Math.max(left, (float) BG_BOUNDS.left);
                    top = Math.max(top, (float) BG_BOUNDS.top);
                    right = Math.min(right, (float) BG_BOUNDS.right);
                    bottom = Math.min(bottom, (float) BG_BOUNDS.bottom);
                }
            }

            float outlineRadius = -1f;
            try {
                ViewOutlineProvider provider = view.getOutlineProvider();
                if (provider != null) {
                    TEMP_OUTLINE.setEmpty();
                    provider.getOutline(view, TEMP_OUTLINE);
                    OUTLINE_RECT.setEmpty();
                    if (TEMP_OUTLINE.getRect(OUTLINE_RECT) && !OUTLINE_RECT.isEmpty()) {
                        left = Math.max(left, (float) OUTLINE_RECT.left);
                        top = Math.max(top, (float) OUTLINE_RECT.top);
                        right = Math.min(right, (float) OUTLINE_RECT.right);
                        bottom = Math.min(bottom, (float) OUTLINE_RECT.bottom);
                    }
                    float r = TEMP_OUTLINE.getRadius();
                    if (r > 0.5f) outlineRadius = r;
                }
            } catch (Throwable ignored) {
            }

            float w = right - left;
            float h = bottom - top;
            if (w <= 2f || h <= 2f) return null;

            float radius = outlineRadius > 0.5f
                    ? Math.min(outlineRadius, Math.min(w, h) * 0.5f)
                    : readRadius(view, w, h);
            BorderGlowConfig.Style style = snapshot.effectiveHeadsUpStyle();
            float density = view.getResources().getDisplayMetrics().density;
            return new FrameState(left, top, right, bottom,
                    radius, alpha, drawableAlphaFactor, style, density);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int readExtClipBottom(View view) {
        if (fieldInjector == null) return 0;
        try {
            Object injector = fieldInjector.get(view);
            if (injector == null) return 0;
            Field f = resolveExtClipField(injector.getClass());
            return f != null ? f.getInt(injector) : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static Field resolveExtClipField(Class<?> type) {
        Field cached = EXT_CLIP_CACHE.get(type);
        if (cached != null) return cached;
        synchronized (EXT_CLIP_CACHE) {
            cached = EXT_CLIP_CACHE.get(type);
            if (cached != null) return cached;
            cached = findField(type, "extClipBottomAmount");
            if (cached != null) {
                cached.setAccessible(true);
            }
            EXT_CLIP_CACHE.put(type, cached);
            return cached;
        }
    }

    private static float readRadius(View view, float w, float h) {
        float maxRadius = Math.min(w, h) * 0.5f;
        if (methodGetCornerRadii != null) {
            try {
                Object raw = methodGetCornerRadii.invoke(view);
                if (raw instanceof float[] && ((float[]) raw).length >= 1) {
                    float r = ((float[]) raw)[0];
                    if (r > 0.5f && r <= maxRadius * 2.5f) {
                        return Math.min(r, maxRadius);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        float fallback = 20f * view.getResources().getDisplayMetrics().density;
        return Math.min(fallback, maxRadius);
    }

    private static float chainAlpha(View start, View ancestor) {
        float alpha = 1f;
        View current = start;
        int depth = 0;
        while (current != null && depth < 12) {
            alpha *= Math.max(0f, Math.min(1f, current.getAlpha()));
            if (current == ancestor) break;
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
            depth++;
        }
        return Math.max(0f, Math.min(1f, alpha));
    }

    private static boolean mapRectToHost(View start, View host, RectF out, float[] radiusScaleOut) {
        RectF currentRect = new RectF(out);
        float scaleX = 1f;
        View current = start;
        int depth = 0;
        while (current != null && depth < 12) {
            if (current == host) {
                out.set(currentRect);
                radiusScaleOut[0] = scaleX;
                return true;
            }
            Matrix matrix = current.getMatrix();
            if (matrix != null && !matrix.isIdentity()) {
                matrix.mapRect(currentRect);
                scaleX *= current.getScaleX();
            }
            currentRect.offset(current.getLeft() - current.getScrollX(),
                    current.getTop() - current.getScrollY());
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
            depth++;
        }
        return false;
    }

    private static boolean isChildInGroup(View row) {
        try {
            RowReflect reflect = resolveRowReflect(row.getClass());
            if (reflect.isChildInGroupMethod != null) {
                Object result = reflect.isChildInGroupMethod.invoke(row);
                if (result instanceof Boolean) return (Boolean) result;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isPrimaryBackground(View row, View view) {
        try {
            RowReflect reflect = resolveRowReflect(row.getClass());
            if (reflect.backgroundNormalField != null) {
                Object bg = reflect.backgroundNormalField.get(row);
                if (bg instanceof View) {
                    return bg == view;
                }
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    private static boolean isPinnedHeadsUp(View row) {
        try {
            RowReflect reflect = resolveRowReflect(row.getClass());
            if (reflect.isPinnedMethod != null) {
                Object result = reflect.isPinnedMethod.invoke(row);
                if (result instanceof Boolean) return (Boolean) result;
            }
            if (reflect.isHeadsUpStateMethod != null) {
                Object result = reflect.isHeadsUpStateMethod.invoke(row);
                if (result instanceof Boolean) return (Boolean) result;
            }
        } catch (Throwable ignored) {
        }
        return false;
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
                    cachedDisplayOn = display.getState() == Display.STATE_ON;
                    return cachedDisplayOn;
                }
            }
        } catch (Throwable ignored) {
        }
        cachedDisplayOn = view.isShown() && view.getWindowVisibility() == View.VISIBLE;
        return cachedDisplayOn;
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

    private static boolean ensureFields(View view) {
        if (fieldsResolved) return true;
        synchronized (HeadsUpNotificationBorderGlowController.class) {
            if (fieldsResolved) return true;
            Class<?> type = view.getClass();
            fieldClipTop = findField(type, "mClipTopAmount");
            fieldClipBottom = findField(type, "mClipBottomAmount");
            fieldTopOverlap = findField(type, "mTopOverlap");
            fieldBottomOverlap = findField(type, "mBottomOverlap");
            fieldDrawableAlpha = findField(type, "mDrawableAlpha");
            fieldBackground = findField(type, "mBackground");
            fieldInjector = findField(type, "mNotificationBackgroundViewInjector");
            methodGetActualWidth = findMethod0(type, "getActualWidth");
            methodGetActualHeight = findMethod0(type, "getActualHeight");
            methodGetCornerRadii = findMethod0(type, "getCornerRadii");
            fieldsResolved = fieldClipTop != null || methodGetActualWidth != null;
            return fieldsResolved;
        }
    }

    private static RowReflect resolveRowReflect(Class<?> type) {
        RowReflect cached = ROW_REFLECT_CACHE.get(type);
        if (cached != null) return cached;
        synchronized (ROW_REFLECT_CACHE) {
            cached = ROW_REFLECT_CACHE.get(type);
            if (cached != null) return cached;
            cached = new RowReflect(
                    findMethod0(type, "isPinned"),
                    findMethod0(type, "isHeadsUpState"),
                    findMethod0(type, "isChildInGroup"),
                    findField(type, "mBackgroundNormal"));
            ROW_REFLECT_CACHE.put(type, cached);
            return cached;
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

    private static int number(Object value, int fallback) {
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    private static boolean isInFront(View candidateRow, View selfRow) {
        float cz = candidateRow.getZ();
        float sz = selfRow.getZ();
        if (cz != sz) return cz > sz;
        ViewParent cp = candidateRow.getParent();
        ViewParent sp = selfRow.getParent();
        if (cp instanceof ViewGroup && cp == sp) {
            int ci = ((ViewGroup) cp).indexOfChild(candidateRow);
            int si = ((ViewGroup) sp).indexOfChild(selfRow);
            if (ci >= 0 && si >= 0 && ci != si) return ci > si;
        }
        return candidateRow.getTranslationY() < selfRow.getTranslationY();
    }

    private static final class RowReflect {
        final Method isPinnedMethod;
        final Method isHeadsUpStateMethod;
        final Method isChildInGroupMethod;
        final Field backgroundNormalField;

        RowReflect(Method isPinnedMethod, Method isHeadsUpStateMethod,
                Method isChildInGroupMethod, Field backgroundNormalField) {
            this.isPinnedMethod = isPinnedMethod;
            this.isHeadsUpStateMethod = isHeadsUpStateMethod;
            this.isChildInGroupMethod = isChildInGroupMethod;
            this.backgroundNormalField = backgroundNormalField;
        }
    }

    private static final class FrameState {
        final float localLeft, localTop, localRight, localBottom;
        final float radius, alpha, drawableAlphaFactor, density;
        final BorderGlowConfig.Style style;

        FrameState(float localLeft, float localTop, float localRight, float localBottom,
                float radius, float alpha, float drawableAlphaFactor,
                BorderGlowConfig.Style style, float density) {
            this.localLeft = localLeft;
            this.localTop = localTop;
            this.localRight = localRight;
            this.localBottom = localBottom;
            this.radius = radius;
            this.alpha = alpha;
            this.drawableAlphaFactor = drawableAlphaFactor;
            this.style = style;
            this.density = density;
        }
    }

    private static final class TrackedView {
        final WeakReference<View> viewRef;
        final GlowOverlayDrawable overlayDrawable;
        WeakReference<View> rowRef;
        WeakReference<View> overlayHostRef;
        boolean usesLargeHost;
        boolean attachedOverlay;
        boolean active;
        float localLeft, localTop, localRight, localBottom, radius, alpha, drawableAlphaFactor, phaseDeg, density;
        BorderGlowConfig.Style style;

        private ViewTreeObserver preDrawObserver;
        private View preDrawHost;
        private final ViewTreeObserver.OnPreDrawListener preDrawListener =
                new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!active || !attachedOverlay) return true;
                View view = viewRef.get();
                View row = rowRef != null ? rowRef.get() : null;
                View host = overlayHostRef != null ? overlayHostRef.get() : null;
                if (view == null || row == null || host == null) {
                    return true;
                }
                if (!view.isShown() || !row.isShown() || isChildInGroup(row)
                        || !isPrimaryBackground(row, view) || !isPinnedHeadsUp(row)) {
                    pauseView(view);
                    return true;
                }
                if (host.getWidth() > 0 && host.getHeight() > 0) {
                    overlayDrawable.setBounds(0, 0, host.getWidth(), host.getHeight());
                }
                overlayDrawable.invalidateSelf();
                host.invalidate();
                return true;
            }
        };

        TrackedView(View view) {
            viewRef = new WeakReference<View>(view);
            overlayDrawable = new GlowOverlayDrawable(this);
        }

        void ensurePreDrawListener(View host) {
            if (host == null || preDrawHost == host) return;
            removePreDrawListener();
            ViewTreeObserver observer = host.getViewTreeObserver();
            if (observer != null && observer.isAlive()) {
                preDrawObserver = observer;
                preDrawHost = host;
                observer.addOnPreDrawListener(preDrawListener);
            }
        }

        void removePreDrawListener() {
            if (preDrawObserver != null && preDrawObserver.isAlive()) {
                try {
                    preDrawObserver.removeOnPreDrawListener(preDrawListener);
                } catch (Throwable ignored) {
                }
            }
            preDrawObserver = null;
            preDrawHost = null;
        }

        boolean isAttached() {
            View v = viewRef.get();
            View r = rowRef != null ? rowRef.get() : null;
            return v != null && v.isAttachedToWindow() && r != null && r.isAttachedToWindow();
        }

        View resolveRow(View view) {
            View cached = rowRef != null ? rowRef.get() : null;
            if (cached != null && cached.isShown()) return cached;
            View current = view.getParent() instanceof View ? (View) view.getParent() : null;
            int depth = 0;
            while (current != null && depth < 10) {
                String name = current.getClass().getName();
                if (name.endsWith("ExpandableNotificationRow")
                        || name.contains("ExpandableNotificationRow")) {
                    rowRef = new WeakReference<View>(current);
                    return current;
                }
                current = current.getParent() instanceof View ? (View) current.getParent() : null;
                depth++;
            }
            return null;
        }

        void update(FrameState state, View row, float phaseDeg, float density) {
            rowRef = new WeakReference<View>(row);
            this.localLeft = state.localLeft;
            this.localTop = state.localTop;
            this.localRight = state.localRight;
            this.localBottom = state.localBottom;
            this.radius = state.radius;
            this.alpha = state.alpha;
            this.drawableAlphaFactor = state.drawableAlphaFactor;
            this.style = state.style;
            this.phaseDeg = phaseDeg;
            this.density = density;
            this.active = true;
        }

        void removeOverlay() {
            removePreDrawListener();
            if (!attachedOverlay) return;
            attachedOverlay = false;
            View host = overlayHostRef != null ? overlayHostRef.get() : null;
            overlayHostRef = null;
            if (host != null) {
                try {
                    ViewOverlay overlay = host.getOverlay();
                    if (overlay != null) overlay.remove(overlayDrawable);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static final class GlowOverlayDrawable extends Drawable {
        private final TrackedView tracked;
        private final RectF localRect = new RectF();
        private final RectF otherRect = new RectF();
        private final float[] radiusScale = new float[1];
        private final float[] otherScale = new float[1];

        GlowOverlayDrawable(TrackedView tracked) {
            this.tracked = tracked;
        }

        @Override
        public void draw(Canvas canvas) {
            if (canvas == null) return;
            BorderGlowConfig.Snapshot snapshot = refreshSnapshotIfNeeded();
            if (!snapshot.headsUpEnabled) return;
            TrackedView t = tracked;
            if (!t.active || t.style == null || t.alpha <= 0.005f) return;
            View view = t.viewRef.get();
            View row = t.rowRef != null ? t.rowRef.get() : null;
            View host = t.overlayHostRef != null ? t.overlayHostRef.get() : null;
            if (view == null || row == null || host == null
                    || !view.isShown() || !row.isShown()) return;
            if (isChildInGroup(row) || !isPrimaryBackground(row, view) || !isPinnedHeadsUp(row)) return;

            float liveAlpha = t.drawableAlphaFactor * chainAlpha(view, row);
            if (liveAlpha <= 0.005f) return;

            localRect.set(t.localLeft, t.localTop, t.localRight, t.localBottom);
            radiusScale[0] = 1f;
            if (!mapRectToHost(view, host, localRect, radiusScale)) return;

            if (t.usesLargeHost && hasOverlappingFrontTracked(t, host, row)) {
                return;
            }

            float liveRadius = t.radius * Math.max(0.1f, radiusScale[0]);
            float phaseDeg = t.style.flowEnabled
                    ? IslandBorderGlowPainter.phaseDegrees(SystemClock.uptimeMillis())
                    : 0f;
            float density = t.density > 0f ? t.density : 3f;
            if (t.usesLargeHost) {
                PAINTER.drawCombined(canvas, localRect, liveRadius, t.style,
                        phaseDeg, liveAlpha, density);
            } else {
                PAINTER.drawCrispRim(canvas, localRect, liveRadius, t.style,
                        phaseDeg, liveAlpha, density);
            }
        }

        private boolean hasOverlappingFrontTracked(TrackedView self, View host, View selfRow) {
            for (TrackedView other : trackedValues()) {
                if (other == null || other == self || !other.active || !other.isAttached()) continue;
                View otherHost = other.overlayHostRef != null ? other.overlayHostRef.get() : null;
                if (otherHost != host) continue;
                View otherView = other.viewRef.get();
                View otherRow = other.rowRef != null ? other.rowRef.get() : null;
                if (otherView == null || otherRow == null
                        || !otherView.isShown() || !otherRow.isShown()) continue;
                if (isChildInGroup(otherRow) || !isPrimaryBackground(otherRow, otherView)
                        || !isPinnedHeadsUp(otherRow)) continue;
                otherRect.set(other.localLeft, other.localTop, other.localRight, other.localBottom);
                otherScale[0] = 1f;
                if (!mapRectToHost(otherView, host, otherRect, otherScale)) continue;
                if (RectF.intersects(localRect, otherRect)
                        && isInFront(otherRow, selfRow)) {
                    return true;
                }
            }
            return false;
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

package com.android.systemui.faceisland;

import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import com.leon.superisland.borderglow.IslandBorderGlowPainter;
import com.leon.superisland.module.RuntimeSettings;
import com.leon.superisland.settings.BorderGlowConfig;

/**
 * 为设置页原生预览场景（收起方式、中岛大小、锁头样式、质感/明暗等）中的中岛与超级岛叠加边框光影。
 * 与正式窗口共用 IslandBorderGlowPainter 与 Choreographer 流光驱动，确保所见即所得。
 */
final class FaceIslandSettingsPreviewBorderGlow {
    private final View host;
    private final View middle;
    private final View material;
    private final View superIsland;
    private final BorderGlowConfig.Snapshot snapshot;
    private final IslandBorderGlowPainter painter = new IslandBorderGlowPainter();
    private final RectF rect = new RectF();
    private final Outline tempOutline = new Outline();

    private final View middleBack;
    private final View middleFront;
    private final View superBack;
    private final View superFront;

    private boolean flowScheduled;
    private boolean disposed;
    private final Choreographer.FrameCallback flowCallback = frameTimeNanos -> onFlowFrame();

    FaceIslandSettingsPreviewBorderGlow(FaceIslandSettingsPreviewScene host, View middle,
            View material, View superIsland) {
        this.host = host;
        this.middle = middle;
        this.material = material;
        this.superIsland = superIsland;
        BorderGlowConfig.Snapshot loaded;
        try {
            loaded = RuntimeSettings.borderGlowSnapshot();
        } catch (Throwable ignored) {
            loaded = BorderGlowConfig.Snapshot.defaultSnapshot();
        }
        snapshot = loaded;

        if (snapshot.middleEnabled && middle != null) {
            middleBack = new GlowLayerView(host.getContext(), true, true);
            middleFront = new GlowLayerView(host.getContext(), true, false);
            float baseElev = middle.getElevation() + 0.5f;
            middleBack.setElevation(baseElev);
            middleFront.setElevation(baseElev + 2f);
            host.addView(middleBack, 0, matchParams());
            host.addView(middleFront, matchParams());
        } else {
            middleBack = null;
            middleFront = null;
        }

        if (snapshot.superEnabled && superIsland != null) {
            superBack = new GlowLayerView(host.getContext(), false, true);
            superFront = new GlowLayerView(host.getContext(), false, false);
            host.addView(superBack, 0, matchParams());
            host.addView(superFront, matchParams());
        } else {
            superBack = null;
            superFront = null;
        }
    }

    private static FrameLayout.LayoutParams matchParams() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    void invalidateAll() {
        if (disposed) return;
        if (middleBack != null) middleBack.invalidate();
        if (middleFront != null) middleFront.invalidate();
        if (superBack != null) superBack.invalidate();
        if (superFront != null) superFront.invalidate();
    }

    void startIfNeeded() {
        if (disposed) return;
        syncFlow();
    }

    void stopFlow() {
        if (flowScheduled) {
            flowScheduled = false;
            try {
                Choreographer.getInstance().removeFrameCallback(flowCallback);
            } catch (Throwable ignored) {
            }
        }
    }

    void dispose() {
        disposed = true;
        stopFlow();
    }

    private void syncFlow() {
        if (disposed) return;
        boolean anyFlow = (snapshot.middleEnabled && snapshot.effectiveMiddleStyle().flowEnabled
                        && isTargetActive(middle, material))
                || (snapshot.superEnabled && superIsland != null
                        && snapshot.effectiveSuperStyle().flowEnabled
                        && isTargetActive(superIsland, null));
        if (anyFlow && !flowScheduled) {
            flowScheduled = true;
            Choreographer.getInstance().postFrameCallback(flowCallback);
        } else if (!anyFlow && flowScheduled) {
            stopFlow();
        }
    }

    private void onFlowFrame() {
        flowScheduled = false;
        if (disposed) return;
        invalidateAll();
        syncFlow();
    }

    private boolean isTargetActive(View target, View extraAlphaView) {
        if (target == null || !target.isShown() || target.getVisibility() != View.VISIBLE) {
            return false;
        }
        float alpha = target.getAlpha();
        if (extraAlphaView != null) alpha *= extraAlphaView.getAlpha();
        return alpha > 0.01f;
    }

    private void drawTarget(Canvas canvas, View target, View extraAlphaView,
            BorderGlowConfig.Style style, boolean outerGlow) {
        if (disposed || canvas == null || target == null || style == null) return;
        if (!host.isShown() || !target.isShown() || target.getVisibility() != View.VISIBLE) return;
        float alpha = Math.max(0f, Math.min(1f, target.getAlpha()));
        if (extraAlphaView != null) alpha *= Math.max(0f, Math.min(1f, extraAlphaView.getAlpha()));
        if (alpha <= 0.005f) return;

        int w = target.getWidth();
        int h = target.getHeight();
        if (w <= 1 || h <= 1) return;

        float left = target.getLeft() + target.getTranslationX();
        float top = target.getTop() + target.getTranslationY();
        rect.set(left, top, left + w, top + h);

        float radius = readRadius(target, w, h);
        float density = host.getResources().getDisplayMetrics().density;
        float phaseDeg = style.flowEnabled
                ? IslandBorderGlowPainter.phaseDegrees(SystemClock.uptimeMillis())
                : 0f;
        if (outerGlow) {
            painter.drawOuterGlow(canvas, rect, radius, style, phaseDeg, alpha, density);
        } else {
            painter.drawCrispRim(canvas, rect, radius, style, phaseDeg, alpha, density);
        }
    }

    private float readRadius(View target, int w, int h) {
        float maxRadius = Math.min(w, h) * 0.5f;
        try {
            ViewOutlineProvider provider = target.getOutlineProvider();
            if (provider != null) {
                tempOutline.setEmpty();
                provider.getOutline(target, tempOutline);
                float r = tempOutline.getRadius();
                if (r > 0f) return Math.min(r, maxRadius);
            }
        } catch (Throwable ignored) {
        }
        return maxRadius;
    }

    private final class GlowLayerView extends View {
        private final boolean forMiddle;
        private final boolean outerGlow;

        GlowLayerView(android.content.Context context, boolean forMiddle, boolean outerGlow) {
            super(context);
            this.forMiddle = forMiddle;
            this.outerGlow = outerGlow;
            setClickable(false);
            setFocusable(false);
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (forMiddle) {
                drawTarget(canvas, middle, material, snapshot.effectiveMiddleStyle(), outerGlow);
            } else {
                drawTarget(canvas, superIsland, null, snapshot.effectiveSuperStyle(), outerGlow);
            }
            syncFlow();
        }
    }
}

package com.android.systemui.faceisland;

import android.annotation.TargetApi;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.view.View;

/**
 * 使用 GPU 着色器对锁屏左侧容器做像素级羽化渐隐遮罩，
 * 避免修改 LayoutParams.width 和 ellipsize 带来的离散跳字与重排。
 */
final class KeyguardLeftFadeMask {
    private static final String SHADER_SOURCE =
            "uniform shader content;\n"
            + "uniform float fadeStart;\n"
            + "uniform float fadeEnd;\n"
            + "uniform float rtl;\n"
            + "half4 main(float2 coord) {\n"
            + "    half4 c = content.eval(coord);\n"
            + "    float span = max(fadeEnd - fadeStart, 1.0);\n"
            + "    float a = rtl > 0.5\n"
            + "        ? clamp((coord.x - fadeStart) / span, 0.0, 1.0)\n"
            + "        : clamp((fadeEnd - coord.x) / span, 0.0, 1.0);\n"
            + "    a = a * a * (3.0 - 2.0 * a);\n"
            + "    return c * half(a);\n"
            + "}\n";

    private final Impl impl;

    KeyguardLeftFadeMask() {
        impl = isSupported() ? new Impl() : null;
    }

    static boolean isSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;
    }

    boolean apply(View frame, int naturalWidth, float visibleWidth, boolean rtl) {
        if (!isSupported() || impl == null) return false;
        return impl.apply(frame, naturalWidth, visibleWidth, rtl);
    }

    void clear() {
        if (impl != null) impl.clear();
    }

    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private static final class Impl {
        private final RuntimeShader shader;
        private View appliedFrame;
        private boolean appliedActive;
        private float lastFadeStart = Float.NaN;
        private float lastFadeEnd = Float.NaN;
        private boolean lastRtl;

        Impl() {
            RuntimeShader created = null;
            try {
                created = new RuntimeShader(SHADER_SOURCE);
            } catch (Throwable ignored) {
                created = null;
            }
            shader = created;
        }

        boolean apply(View frame, int naturalWidth, float visibleWidth, boolean rtl) {
            if (shader == null || !isSupported() || frame == null || naturalWidth <= 0) return false;
            try {
                if (appliedFrame != frame) {
                    clearEffectOn(appliedFrame);
                    appliedFrame = frame;
                    appliedActive = false;
                    lastFadeStart = Float.NaN;
                    lastFadeEnd = Float.NaN;
                }
                float clamped = Math.max(0f, Math.min(naturalWidth, visibleWidth));
                float overlap = naturalWidth - clamped;
                if (overlap <= 0.5f) {
                    if (appliedActive) {
                        frame.setRenderEffect(null);
                        appliedActive = false;
                        lastFadeStart = Float.NaN;
                        lastFadeEnd = Float.NaN;
                    }
                    return true;
                }
                float density = frame.getResources().getDisplayMetrics().density;
                float maxFade = Math.round(density * 22f);
                float effectiveFade = Math.min(maxFade, Math.min(overlap * 1.6f, clamped * 0.45f));
                effectiveFade = Math.max(1f, effectiveFade);
                float fadeStart;
                float fadeEnd;
                float rtlFlag;
                if (rtl) {
                    fadeStart = naturalWidth - clamped;
                    fadeEnd = Math.min(naturalWidth, fadeStart + effectiveFade);
                    rtlFlag = 1f;
                } else {
                    fadeEnd = clamped;
                    fadeStart = Math.max(0f, fadeEnd - effectiveFade);
                    rtlFlag = 0f;
                }
                if (appliedFrame == frame && appliedActive
                        && Math.abs(lastFadeStart - fadeStart) < 0.25f
                        && Math.abs(lastFadeEnd - fadeEnd) < 0.25f
                        && lastRtl == rtl) {
                    return true;
                }
                shader.setFloatUniform("fadeStart", fadeStart);
                shader.setFloatUniform("fadeEnd", fadeEnd);
                shader.setFloatUniform("rtl", rtlFlag);
                frame.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"));
                appliedActive = true;
                lastFadeStart = fadeStart;
                lastFadeEnd = fadeEnd;
                lastRtl = rtl;
                return true;
            } catch (Throwable ignored) {
                clear();
                return false;
            }
        }

        void clear() {
            clearEffectOn(appliedFrame);
            appliedFrame = null;
            appliedActive = false;
            lastFadeStart = Float.NaN;
            lastFadeEnd = Float.NaN;
        }

        private static void clearEffectOn(View view) {
            if (view == null) return;
            try {
                view.setRenderEffect(null);
            } catch (Throwable ignored) { }
        }
    }
}

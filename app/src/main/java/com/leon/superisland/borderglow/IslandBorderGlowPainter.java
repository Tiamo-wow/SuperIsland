package com.leon.superisland.borderglow;

import android.annotation.TargetApi;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.SweepGradient;
import android.os.Build;
import android.os.SystemClock;

import com.leon.superisland.settings.BorderGlowConfig;

import java.util.Arrays;

/**
 * 超级岛与中岛共用的彩色边框光影渲染器。
 * API 33+ 硬件画布优先使用 GPU RuntimeShader 以圆角矩形 SDF 绘制外柔光与贴边细描边；
 * 低版本或软件画布自动回退到 SweepGradient 分层描边，避免边缘截断。
 */
public final class IslandBorderGlowPainter {
    public static final long FLOW_CYCLE_MS = 5200L;

    public static final int MODE_OUTER_GLOW = 0;
    public static final int MODE_CRISP_RIM = 1;
    public static final int MODE_COMBINED = 2;

    private static final String SHADER_SOURCE =
            "uniform float2 center;\n"
            + "uniform float2 halfSize;\n"
            + "uniform float radius;\n"
            + "uniform float rimWidth;\n"
            + "uniform float glowSpread;\n"
            + "uniform float rimAlpha;\n"
            + "uniform float glowAlpha;\n"
            + "uniform float alpha;\n"
            + "uniform float phase;\n"
            + "uniform float flowOn;\n"
            + "uniform float mode;\n"
            + "uniform float colorCount;\n"
            + "uniform half4 c0;\n"
            + "uniform half4 c1;\n"
            + "uniform half4 c2;\n"
            + "uniform half4 c3;\n"
            + "uniform half4 c4;\n"
            + "\n"
            + "float sdRoundBox(float2 p, float2 b, float r) {\n"
            + "    float2 q = abs(p) - b + float2(r, r);\n"
            + "    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0, 0.0))) - r;\n"
            + "}\n"
            + "\n"
            + "half4 evalColor(float angle, float flowPhase) {\n"
            + "    if (colorCount < 1.5) {\n"
            + "        return c0;\n"
            + "    }\n"
            + "    float t = fract((angle + flowPhase) / 6.28318530718);\n"
            + "    float scaled = t * colorCount;\n"
            + "    int idx = int(floor(scaled));\n"
            + "    float frac = fract(scaled);\n"
            + "    half4 a;\n"
            + "    half4 b;\n"
            + "    if (idx <= 0) { a = c0; b = c1; }\n"
            + "    else if (idx == 1) { a = c1; b = c2; }\n"
            + "    else if (idx == 2) { a = c2; b = c3; }\n"
            + "    else if (idx == 3) { a = c3; b = c4; }\n"
            + "    else { a = c4; b = c0; }\n"
            + "    return mix(a, b, half(frac));\n"
            + "}\n"
            + "\n"
            + "half4 main(float2 coord) {\n"
            + "    float2 halfExt = max(halfSize, float2(0.5, 0.5));\n"
            + "    float clampedR = clamp(radius, 0.0, min(halfExt.x, halfExt.y));\n"
            + "    float d = sdRoundBox(coord - center, halfExt, clampedR);\n"
            + "    float glowOuter = max(glowSpread, 0.5);\n"
            + "    float rimHalf = max(rimWidth * 0.5, 0.5);\n"
            + "    if (d > glowOuter + 1.5 && abs(d) > rimWidth + 2.0) {\n"
            + "        return half4(0.0);\n"
            + "    }\n"
            + "    float2 p = coord - center;\n"
            + "    float angle = atan(p.y, p.x);\n"
            + "    if (angle < 0.0) angle += 6.28318530718;\n"
            + "    half4 baseCol = evalColor(angle, phase);\n"
            + "    half3 rgb = baseCol.rgb;\n"
            + "    if (colorCount < 1.5 && flowOn > 0.5) {\n"
            + "        float2 unitP = p / max(length(p), 0.001);\n"
            + "        float dir = dot(unitP, float2(cos(phase), sin(phase)));\n"
            + "        float sheen = 0.70 + 0.30 * (0.5 + 0.5 * dir);\n"
            + "        rgb = rgb * half(sheen);\n"
            + "    }\n"
            + "\n"
            + "    float glowFade = 1.0 - clamp(d / glowOuter, 0.0, 1.0);\n"
            + "    float glowMask = glowFade * glowFade * (3.0 - 2.0 * glowFade);\n"
            + "    float nearBoost = mix(0.32, 1.0, glowMask * glowMask);\n"
            + "    float glowShape = (d >= 0.0) ? (glowMask * nearBoost) : 0.0;\n"
            + "    float gA = glowShape * glowAlpha * alpha;\n"
            + "\n"
            + "    float rimCenter = -rimHalf * 0.25;\n"
            + "    float rimDist = abs(d - rimCenter) - rimHalf;\n"
            + "    float rimCoverage = 1.0 - smoothstep(-0.65, 0.65, rimDist);\n"
            + "    float rA = rimCoverage * rimAlpha * alpha;\n"
            + "    half3 rimRgb = mix(rgb, half3(1.0, 1.0, 1.0), half(0.22));\n"
            + "\n"
            + "    if (mode < 0.5) {\n"
            + "        return half4(rgb * half(gA), half(gA));\n"
            + "    }\n"
            + "    if (mode < 1.5) {\n"
            + "        return half4(rimRgb * half(rA), half(rA));\n"
            + "    }\n"
            + "    float outA = rA + gA * (1.0 - rA);\n"
            + "    if (outA <= 0.001) return half4(0.0);\n"
            + "    half3 outRgb = (rimRgb * half(rA) + rgb * half(gA * (1.0 - rA))) / half(max(outA, 0.001));\n"
            + "    return half4(outRgb * half(outA), half(outA));\n"
            + "}\n";

    private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF workRect = new RectF();
    private final Matrix sweepMatrix = new Matrix();
    private final RuntimeShader runtimeShader;
    private boolean shaderDisabled;

    private int cachedColorCount = -1;
    private int[] cachedColors;
    private SweepGradient cachedGlowGradient;
    private SweepGradient cachedRimGradient;

    public IslandBorderGlowPainter() {
        Paint.Style style = Paint.Style.FILL;
        shaderPaint.setStyle(style);
        fallbackPaint.setStyle(Paint.Style.STROKE);
        fallbackPaint.setStrokeJoin(Paint.Join.ROUND);
        fallbackPaint.setStrokeCap(Paint.Cap.ROUND);
        fallbackHighlightPaint.setStyle(Paint.Style.STROKE);
        fallbackHighlightPaint.setStrokeJoin(Paint.Join.ROUND);
        fallbackHighlightPaint.setStrokeCap(Paint.Cap.ROUND);

        RuntimeShader created = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                created = new RuntimeShader(SHADER_SOURCE);
            } catch (Throwable ignored) {
                created = null;
            }
        }
        runtimeShader = created;
    }

    public static float phaseDegrees(long uptimeMs) {
        long cycle = ((uptimeMs % FLOW_CYCLE_MS) + FLOW_CYCLE_MS) % FLOW_CYCLE_MS;
        return (cycle * 360.0f) / (float) FLOW_CYCLE_MS;
    }

    public static float phaseRadians(long uptimeMs) {
        return (float) Math.toRadians(phaseDegrees(uptimeMs));
    }

    public static FixedParams paramsFor(BorderGlowConfig.Style style, float density) {
        String intensity = style == null ? BorderGlowConfig.INTENSITY_STANDARD : style.intensity;
        if (BorderGlowConfig.INTENSITY_SOFT.equals(intensity)) {
            return new FixedParams(1.1f * density, 5.0f * density, 0.72f, 0.42f);
        }
        if (BorderGlowConfig.INTENSITY_VIVID.equals(intensity)) {
            return new FixedParams(1.8f * density, 10.5f * density, 1.00f, 0.82f);
        }
        return new FixedParams(1.4f * density, 7.5f * density, 0.90f, 0.62f);
    }

    public static float outerPaddingPx(BorderGlowConfig.Style style, float density) {
        FixedParams params = paramsFor(style, density);
        return (float) Math.ceil(params.glowSpread + params.rimWidth + 2.0f);
    }

    /** 在目标画布坐标系中仅绘制轮廓外柔光（位于内容之后，不污染半透明内部）。 */
    public void drawOuterGlow(Canvas canvas, RectF rect, float radius,
            BorderGlowConfig.Style style, float phaseDeg, float alpha, float density) {
        draw(canvas, rect, radius, style, phaseDeg, alpha, density, MODE_OUTER_GLOW);
    }

    /** 在目标画布坐标系中仅绘制贴边高亮细描边（位于最上层）。 */
    public void drawCrispRim(Canvas canvas, RectF rect, float radius,
            BorderGlowConfig.Style style, float phaseDeg, float alpha, float density) {
        draw(canvas, rect, radius, style, phaseDeg, alpha, density, MODE_CRISP_RIM);
    }

    /** 同图层合并绘制外柔光 + 贴边细描边（设置页预览等轻量场景）。 */
    public void drawCombined(Canvas canvas, RectF rect, float radius,
            BorderGlowConfig.Style style, float phaseDeg, float alpha, float density) {
        draw(canvas, rect, radius, style, phaseDeg, alpha, density, MODE_COMBINED);
    }

    private void draw(Canvas canvas, RectF rect, float radius, BorderGlowConfig.Style style,
            float phaseDeg, float alpha, float density, int mode) {
        if (canvas == null || rect == null || style == null) return;
        if (rect.width() <= 1.0f || rect.height() <= 1.0f || alpha <= 0.005f || density <= 0f) {
            return;
        }
        float clampedAlpha = Math.max(0f, Math.min(1f, alpha));
        float clampedRadius = Math.max(0f, Math.min(radius, Math.min(rect.width(), rect.height()) * 0.5f));
        FixedParams params = paramsFor(style, density);

        if (shouldUseShader(canvas)) {
            try {
                drawWithShader(canvas, rect, clampedRadius, style, params,
                        phaseDeg, clampedAlpha, mode);
                return;
            } catch (Throwable error) {
                shaderDisabled = true;
            }
        }
        drawWithFallback(canvas, rect, clampedRadius, style, params,
                phaseDeg, clampedAlpha, mode);
    }

    private boolean shouldUseShader(Canvas canvas) {
        return !shaderDisabled
                && runtimeShader != null
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && canvas.isHardwareAccelerated();
    }

    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private void drawWithShader(Canvas canvas, RectF rect, float radius,
            BorderGlowConfig.Style style, FixedParams params,
            float phaseDeg, float alpha, int mode) {
        RuntimeShader shader = runtimeShader;
        float cx = rect.centerX();
        float cy = rect.centerY();
        float hx = rect.width() * 0.5f;
        float hy = rect.height() * 0.5f;
        float phase = (float) Math.toRadians(phaseDeg);

        shader.setFloatUniform("center", cx, cy);
        shader.setFloatUniform("halfSize", hx, hy);
        shader.setFloatUniform("radius", radius);
        shader.setFloatUniform("rimWidth", params.rimWidth);
        shader.setFloatUniform("glowSpread", params.glowSpread);
        shader.setFloatUniform("rimAlpha", params.rimAlpha);
        shader.setFloatUniform("glowAlpha", params.glowAlpha);
        shader.setFloatUniform("alpha", alpha);
        shader.setFloatUniform("phase", phase);
        shader.setFloatUniform("flowOn", style.flowEnabled ? 1.0f : 0.0f);
        shader.setFloatUniform("mode", (float) mode);
        shader.setFloatUniform("colorCount", (float) style.colorCount());
        bindColors(shader, style);

        shaderPaint.setShader(shader);
        float pad = params.glowSpread + params.rimWidth + 2.0f;
        canvas.drawRect(
                rect.left - pad,
                rect.top - pad,
                rect.right + pad,
                rect.bottom + pad,
                shaderPaint);
        shaderPaint.setShader(null);
    }

    private static void bindColors(RuntimeShader shader, BorderGlowConfig.Style style) {
        int count = style.colorCount();
        int c0 = style.colorAt(0);
        int c1 = count > 1 ? style.colorAt(1) : c0;
        int c2 = count > 2 ? style.colorAt(2) : c0;
        int c3 = count > 3 ? style.colorAt(3) : c0;
        int c4 = count > 4 ? style.colorAt(4) : c0;
        shader.setFloatUniform("c0", Color.red(c0) / 255f, Color.green(c0) / 255f, Color.blue(c0) / 255f, 1f);
        shader.setFloatUniform("c1", Color.red(c1) / 255f, Color.green(c1) / 255f, Color.blue(c1) / 255f, 1f);
        shader.setFloatUniform("c2", Color.red(c2) / 255f, Color.green(c2) / 255f, Color.blue(c2) / 255f, 1f);
        shader.setFloatUniform("c3", Color.red(c3) / 255f, Color.green(c3) / 255f, Color.blue(c3) / 255f, 1f);
        shader.setFloatUniform("c4", Color.red(c4) / 255f, Color.green(c4) / 255f, Color.blue(c4) / 255f, 1f);
    }

    private void drawWithFallback(Canvas canvas, RectF rect, float radius,
            BorderGlowConfig.Style style, FixedParams params,
            float phaseDeg, float alpha, int mode) {
        ensureGradients(rect.centerX(), rect.centerY(), style);
        float rotation = phaseDeg;
        if (cachedGlowGradient != null) {
            sweepMatrix.setRotate(rotation);
            sweepMatrix.postTranslate(rect.centerX(), rect.centerY());
            cachedGlowGradient.setLocalMatrix(sweepMatrix);
        }
        if (cachedRimGradient != null) {
            sweepMatrix.setRotate(rotation);
            sweepMatrix.postTranslate(rect.centerX(), rect.centerY());
            cachedRimGradient.setLocalMatrix(sweepMatrix);
        }

        if (mode == MODE_OUTER_GLOW || mode == MODE_COMBINED) {
            float spread = params.glowSpread;
            int[] colors = style.colorsCopy();
            if (colors.length == 1) {
                drawSingleColorGlow(canvas, rect, radius, colors[0], spread,
                        params.glowAlpha * alpha, phaseDeg);
            } else {
                drawGradientOuterGlowLayers(canvas, rect, radius, cachedGlowGradient,
                        spread, params.glowAlpha * alpha);
            }
        }

        if (mode == MODE_CRISP_RIM || mode == MODE_COMBINED) {
            int rimColorAlpha = Math.round(Math.max(0f, Math.min(1f, params.rimAlpha * alpha)) * 255f);
            int[] colors = style.colorsCopy();
            if (colors.length == 1) {
                fallbackPaint.setShader(null);
                fallbackPaint.setStrokeWidth(params.rimWidth);
                fallbackPaint.setColor(withAlpha(colors[0], rimColorAlpha));
                canvas.drawRoundRect(rect, radius, radius, fallbackPaint);
                fallbackHighlightPaint.setShader(null);
                fallbackHighlightPaint.setStrokeWidth(Math.max(0.6f, params.rimWidth * 0.35f));
                fallbackHighlightPaint.setColor(Color.argb(Math.round(rimColorAlpha * 0.25f), 255, 255, 255));
                canvas.drawRoundRect(rect, radius, radius, fallbackHighlightPaint);
            } else if (cachedRimGradient != null) {
                fallbackPaint.setShader(cachedRimGradient);
                fallbackPaint.setStrokeWidth(params.rimWidth);
                fallbackPaint.setAlpha(rimColorAlpha);
                canvas.drawRoundRect(rect, radius, radius, fallbackPaint);
                fallbackHighlightPaint.setShader(cachedRimGradient);
                fallbackHighlightPaint.setStrokeWidth(Math.max(0.6f, params.rimWidth * 0.35f));
                fallbackHighlightPaint.setAlpha(Math.round(rimColorAlpha * 0.25f));
                canvas.drawRoundRect(rect, radius, radius, fallbackHighlightPaint);
                fallbackPaint.setAlpha(255);
                fallbackHighlightPaint.setAlpha(255);
                fallbackPaint.setShader(null);
                fallbackHighlightPaint.setShader(null);
            }
        }
    }

    private void drawSingleColorGlow(Canvas canvas, RectF rect, float radius, int color,
            float spread, float baseAlpha, float phaseDeg) {
        float phaseRad = (float) Math.toRadians(phaseDeg);
        float breath = 0.5f + 0.5f * (float) Math.cos(phaseRad);
        float alphaScale = 0.86f + 0.14f * breath;
        drawGlowLayer(canvas, rect, radius, color, spread * 0.28f, baseAlpha * alphaScale * 0.44f);
        drawGlowLayer(canvas, rect, radius, color, spread * 0.58f, baseAlpha * alphaScale * 0.26f);
        drawGlowLayer(canvas, rect, radius, color, spread * 0.92f, baseAlpha * alphaScale * 0.15f);
        drawGlowLayer(canvas, rect, radius, color, spread * 1.25f, baseAlpha * alphaScale * 0.08f);
    }

    private void drawGradientOuterGlowLayers(Canvas canvas, RectF rect, float radius,
            SweepGradient gradient, float spread, float baseAlpha) {
        float[] fractions = {0.25f, 0.52f, 0.80f, 1.05f};
        float[] weights = {0.46f, 0.54f, 0.32f, 0.16f};
        for (int i = 0; i < fractions.length; i++) {
            float width = spread * fractions[i];
            if (width <= 0.5f) continue;
            float half = width * 0.5f;
            workRect.set(rect.left - half, rect.top - half, rect.right + half, rect.bottom + half);
            int alphaInt = Math.round(Math.max(0f, Math.min(1f, baseAlpha * weights[i])) * 255f);
            fallbackPaint.setShader(gradient);
            fallbackPaint.setStrokeWidth(width);
            fallbackPaint.setAlpha(alphaInt);
            canvas.drawRoundRect(workRect, radius + half, radius + half, fallbackPaint);
        }
        fallbackPaint.setAlpha(255);
        fallbackPaint.setShader(null);
    }

    private void drawGlowLayer(Canvas canvas, RectF rect, float radius, int color,
            float width, float alpha) {
        if (width <= 0.5f || alpha <= 0.004f) return;
        float half = width * 0.5f;
        workRect.set(rect.left - half, rect.top - half, rect.right + half, rect.bottom + half);
        fallbackPaint.setShader(null);
        fallbackPaint.setStrokeWidth(width);
        fallbackPaint.setColor(withAlpha(color, Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f)));
        canvas.drawRoundRect(workRect, radius + half, radius + half, fallbackPaint);
    }

    private void ensureGradients(float cx, float cy, BorderGlowConfig.Style style) {
        int count = style.colorCount();
        int[] colors = style.colorsCopy();
        if (cachedColorCount == count && Arrays.equals(cachedColors, colors) && cachedGlowGradient != null) {
            return;
        }
        cachedColorCount = count;
        cachedColors = colors;
        if (count <= 1) {
            cachedGlowGradient = null;
            cachedRimGradient = null;
            return;
        }
        int[] closedColors = new int[count + 1];
        float[] positions = new float[count + 1];
        for (int i = 0; i < count; i++) {
            closedColors[i] = colors[i];
            positions[i] = i / (float) count;
        }
        closedColors[count] = colors[0];
        positions[count] = 1.0f;
        cachedRimGradient = new SweepGradient(0f, 0f, closedColors, positions);
        cachedGlowGradient = cachedRimGradient;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, alpha))) << 24);
    }

    public static final class FixedParams {
        public final float rimWidth;
        public final float glowSpread;
        public final float rimAlpha;
        public final float glowAlpha;

        FixedParams(float rimWidth, float glowSpread, float rimAlpha, float glowAlpha) {
            this.rimWidth = rimWidth;
            this.glowSpread = glowSpread;
            this.rimAlpha = rimAlpha;
            this.glowAlpha = glowAlpha;
        }
    }
}

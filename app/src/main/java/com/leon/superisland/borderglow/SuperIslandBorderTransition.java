package com.leon.superisland.borderglow;

/**
 * 超级岛边框光影展开/收回过渡算法（零 Android 依赖，供插件控制器与回归单测共用）。
 * 通过「相对挖孔的几何展开度 + 时间淡入淡出包络」双因子实现：
 * - 胶囊收缩到挖孔/圆点区域时完全归零，不再套在挖孔上残留；
 * - 胶囊从挖孔向外展开时随超出宽度平滑淡入；
 * - 亮屏全宽首次显现与进入隐藏/删除态时按时间平滑淡入/淡出。
 */
public final class SuperIslandBorderTransition {
    /** 胶囊宽度在挖孔/高度基线 + 该值以内时完全透明，避免挖孔处残留光圈。 */
    public static final float CUTOUT_DEAD_ZONE_DP = 12f;
    /** 超出死区后经过该宽度区间平滑过渡到完全不透明。 */
    public static final float CUTOUT_FADE_SPAN_DP = 44f;
    /** 胶囊中心距挖孔中心的容差，避免误伤双岛并发时偏置在外侧的独立圆形小岛。 */
    public static final float CUTOUT_CENTER_TOLERANCE_DP = 14f;
    /** 首次显现或脱离挖孔时的平滑淡入时长。 */
    public static final long FADE_IN_MS = 220L;
    /** 应用落岛交接时的快速平滑淡入时长，消除落地后黑一拍断层。 */
    public static final long FAST_HANDOFF_FADE_IN_MS = 70L;
    /** 进入隐藏/删除态时的平滑淡出时长。 */
    public static final long FADE_OUT_MS = 130L;

    private SuperIslandBorderTransition() {
    }

    /**
     * 计算当前矩形对应的几何展开度系数（0..1）。
     * 展开大卡片始终返回 1；偏置在挖孔外侧的稳态独立小圆岛返回 1；
     * 居中挖孔处的胶囊在接近挖孔/圆点宽度时归零，向外展宽时 smoothstep 递增。
     */
    public static float geometryAlpha(float left, float top, float right, float bottom,
            float density, boolean expanded, boolean hiddenState,
            float cutoutCenterX, float cutoutWidth) {
        if (right <= left || bottom <= top || density <= 0f) {
            return 0f;
        }
        if (expanded) {
            return 1f;
        }
        float width = right - left;
        float height = bottom - top;
        float centerX = (left + right) * 0.5f;
        float baseSpan = Math.max(height, Math.max(0f, cutoutWidth));
        float centerTolerance = baseSpan * 0.5f + CUTOUT_CENTER_TOLERANCE_DP * density;
        boolean nearCutout = Math.abs(centerX - cutoutCenterX) <= centerTolerance;
        if (!hiddenState && !nearCutout) {
            return 1f;
        }
        float deadEnd = baseSpan + CUTOUT_DEAD_ZONE_DP * density;
        if (width <= deadEnd) {
            return 0f;
        }
        float fadeSpan = Math.max(1f, CUTOUT_FADE_SPAN_DP * density);
        float t = (width - deadEnd) / fadeSpan;
        return smoothstep(t);
    }

    public static float smoothstep(float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        return clamped * clamped * (3f - 2f * clamped);
    }

    /** 单实例时间淡入/淡出包络；到达 0 或 1 稳态后 animating 为 false，便于停帧省电。 */
    public static final class TimeEnvelope {
        private float progress = 0f;
        private long lastStepMs = 0L;
        private boolean animating = false;

        public float step(boolean targetVisible, long nowMs) {
            return step(targetVisible, nowMs, FADE_IN_MS);
        }

        public float step(boolean targetVisible, long nowMs, long fadeInDurationMs) {
            if (lastStepMs == 0L) {
                lastStepMs = nowMs;
            }
            long rawDt = nowMs - lastStepMs;
            long dt = rawDt < 0L ? 0L : Math.min(rawDt, 64L);
            lastStepMs = nowMs;
            long fadeInMs = Math.max(1L, fadeInDurationMs);
            if (targetVisible) {
                progress = Math.min(1f, progress + dt / (float) fadeInMs);
                animating = progress < 0.999f;
            } else {
                progress = Math.max(0f, progress - dt / (float) FADE_OUT_MS);
                animating = progress > 0.001f;
            }
            return smoothstep(progress);
        }

        public void reset() {
            progress = 0f;
            lastStepMs = 0L;
            animating = false;
        }

        public boolean isAnimating() {
            return animating;
        }

        public float progress() {
            return progress;
        }
    }
}

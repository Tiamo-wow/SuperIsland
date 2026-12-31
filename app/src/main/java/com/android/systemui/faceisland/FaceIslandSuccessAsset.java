package com.android.systemui.faceisland;

/** 动态光环档按解锁来源选择循环素材，其余档沿用原有的一次性成功动画资源。 */
final class FaceIslandSuccessAsset {
    /** 项目自制的循环素材，随模块打包。 */
    static final String FACE_LOOP = "loop_face_ring";
    static final String FINGERPRINT_LOOP = "loop_fingerprint";

    private FaceIslandSuccessAsset() {
    }

    static String forSource(boolean fingerprint) {
        return fingerprint ? FINGERPRINT_LOOP : FACE_LOOP;
    }

    static boolean isLoopAsset(String resourceName) {
        return FACE_LOOP.equals(resourceName) || FINGERPRINT_LOOP.equals(resourceName);
    }

    /** 把进度归一化到 [0,1)，负数与超过 1 的值都折回同一循环内。 */
    static float wrap01(float value) {
        float mod = value % 1f;
        return mod < 0f ? mod + 1f : mod;
    }

    /**
     * 从当前相位顺向走到峰值的弧长。
     *
     * <p>只有顺向走才不会出现“倒放回扯”：成功事件到达时相位可能已经越过峰值，
     * 此时继续向前绕回峰值，而不是反向退回去。</p>
     */
    static float forwardDelta(float from, float peak) {
        float start = wrap01(from);
        float delta = wrap01(peak) - start;
        return delta < 0f ? delta + 1f : delta;
    }

    /**
     * 按顺向弧长给吸附时长：弧长越长给的时间越多，避免长距离跳帧，
     * 同时保证最短 180 ms、最长 580 ms，观感比固定 280 ms 更均匀。
     */
    static long settleDurationMs(float from, float peak) {
        long scaled = Math.round(180f + forwardDelta(from, peak) * 400f);
        return Math.max(180L, Math.min(580L, scaled));
    }

    /** 顺向环绕插值后的相位，中岛、超级岛与设置预览共用同一套曲线。 */
    static float settleProgress(float from, float peak, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        float inverse = 1f - clamped;
        float eased = 1f - inverse * inverse;
        return wrap01(wrap01(from) + forwardDelta(from, peak) * eased);
    }
}

package com.leon.superisland.pinglass;

/** 保存系统位置与模块偏移，避免布局复用时重复累加。 */
final class PinGlassOffset {
    private float base;
    private float applied;
    private boolean active;

    float apply(float current, float offset, boolean systemUpdated) {
        if (!systemUpdated && active && Math.abs(current - applied) < .01f) return current;
        base = current;
        applied = current + offset;
        active = true;
        return applied;
    }

    float restore(float current) {
        float result = active && Math.abs(current - applied) < .01f ? base : current;
        active = false;
        return result;
    }
}

package com.leon.superisland.preview;

/** 判断预览触摸是否从远端返回的挖孔热区开始。 */
public final class PreviewTouchRouter {
    public static final int DOWN = 0, UP = 1, MOVE = 2, CANCEL = 3;
    private float left, top, right, bottom;
    private boolean enabled, tracking;

    /** 配置当前会话热区，场景变更时结束此前手势。 */
    public void configure(boolean enabled, float left, float top, float right, float bottom) {
        if (matches(enabled, left, top, right, bottom)) return;
        this.enabled = valid(enabled, left, top, right, bottom);
        this.left = left; this.top = top; this.right = right; this.bottom = bottom;
        tracking = false;
    }

    /** 判断热区和操作资格是否发生变化。 */
    public boolean matches(boolean enabled, float left, float top, float right, float bottom) {
        boolean usable = valid(enabled, left, top, right, bottom);
        if (this.enabled != usable) return false;
        return !usable || (this.left == left && this.top == top && this.right == right && this.bottom == bottom);
    }

    private static boolean valid(boolean enabled, float left, float top, float right, float bottom) {
        return enabled && Float.isFinite(left) && Float.isFinite(top)
                && Float.isFinite(right) && Float.isFinite(bottom) && right > left && bottom > top;
    }

    /** 只接收热区内的按下及对应的后续事件。 */
    public boolean accept(int action, float x, float y) {
        if (action == DOWN) {
            tracking = enabled && x >= left && x <= right && y >= top && y <= bottom;
            return tracking;
        }
        if (!tracking) return false;
        if (action == UP || action == CANCEL) tracking = false;
        return true;
    }
}

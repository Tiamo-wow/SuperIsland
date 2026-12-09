package com.leon.superisland.pinswipe;

import java.util.Arrays;

/** 数字键的屏幕坐标，以及滑动判断所需的安全边界。 */
public final class PinSwipeGeometry {
    final int[] ids;
    final float[] left, top, right, bottom;
    final float slop, minX, minY, maxX, maxY;

    public PinSwipeGeometry(int[] ids, float[] left, float[] top, float[] right, float[] bottom, float touchSlop) {
        if (ids == null || left == null || top == null || right == null || bottom == null
                || ids.length != 10 || left.length != 10 || top.length != 10
                || right.length != 10 || bottom.length != 10 || !Float.isFinite(touchSlop) || touchSlop < 0) {
            throw new IllegalArgumentException("数字键布局无效");
        }
        this.ids = ids.clone(); this.left = left.clone(); this.top = top.clone();
        this.right = right.clone(); this.bottom = bottom.clone(); this.slop = touchSlop;
        float x1 = Float.POSITIVE_INFINITY, y1 = x1, x2 = Float.NEGATIVE_INFINITY, y2 = x2;
        for (int i = 0; i < 10; i++) {
            if (!Float.isFinite(left[i]) || !Float.isFinite(top[i]) || !Float.isFinite(right[i])
                    || !Float.isFinite(bottom[i]) || left[i] >= right[i] || top[i] >= bottom[i]) {
                throw new IllegalArgumentException("数字键矩形无效");
            }
            for (int j = 0; j < i; j++) if (ids[j] == ids[i]) throw new IllegalArgumentException("数字键重复");
            x1 = Math.min(x1, left[i]); y1 = Math.min(y1, top[i]);
            x2 = Math.max(x2, right[i]); y2 = Math.max(y2, bottom[i]);
        }
        minX = x1; minY = y1; maxX = x2; maxY = y2;
    }

    int indexOf(int id) { for (int i = 0; i < 10; i++) if (ids[i] == id) return i; return -1; }
    float inset(int i) { return Math.min(slop * .25f, Math.min(right[i] - left[i], bottom[i] - top[i]) * .1f); }
    boolean insideBounds(float x, float y) { return x >= minX && x <= maxX && y >= minY && y <= maxY; }
    boolean sameKeys(PinSwipeGeometry other) { return other != null && Arrays.equals(ids, other.ids); }

    /** 在两个按键布局之间按时间比例插值。 */
    public static PinSwipeGeometry interpolate(PinSwipeGeometry from, PinSwipeGeometry to, float fraction) {
        if (from == null || !from.sameKeys(to) || !Float.isFinite(fraction) || fraction < 0 || fraction > 1) {
            throw new IllegalArgumentException("布局插值参数无效");
        }
        if (fraction == 0) return from;
        if (fraction == 1) return to;
        float[] l = new float[10], t = new float[10], r = new float[10], b = new float[10];
        for (int i = 0; i < 10; i++) {
            l[i] = lerp(from.left[i], to.left[i], fraction); t[i] = lerp(from.top[i], to.top[i], fraction);
            r[i] = lerp(from.right[i], to.right[i], fraction); b[i] = lerp(from.bottom[i], to.bottom[i], fraction);
        }
        return new PinSwipeGeometry(from.ids, l, t, r, b, lerp(from.slop, to.slop, fraction));
    }
    private static float lerp(float a, float b, float f) { return (float)((double)a + ((double)b - a) * f); }

    /** 计算移动手指与线性变化的矩形相交的时间区间。 */
    public static double[] movingIntersect(float x1, float y1, float x2, float y2,
            float l1, float t1, float r1, float b1, float l2, float t2, float r2, float b2) {
        double[] q = {(double)x1-l1, (double)r1-x1, (double)y1-t1, (double)b1-y1};
        double[] end = {(double)x2-l2, (double)r2-x2, (double)y2-t2, (double)b2-y2};
        double lo = 0, hi = 1;
        for (int i = 0; i < 4; i++) {
            if (!Double.isFinite(q[i]) || !Double.isFinite(end[i])) return null;
            double d = end[i] - q[i];
            if (d == 0) { if (q[i] < 0) return null; continue; }
            double at = -q[i] / d;
            if (d > 0) lo = Math.max(lo, at); else hi = Math.min(hi, at);
            if (lo > hi) return null;
        }
        return new double[]{lo, hi};
    }

    // 返回线段进入和离开矩形的参数，未相交时返回 null。
    static double[] intersect(float x, float y, float x2, float y2, float l, float t, float r, float b) {
        return movingIntersect(x, y, x2, y2, l, t, r, b, l, t, r, b);
    }
}

package com.leon.superisland.pinswipe;

import java.util.ArrayDeque;

/** 不保存输入内容的单指 PIN 滑动状态机。 */
public final class PinSwipeGesture {
    public interface Sink {
        boolean activate(int keyId, boolean originAlreadyPressed);
        void release(int keyId);
    }
    public enum State { IDLE, TRACKING, NATIVE_TRACKING, SLIDING, DRAINING }
    private static final int MAX_PENDING_SAMPLES = 2048;
    private static final class Sample {
        final float x, y;
        final PinSwipeGeometry geometry;
        Sample(float x, float y, PinSwipeGeometry geometry) { this.x = x; this.y = y; this.geometry = geometry; }
    }
    private final ArrayDeque<Sample> pending = new ArrayDeque<>();
    private PinSwipeGeometry geometry, startGeometry;
    private final Sink sink;
    private State state = State.IDLE;
    private int origin = -1, pressed = -1, generation;
    private float startX, startY, lastX, lastY;

    public PinSwipeGesture(PinSwipeGeometry geometry, Sink sink) {
        if (geometry == null || sink == null) throw new IllegalArgumentException("参数不能为空");
        this.geometry = geometry; this.sink = sink;
    }
    public State getState() { return state; }

    /** DOWN 已由原生控件处理；返回值表示是否消费。 */
    public boolean begin(int keyId, float x, float y) {
        if (state != State.IDLE) { abort(); return true; }
        int index = geometry.indexOf(keyId);
        if (index < 0 || !finite(x, y) || !geometry.insideBounds(x, y)) { state = State.DRAINING; return true; }
        origin = pressed = index; startX = lastX = x; startY = lastY = y;
        startGeometry = geometry;
        state = State.TRACKING; generation++; return false;
    }

    /** 按时间顺序传入每个历史点和当前点。 */
    public boolean move(float x, float y) {
        return move(x, y, geometry);
    }

    /** 传入当前采样点对应的实时按键布局。 */
    public boolean move(float x, float y, PinSwipeGeometry next) {
        if (state == State.IDLE) return false;
        if (state == State.DRAINING) return true;
        if (!finite(x, y) || !geometry.sameKeys(next)) { abort(); return true; }
        if (state == State.NATIVE_TRACKING) { geometry = next; return false; }
        if (state == State.TRACKING) {
            double dx = (double)x - startX, dy = (double)y - startY;
            if (dx * dx + dy * dy <= (double)geometry.slop * geometry.slop) {
                if ((x != lastX || y != lastY) && !next.insideBounds(x, y)) { abort(); return true; }
                if (pending.size() == MAX_PENDING_SAMPLES) {
                    pending.clear(); startGeometry = null; geometry = next; state = State.NATIVE_TRACKING;
                    return false;
                }
                pending.addLast(new Sample(x, y, next));
                lastX = x; lastY = y; geometry = next; return false;
            }
            state = State.SLIDING;
            if (!activate(origin, true)) return true;
            // 阈值内采样按原顺序回放，避免折线和变化的布局被直线替代。
            lastX = startX; lastY = startY; geometry = startGeometry;
            startGeometry = null;
            while (state == State.SLIDING && !pending.isEmpty()) {
                Sample sample = pending.removeFirst();
                applySegment(sample.x, sample.y, sample.geometry);
            }
            if (state != State.SLIDING) { pending.clear(); return true; }
        }
        applySegment(x, y, next);
        return true;
    }

    private void applySegment(float x, float y, PinSwipeGeometry next) {
        if (lastX == x && lastY == y) {
            if (pressed >= 0) {
                int i = pressed; float s = next.slop;
                if (x < next.left[i]-s || x > next.right[i]+s || y < next.top[i]-s || y > next.bottom[i]+s) release();
            }
        } else {
            process(lastX, lastY, x, y, next);
        }
        if (state == State.SLIDING) { lastX = x; lastY = y; geometry = next; }
    }

    /** 普通点击放行原生 UP；滑动结束时释放按键并消费 UP。 */
    public boolean up(float x, float y) {
        return up(x, y, geometry);
    }

    /** 使用抬手时的实时布局结束手势。 */
    public boolean up(float x, float y, PinSwipeGeometry next) {
        if (state == State.IDLE) return false;
        if (state != State.DRAINING && !geometry.sameKeys(next)) { abort(); }
        if (state == State.NATIVE_TRACKING && finite(x, y)) { pressed = -1; reset(); return false; }
        if (state == State.TRACKING && finite(x, y) && next.insideBounds(x, y)) {
            double dx = (double)x - startX, dy = (double)y - startY;
            if (dx * dx + dy * dy <= (double)geometry.slop * geometry.slop) {
                pressed = -1; reset(); return false;
            }
        }
        if (state != State.DRAINING) move(x, y, next);
        if (state != State.DRAINING) abort();
        reset(); return true;
    }

    /** 中止当前输入并消费后续事件，直到 UP 或显式 reset。 */
    public void abort() {
        if (state == State.IDLE || state == State.DRAINING) return;
        state = State.DRAINING; pending.clear(); startGeometry = null; generation++;
        release();
    }
    /** 清除状态；调用者必须确保不再需要消费当前手势。 */
    public void reset() { state = State.IDLE; origin = pressed = -1; pending.clear(); startGeometry = null; generation++; }

    private boolean activate(int index, boolean original) {
        int epoch = generation;
        if (!original) pressed = index;
        try {
            boolean accepted = sink.activate(geometry.ids[index], original);
            if (generation != epoch || state != State.SLIDING) return false;
            if (!accepted) { abort(); return false; }
            return true;
        } catch (RuntimeException | Error e) { abort(); throw e; }
    }
    private void release() {
        int index = pressed; pressed = -1;
        if (index < 0) return;
        try { sink.release(geometry.ids[index]); }
        catch (RuntimeException | Error e) { state = State.DRAINING; generation++; throw e; }
    }
    private void process(float x, float y, float x2, float y2, PinSwipeGeometry next) {
        double[] bounds = PinSwipeGeometry.movingIntersect(x, y, x2, y2, geometry.minX, geometry.minY, geometry.maxX, geometry.maxY, next.minX, next.minY, next.maxX, next.maxY);
        double limit = bounds == null ? 0 : bounds[1];
        double cursor = 0;
        // 事件按线段上的位置处理；释放后才允许再次激活同一按键。
        for (int steps = 0; steps < 32 && state == State.SLIDING; steps++) {
            if (pressed >= 0) {
                int i = pressed; float s = geometry.slop, ns = next.slop;
                double[] interval = PinSwipeGeometry.movingIntersect(x, y, x2, y2, geometry.left[i]-s, geometry.top[i]-s, geometry.right[i]+s, geometry.bottom[i]+s, next.left[i]-ns, next.top[i]-ns, next.right[i]+ns, next.bottom[i]+ns);
                if (interval != null && interval[1] >= limit) break;
                double exit = interval == null ? cursor : Math.max(cursor, interval[1]);
                cursor = Math.min(1, Math.nextUp(exit));
                int epoch = generation; release();
                if (generation != epoch || state != State.SLIDING) return;
            } else {
                int nextKey = -1; double first = Double.POSITIVE_INFINITY;
                for (int i = 0; i < 10; i++) {
                    float inset = geometry.inset(i), ni = next.inset(i);
                    double[] hit = PinSwipeGeometry.movingIntersect(x, y, x2, y2, geometry.left[i]+inset, geometry.top[i]+inset, geometry.right[i]-inset, geometry.bottom[i]-inset, next.left[i]+ni, next.top[i]+ni, next.right[i]-ni, next.bottom[i]-ni);
                    // 仅触碰矩形角点没有经过按键内部，不应输入。
                    if (hit == null || hit[0] >= hit[1] || hit[1] <= cursor) continue;
                    double at = Math.max(cursor, hit[0]);
                    if (at <= limit && at < first) { first = at; nextKey = i; }
                }
                if (nextKey < 0) break;
                cursor = first;
                if (!activate(nextKey, false)) return;
            }
        }
        if (state == State.SLIDING && !next.insideBounds(x2, y2)) abort();
    }
    private static boolean finite(float x, float y) { return Float.isFinite(x) && Float.isFinite(y); }
}

package com.leon.superisland.pinswipe;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import java.util.HashSet;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** 一个普通 PIN 页的触摸接入；只触发系统按键，不持有密码文本。 */
final class PinSwipeSession implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener, PinSwipeGesture.Sink {
    interface Original { Object call() throws Throwable; }
    interface Dispatcher { boolean dispatch(View key, MotionEvent event); }
    interface Failure { void report(Throwable error); }

    private final View page;
    private final PinSwipeTargets targets;
    private final Dispatcher dispatcher;
    private final Failure failure;
    private final BooleanSupplier enabled;
    private final Consumer<String> diagnostic;
    private final HashSet<String> reportedStates = new HashSet<>();
    private final View[] keys = new View[10];
    private final Rect[] bounds = new Rect[10];
    private final Rect checkBounds = new Rect();
    private final float[] historicalPoint = new float[2];
    private final HashSet<Integer> pointers = new HashSet<>();
    private final AccessibilityManager accessibility;
    private final PowerManager power;
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) interrupt();
        }
    };
    private PinSwipeGesture gesture;
    private PinSwipeGeometry geometry;
    private View origin, heldKey;
    private ViewParent interceptParent;
    private MotionEvent currentEvent;
    private int pointerId = -1;
    private long downTime;
    private long previousEventTime;
    private boolean closed, failed, receiverRegistered, previousAppearing;

    PinSwipeSession(View page, PinSwipeTargets targets, Dispatcher dispatcher,
            Failure failure, BooleanSupplier enabled) {
        this(page, targets, dispatcher, failure, enabled, state -> { });
    }

    PinSwipeSession(View page, PinSwipeTargets targets, Dispatcher dispatcher,
            Failure failure, BooleanSupplier enabled, Consumer<String> diagnostic) {
        this.page = page;
        this.targets = targets;
        this.dispatcher = dispatcher;
        this.failure = failure;
        this.enabled = enabled;
        this.diagnostic = diagnostic;
        accessibility = (AccessibilityManager) page.getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
        power = (PowerManager) page.getContext().getSystemService(Context.POWER_SERVICE);
        try {
            page.addOnAttachStateChangeListener(this);
            page.getViewTreeObserver().addOnWindowFocusChangeListener(this);
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            if (Build.VERSION.SDK_INT >= 33) {
                page.getContext().registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                page.getContext().registerReceiver(screenReceiver, filter);
            }
            receiverRegistered = true;
        } catch (RuntimeException error) {
            close();
            throw error;
        }
    }

    /** 原生点按继续原有处理；已接管或取消的手势一直消费到真实结束。 */
    Object intercept(View source, MotionEvent event, Original original) throws Throwable {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            // 失焦后系统可能不再投递旧 UP；新的 downTime 表示新的物理手势。
            if (ownsTouch() && event.getPointerCount() == 1 && event.getDownTime() != downTime) {
                interrupt();
                finish();
            }
            if (ownsTouch()) {
                rememberPointers(event);
                View previous = heldKey;
                interrupt();
                if (source != previous) {
                    try { cancel(source); } catch (Throwable error) { fail(error); }
                }
                return true;
            }
            boolean start;
            try {
                start = canStart(source, event);
                if (start) prepareGeometry();
            } catch (Throwable error) {
                fail(error);
                start = false;
            }
            // 系统自己的异常保持原样向上传递，不能伪装成模块回退。
            Object result = original.call();
            if (start && Boolean.TRUE.equals(result)) {
                try {
                    if (canInput()) begin(source, event);
                } catch (Throwable error) { fail(error); }
            }
            return result;
        }
        if (!ownsTouch()) return original.call();
        if (event.getDownTime() != downTime) return true;
        currentEvent = event;
        try {
            rememberPointers(event);
            if (action == MotionEvent.ACTION_CANCEL) {
                interrupt();
                pointers.clear();
                finish();
                return true;
            }
            if (failed || closed) {
                interrupt();
                removeFinishedPointer(event);
                return true;
            }
            if (action == MotionEvent.ACTION_POINTER_DOWN || event.getPointerCount() != 1
                    || source != origin || event.getPointerId(0) != pointerId) {
                interrupt();
                removeFinishedPointer(event);
                return true;
            }
            if (action != MotionEvent.ACTION_MOVE && action != MotionEvent.ACTION_UP) return true;
            PinSwipeGeometry previousGeometry = geometry;
            if (gesture.getState() != PinSwipeGesture.State.DRAINING) {
                if (!canInput() || obscured(event)) {
                    interrupt();
                } else {
                    boolean appearing = targets.appearing.getBoolean(page);
                    if (!sameGeometry()) {
                        if (appearing || previousAppearing) {
                            // 系统出现动画会逐帧移动或缩放按键，保留整段真实触摸轨迹并跟随键位。
                            geometry = captureGeometry();
                            observe("ANIMATED_LAYOUT_FOLLOWED");
                        } else {
                            observe("KEY_LAYOUT_CHANGED");
                            interrupt();
                        }
                    }
                    previousAppearing = appearing;
                }
            }
            boolean consumed = false;
            for (int i = 0; i < event.getHistorySize(); i++) {
                float fraction = event.getEventTime() <= previousEventTime ? 1f
                        : (float) (event.getHistoricalEventTime(i) - previousEventTime)
                                / (event.getEventTime() - previousEventTime);
                fraction = Math.max(0f, Math.min(1f, fraction));
                PinSwipeGeometry frame = previousGeometry == geometry ? geometry
                        : PinSwipeGeometry.interpolate(previousGeometry, geometry, fraction);
                mapHistoricalPoint(source, event, i);
                consumed |= gesture.move(historicalPoint[0], historicalPoint[1], frame);
            }
            if (action == MotionEvent.ACTION_UP) {
                consumed |= gesture.up(event.getRawX(), event.getRawY(), geometry);
                // 普通 UP 将由系统释放原始按压，不能再合成 CANCEL。
                if (!consumed) heldKey = null;
                removeFinishedPointer(event);
            } else {
                consumed |= gesture.move(event.getRawX(), event.getRawY(), geometry);
            }
            previousEventTime = event.getEventTime();
            if (consumed) return true;
        } catch (Throwable error) {
            fail(error);
            removeFinishedPointer(event);
            return true;
        } finally {
            currentEvent = null;
        }
        return original.call();
    }

    private void begin(View source, MotionEvent event) throws ReflectiveOperationException {
        origin = heldKey = source;
        pointerId = event.getPointerId(0);
        downTime = event.getDownTime();
        previousEventTime = event.getEventTime();
        previousAppearing = targets.appearing.getBoolean(page);
        pointers.clear();
        pointers.add(pointerId);
        if (gesture.begin(targets.digit.getInt(source), event.getRawX(), event.getRawY())) {
            View key = heldKey;
            heldKey = null;
            cancel(key);
            return;
        }
        interceptParent = source.getParent();
        if (interceptParent != null) interceptParent.requestDisallowInterceptTouchEvent(true);
        observe("TOUCH_TRACKING_READY");
    }

    private boolean canStart(View source, MotionEvent event) throws ReflectiveOperationException {
        return !closed && !failed && enabled.getAsBoolean() && event.getPointerCount() == 1
                && event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) && !obscured(event)
                && source.getClass() == targets.key && source.isEnabled() && source.isClickable()
                && (power == null || power.isInteractive()) && canInput();
    }

    private boolean canInput() throws ReflectiveOperationException {
        if (closed || page.getClass() != targets.page || !page.isAttachedToWindow()
                || !page.isShown() || !page.isEnabled()) return blocked("PAGE_NOT_READY");
        if (!page.hasWindowFocus()) return blocked("WINDOW_NOT_FOCUSED");
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) return blocked("TOUCH_EXPLORATION");
        if (targets.appearing.getBoolean(page)) observe("APPEAR_LAYOUT_ACTIVE");
        if (targets.smallLayout.getBoolean(page) || targets.splitLayout.getBoolean(page)) return blocked("SPECIAL_LAYOUT");
        if (Boolean.TRUE.equals(targets.isManualMode.invoke(page))) return blocked("MANUAL_FEEDBACK_MODE");
        View entry = (View) targets.password.get(page);
        if (entry == null || !entry.isEnabled()) return blocked("ENTRY_DISABLED");
        return true;
    }

    private boolean blocked(String state) { observe(state); return false; }

    private void observe(String state) {
        if (!reportedStates.add(state)) return;
        try { diagnostic.accept(state); } catch (Throwable ignored) { }
    }

    private void prepareGeometry() throws ReflectiveOperationException {
        for (int i = 0; i < keys.length; i++) keys[i] = null;
        collect(page);
        geometry = captureGeometry();
        gesture = new PinSwipeGesture(geometry, this);
    }

    private PinSwipeGeometry captureGeometry() {
        int[] ids = new int[10];
        float[] left = new float[10], top = new float[10], right = new float[10], bottom = new float[10];
        for (int i = 0; i < 10; i++) {
            View key = keys[i];
            if (key == null || !key.hasOnClickListeners() || !key.isShown()
                    || key.getWidth() <= 0 || key.getHeight() <= 0) {
                throw new IllegalStateException("普通 PIN 按键未就绪");
            }
            Rect rect = new Rect();
            if (!key.getGlobalVisibleRect(rect) || rect.isEmpty()) {
                throw new IllegalStateException("普通 PIN 按键范围无效");
            }
            bounds[i] = rect;
            ids[i] = i;
            left[i] = rect.left; top[i] = rect.top; right[i] = rect.right; bottom[i] = rect.bottom;
        }
        return new PinSwipeGeometry(ids, left, top, right, bottom,
                ViewConfiguration.get(page.getContext()).getScaledTouchSlop());
    }

    private void collect(View view) throws ReflectiveOperationException {
        if (view.getClass() == targets.key) {
            int id = targets.digit.getInt(view);
            if (id < 0 || id > 9 || keys[id] != null) throw new IllegalStateException("普通 PIN 数字键不匹配");
            keys[id] = view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i));
        }
    }

    private boolean sameGeometry() {
        for (int i = 0; i < 10; i++) {
            if (!keys[i].isShown() || !keys[i].getGlobalVisibleRect(checkBounds)
                    || !bounds[i].equals(checkBounds)) return false;
        }
        return true;
    }

    private void mapHistoricalPoint(View source, MotionEvent event, int historyIndex) {
        historicalPoint[0] = event.getHistoricalX(historyIndex) - event.getX();
        historicalPoint[1] = event.getHistoricalY(historyIndex) - event.getY();
        View view = source;
        while (view != null) {
            // 事件历史坐标已映射到当前按键；还原缩放后才能与屏幕键位比较。
            view.getMatrix().mapVectors(historicalPoint);
            ViewParent parent = view.getParent();
            view = parent instanceof View ? (View) parent : null;
        }
        historicalPoint[0] += event.getRawX();
        historicalPoint[1] += event.getRawY();
    }

    @Override public boolean activate(int keyId, boolean originAlreadyPressed) {
        try {
            if (!canInput() || !sameGeometry()) return false;
            View key = keys[keyId];
            if (!key.isEnabled() || !key.isClickable()) return false;
            if (!originAlreadyPressed) {
                if (currentEvent == null) return false;
                MotionEvent down = MotionEvent.obtainNoHistory(currentEvent);
                try {
                    down.setAction(MotionEvent.ACTION_DOWN);
                    down.setLocation(key.getWidth() / 2f, key.getHeight() / 2f);
                    heldKey = key;
                    if (!dispatcher.dispatch(key, down)) return false;
                } finally { down.recycle(); }
            }
            // 只调用既有点击入口，密码追加、自动验证及错误次数仍由系统处理。
            observe("SLIDE_ACTIVE");
            boolean clicked = key.performClick();
            return clicked && canInput();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("普通 PIN 输入状态不可用", error);
        }
    }

    @Override public void release(int keyId) {
        View key = heldKey;
        heldKey = null;
        if (key != null) cancel(key);
    }

    private void cancel(View key) {
        MotionEvent cancel = currentEvent == null
                ? MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL,
                        key.getWidth() / 2f, key.getHeight() / 2f, 0)
                : MotionEvent.obtainNoHistory(currentEvent);
        try {
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            cancel.setLocation(key.getWidth() / 2f, key.getHeight() / 2f);
            dispatcher.dispatch(key, cancel);
        } finally {
            key.setPressed(false);
            cancel.recycle();
        }
    }

    private boolean ownsTouch() { return origin != null || !pointers.isEmpty(); }

    private void rememberPointers(MotionEvent event) {
        for (int i = 0; i < event.getPointerCount(); i++) pointers.add(event.getPointerId(i));
    }

    private void removeFinishedPointer(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            pointers.remove(event.getPointerId(event.getActionIndex()));
            if (pointers.isEmpty()) finish();
        }
    }

    /** 禁用、清空或退出后保持排空，系统重新启用也不能延续旧手势。 */
    void interrupt() {
        try {
            if (gesture != null) gesture.abort();
        } catch (Throwable error) { fail(error); }
        releaseIntercept();
    }

    private void finish() {
        if (gesture != null) gesture.reset();
        origin = heldKey = null;
        pointerId = -1;
        pointers.clear();
        releaseIntercept();
    }

    private void releaseIntercept() {
        ViewParent parent = interceptParent;
        interceptParent = null;
        if (parent != null) cleanup(() -> parent.requestDisallowInterceptTouchEvent(false));
    }

    private void fail(Throwable error) {
        failed = true;
        if (gesture != null) {
            try { gesture.abort(); } catch (Throwable ignored) { }
        }
        View key = heldKey;
        heldKey = null;
        if (key != null) {
            try { cancel(key); } catch (Throwable ignored) { cleanup(() -> key.setPressed(false)); }
        }
        releaseIntercept();
        report(error);
    }

    private void report(Throwable error) {
        try { failure.report(error); } catch (Throwable ignored) { }
    }

    private void cleanup(Runnable action) {
        try { action.run(); }
        catch (Throwable error) { failed = true; report(error); }
    }

    private static boolean obscured(MotionEvent event) {
        int flags = MotionEvent.FLAG_WINDOW_IS_OBSCURED | MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED;
        return (event.getFlags() & flags) != 0;
    }

    void close() {
        if (closed) return;
        closed = true;
        interrupt();
        cleanup(() -> page.removeOnAttachStateChangeListener(this));
        cleanup(() -> {
            if (page.getViewTreeObserver().isAlive()) page.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
        });
        if (receiverRegistered) {
            receiverRegistered = false;
            cleanup(() -> page.getContext().unregisterReceiver(screenReceiver));
        }
    }

    @Override public void onViewAttachedToWindow(View view) { }
    @Override public void onViewDetachedFromWindow(View view) { close(); }
    @Override public void onWindowFocusChanged(boolean hasFocus) { if (!hasFocus) interrupt(); }
}

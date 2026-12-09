package com.leon.superisland.pinswipe;

import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import com.leon.superisland.module.RuntimeSettings;
import io.github.libxposed.api.XposedModule;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/** 在普通锁屏 PIN 页接入连续滑动，保留系统认证及其他键盘页面。 */
public final class PinSwipeHookRegistrar {
    private PinSwipeHookRegistrar() { }

    /** 仅由已启用模块的 SystemUI 主进程在启动时调用。 */
    public static void register(XposedModule module, ClassLoader loader) {
        if (module == null || loader == null) return;
        try {
            PinSwipeTargets targets = new PinSwipeTargets(loader);
            Controller controller = new Controller(module, targets);
            module.hook(targets.touch).setId("pinswipe.touch").intercept(chain -> {
                if (!controller.ready || controller.internalDepth.get() > 0) return chain.proceed();
                Object event = chain.getArgs().get(0);
                Object source = chain.getThisObject();
                if (!(source instanceof View) || !(event instanceof MotionEvent)) return chain.proceed();
                return controller.intercept((View) source, (MotionEvent) event, chain::proceed);
            });
            controller.hookInterrupt(targets.inputEnabled, true);
            controller.hookInterrupt(targets.entryEnabled, true);
            controller.hookInterrupt(targets.reset, false);
            controller.hookInterrupt(targets.configuration, false);
            controller.hookInterrupt(targets.manualMode, false);
            controller.hookInterrupt(targets.appear, false);
            controller.hookInterrupt(targets.back, false);
            controller.hookInterrupt(targets.disappear, false);
            controller.ready = true;
            RuntimeSettings.persistInfo("SuperIsland", "PIN_SWIPE 目标成员检查通过，等待普通 PIN 页面");
        } catch (Throwable error) {
            RuntimeSettings.persistError("SuperIsland", "PIN_SWIPE 能力不足，保留原生输入", error);
        }
    }

    /** 每页独立持有状态；内部事件只跳过本功能，其他挂接仍正常执行。 */
    private static final class Controller {
        final XposedModule module;
        final PinSwipeTargets targets;
        final ThreadLocal<Integer> internalDepth = ThreadLocal.withInitial(() -> 0);
        final WeakHashMap<View, WeakReference<PinSwipeSession>> sessions = new WeakHashMap<>();
        final WeakHashMap<View, Boolean> failedPages = new WeakHashMap<>();
        volatile boolean ready;

        Controller(XposedModule module, PinSwipeTargets targets) { this.module = module; this.targets = targets; }

        void hookInterrupt(Method method, boolean onlyDisabled) {
            module.hook(method).setId("pinswipe.interrupt-" + method.getName()).intercept(chain -> {
                Object instance = chain.getThisObject();
                if (ready && instance != null && instance.getClass() == targets.page
                        && (!onlyDisabled || Boolean.FALSE.equals(chain.getArgs().get(0)))) {
                    PinSwipeSession session = session((View) instance);
                    if (session != null) session.interrupt();
                }
                return chain.proceed();
            });
        }

        Object intercept(View source, MotionEvent event, PinSwipeSession.Original original) throws Throwable {
            View page;
            PinSwipeSession session = null;
            try {
                page = page(source);
                if (page != null) session = session(page);
                if (page != null && session == null && event.getActionMasked() == MotionEvent.ACTION_DOWN
                        && !failedPages.containsKey(page)) {
                    View owner = page;
                    session = new PinSwipeSession(page, targets, this::dispatch,
                            error -> report(owner, error),
                            () -> RuntimeSettings.moduleEnabled() && RuntimeSettings.pinSwipeEnabled(),
                            this::diagnostic);
                    sessions.put(page, new WeakReference<>(session));
                }
            } catch (Throwable error) {
                // 此处尚未执行原生事件；只回退一次，避免重复调用原方法。
                report(null, error);
                return original.call();
            }
            return session == null ? original.call() : session.intercept(source, event, original);
        }

        private View page(View child) {
            View current = child;
            while (current != null) {
                if (current.getClass() == targets.page) return current;
                ViewParent parent = current.getParent();
                current = parent instanceof View ? (View) parent : null;
            }
            return null;
        }

        private PinSwipeSession session(View page) {
            WeakReference<PinSwipeSession> reference = sessions.get(page);
            return reference == null ? null : reference.get();
        }

        private boolean dispatch(View key, MotionEvent event) {
            int previous = internalDepth.get();
            internalDepth.set(previous + 1);
            try {
                return key.onTouchEvent(event);
            } finally {
                if (previous == 0) internalDepth.remove(); else internalDepth.set(previous);
            }
        }

        private void report(View page, Throwable error) {
            if (page != null && failedPages.put(page, true) != null) return;
            try {
                // 输入回调异常可能携带敏感文本，只记录异常类型，不记录对象、坐标或按键。
                RuntimeSettings.persistError("SuperIsland", "PIN_SWIPE 已停止当前页面的滑动输入，原生点按保留；类型="
                        + error.getClass().getSimpleName(), null);
            } catch (Throwable ignored) { }
        }

        private void diagnostic(String state) {
            RuntimeSettings.persistInfo("SuperIsland", "PIN_SWIPE_STATE " + state);
        }
    }
}

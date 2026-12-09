package com.leon.superisland.pinglass;

import android.content.res.Configuration;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import io.github.libxposed.api.XposedModule;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/** 只为普通锁屏 PIN 页注册玻璃键盘观察入口。 */
public final class PinGlassHookRegistrar {
    private PinGlassHookRegistrar() { }

    /** 在 SystemUI 且启动时总开关与键盘开关均开启时调用。 */
    public static void register(XposedModule module, ClassLoader loader) {
        if (module == null || loader == null) return;
        try {
            PinGlassTargets targets = new PinGlassTargets(loader);
            Controller controller = new Controller(module, targets);
            Method config = targets.key.getDeclaredMethod("onConfigurationChanged", Configuration.class);
            if (config.getReturnType() != void.class) throw new NoSuchMethodException("onConfigurationChanged");
            config.setAccessible(true);
            module.hook(targets.layout).setId("pinglass.layout").intercept(chain -> {
                Object result = chain.proceed();
                if (controller.ready) controller.layout((View) chain.getThisObject());
                return result;
            });
            module.hook(targets.touch).setId("pinglass.touch").intercept(chain -> {
                View view = (View) chain.getThisObject();
                Object event = chain.getArgs().get(0);
                int action = event instanceof MotionEvent ? ((MotionEvent) event).getActionMasked() : -1;
                return PinGlassTouchDispatch.dispatch(action,
                        value -> { if (controller.ready) controller.touch(view, value); }, chain::proceed);
            });
            module.hook(targets.update).setId("pinglass.appear-frame").intercept(chain -> {
                Object result = chain.proceed();
                if (controller.ready) controller.frame(chain.getThisObject(), true);
                return result;
            });
            module.hook(targets.complete).setId("pinglass.appear-complete").intercept(chain -> {
                Object result = chain.proceed();
                if (controller.ready) controller.frame(chain.getThisObject(), false);
                return result;
            });
            module.hook(targets.cancel).setId("pinglass.appear-cancel").intercept(chain -> {
                Object result = chain.proceed();
                if (controller.ready) controller.frame(chain.getThisObject(), false);
                return result;
            });
            module.hook(config).setId("pinglass.configuration").intercept(chain -> {
                if (controller.ready) controller.reset((View) chain.getThisObject());
                return chain.proceed();
            });
            // 下次亮屏拉起密码页时重新比对布局快照，让开关与半径热生效。
            module.hook(targets.appear).setId("pinglass.appear-mode").intercept(chain -> {
                Object result = chain.proceed();
                if (controller.ready) controller.syncMode((View) chain.getThisObject());
                return result;
            });
            controller.ready = true;
            log(module, "PIN_GLASS 目标成员检查通过，等待普通 PIN 页面", null);
        } catch (Throwable error) { log(module, "PIN_GLASS 能力不足，保留系统键盘", error); }
    }

    private static void log(XposedModule module, String message, Throwable error) {
        if (error == null) com.leon.superisland.module.RuntimeSettings.persistInfo("SuperIsland", message);
        else com.leon.superisland.module.RuntimeSettings.persistError("SuperIsland", message, error);
    }

    /** 状态按页面持有；弱引用避免注册器延长页面生命周期。 */
    private static final class Controller {
        final XposedModule module;
        final PinGlassTargets targets;
        final WeakHashMap<View, WeakReference<PinGlassSession>> sessions = new WeakHashMap<>();
        final WeakHashMap<View, WeakReference<PinGlassPreDrawRetry>> retries = new WeakHashMap<>();
        final WeakHashMap<View, Boolean> failed = new WeakHashMap<>();
        volatile boolean ready;
        Controller(XposedModule module, PinGlassTargets targets) { this.module = module; this.targets = targets; }

        private View page(View child) {
            View current = child;
            while (current != null) {
                if (PinGlassScope.isExactPage(current, targets.page)) return current;
                ViewParent parent = current.getParent();
                current = parent instanceof View ? (View) parent : null;
            }
            return null;
        }
        private PinGlassSession session(View page) {
            WeakReference<PinGlassSession> ref = sessions.get(page);
            return ref == null ? null : ref.get();
        }
        private boolean allKeysReady(View root, int[] count) {
            if (root.getClass() == targets.key) {
                count[0]++;
                if (root.getWidth() <= 0 || root.getHeight() <= 0) return false;
            }
            if (root instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) root;
                boolean ready = true;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (!allKeysReady(group.getChildAt(i), count)) ready = false;
                }
                return ready;
            }
            return true;
        }
        void layout(View key) {
            View page = null;
            try {
                page = page(key);
                if (page == null || !page.isAttachedToWindow() || failed.containsKey(page)) return;
                PinGlassSession state = session(page);
                if (state != null && !state.matchesConfiguration()) { state.close(); sessions.remove(page); state = null; }
                if (state == null) {
                    schedule(page);
                    return;
                }
                state.layout(key);
            } catch (Throwable error) { if (page != null) fail(page, error); else log(module, "PIN_GLASS 页面识别失败", error); }
        }
        private void schedule(View page) {
            WeakReference<PinGlassPreDrawRetry> reference = retries.get(page);
            PinGlassPreDrawRetry previous = reference == null ? null : reference.get();
            if (previous != null && previous.isActive()) return;
            PinGlassPreDrawRetry retry = new PinGlassPreDrawRetry(page, () -> attempt(page));
            retries.put(page, new WeakReference<>(retry));
            retry.start();
        }
        private boolean attempt(View page) {
            if (!page.isAttachedToWindow() || failed.containsKey(page)) return true;
            if (session(page) != null) return true;
            try {
                int[] count = {0};
                boolean measured = allKeysReady(page, count);
                if (count[0] != 10) throw new IllegalStateException("PIN 按键数量不匹配");
                if (!measured) return false;
                PinGlassSession state = new PinGlassSession(page, targets);
                state.apply();
                sessions.put(page, new WeakReference<>(state));
                log(module, "PIN_GLASS 页面已应用，材质调用完成", null);
                return true;
            } catch (PinGlassSession.SpacingNotReady ignored) {
                return false;
            } catch (Throwable error) { fail(page, error); return true; }
        }
        private void cancelRetry(View page) {
            WeakReference<PinGlassPreDrawRetry> reference = retries.remove(page);
            PinGlassPreDrawRetry retry = reference == null ? null : reference.get();
            if (retry != null) retry.cancel();
        }
        void touch(View key, int action) {
            View page = null;
            try {
                page = page(key);
                if (page == null) return;
                PinGlassSession state = session(page); if (state != null) state.touch(key, action);
            } catch (Throwable error) { if (page != null) fail(page, error); else log(module, "PIN_GLASS 页面识别失败", error); }
        }
        void frame(Object listener, boolean updated) {
            View page = null;
            try {
                if (targets.listenerId.getInt(listener) != 0) return;
                Object owner = targets.listenerPage.get(listener);
                if (!PinGlassScope.isExactPage(owner, targets.page)) return;
                page = (View) owner;
                if (updated && targets.appearCanceled.getBoolean(page)) return;
                PinGlassSession state = session(page);
                if (state != null) state.applyPasswordOffset(updated);
            } catch (Throwable error) { if (page != null) fail(page, error); }
        }
        void reset(View key) {
            try {
                View page = page(key);
                if (page == null) return;
                cancelRetry(page);
                PinGlassSession state = session(page); if (state != null) state.close();
                sessions.remove(page); failed.remove(page);
            } catch (Throwable error) { log(module, "PIN_GLASS 恢复失败", error); }
        }

        /** 仅在快照变化时重算，避免每次亮屏都重设行与圆径。 */
        void syncMode(View key) {
            try {
                View page = page(key);
                if (page == null) return;
                PinGlassSession state = session(page);
                if (state != null) state.syncLayoutMode();
            } catch (Throwable error) { log(module, "PIN_GLASS 布局模式同步失败", error); }
        }
        void fail(View page, Throwable error) {
            try { cancelRetry(page); } catch (Throwable ignored) { }
            try { PinGlassSession state = session(page); if (state != null) state.close(); }
            catch (Throwable ignored) { }
            sessions.remove(page); failed.put(page, true);
            log(module, "PIN_GLASS 页面处理失败，已尝试恢复系统键盘", error);
        }
    }
}

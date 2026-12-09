package com.leon.superisland.pinlayout;

import android.view.View;
import android.view.ViewParent;
import com.leon.superisland.module.RuntimeSettings;
import io.github.libxposed.api.XposedModule;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/**
 * 为普通锁屏 PIN 页注册布局叠加入口。
 *
 * <p>每个布局入口都先让系统写完自己的参数，再叠加用户增量；
 * 关闭自定义布局时只做基准值恢复，不改动原生行为。</p>
 */
public final class PinLayoutHookRegistrar {
    private PinLayoutHookRegistrar() { }

    public static void register(XposedModule module, ClassLoader loader) {
        if (module == null || loader == null) return;
        try {
            PinLayoutTargets targets = new PinLayoutTargets(loader);
            Controller controller = new Controller(targets);
            module.hook(targets.updateLayoutParams).setId("pinlayout.container").intercept(chain -> {
                Object result = chain.proceed();
                controller.apply((View) chain.getThisObject());
                return result;
            });
            module.hook(targets.updateRowLayoutParams).setId("pinlayout.rows").intercept(chain -> {
                Object result = chain.proceed();
                controller.apply((View) chain.getThisObject());
                return result;
            });
            module.hook(targets.updatePositionForFod).setId("pinlayout.fod").intercept(chain -> {
                Object result = chain.proceed();
                controller.apply((View) chain.getThisObject());
                return result;
            });
            // 每次亮屏拉起密码页都会走到这里，用于热读取新设置，不必重启 SystemUI。
            module.hook(targets.startAppearAnimation).setId("pinlayout.appear").intercept(chain -> {
                Object result = chain.proceed();
                controller.apply((View) chain.getThisObject());
                return result;
            });
            module.hook(targets.configuration).setId("pinlayout.configuration").intercept(chain -> {
                Object result = chain.proceed();
                controller.apply((View) chain.getThisObject());
                return result;
            });
            if (targets.ripple) {
                module.hook(targets.keyLayout).setId("pinlayout.ripple").intercept(chain -> {
                    Object result = chain.proceed();
                    controller.ripple(chain.getThisObject());
                    return result;
                });
            }
            controller.ready = true;
            RuntimeSettings.persistInfo("SuperIsland", "PIN_LAYOUT 目标成员检查通过"
                    + (targets.ripple ? "，原生按键半径可调" : "，原生按键半径不可调"));
        } catch (Throwable error) {
            RuntimeSettings.persistError("SuperIsland", "PIN_LAYOUT 能力不足，保留系统原生布局", error);
        }
    }

    /** 状态按页面持有，弱引用避免延长页面生命周期。 */
    private static final class Controller {
        final PinLayoutTargets targets;
        final WeakHashMap<View, WeakReference<PinLayoutSession>> sessions = new WeakHashMap<>();
        volatile boolean ready;

        Controller(PinLayoutTargets targets) {
            this.targets = targets;
        }

        void apply(View page) {
            if (!ready || page == null || page.getClass() != targets.page) return;
            try {
                PinLayoutSession session = session(page);
                if (session == null) {
                    session = new PinLayoutSession(page, targets);
                    sessions.put(page, new WeakReference<>(session));
                }
                session.apply();
            } catch (Throwable error) {
                RuntimeSettings.persistError("SuperIsland", "PIN_LAYOUT 页面叠加失败，已回退原生布局", error);
            }
        }

        void ripple(Object source) {
            if (!ready || !(source instanceof View)) return;
            View key = (View) source;
            try {
                View page = page(key);
                if (page == null) return;
                PinLayoutSession session = session(page);
                if (session != null) session.ripple(key);
            } catch (Throwable error) {
                RuntimeSettings.persistError("SuperIsland", "PIN_LAYOUT 按键半径调整失败，保留原生按压效果", error);
            }
        }

        private PinLayoutSession session(View page) {
            WeakReference<PinLayoutSession> reference = sessions.get(page);
            return reference == null ? null : reference.get();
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
    }
}

package com.leon.superisland.pinlayout;

import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewParent;
import com.leon.superisland.module.RuntimeSettings;
import io.github.libxposed.api.XposedModule;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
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
            // 进场动画会读取提示文字当前 Y 作为起点，因此先叠加布局再让系统执行动画。
            module.hook(targets.startAppearAnimation).setId("pinlayout.appear").intercept(chain -> {
                controller.apply((View) chain.getThisObject());
                return chain.proceed();
            });
            module.hook(targets.configuration).setId("pinlayout.configuration").intercept(chain -> {
                Object result = chain.proceed();
                controller.apply((View) chain.getThisObject());
                return result;
            });
            // 设置页每次改参数都会走一次布局，这里让已缓存的密码页即时重算。
            if (targets.pageLayout != null) {
                module.hook(targets.pageLayout).setId("pinlayout.layout").intercept(chain -> {
                    Object result = chain.proceed();
                    controller.apply((View) chain.getThisObject());
                    return result;
                });
            }
            // 控制器入口覆盖“复用已缓存的 KeyguardPINView”这条不经过 inflate 的路径。
            if (targets.controllerView != null) {
                if (targets.controllerResetState != null) {
                    module.hook(targets.controllerResetState).setId("pinlayout.controller-reset")
                            .intercept(chain -> {
                                Object result = chain.proceed();
                                controller.applyController(chain.getThisObject());
                                return result;
                            });
                }
                if (targets.controllerViewAttached != null) {
                    module.hook(targets.controllerViewAttached).setId("pinlayout.controller-attach")
                            .intercept(chain -> {
                                Object result = chain.proceed();
                                controller.applyController(chain.getThisObject());
                                return result;
                            });
                }
                if (targets.controllerResume != null) {
                    module.hook(targets.controllerResume).setId("pinlayout.controller-resume")
                            .intercept(chain -> {
                                Object result = chain.proceed();
                                controller.applyController(chain.getThisObject());
                                return result;
                            });
                }
            }
            if (targets.ripple) {
                module.hook(targets.keyLayout).setId("pinlayout.ripple").intercept(chain -> {
                    Object result = chain.proceed();
                    controller.ripple(chain.getThisObject());
                    return result;
                });
            }
            controller.watchPreferences(module);
            controller.ready = true;
            RuntimeSettings.persistInfo("SuperIsland", "PIN_LAYOUT 目标成员检查通过"
                    + (targets.ripple ? "，原生按键半径可调" : "，原生按键半径不可调")
                    + (targets.pageLayout != null ? "，支持布局热更新" : "，不支持布局热更新"));
        } catch (Throwable error) {
            RuntimeSettings.persistError("SuperIsland", "PIN_LAYOUT 能力不足，保留系统原生布局", error);
        }
    }

    /** 状态按页面持有，弱引用避免延长页面生命周期。 */
    private static final class Controller {
        final PinLayoutTargets targets;
        final WeakHashMap<View, WeakReference<PinLayoutSession>> sessions = new WeakHashMap<>();
        /**
         * 远程偏好只弱引用监听器，必须由这里强持有，否则设置一变就被回收。
         */
        SharedPreferences.OnSharedPreferenceChangeListener prefListener;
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
                    synchronized (sessions) {
                        sessions.put(page, new WeakReference<>(session));
                    }
                }
                session.apply();
            } catch (Throwable error) {
                RuntimeSettings.persistError("SuperIsland", "PIN_LAYOUT 页面叠加失败，已回退原生布局", error);
            }
        }

        /** 从控制器拿当前页面再叠加，覆盖复用视图时的生命周期入口。 */
        void applyController(Object controller) {
            if (!ready || controller == null || targets.controllerView == null) return;
            try {
                Object view = targets.controllerView.get(controller);
                if (view instanceof View) apply((View) view);
            } catch (Throwable error) {
                RuntimeSettings.persistError("SuperIsland", "PIN_LAYOUT 控制器入口叠加失败", error);
            }
        }

        /**
         * 监听布局相关偏好，变化时把已缓存的密码页逐个排到主线程重算。
         *
         * <p>设置页写入的是远程偏好，回调可能来自 binder 线程，因此这里只做快照，
         * 再用 {@link View#post(Runnable)} 回到页面自己的线程执行。</p>
         */
        void watchPreferences(XposedModule module) {
            try {
                SharedPreferences preferences = module.getRemotePreferences("super_island_settings");
                if (preferences == null) return;
                prefListener = (sharedPreferences, key) -> {
                    if (key != null && !key.startsWith("lockscreen_pin_layout_")
                            && !"module_enabled".equals(key)) {
                        return;
                    }
                    for (View page : livePages()) {
                        try {
                            page.post(() -> apply(page));
                        } catch (Throwable ignored) {
                            // 页面已销毁时忽略，下一次亮屏会重新叠加。
                        }
                    }
                };
                preferences.registerOnSharedPreferenceChangeListener(prefListener);
                RuntimeSettings.persistInfo("SuperIsland", "PIN_LAYOUT 已监听布局偏好变化");
            } catch (Throwable error) {
                RuntimeSettings.persistError("SuperIsland", "PIN_LAYOUT 偏好监听注册失败，改为布局时重算", error);
            }
        }

        private ArrayList<View> livePages() {
            ArrayList<View> pages = new ArrayList<>();
            synchronized (sessions) {
                for (View page : sessions.keySet()) {
                    if (page != null && page.isAttachedToWindow()) pages.add(page);
                }
            }
            return pages;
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
            synchronized (sessions) {
                WeakReference<PinLayoutSession> reference = sessions.get(page);
                return reference == null ? null : reference.get();
            }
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

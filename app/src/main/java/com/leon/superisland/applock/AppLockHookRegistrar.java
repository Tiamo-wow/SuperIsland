package com.leon.superisland.applock;

import android.app.Activity;
import android.os.Build;
import com.leon.superisland.module.RuntimeSettings;
import java.lang.reflect.Method;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/** 按已确认的完整成员签名注册安全中心应用锁观察入口。 */
public final class AppLockHookRegistrar {
    private AppLockHookRegistrar() { }

    public static void register(XposedModule module, ClassLoader loader) {
        if (Build.VERSION.SDK_INT < 34) return;
        try {
            AppLockTarget target = AppLockTargetResolver.resolve(loader);
            AppLockSessionTracker tracker = new AppLockSessionTracker(target);
            RuntimeSettings.persistInfo("SuperIsland", "APPLOCK 实现结构匹配 id="
                    + target.implementationId + " controller=" + target.controllerClass.getName());
            module.hook(target.controllerConstructor).setId("applock.controller").intercept(chain -> {
                Object result = chain.proceed();
                Object owner = chain.getThisObject();
                tracker.runSafely(() -> tracker.bound(owner));
                return result;
            });
            hook(module, target.created, "create", chain -> {
                Activity host = (Activity) chain.getThisObject();
                tracker.runSafely(() -> tracker.created(host));
                return chain.proceed();
            });
            hook(module, target.resumed, "resume", chain -> {
                Object result = chain.proceed();
                tracker.runSafely(() -> tracker.resumed((Activity) chain.getThisObject()));
                return result;
            });
            hook(module, target.focused, "focus", chain -> {
                Object result = chain.proceed();
                tracker.runSafely(() -> tracker.focus((Activity) chain.getThisObject()));
                return result;
            });
            hook(module, target.paused, "pause", chain -> {
                Object result = chain.proceed();
                tracker.runSafely(() -> tracker.paused((Activity) chain.getThisObject()));
                return result;
            });
            hook(module, target.stopped, "stop", chain -> {
                Object result = chain.proceed();
                tracker.runSafely(() -> tracker.stopped((Activity) chain.getThisObject()));
                return result;
            });
            hook(module, target.destroyed, "destroy", chain -> {
                Object result = chain.proceed();
                tracker.runSafely(() -> tracker.destroyed((Activity) chain.getThisObject()));
                return result;
            });
            hook(module, target.newRequest, "new-request", chain -> {
                tracker.runSafely(() -> tracker.newRequest((Activity) chain.getThisObject()));
                return chain.proceed();
            });
            hook(module, target.faceStarted, "face-start", chain -> {
                tracker.runSafely(() -> tracker.hideNativeFace(chain.getThisObject()));
                Object result = chain.proceed();
                tracker.runSafely(() -> tracker.started(chain.getThisObject()));
                return result;
            });
            hook(module, target.faceFailed, "face-failed", chain -> {
                tracker.runSafely(() -> tracker.hideNativeFace(chain.getThisObject()));
                Object result = chain.proceed();
                tracker.runSafely(() -> tracker.failed(chain.getThisObject()));
                return result;
            });
            hook(module, target.faceStopped, "face-stop", chain -> {
                Object result = chain.proceed();
                tracker.runSafely(() -> tracker.stoppedFace(chain.getThisObject()));
                return result;
            });
            hook(module, target.faceAccepted, "face-accepted", chain -> {
                tracker.runSafely(() -> tracker.hideNativeFace(chain.getThisObject()));
                tracker.runSafely(() -> tracker.accepted(chain.getThisObject(), "FACE"));
                return chain.proceed();
            });
            hook(module, target.fingerprintAccepted, "fingerprint-accepted", chain -> {
                tracker.runSafely(() -> tracker.accepted(chain.getThisObject(), "FINGERPRINT"));
                return chain.proceed();
            });
            hook(module, target.credentialSelected, "credential", chain -> {
                tracker.runSafely(() -> tracker.credential(chain.getThisObject()));
                return chain.proceed();
            });
            hook(module, target.cancelled, "cancel", chain -> {
                tracker.runSafely(() -> tracker.cancelled((Activity) chain.getThisObject()));
                return chain.proceed();
            });
            hook(module, target.publishNotification, "native-notification", chain -> {
                Object[] args = chain.getArgs().toArray(new Object[0]);
                try {
                    if (tracker.suppressNativeNotification((android.content.Context) args[0])) {
                        AppLockRuntimeTrace.event("NATIVE_NOTIFICATION_SUPPRESSED", 0, 0, "");
                        return null;
                    }
                } catch (Throwable error) {
                    AppLockRuntimeTrace.error("NOTIFICATION_OBSERVER_FAILED", error);
                }
                return chain.proceed();
            });
            int sceneCount = 0;
            for (AppLockScene scene : AppLockScene.values()) {
                AppLockTarget.SceneTarget sceneTarget = target.scenes.get(scene);
                if (sceneTarget == null) {
                    RuntimeSettings.persistInfo("SuperIsland", "APPLOCK 跳过不支持的场景 scene="
                            + scene + " reason=" + target.unsupportedScenes.get(scene));
                    continue;
                }
                try {
                    registerScene(module, sceneTarget, scene, tracker);
                    sceneCount++;
                    RuntimeSettings.persistInfo("SuperIsland", "APPLOCK 场景挂接完成 scene=" + scene);
                } catch (Throwable error) {
                    RuntimeSettings.persistError("SuperIsland", "APPLOCK 跳过不支持的场景 scene=" + scene, error);
                }
            }
            if (sceneCount == 0) return;
            tracker.remoteSupported();
            tracker.registered();
            RuntimeSettings.persistInfo("SuperIsland", "APPLOCK 目标结构检查及观察挂接完成 scenes=" + sceneCount);
        } catch (Throwable error) {
            RuntimeSettings.persistError("SuperIsland", "APPLOCK 结构或挂接不足，跳过应用锁接管", error);
        }
    }

    /** 每个页面只挂接自己的成功实现，父类调用继续执行原生返回与转场。 */
    private static void registerScene(XposedModule module, AppLockTarget.SceneTarget target,
            AppLockScene scene, AppLockSessionTracker tracker) {
        hook(module, target.released, "released." + scene.name(), chain -> {
            Activity host = (Activity) chain.getThisObject();
            long[] releaseSession = { -1L };
            tracker.runSafely(() -> releaseSession[0] = tracker.beforeReleased(host));
            Object result = chain.proceed();
            tracker.runSafely(() -> tracker.released(host, releaseSession[0]));
            return result;
        });
        if (target.cancelled != null) {
            hook(module, target.cancelled, "cancel." + scene.name(), chain -> {
                tracker.runSafely(() -> tracker.cancelled((Activity) chain.getThisObject()));
                return chain.proceed();
            });
        }
        tracker.enableScene(scene);
    }

    private static void hook(XposedModule module, Method method, String name, XposedInterface.Hooker hooker) {
        module.hook(method).setId("applock." + name).intercept(hooker);
    }
}

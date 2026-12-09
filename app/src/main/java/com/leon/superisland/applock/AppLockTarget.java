package com.leon.superisland.applock;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** 持有同一套实现的已检查成员，以真实职责提供访问，运行时不再查短名称。 */
final class AppLockTarget {
    enum MethodRole {
        CREATE, RESUME, FOCUS, PAUSE, STOP, DESTROY, NEW_REQUEST, CANCEL,
        FACE_START, FACE_FAILED, FACE_STOP, FACE_ACCEPTED, FINGERPRINT_ACCEPTED,
        CREDENTIAL, REQUEST_RETRY, REGISTER_FACE, LOCAL_FACE, SCREEN_BLOCKED,
        PUBLISH_NOTIFICATION, FACE_FAILURES
    }

    enum FieldRole {
        ACTIVITY, FACE_VIEW, HANDLER, FACE_SCANNING, FACE_ENABLED,
        FACE_CANCELLED, FACE_RESTRICTED, AUTHENTICATION_ACCEPTED
    }

    /** 一个页面的真实放行与取消实现，未核对通过的页面不会加入结果。 */
    static final class SceneTarget {
        final Method released;
        final Method cancelled;

        SceneTarget(Method released, Method cancelled) {
            this.released = released;
            this.cancelled = cancelled;
        }
    }

    final String implementationId;
    final Class<?> controllerClass;
    final Constructor<?> controllerConstructor;
    final Method created, resumed, focused, paused, stopped, destroyed, newRequest, cancelled;
    final Method faceStarted, faceFailed, faceStopped, faceAccepted, fingerprintAccepted;
    final Method credentialSelected, publishNotification;
    final Map<AppLockScene, SceneTarget> scenes;
    final Map<AppLockScene, String> unsupportedScenes;
    private final Map<MethodRole, Method> methods;
    private final Map<FieldRole, Field> fields;

    AppLockTarget(AppLockImplementation implementation, Class<?> controllerClass,
            Constructor<?> controllerConstructor, Map<MethodRole, Method> methods,
            Map<FieldRole, Field> fields, Map<AppLockScene, SceneTarget> scenes,
            Map<AppLockScene, String> unsupportedScenes) {
        this.implementationId = implementation.implementationId;
        this.controllerClass = controllerClass;
        this.controllerConstructor = controllerConstructor;
        this.methods = Collections.unmodifiableMap(new EnumMap<>(methods));
        this.fields = Collections.unmodifiableMap(new EnumMap<>(fields));
        this.scenes = Collections.unmodifiableMap(new EnumMap<>(scenes));
        this.unsupportedScenes = Collections.unmodifiableMap(new EnumMap<>(unsupportedScenes));
        created = methods.get(MethodRole.CREATE);
        resumed = methods.get(MethodRole.RESUME);
        focused = methods.get(MethodRole.FOCUS);
        paused = methods.get(MethodRole.PAUSE);
        stopped = methods.get(MethodRole.STOP);
        destroyed = methods.get(MethodRole.DESTROY);
        newRequest = methods.get(MethodRole.NEW_REQUEST);
        cancelled = methods.get(MethodRole.CANCEL);
        faceStarted = methods.get(MethodRole.FACE_START);
        faceFailed = methods.get(MethodRole.FACE_FAILED);
        faceStopped = methods.get(MethodRole.FACE_STOP);
        faceAccepted = methods.get(MethodRole.FACE_ACCEPTED);
        fingerprintAccepted = methods.get(MethodRole.FINGERPRINT_ACCEPTED);
        credentialSelected = methods.get(MethodRole.CREDENTIAL);
        publishNotification = methods.get(MethodRole.PUBLISH_NOTIFICATION);
    }

    Activity activity(Object owner) throws ReflectiveOperationException {
        return (Activity) value(owner, FieldRole.ACTIVITY);
    }

    View faceView(Object owner) throws ReflectiveOperationException {
        return (View) value(owner, FieldRole.FACE_VIEW);
    }

    Handler handler(Object owner) throws ReflectiveOperationException {
        return (Handler) value(owner, FieldRole.HANDLER);
    }

    boolean faceScanning(Object owner) throws ReflectiveOperationException {
        return flag(owner, FieldRole.FACE_SCANNING);
    }

    boolean faceEnabled(Object owner) throws ReflectiveOperationException {
        return flag(owner, FieldRole.FACE_ENABLED);
    }

    boolean faceCancelled(Object owner) throws ReflectiveOperationException {
        return flag(owner, FieldRole.FACE_CANCELLED);
    }

    boolean faceRestricted(Object owner) throws ReflectiveOperationException {
        return flag(owner, FieldRole.FACE_RESTRICTED);
    }

    boolean authenticationAccepted(Object owner) throws ReflectiveOperationException {
        return flag(owner, FieldRole.AUTHENTICATION_ACCEPTED);
    }

    boolean localFace(Object owner) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(invoke(owner, MethodRole.LOCAL_FACE));
    }

    boolean blockedByLockscreen(Object owner) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(invoke(owner, MethodRole.SCREEN_BLOCKED));
    }

    int faceFailures(Context context) throws ReflectiveOperationException {
        return ((Number) methods.get(MethodRole.FACE_FAILURES).invoke(null, context)).intValue();
    }

    /** 经过原生重试包装入口，保留重试标记及其后的资格检查。 */
    void requestRetry(Object owner) throws ReflectiveOperationException {
        invoke(owner, MethodRole.REQUEST_RETRY);
    }

    private Object value(Object owner, FieldRole role) throws ReflectiveOperationException {
        return fields.get(role).get(checkedOwner(owner));
    }

    private boolean flag(Object owner, FieldRole role) throws ReflectiveOperationException {
        return fields.get(role).getBoolean(checkedOwner(owner));
    }

    private Object invoke(Object owner, MethodRole role) throws ReflectiveOperationException {
        return methods.get(role).invoke(checkedOwner(owner));
    }

    private Object checkedOwner(Object owner) throws ReflectiveOperationException {
        if (!controllerClass.isInstance(owner)) {
            throw new ReflectiveOperationException("应用锁控制器与已解析实现不一致：" + implementationId);
        }
        return owner;
    }
}

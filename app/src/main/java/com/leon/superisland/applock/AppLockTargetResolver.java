package com.leon.superisland.applock;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.leon.superisland.applock.AppLockTarget.FieldRole.*;
import static com.leon.superisland.applock.AppLockTarget.MethodRole.*;

/** 在当前类加载器内完整核对每套实现，唯一匹配后才返回可用于挂接的成员。 */
final class AppLockTargetResolver {
    private AppLockTargetResolver() { }

    static AppLockTarget resolve(ClassLoader loader) throws ReflectiveOperationException {
        return resolve(loader, AppLockImplementation.values());
    }

    static AppLockTarget resolve(ClassLoader loader, AppLockImplementation... candidates)
            throws ReflectiveOperationException {
        List<AppLockTarget> matches = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        for (AppLockImplementation candidate : candidates) {
            try {
                matches.add(inspect(loader, candidate));
            } catch (ReflectiveOperationException | LinkageError | SecurityException error) {
                failures.add(candidate.implementationId + ": " + error);
            }
        }
        if (matches.size() != 1) {
            throw new ReflectiveOperationException(matches.isEmpty()
                    ? "应用锁未匹配完整实现：" + failures
                    : "应用锁实现匹配存在歧义，已停止接管：" + matches.size());
        }
        return matches.get(0);
    }

    private static AppLockTarget inspect(ClassLoader loader, AppLockImplementation implementation)
            throws ReflectiveOperationException {
        Class<?> base = Class.forName("com.miui.auth.BiometricActivity", false, loader);
        Class<?> controllerBase = Class.forName("com.miui.auth.i", false, loader);
        Class<?> face = Class.forName(implementation.controllerClassName, false, loader);
        if (!Activity.class.isAssignableFrom(base) || !controllerBase.isAssignableFrom(face)
                || face.isSynthetic() || Modifier.isAbstract(face.getModifiers())) {
            throw new ReflectiveOperationException("应用锁认证页面或控制器继承结构不符");
        }
        Class<?> coordinator = Class.forName("com.miui.auth.j", false, loader);
        Constructor<?> constructor = face.getDeclaredConstructor(Activity.class, int.class,
                String.class, String.class, String.class, coordinator);
        if (constructor.isSynthetic()) throw new NoSuchMethodException("应用锁控制器构造函数为合成成员");
        constructor.setAccessible(true);

        Map<AppLockTarget.MethodRole, Method> methods = new EnumMap<>(AppLockTarget.MethodRole.class);
        methods.put(CREATE, method(base, "onCreate", void.class, false, Bundle.class));
        methods.put(RESUME, method(base, "onResume", void.class, false));
        methods.put(FOCUS, method(base, "onWindowFocusChanged", void.class, false, boolean.class));
        methods.put(PAUSE, method(base, "onPause", void.class, false));
        methods.put(STOP, method(base, "onStop", void.class, false));
        methods.put(DESTROY, method(base, "onDestroy", void.class, false));
        methods.put(NEW_REQUEST, method(base, "onNewIntent", void.class, false, Intent.class));
        methods.put(CANCEL, method(base, implementation.cancelMethodName, void.class, false));
        method(base, implementation.releaseMethodName, void.class, false, byte[].class);
        for (Map.Entry<AppLockTarget.MethodRole, String> entry : implementation.controllerMethods.entrySet()) {
            AppLockTarget.MethodRole role = entry.getKey();
            Class<?> result = role == LOCAL_FACE || role == SCREEN_BLOCKED ? boolean.class : void.class;
            Class<?>[] parameters = role == CREDENTIAL ? new Class<?>[]{String.class} : new Class<?>[0];
            methods.put(role, method(face, entry.getValue(), result, false, parameters));
        }
        Class<?> publisher = Class.forName(implementation.notificationPublisherClassName, false, loader);
        methods.put(PUBLISH_NOTIFICATION, method(publisher, "a", void.class, true, Context.class, String.class));
        Class<?> checks = Class.forName("com.miui.auth.PasswordCheckUtil", false, loader);
        methods.put(FACE_FAILURES, method(checks, "l", int.class, true, Context.class));

        Map<AppLockTarget.FieldRole, Field> fields = new EnumMap<>(AppLockTarget.FieldRole.class);
        fields.put(ACTIVITY, field(face, "h", Activity.class, true));
        fields.put(FACE_VIEW, field(face, "n", View.class, true));
        fields.put(HANDLER, field(face, implementation.handlerFieldName, Handler.class, false));
        fields.put(FACE_SCANNING, field(face, "f", boolean.class, false));
        fields.put(FACE_ENABLED, field(face, "g", boolean.class, false));
        fields.put(FACE_CANCELLED, field(face, "q", boolean.class, false));
        fields.put(FACE_RESTRICTED, field(face, implementation.faceRestrictedFieldName, boolean.class, false));
        fields.put(AUTHENTICATION_ACCEPTED, field(face, "E", boolean.class, false));

        Map<AppLockScene, AppLockTarget.SceneTarget> scenes = new EnumMap<>(AppLockScene.class);
        Map<AppLockScene, String> unsupported = new EnumMap<>(AppLockScene.class);
        for (AppLockScene scene : AppLockScene.values()) {
            try {
                Class<?> page = Class.forName(scene.activityClass, false, loader);
                if (!base.isAssignableFrom(page)) {
                    throw new ReflectiveOperationException("页面认证父类不符：" + scene.activityClass);
                }
                Method release = method(page, implementation.releaseMethodName, void.class, false, byte[].class);
                Method cancel = scene == AppLockScene.LOCKED_APP
                        ? method(page, implementation.cancelMethodName, void.class, false) : null;
                scenes.put(scene, new AppLockTarget.SceneTarget(release, cancel));
            } catch (ReflectiveOperationException | LinkageError | SecurityException error) {
                unsupported.put(scene, error.toString());
            }
        }
        if (scenes.isEmpty()) throw new ReflectiveOperationException("应用锁没有可接管的页面：" + unsupported);
        return new AppLockTarget(implementation, face, constructor, methods, fields, scenes, unsupported);
    }

    private static Method method(Class<?> owner, String name, Class<?> result, boolean isStatic,
            Class<?>... parameters) throws ReflectiveOperationException {
        Method method = AppLockReflection.method(owner, name, parameters);
        if (method.getReturnType() != result || Modifier.isStatic(method.getModifiers()) != isStatic
                || method.isSynthetic() || Modifier.isAbstract(method.getModifiers())) {
            throw new NoSuchMethodException(owner.getName() + "#" + name + " 返回类型或调用方式不符");
        }
        return method;
    }

    private static Field field(Class<?> owner, String name, Class<?> expected, boolean allowSubtype)
            throws ReflectiveOperationException {
        Field field = AppLockReflection.field(owner, name);
        boolean typeMatches = allowSubtype ? expected.isAssignableFrom(field.getType()) : expected == field.getType();
        if (!typeMatches || Modifier.isStatic(field.getModifiers())) {
            throw new NoSuchFieldException(owner.getName() + "#" + name + " 类型或访问方式不符");
        }
        return field;
    }
}

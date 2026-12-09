package com.leon.superisland.pinswipe;

import android.content.res.Configuration;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

/** 核对普通 PIN 键盘的输入及中断入口，不读取密码内容。 */
final class PinSwipeTargets {
    final Class<?> page, key;
    final Method touch, inputEnabled, entryEnabled, reset, configuration, manualMode;
    final Method appear, back, disappear, isManualMode;
    final Field digit, password, appearing, smallLayout, splitLayout;

    PinSwipeTargets(ClassLoader loader) throws ReflectiveOperationException {
        page = Class.forName("com.android.keyguard.KeyguardPINView", false, loader);
        key = Class.forName("com.android.keyguard.NumPadKey", false, loader);
        Class<?> base = Class.forName("com.android.keyguard.KeyguardPinBasedInputView", false, loader);
        if (!ViewGroup.class.isAssignableFrom(page) || !ViewGroup.class.isAssignableFrom(key)
                || !base.isAssignableFrom(page)) {
            throw new NoSuchMethodException("普通 PIN 页面类型不匹配");
        }
        touch = method(key, "onTouchEvent", boolean.class, MotionEvent.class);
        inputEnabled = method(page, "setPasswordEntryInputEnabled", void.class, boolean.class);
        entryEnabled = method(base, "setPasswordEntryEnabled", void.class, boolean.class);
        reset = method(page, "resetPasswordText", void.class, boolean.class, boolean.class);
        configuration = method(page, "onConfigurationChanged", void.class, Configuration.class);
        manualMode = method(page, "setPasswordManualVerify", void.class, boolean.class);
        isManualMode = method(page, "isPasswordManualVerify", boolean.class);
        appear = method(page, "startAppearAnimation", void.class);
        back = method(page, "startBackAnimation", void.class, Runnable.class);
        disappear = method(page, "startDisappearAnimation", void.class, Runnable.class);
        digit = field(key, "mDigit", int.class);
        password = base.getDeclaredField("mPasswordEntry");
        if (Modifier.isStatic(password.getModifiers()) || !View.class.isAssignableFrom(password.getType())) {
            throw new NoSuchFieldException("PIN 输入控件类型不匹配");
        }
        password.setAccessible(true);
        appearing = field(page, "mAppearAnimating", boolean.class);
        smallLayout = field(page, "mIsSmallLockScreenLandscapeEnabled", boolean.class);
        splitLayout = field(page, "mAlreadyUsingSplitBouncer", boolean.class);
    }

    private static Method method(Class<?> owner, String name, Class<?> result, Class<?>... arguments)
            throws NoSuchMethodException {
        // 此系统包含参数相同、返回值不同的桥接方法，必须同时核对返回类型。
        for (Method method : owner.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getReturnType() == result
                    && Arrays.equals(method.getParameterTypes(), arguments)
                    && !Modifier.isStatic(method.getModifiers())) {
                method.setAccessible(true);
                return method;
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name);
    }

    private static Field field(Class<?> owner, String name, Class<?> type) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        if (field.getType() != type || Modifier.isStatic(field.getModifiers())) {
            throw new NoSuchFieldException(owner.getName() + "." + name);
        }
        field.setAccessible(true);
        return field;
    }
}

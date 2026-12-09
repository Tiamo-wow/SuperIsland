package com.leon.superisland.pinlayout;

import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

/**
 * 核对普通锁屏 PIN 页的布局入口，不读写密码内容。
 *
 * <p>必需成员缺失时整体跳过；波纹半径只作为可选增强，缺任何一项即关闭该项。</p>
 */
final class PinLayoutTargets {
    final Class<?> page, key;
    final Method updateLayoutParams, updateRowLayoutParams, updatePositionForFod;
    final Method startAppearAnimation, configuration;
    final Field container, row0, smallLandscape, splitBouncer, digit;

    /** 可选：指纹底部留白，用于纵向位置而不压缩行高。 */
    final Field bottomSpace;

    /** 可选：提示文字（主/副）与头部容器；缺失时只跳过提示跟随。 */
    final Field promptTitle, promptMessage, headerView, faceView;

    /** 可选：原生数字键按压波纹半径。 */
    final boolean ripple;
    final Method rippleAdd, rippleClear, keyLayout;
    final Field pressedFrom, pressedTo, released, outerRadius, innerRadius, rippleAlpha;

    /** 可选：页面每次布局都会走的入口，用接收热点更新。 */
    final Method pageLayout;

    /** 可选：控制器生命周期入口，在密码页复用时不经过 inflate 也能重算。 */
    final Method controllerResetState, controllerViewAttached, controllerResume;
    final Field controllerView;

    PinLayoutTargets(ClassLoader loader) throws ReflectiveOperationException {
        page = Class.forName("com.android.keyguard.KeyguardPINView", false, loader);
        key = Class.forName("com.android.keyguard.NumPadKey", false, loader);
        if (!ViewGroup.class.isAssignableFrom(page) || !ViewGroup.class.isAssignableFrom(key)) {
            throw new NoSuchMethodException("PIN 页面或数字键类型不匹配");
        }
        method(page, "onFinishInflate", void.class);
        updateLayoutParams = method(page, "updateLayoutParams", void.class);
        updateRowLayoutParams = method(page, "updateRowLayoutParams", void.class, int.class, int.class, int.class);
        updatePositionForFod = method(page, "updatePositionForFod", void.class);
        startAppearAnimation = method(page, "startAppearAnimation", void.class);
        configuration = method(page, "onConfigurationChanged", void.class, Configuration.class);
        container = field(page, "mContainerConstraintLayout", ViewGroup.class);
        row0 = field(page, "mRow0Container", View.class);
        smallLandscape = field(page, "mIsSmallLockScreenLandscapeEnabled", boolean.class);
        splitBouncer = field(page, "mAlreadyUsingSplitBouncer", boolean.class);
        digit = field(key, "mDigit", int.class);
        Field space = null;
        try {
            space = page.getDeclaredField("mBottomSpaceForFod");
            if (Modifier.isStatic(space.getModifiers()) || !View.class.isAssignableFrom(space.getType())) {
                space = null;
            } else {
                space.setAccessible(true);
            }
        } catch (Throwable ignored) {
            // 非屏下指纹机型没有这块留白，纵向位置改用容器底部间距。
        }
        bottomSpace = space;

        // 这些成员声明在 KeyguardInputView 上，沿父类链查找，缺失时只关闭提示跟随。
        promptTitle = optionalField(page, "mBouncerMessageAreaTitle", View.class);
        promptMessage = optionalField(page, "mBouncerMessageArea", View.class);
        headerView = optionalField(page, "mFlHeaderView", View.class);
        faceView = optionalField(page, "mFaceUnlockView", View.class);

        Ripple probe = Ripple.inspect(loader);
        ripple = probe != null;
        rippleAdd = probe == null ? null : probe.add;
        rippleClear = probe == null ? null : probe.clear;
        keyLayout = probe == null ? null : probe.onLayout;
        pressedFrom = probe == null ? null : probe.pressedFrom;
        pressedTo = probe == null ? null : probe.pressedTo;
        released = probe == null ? null : probe.released;
        outerRadius = probe == null ? null : probe.outerRadius;
        innerRadius = probe == null ? null : probe.innerRadius;
        rippleAlpha = probe == null ? null : probe.alpha;

        pageLayout = optionalMethod(page, "onLayout", void.class,
                boolean.class, int.class, int.class, int.class, int.class);
        Class<?> controller = optionalClass(loader, "com.android.keyguard.KeyguardPinViewController");
        controllerResetState = optionalMethod(controller, "resetState", void.class);
        controllerViewAttached = optionalMethod(controller, "onViewAttached", void.class);
        controllerResume = optionalMethod(controller, "onResume", void.class, int.class);
        controllerView = optionalField(controller, "mView", View.class);
    }

    private static Method method(Class<?> owner, String name, Class<?> result, Class<?>... args)
            throws NoSuchMethodException {
        // 该 ROM 存在同参数不同返回值的桥接方法，必须同时核对返回类型。
        for (Method method : owner.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getReturnType() == result
                    && Arrays.equals(method.getParameterTypes(), args)
                    && !Modifier.isStatic(method.getModifiers())) {
                method.setAccessible(true);
                return method;
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name);
    }

    private static Field field(Class<?> owner, String name, Class<?> type) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        if (Modifier.isStatic(field.getModifiers()) || !type.isAssignableFrom(field.getType())) {
            throw new NoSuchFieldException(owner.getName() + "." + name);
        }
        field.setAccessible(true);
        return field;
    }

    private static Field staticField(Class<?> owner, String name, Class<?> type) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        if (!Modifier.isStatic(field.getModifiers()) || !type.isAssignableFrom(field.getType())) {
            throw new NoSuchFieldException(owner.getName() + "." + name);
        }
        field.setAccessible(true);
        return field;
    }

    /**
     * 沿父类链查找可选成员，找不到或类型不符时返回 {@code null}。
     *
     * <p>提示文字与头部容器声明在 {@code KeyguardInputView}，不在 {@code KeyguardPINView} 上，
     * 因此不能用只查本类的 {@link #field}。</p>
     */
    private static Field optionalField(Class<?> owner, String name, Class<?> type) {
        for (Class<?> current = owner; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                if (Modifier.isStatic(field.getModifiers()) || !type.isAssignableFrom(field.getType())) {
                    return null;
                }
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // 继续沿父类查找。
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    /** 可选类名；ROM 缺少对应实现时返回 {@code null}，不阻断基础布局。 */
    private static Class<?> optionalClass(ClassLoader loader, String name) {
        try {
            return Class.forName(name, false, loader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 沿父类链查找可选方法；找不到或签名不符时返回 {@code null}。 */
    private static Method optionalMethod(Class<?> owner, String name, Class<?> result, Class<?>... args) {
        if (owner == null) return null;
        for (Class<?> current = owner; current != null; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (!method.getName().equals(name) || method.getReturnType() != result
                        || Modifier.isStatic(method.getModifiers())
                        || !Arrays.equals(method.getParameterTypes(), args)) {
                    continue;
                }
                try {
                    method.setAccessible(true);
                    return method;
                } catch (Throwable ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    /** 原生数字键波纹的三组动画状态；任一缺失即整体放弃该项。 */
    private static final class Ripple {
        final Method add, clear, onLayout;
        final Field pressedFrom, pressedTo, released, outerRadius, innerRadius, alpha;

        private Ripple(Method add, Method clear, Method onLayout, Field pressedFrom, Field pressedTo,
                       Field released, Field outerRadius, Field innerRadius, Field alpha) {
            this.add = add;
            this.clear = clear;
            this.onLayout = onLayout;
            this.pressedFrom = pressedFrom;
            this.pressedTo = pressedTo;
            this.released = released;
            this.outerRadius = outerRadius;
            this.innerRadius = innerRadius;
            this.alpha = alpha;
        }

        static Ripple inspect(ClassLoader loader) {
            try {
                Class<?> key = Class.forName("com.android.keyguard.NumPadKey", false, loader);
                Class<?> property = Class.forName("miuix.animation.property.FloatProperty", false, loader);
                Class<?> state = Class.forName("miuix.animation.controller.AnimState", false, loader);
                Method add = state.getDeclaredMethod("add", property, float.class, long[].class);
                if (Modifier.isStatic(add.getModifiers()) || add.getReturnType() != state) return null;
                add.setAccessible(true);
                Method clear = state.getDeclaredMethod("clear");
                if (Modifier.isStatic(clear.getModifiers())) return null;
                clear.setAccessible(true);
                Method onLayout = key.getDeclaredMethod("onLayout",
                        boolean.class, int.class, int.class, int.class, int.class);
                if (Modifier.isStatic(onLayout.getModifiers())) return null;
                onLayout.setAccessible(true);
                Field from = key.getDeclaredField("mPressedFrom");
                Field to = key.getDeclaredField("mPressedTo");
                Field released = key.getDeclaredField("mReleased");
                for (Field field : new Field[]{from, to, released}) {
                    if (Modifier.isStatic(field.getModifiers()) || !state.isAssignableFrom(field.getType())) {
                        return null;
                    }
                    field.setAccessible(true);
                }
                return new Ripple(add, clear, onLayout, from, to, released,
                        staticField(key, "OUTER_RADIUS", property),
                        staticField(key, "INNER_RADIUS", property),
                        staticField(key, "ALPHA", property));
            } catch (Throwable ignored) {
                return null;
            }
        }
    }
}

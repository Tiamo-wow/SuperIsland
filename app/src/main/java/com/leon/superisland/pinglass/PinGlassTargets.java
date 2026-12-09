package com.leon.superisland.pinglass;

import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;

/** 核对目标系统完整成员签名，不修改系统对象。 */
final class PinGlassTargets {
    final Class<?> page, key;
    final Method layout, touch, update, complete, cancel, appear;
    final Field digit, digitText, letters, row, listenerPage, listenerId, appearCanceled;
    final Field alpha, inner, outer, drawableInner, drawableOuter;
    final Class<?> ripple;
    final PinGlassMaterial material;

    PinGlassTargets(ClassLoader loader) throws ReflectiveOperationException {
        page = Class.forName("com.android.keyguard.KeyguardPINView", false, loader);
        key = Class.forName("com.android.keyguard.NumPadKey", false, loader);
        ripple = Class.forName("com.android.keyguard.widget.NumPadRippleDrawable", false, loader);
        Class<?> listener = Class.forName("com.android.keyguard.KeyguardPINView$appearAnimConfig$1", false, loader);
        if (!View.class.isAssignableFrom(page) || !android.view.ViewGroup.class.isAssignableFrom(key)) {
            throw new NoSuchMethodException("PIN 页面或按键类型不匹配");
        }
        layout = method(key, "onLayout", void.class, boolean.class, int.class, int.class, int.class, int.class);
        touch = method(key, "onTouchEvent", boolean.class, MotionEvent.class);
        method(key, "drawableStateChanged", void.class);
        method(page, "onFinishInflate", void.class);
        appear = method(page, "startAppearAnimation", void.class);
        update = method(listener, "onUpdate", void.class, Object.class, Collection.class);
        complete = method(listener, "onComplete", void.class, Object.class);
        cancel = method(listener, "onCancel", void.class, Object.class);
        digit = field(key, "mDigit", int.class);
        digitText = field(key, "mDigitText", TextView.class);
        letters = field(key, "mKlondikeText", TextView.class);
        row = field(page, "mRow0Container", View.class);
        field(page, "mNumViews", View[][].class);
        listenerPage = field(listener, "this$0", page);
        listenerId = field(listener, "$r8$classId", int.class);
        appearCanceled = field(page, "appearAnimCanceled", boolean.class);
        alpha = field(key, "mBgDrawableAlpha", float.class);
        inner = field(key, "mBgDrawableInnerRadius", float.class);
        outer = field(key, "mBgDrawableOuterRadius", float.class);
        drawableInner = field(ripple, "mInnerRadius", float.class);
        drawableOuter = field(ripple, "mOuterRadius", float.class);
        material = new PinGlassMaterial(loader);
    }

    private static Method method(Class<?> owner, String name, Class<?> result, Class<?>... args)
            throws ReflectiveOperationException {
        Method method = owner.getDeclaredMethod(name, args);
        if (method.getReturnType() != result || Modifier.isStatic(method.getModifiers())) {
            throw new NoSuchMethodException(owner.getName() + "." + name);
        }
        method.setAccessible(true);
        return method;
    }

    private static Field field(Class<?> owner, String name, Class<?> type)
            throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        if (field.getType() != type || Modifier.isStatic(field.getModifiers())) {
            throw new NoSuchFieldException(owner.getName() + "." + name);
        }
        field.setAccessible(true);
        return field;
    }
}

package com.leon.superisland.pinglass;

import android.view.View;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** 对单个显示层配置系统玻璃材质。 */
final class PinGlassMaterial {
    private static final float[] BLOOM = {3f, 180f, 1f, 1f, 1f, .05f, 8f, .5f, .5f,
            -.5f, 1f, 1f, 1f, .6f, .5f, .95f, -.5f, 1f, 1f, 1f, .35f};
    private static final float[] RECIPE = {.67f, .16f, .09f, 0f, .14f, 1.4f, -.02f,
            .3f, .6f, 1f, .03f, 1f, 1f, 1f, .1f, .2f, .3f, 1f, 1f, 72f, 3.8f,
            80f, 800f, 1.2f, 1f, -.4f, .6f, -.8f, 1.4f, .7f, .8f, 1.15f, 4f, 2f,
            0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f};
    private final Method clear, pass, passGetter, viewMode, backgroundMode, radius, blend;
    private final Method glassRadius, materialType, glass, bloom;

    PinGlassMaterial(ClassLoader loader) throws ReflectiveOperationException {
        clear = viewMethod("clearMiBackgroundBlendColor");
        pass = viewMethod("setPassWindowBlurEnabled", boolean.class);
        if (pass.getReturnType() != boolean.class) throw new NoSuchMethodException("setPassWindowBlurEnabled 返回类型不匹配");
        passGetter = View.class.getDeclaredMethod("getPassWindowBlurEnabled");
        if (Modifier.isStatic(passGetter.getModifiers()) || passGetter.getReturnType() != boolean.class) {
            throw new NoSuchMethodException("getPassWindowBlurEnabled 返回类型不匹配");
        }
        passGetter.setAccessible(true);
        viewMode = viewMethod("setMiViewBlurMode", int.class);
        backgroundMode = viewMethod("setMiBackgroundBlurMode", int.class);
        radius = viewMethod("setMiBackgroundBlurRadius", int.class);
        blend = viewMethod("addMiBackgroundBlendColor", int.class, int.class);
        glassRadius = viewMethod("setMiGlassBlurRadius", int.class, int.class);
        materialType = viewMethod("setMiViewMaterialType", int.class);
        glass = viewMethod("setMiGlass", float[].class);
        Class<?> bloomClass = Class.forName("miuix.core.util.HyperBloomStrokeUtils", false, loader);
        bloom = bloomClass.getDeclaredMethod("setBloomStroke", View.class, float[].class);
        if (bloom.getReturnType() != boolean.class || !Modifier.isStatic(bloom.getModifiers())) {
            throw new NoSuchMethodException("setBloomStroke 返回类型或修饰符不匹配");
        }
        bloom.setAccessible(true);
    }

    private static Method viewMethod(String name, Class<?>... parameters)
            throws ReflectiveOperationException {
        Method method = View.class.getDeclaredMethod(name, parameters);
        Class<?> expected = name.equals("setPassWindowBlurEnabled") ? boolean.class : void.class;
        if (Modifier.isStatic(method.getModifiers()) || method.getReturnType() != expected) throw new NoSuchMethodException(name);
        method.setAccessible(true);
        return method;
    }

    void apply(View view) throws ReflectiveOperationException {
        clear.invoke(view);
        // 返回 false 也可能表示状态已经开启，不能将其当成能力失败。
        pass.invoke(view, true);
        if (!Boolean.TRUE.equals(passGetter.invoke(view))) throw new IllegalStateException("窗口模糊未开启");
        viewMode.invoke(view, 1);
        backgroundMode.invoke(view, 1);
        radius.invoke(view, 15);
        blend.invoke(view, 0x23ffffff, 101);
        if (!Boolean.TRUE.equals(bloom.invoke(null, view, BLOOM.clone()))) {
            throw new IllegalStateException("玻璃边缘反光不可用");
        }
        glassRadius.invoke(view, 15, 30);
        materialType.invoke(view, 1);
        glass.invoke(view, (Object) RECIPE.clone());
    }
}

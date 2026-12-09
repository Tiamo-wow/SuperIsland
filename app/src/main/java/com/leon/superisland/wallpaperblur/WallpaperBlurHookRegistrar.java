package com.leon.superisland.wallpaperblur;

import android.util.Log;
import android.view.View;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import io.github.libxposed.api.XposedModule;

/** 为当前 SystemUI 可识别的锁屏壁纸模糊入口分别注册挂接。 */
public final class WallpaperBlurHookRegistrar {
    private WallpaperBlurHookRegistrar() { }

    /** 仅在主 SystemUI 进程启动且模块与壁纸模糊开关均启用时调用。 */
    public static void register(XposedModule module, ClassLoader loader) {
        if (module == null || loader == null) return;
        registerFlow(module, loader);
        registerSync(module, loader);
        registerWallpaperManager(module, loader);
    }

    private static void registerFlow(XposedModule module, ClassLoader loader) {
        try {
            Class<?> owner = Class.forName("com.android.keyguard.blur.MiuiKeyguardBlurInteractor$wallpaperBlurRatio$2$1", false, loader);
            Method method = method(owner, "invokeSuspend", Object.class, false, Object.class);
            module.hook(method).setId("wallpaperblur.flow").intercept(chain ->
                    WallpaperBlurPolicy.suppressFloatResult(chain::proceed));
            log(module, "WALLPAPER_BLUR 壁纸比率流已挂接", null);
        } catch (Throwable error) { log(module, "WALLPAPER_BLUR 壁纸比率流不可用，保留原行为", error); }
    }

    private static void registerSync(XposedModule module, ClassLoader loader) {
        try {
            Class<?> owner = Class.forName("com.android.keyguard.panel.KeyguardPanelViewController", false, loader);
            Method method = method(owner, "setWallpaperSyncBlur", void.class, true, float.class, View.class);
            module.hook(method).setId("wallpaperblur.sync").intercept(chain ->
                    WallpaperBlurPolicy.suppressFirstFloat(chain.getArgs().toArray(), 2,
                            args -> args == null ? chain.proceed() : chain.proceed(args)));
            log(module, "WALLPAPER_BLUR 壁纸同步模糊已挂接", null);
        } catch (Throwable error) { log(module, "WALLPAPER_BLUR 壁纸同步模糊不可用，保留原行为", error); }
    }

    private static void registerWallpaperManager(XposedModule module, ClassLoader loader) {
        try {
            Class<?> owner = Class.forName("com.android.keyguard.wallpaper.MiuiKeyguardWallPaperManager", false, loader);
            Method method = method(owner, "updateKeyguardWallpaperRatio", void.class, false, float.class);
            module.hook(method).setId("wallpaperblur.manager").intercept(chain ->
                    WallpaperBlurPolicy.suppressFirstFloat(chain.getArgs().toArray(), 1,
                            args -> args == null ? chain.proceed() : chain.proceed(args)));
            log(module, "WALLPAPER_BLUR 锁屏壁纸管理器已挂接", null);
        } catch (Throwable error) { log(module, "WALLPAPER_BLUR 锁屏壁纸管理器不可用，保留原行为", error); }
    }

    private static Method method(Class<?> owner, String name, Class<?> result, boolean isStatic,
            Class<?>... parameters) throws ReflectiveOperationException {
        Method method = owner.getDeclaredMethod(name, parameters);
        if (method.getReturnType() != result || Modifier.isStatic(method.getModifiers()) != isStatic) {
            throw new NoSuchMethodException(owner.getName() + "." + name + " 签名不匹配");
        }
        method.setAccessible(true);
        return method;
    }

    private static void log(XposedModule module, String message, Throwable error) {
        if (error == null) com.leon.superisland.module.RuntimeSettings.persistInfo("SuperIsland", message);
        else com.leon.superisland.module.RuntimeSettings.persistError("SuperIsland", message, error);
    }
}

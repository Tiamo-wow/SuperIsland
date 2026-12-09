package com.leon.superisland.module;

import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;

import com.leon.superisland.BuildConfig;
import com.leon.superisland.compatibility.RuntimeCompatibilityChecker;
import com.leon.superisland.pinglass.PinGlassHookRegistrar;
import com.leon.superisland.pinlayout.PinLayoutHookRegistrar;
import com.leon.superisland.pinswipe.PinSwipeHookRegistrar;
import com.leon.superisland.settings.SettingsStore;
import com.leon.superisland.wallpaperblur.WallpaperBlurHookRegistrar;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/** 现代 LSPosed 入口，只检查目标进程结构，不检查目标 APK 签名或固定哈希。 */
public final class SuperIslandModule extends XposedModule {
    private static final String TAG = "SuperIsland";

    @Override
    public void onPackageReady(@NonNull XposedModuleInterface.PackageReadyParam param) {
        String packageName = param.getPackageName();
        if ("com.miui.securitycenter".equals(packageName)) {
            if (android.os.Build.VERSION.SDK_INT >= 34
                    && "com.miui.securitycenter".equals(android.app.Application.getProcessName())) {
                RuntimeSettings.bind(this);
                com.leon.superisland.applock.AppLockHookRegistrar.register(this, param.getClassLoader());
            }
            return;
        }
        if ("com.android.systemui".equals(packageName)
                || "miui.systemui.plugin".equals(packageName)) {
            RuntimeSettings.bind(this);
            RuntimeSettings.persistInfo(TAG, "超级岛模块 v" + BuildConfig.VERSION_NAME + "，目标进程已加载：" + packageName);
            boolean enabled = isModuleEnabled();
            boolean systemUi = "com.android.systemui".equals(packageName);
            if (enabled && systemUi
                    && "com.android.systemui".equals(android.app.Application.getProcessName())) {
                registerLockscreenAppearance(param.getClassLoader());
            }
            if (!systemUi && !"miui.systemui.plugin".equals(
                    android.app.Application.getProcessName())) {
                // 插件被加载进 SystemUI 进程时，这里拿到的是宿主 ClassLoader，
                // 真实结构检查与挂接由 PluginInstance 路径完成，避免误报不兼容。
                RuntimeSettings.persistInfo(TAG, "插件在 SystemUI 进程内加载，结构检查交给插件实例");
                return;
            }
            registerIfCompatible(packageName, param.getClassLoader(), enabled);
        }
    }

    /** 独立进程的包就绪检查；同进程插件不走这里，见 onPackageReady 的分支。 */
    private void registerIfCompatible(String packageName, ClassLoader loader, boolean enabled) {
        RuntimeCompatibilityChecker.Result result = RuntimeCompatibilityChecker.inspect(
                packageName,
                loader);
        if (result.isReady()) {
            RuntimeSettings.persistInfo(TAG, "目标结构检查结果：" + result.message());
        } else {
            RuntimeSettings.persistError(TAG, "目标结构检查结果：" + result.message(), null);
        }
        if (result.isReady() && enabled) {
            HookRegistrar.register(this, packageName, loader);
        } else if (result.isReady()) {
            RuntimeSettings.persistInfo(TAG, "模块开关未开启，本次不注册业务挂接");
        } else {
            RuntimeSettings.persistError(TAG, "目标结构不足，已跳过业务挂接", null);
        }
    }

    /** 键盘和壁纸分别检查与注册，避免单项失败影响其他挂接。 */
    private void registerLockscreenAppearance(ClassLoader loader) {
        RuntimeSettings.bind(this);
        // 布局挂接不按开关采样：设置页开关后下一次锁屏直接生效，无需重启 SystemUI。
        try {
            PinLayoutHookRegistrar.register(this, loader);
        } catch (Throwable error) {
            RuntimeSettings.persistError(TAG, "数字密码布局挂接失败，保留系统原始布局", error);
        }
        if (RuntimeSettings.pinGlassEnabled()) {
            try {
                PinGlassHookRegistrar.register(this, loader);
            } catch (Throwable error) {
                RuntimeSettings.persistError(TAG, "锁屏键盘挂接失败，保留系统原始键盘", error);
            }
        }
        if (RuntimeSettings.pinSwipeEnabled()) {
            try {
                PinSwipeHookRegistrar.register(this, loader);
            } catch (Throwable error) {
                RuntimeSettings.persistError(TAG, "锁屏滑动输入挂接失败，保留系统原始输入", error);
            }
        }
        if (RuntimeSettings.wallpaperBlurDisabled()) {
            try {
                WallpaperBlurHookRegistrar.register(this, loader);
            } catch (Throwable error) {
                RuntimeSettings.persistError(TAG, "锁屏壁纸模糊挂接失败，保留系统原始效果", error);
            }
        }
    }

    private boolean isModuleEnabled() {
        try {
            SharedPreferences preferences = getRemotePreferences(SettingsStore.FILE_NAME);
            return preferences != null && preferences.getBoolean(SettingsStore.KEY_ENABLED, false);
        } catch (Throwable error) {
            RuntimeSettings.persistError(TAG, "读取模块开关失败，本次不注册业务挂接", error);
            return false;
        }
    }
}

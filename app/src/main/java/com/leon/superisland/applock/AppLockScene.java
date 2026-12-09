package com.leon.superisland.applock;

/** 限定共用应用锁样式的三个认证页面，其他系统认证入口单独处理。 */
enum AppLockScene {
    LOCKED_APP("com.miui.applicationlock.AppLockActivity"),
    APP_LOCK_SETTINGS("com.miui.auth.BiometricAppLockSettingMainActivity"),
    HIDDEN_APPS("com.miui.auth.BiometricPrivacyAppsAnimActivity");

    final String activityClass;

    AppLockScene(String name) { activityClass = name; }

    static AppLockScene resolve(String name) {
        for (AppLockScene scene : values()) {
            if (scene.activityClass.equals(name)) return scene;
        }
        return null;
    }
}

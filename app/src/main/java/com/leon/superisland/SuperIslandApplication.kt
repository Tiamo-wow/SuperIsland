package com.leon.superisland

import android.app.Application
import com.leon.superisland.settings.RemoteSettingsBridge
import com.leon.superisland.settings.SettingsStore
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

/** 注册现代 LSPosed 服务，让目标进程可以读取模块的远程设置。 */
class SuperIslandApplication : Application(), XposedServiceHelper.OnServiceListener {
    private val settingsStore by lazy { SettingsStore(applicationContext) }

    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }

    override fun onServiceBind(service: XposedService) {
        RemoteSettingsBridge.bind(service)
        settingsStore.syncRemote()
    }

    override fun onServiceDied(service: XposedService) {
        RemoteSettingsBridge.unbind(service)
    }
}

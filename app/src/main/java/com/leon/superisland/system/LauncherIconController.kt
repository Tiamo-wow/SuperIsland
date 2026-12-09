package com.leon.superisland.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** 控制独立桌面启动入口，隐藏图标时不影响模块进程挂接。 */
object LauncherIconController {
    private const val ALIAS_NAME = "com.leon.superisland.LauncherAlias"

    fun setHidden(context: Context, hidden: Boolean): Boolean = runCatching {
        val component = ComponentName(context.packageName, ALIAS_NAME)
        context.packageManager.setComponentEnabledSetting(
            component,
            if (hidden) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            else PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        true
    }.getOrDefault(false)
}

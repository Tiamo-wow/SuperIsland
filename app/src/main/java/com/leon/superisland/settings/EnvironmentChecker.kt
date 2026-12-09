package com.leon.superisland.settings

import android.content.Context
import android.content.pm.PackageInfo
import android.os.Build

/** 在普通应用权限下读取 HyperOS、SystemUI 和系统界面组件信息。 */
class EnvironmentChecker(private val context: Context) {
    fun check(): EnvironmentSnapshot {
        val systemUi = packageInfo(SYSTEM_UI_PACKAGE)
        val systemInterface = packageInfo(SYSTEM_INTERFACE_PACKAGE)
        val securityCenter = packageInfo("com.miui.securitycenter")
        val hyperOsVersion = readHyperOsVersion()

        val checks = listOf(
            EnvironmentCheckItem(
                title = "应用锁安全中心",
                value = securityCenter?.versionName ?: "未找到，应用锁能力待确认",
                passed = securityCenter != null,
                warning = true,
            ),
            EnvironmentCheckItem(
                title = "系统版本",
                value = hyperOsVersion,
                passed = HyperOsVersion.major(hyperOsVersion) == 4,
                warning = HyperOsVersion.major(hyperOsVersion) < 0,
            ),
            EnvironmentCheckItem(
                title = "SystemUI",
                value = systemUi?.versionName ?: "未找到",
                passed = systemUi != null,
            ),
            EnvironmentCheckItem(
                title = "系统界面组件",
                value = systemInterface?.versionName ?: "未找到",
                passed = systemInterface != null,
            ),
            EnvironmentCheckItem(
                title = "系统版本要求",
                value = "Android ${Build.VERSION.SDK_INT}",
                passed = Build.VERSION.SDK_INT >= 34,
            ),
        )

        return EnvironmentSnapshot(
            hyperOsVersion = hyperOsVersion,
            systemUiVersion = systemUi?.versionName ?: "未找到",
            systemUiProcess = systemUi?.applicationInfo?.processName ?: SYSTEM_UI_PACKAGE,
            systemInterfaceVersion = systemInterface?.versionName ?: "未找到",
            systemInterfaceProcess = systemInterface?.applicationInfo?.processName ?: SYSTEM_INTERFACE_PACKAGE,
            checks = checks,
            appLockAvailable = securityCenter != null,
        )
    }

    private fun packageInfo(packageName: String): PackageInfo? = runCatching {
        context.packageManager.getPackageInfo(packageName, 0)
    }.getOrNull()

    private fun readHyperOsVersion(): String {
        val propertyValue = sequenceOf("ro.mi.os.version.name", "ro.miui.ui.version.name")
            .map(::readSystemProperty)
            .firstOrNull { it.isNotBlank() }
        return propertyValue?.takeIf { it.isNotBlank() }
            ?: Build.DISPLAY.takeIf { it.isNotBlank() }
            ?: UNKNOWN
    }

    private fun readSystemProperty(name: String): String = runCatching {
        val type = Class.forName("android.os.SystemProperties")
        type.getMethod("get", String::class.java).invoke(null, name) as? String ?: ""
    }.getOrDefault("")

    private companion object {
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        const val SYSTEM_INTERFACE_PACKAGE = "miui.systemui.plugin"
        const val UNKNOWN = "未读取到"
    }
}

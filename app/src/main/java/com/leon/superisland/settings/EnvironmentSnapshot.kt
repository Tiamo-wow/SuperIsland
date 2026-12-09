package com.leon.superisland.settings

/** 单项环境检测结果。 */
data class EnvironmentCheckItem(
    val title: String,
    val value: String,
    val passed: Boolean,
    val warning: Boolean = false,
)

/** 供配置可用状态和诊断使用的系统信息。 */
data class EnvironmentSnapshot(
    val hyperOsVersion: String,
    val systemUiVersion: String,
    val systemUiProcess: String,
    val systemInterfaceVersion: String,
    val systemInterfaceProcess: String,
    val checks: List<EnvironmentCheckItem>,
    val appLockAvailable: Boolean = true,
) {
    val hyperOsMajor: Int get() = HyperOsVersion.major(hyperOsVersion)

    val ready: Boolean
        get() = checks.none { !it.passed && !it.warning }
}

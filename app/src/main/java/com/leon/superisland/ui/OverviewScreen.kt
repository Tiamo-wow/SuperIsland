package com.leon.superisland.ui

import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*
import androidx.compose.runtime.Composable
import com.leon.superisland.ui.components.SettingsSectionTitle
import com.leon.superisland.ui.components.SettingsDivider
import com.leon.superisland.settings.ModuleAvailability
import com.leon.superisland.ui.components.PreferenceGroup
import com.leon.superisland.ui.components.SettingsLink
import com.leon.superisland.ui.components.SettingsNote
import com.leon.superisland.ui.components.SettingsPage
import com.leon.superisland.ui.navigation.AppDestination
import com.leon.superisland.ui.components.SettingsSwitch

/** 概览只呈现异常、总开关与功能入口。 */
@Composable
fun OverviewScreen(state: SettingsUiState, availability: ModuleAvailability,
                   onNavigate: (AppDestination) -> Unit, onCheck: () -> Unit, onHelp: () -> Unit) {
    val values = state.values
    SettingsPage {
        if (!availability.canConfigure) {
            PreferenceGroup {
                SettingsLink(availability.title, summary = availability.message.ifBlank { null }, onClick = onHelp)
                SettingsLink("重新检测", onClick = onCheck)
            }
        }
        PreferenceGroup {
            SettingsSwitch(title = "启用模块", checked = values.enabled, enabled = availability.canConfigure,
                onCheckedChange = { state.update { setEnabled(it) } })
        }
        if (values.enabled) {
            SettingsSectionTitle("功能")
            PreferenceGroup {
                SettingsLink("锁屏", summary = if (values.lockscreen) "动画已开启" else "动画已关闭",
                    symbol = MiuixIcons.Lock, enabled = availability.canConfigure) { onNavigate(AppDestination.LOCKSCREEN) }
                SettingsDivider()
                SettingsLink("应用锁", summary = if (!availability.appLockAvailable) "安全中心不可用" else if (values.appLock) "已开启" else "已关闭",
                    symbol = MiuixIcons.GridView, enabled = availability.canConfigure && availability.appLockAvailable) { onNavigate(AppDestination.APP_LOCK) }
            }
            SettingsSectionTitle("共用外观")
            PreferenceGroup {
                SettingsLink("动画与外观", summary = "样式、材质与尺寸", symbol = MiuixIcons.Tune,
                    enabled = availability.canConfigure) { onNavigate(AppDestination.APPEARANCE) }
            }
            SettingsNote("外观设置同时应用于锁屏和应用锁。")
        }
    }
}

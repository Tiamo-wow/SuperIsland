package com.leon.superisland.ui

import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.leon.superisland.BuildConfig
import com.leon.superisland.R
import com.leon.superisland.settings.AppThemeMode
import com.leon.superisland.ui.components.*
import top.yukonga.miuix.kmp.basic.Text
import com.leon.superisland.ui.components.SettingsSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 应用信息和直接可达的界面设置。 */
@Composable
fun SettingsScreen(state: SettingsUiState, onLauncherChanged: (Boolean) -> Unit, onLicenses: () -> Unit) {
    var showTheme by remember { mutableStateOf(false) }
    var showIconNotice by remember { mutableStateOf(false) }
    SettingsPage {
        Column(Modifier.fillMaxWidth().padding(top = 27.dp, bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(R.drawable.superisland_icon), "SuperIsland", Modifier.padding(bottom = 8.dp).size(72.dp))
            Text("SuperIsland", style = MiuixTheme.textStyles.title3)
            Text("版本 ${BuildConfig.VERSION_NAME}", style = MiuixTheme.textStyles.subtitle, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        PreferenceGroup {
            SettingsSwitch(title = "隐藏桌面图标", checked = state.values.hideIcon,
                onCheckedChange = { if (it) showIconNotice = true else onLauncherChanged(false) })
            SettingsDivider()
            SettingsLink("外观模式", value = state.values.theme.title) { showTheme = true }
        }
        PreferenceGroup { SettingsLink("第三方开源许可", symbol = MiuixIcons.Link, onClick = onLicenses) }
        DeveloperCard()
    }
    SketchDialog(show = showTheme, title = "外观模式", summary = "设置应用的界面明暗", onDismiss = { showTheme = false }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppThemeMode.entries.forEach { mode ->
                SketchMenuRow(title = mode.title, selected = state.values.theme == mode, onClick = {
                    state.update { setAppThemeMode(mode) }; showTheme = false
                })
            }
            SketchButton("关闭", Modifier.fillMaxWidth().padding(top = 17.dp)) { showTheme = false }
        }
    }
    SketchDialog(show = showIconNotice, title = "隐藏桌面图标", summary = "隐藏后可从 LSPosed 的模块设置入口重新打开，并恢复桌面图标。",
        onDismiss = { showIconNotice = false }) {
        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            SketchButton(text = "取消", modifier = Modifier.weight(1f), onClick = { showIconNotice = false })
            SketchButton(text = "隐藏", modifier = Modifier.weight(1f), primary = true, onClick = { showIconNotice = false; onLauncherChanged(true) })
        }
    }
}

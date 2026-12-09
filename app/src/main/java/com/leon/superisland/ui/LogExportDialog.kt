package com.leon.superisland.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.leon.superisland.ui.components.PreferenceGroup
import com.leon.superisland.ui.components.SettingsSwitch
import com.leon.superisland.ui.components.SketchButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 在日志导出前选择是否附带目标应用的安装包。 */
@Composable
fun LogExportDialog(show: Boolean, onDismiss: () -> Unit, onConfirm: (Boolean) -> Unit) {
    var includeApks by remember { mutableStateOf(false) }
    var confirmed by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(show) {
        if (show) { includeApks = false; confirmed = null }
    }
    OverlayDialog(show = show, onDismissRequest = onDismiss, onDismissFinished = {
        confirmed?.let { selected -> confirmed = null; onConfirm(selected) }
    }, largeScreen = true, cornerRadius = 27.dp, outsideMargin = DpSize(25.dp, 25.dp),
        insideMargin = DpSize(23.dp, 23.dp), backgroundColor = MiuixTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth()) {
            Text("导出诊断包", style = MiuixTheme.textStyles.title4, modifier = Modifier.padding(bottom = 8.dp))
            Text("包含本模块日志、设备信息和模块设置。", style = MiuixTheme.textStyles.subtitle,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.padding(bottom = 18.dp))
            PreferenceGroup {
                SettingsSwitch("附带三个目标应用 APK", includeApks) { includeApks = it }
            }
            Text("系统界面、系统界面组件和安全中心，文件体积较大。",
                style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 5.dp, end = 5.dp, bottom = 18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                SketchButton("取消", Modifier.weight(1f)) { if (show) onDismiss() }
                SketchButton("导出", Modifier.weight(1f), primary = true) {
                    if (show && confirmed == null) { confirmed = includeApks; onDismiss() }
                }
            }
        }
    }
}

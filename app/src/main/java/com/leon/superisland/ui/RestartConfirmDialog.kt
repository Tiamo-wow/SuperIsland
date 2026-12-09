package com.leon.superisland.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.leon.superisland.system.RestartTarget
import com.leon.superisland.ui.components.SketchDialog
import com.leon.superisland.ui.components.SketchButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text

/** 选择需要重新加载模块的系统界面与安全中心进程。 */
@Composable
fun RestartConfirmDialog(
    visible: Boolean,
    includeSecurityCenter: Boolean,
    onConfirm: (Set<RestartTarget>) -> Unit,
    onDismiss: () -> Unit,
) {
    var systemUi by remember(visible) { mutableStateOf(true) }
    var securityCenter by remember(visible) { mutableStateOf(includeSecurityCenter) }
    val selected = buildSet {
        if (systemUi) add(RestartTarget.SYSTEM_UI)
        if (securityCenter) add(RestartTarget.SECURITY_CENTER)
    }
    SketchDialog(
        show = visible,
        title = "重启相关进程",
        summary = "系统界面会重新拉起，安全中心会在下次使用时加载。界面可能短暂闪烁。",
        onDismiss = onDismiss,
    ) {
        Column {
            RestartTargetRow("系统界面", systemUi) { systemUi = !systemUi }
            RestartTargetRow("安全中心", securityCenter) { securityCenter = !securityCenter }
            Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                SketchButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                SketchButton(
                    text = "确认重启",
                    onClick = { if (selected.isNotEmpty()) onConfirm(selected) },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    primary = true,
                )
            }
        }
    }
}

@Composable
private fun RestartTargetRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MiuixTheme.textStyles.button)
        Checkbox(if (selected) ToggleableState.On else ToggleableState.Off, onClick = onClick, modifier = Modifier.size(20.dp))
    }
}

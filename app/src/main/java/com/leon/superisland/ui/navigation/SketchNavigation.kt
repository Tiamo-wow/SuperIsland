package com.leon.superisland.ui.navigation

import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leon.superisland.ui.components.SketchIconButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 紧凑工具栏对齐草图的标题、线性图标和留白。 */
@Composable
fun SketchTopBar(destination: AppDestination, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().background(MiuixTheme.colorScheme.surface).statusBarsPadding()
        .height(63.dp).padding(start = 19.dp, end = 19.dp, top = 7.dp, bottom = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (!destination.isTopLevel) SketchIconButton(MiuixIcons.Back, "返回", onBack)
        Text(destination.title, Modifier.weight(1f), style = if (destination == AppDestination.OVERVIEW)
            MiuixTheme.textStyles.title3 else MiuixTheme.textStyles.title4)
        actions()
    }
}

/** 三个 Dock 项使用与草图相同的图标比例和文字层级。 */
@Composable
fun SketchDock(selected: String, onSelected: (AppDestination) -> Unit) {
    Column(Modifier.fillMaxWidth().background(MiuixTheme.colorScheme.background).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MiuixTheme.colorScheme.dividerLine))
        Row(Modifier.fillMaxWidth().padding(start = 21.dp, end = 21.dp, top = 13.dp, bottom = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            listOf(Triple(AppDestination.OVERVIEW, MiuixIcons.Home, "概览"),
                Triple(AppDestination.LOGS, MiuixIcons.Backup, "日志"),
                Triple(AppDestination.SETTINGS, MiuixIcons.Settings, "设置")).forEach { (destination, symbol, label) ->
                val active = selected == destination.name
                val color = if (active) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurfaceVariantSummary
                Column(Modifier.weight(1f).heightIn(min = 49.dp).semantics { this.selected = active }
                    .clickable(role = Role.Tab, onClick = { onSelected(destination) }).padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(symbol, null, Modifier.size(23.dp), tint = color)
                    Text(label, color = color, fontSize = 11.sp)
                }
            }
        }
    }
}

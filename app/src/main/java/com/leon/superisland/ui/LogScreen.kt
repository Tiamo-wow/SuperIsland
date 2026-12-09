package com.leon.superisland.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.leon.superisland.diagnostics.DiagnosticLogEntry
import com.leon.superisland.ui.components.PreferenceGroup
import com.leon.superisland.ui.components.SettingsDivider
import com.leon.superisland.ui.components.SettingsSwitch
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 日志采用日期分组列表，开关关闭后收起筛选和全部数据。 */
@Composable
fun LogScreen(enabled: Boolean, entries: List<DiagnosticLogEntry>, error: String?, refreshing: Boolean,
              moduleHint: String? = null,
              onEnabledChanged: (Boolean) -> Unit, onRefresh: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf("全部") }
    val selected = entries.filter { filter == "全部" || (filter == "警告" && it.level == "WARN") || (filter == "错误" && it.level == "ERROR") }
    PullToRefresh(
        isRefreshing = refreshing,
        onRefresh = { if (enabled) onRefresh() },
        refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新完成")
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 19.dp, end = 19.dp, top = 6.dp, bottom = 26.dp)) {
            item { PreferenceGroup { SettingsSwitch("记录全部日志", enabled, onCheckedChange = onEnabledChanged) } }
            if (!enabled) {
                item {
                    Text("关闭后仅记录模块错误；开启后记录注册、结构检查与运行时跟踪日志。",
                        Modifier.padding(start = 14.dp, top = 12.dp, bottom = 6.dp),
                        style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
            if (enabled) {
                item {
                    Row(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf("全部", "警告", "错误").forEach { label ->
                            TextButton(text = label, onClick = { filter = label },
                                colors = if (filter == label) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors())
                        }
                    }
                }
                if (error != null) item { Text("日志读取失败，$error", color = MiuixTheme.colorScheme.error) }
                if (selected.none { it.timestamp.isNotBlank() } && error == null) {
                    item { Text(if (filter == "全部") "暂无事件记录" else "没有符合条件的记录", Modifier.padding(vertical = 24.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
                }
                itemsIndexed(selected) { index, entry ->
                    val date = entry.timestamp.take(10)
                    val first = index == 0 || selected[index - 1].timestamp.take(10) != date
                    val last = index == selected.lastIndex || selected[index + 1].timestamp.take(10) != date
                    if (first) Text(date.ifBlank { "文件信息" }, Modifier.padding(start = 14.dp, bottom = 10.dp, top = if (index == 0) 0.dp else 18.dp),
                        style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    val shape = RoundedCornerShape(topStart = if (first) 28.dp else 0.dp, topEnd = if (first) 28.dp else 0.dp,
                        bottomStart = if (last) 28.dp else 0.dp, bottomEnd = if (last) 28.dp else 0.dp)
                    Card(Modifier.fillMaxWidth().clip(shape), cornerRadius = 0.dp, insideMargin = PaddingValues(0.dp)) {
                        if (!first) SettingsDivider()
                        LogEntryRow(entry)
                    }
                }
                if (moduleHint != null) item {
                    Text(moduleHint, Modifier.padding(start = 14.dp, top = 10.dp),
                        style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                item { Text("下拉刷新 · 应用日志与模块日志（模块日志需 Root）", Modifier.padding(start = 14.dp, top = 12.dp),
                    style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
            }
        }
    }
}

/** 收起时保留时间、级别和名称，展开后可选中复制完整详情。 */
@Composable
private fun LogEntryRow(entry: DiagnosticLogEntry) {
    var expanded by rememberSaveable(entry.timestamp, entry.title) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }.padding(horizontal = 17.dp, vertical = 15.dp)) {
        Row(Modifier.padding(bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(entry.timestamp.drop(11), style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            Text(entry.level, style = MiuixTheme.textStyles.footnote2,
                color = if (entry.level == "ERROR") MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.primary)
        }
        Text(entry.title, style = MiuixTheme.textStyles.body1)
        if (expanded) SelectionContainer {
            Text("${entry.source}\n${entry.details.ifBlank { "无附加详情" }}", Modifier.padding(top = 12.dp),
                style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

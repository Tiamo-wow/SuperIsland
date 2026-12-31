package com.leon.superisland.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.extended.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

/** 设置页面采用草图边距，各分组自行提供组间距离；需要跟随滚动时由调用方传入 scrollState。 */
@Composable
fun SettingsPage(
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(scrollState)
        .padding(start = 19.dp, end = 19.dp, top = 6.dp, bottom = 26.dp), content = content)
}

/** Miuix 卡片保持统一圆角，设置行填满卡片宽度。 */
@Composable
fun PreferenceGroup(content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
        insideMargin = PaddingValues(0.dp)) { content() }
}

/** 分组内细线使用草图中的两侧缩进。 */
@Composable
fun SettingsDivider() {
    Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(1.dp).background(MiuixTheme.colorScheme.dividerLine))
}

/** 设置组的小标题。 */
@Composable
fun SettingsSectionTitle(text: String) {
    Text(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 5.dp, bottom = 9.dp),
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = MiuixTheme.textStyles.footnote1)
}

/** 与当前分组直接相关的说明。 */
@Composable
fun SettingsNote(text: String) {
    Text(text, Modifier.padding(start = 15.dp, end = 15.dp, bottom = 20.dp),
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = MiuixTheme.textStyles.footnote1)
}

/** Miuix 开关提供交互，整行和开关均可点击。 */
@Composable
fun SettingsSwitch(title: String, checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    SwitchPreference(title = title, checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
}

/** 箭头行只显示一次当前值，图标采用草图中的小圆角底。 */
@Composable
fun SettingsLink(title: String, value: String? = null, summary: String? = null,
                 symbol: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    ArrowPreference(title = title, summary = summary, enabled = enabled, startAction = symbol?.let { resource -> {
        Box(Modifier.size(38.dp).background(MiuixTheme.colorScheme.secondaryContainer,
            RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(resource, null, Modifier.size(21.dp), tint = MiuixTheme.colorScheme.onSurface)
        }
    } }, endActions = {
        if (value != null) Text(value, Modifier.widthIn(max = 145.dp),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = MiuixTheme.textStyles.body2,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }, onClick = onClick)
}

/** 滑块拖动只更新页面值，结束后提交已有存储。 */
@Composable
fun SettingsSlider(title: String, value: Int, range: IntRange, step: Int = 1,
                   unit: String, summary: String? = null, enabled: Boolean = true, onSaved: (Int) -> Unit) {
    var pending by remember(value) { mutableFloatStateOf(value.toFloat()) }
    SliderPreference(value = pending, onValueChange = { if (enabled) pending = it }, title = title, summary = summary, enabled = enabled,
        valueText = (if (unit == "dp" && pending > 0) "+" else "") + "${pending.toInt()}$unit",
        valueRange = range.first.toFloat()..range.last.toFloat(), steps = ((range.last - range.first) / step - 1).coerceAtLeast(0),
        onValueChangeFinished = { if (enabled) onSaved((kotlin.math.round(pending / step) * step).toInt().coerceIn(range)) })
}

/** 统一显示 Miuix 图标。 */
@Composable
fun SketchIcon(resource: ImageVector, description: String? = null, modifier: Modifier = Modifier.size(22.dp), tintPrimary: Boolean = false) {
    Icon(resource, description, modifier,
        tint = if (tintPrimary) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface)
}

/** 工具栏按钮保持紧凑外观和完整点击区域。 */
@Composable
fun SketchIconButton(resource: ImageVector, description: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) { SketchIcon(resource, description) }
}

/** 操作按钮沿用 Miuix 样式，主次关系由调用位置指定。 */
@Composable
fun SketchButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false,
                 danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(text = text, modifier = modifier, enabled = enabled, onClick = onClick,
        colors = when {
            danger -> ButtonDefaults.textButtonColors(
                color = MiuixTheme.colorScheme.errorContainer,
                textColor = MiuixTheme.colorScheme.onErrorContainer)
            primary -> ButtonDefaults.textButtonColorsPrimary()
            else -> ButtonDefaults.textButtonColors()
        })
}

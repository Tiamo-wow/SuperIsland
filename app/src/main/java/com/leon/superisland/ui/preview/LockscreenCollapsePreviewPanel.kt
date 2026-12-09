package com.leon.superisland.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.leon.superisland.preview.PreviewConfiguration
import com.leon.superisland.settings.LockscreenCollapseMode
import com.leon.superisland.ui.components.SketchButton
import com.leon.superisland.ui.components.SketchIcon
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 锁屏收起方式的临时选择和原生演示。 */
@Composable
fun LockscreenCollapsePreviewPanel(initial: PreviewConfiguration, onApply: (String, Long, Long) -> Unit, onDismiss: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var visible by remember { mutableStateOf(true) }
    val overlayState = remember { PreviewOverlayState() }
    var pending by remember { mutableStateOf(LockscreenCollapseMode.normalize(initial.collapseMode)) }
    var hold by remember { mutableLongStateOf(initial.desktopExitHoldMs.coerceIn(0L, 5000L)) }
    var resultHold by remember { mutableLongStateOf(initial.lockscreenSuccessHoldMs.coerceIn(0L, 5000L)) }
    var previewHold by remember { mutableLongStateOf(hold) }
    var previewResultHold by remember { mutableLongStateOf(resultHold) }
    var result by remember { mutableStateOf("success") }
    var replay by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) onDismiss() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val stack = LocalDensity.current.fontScale > 1.2f || LocalConfiguration.current.screenWidthDp < 360
    PreviewOverlayDialog(show = visible, state = overlayState, onDismissRequest = { visible = false }, onDismissFinished = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 23.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 15.dp).size(32.dp, 4.dp)
                .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = .28f), RoundedCornerShape(5.dp)))
            Row(Modifier.fillMaxWidth().padding(bottom = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("收起方式", Modifier.weight(1f), style = MiuixTheme.textStyles.title4)
                Box(Modifier.size(35.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = { visible = false }),
                    contentAlignment = Alignment.Center) { SketchIcon(MiuixIcons.Close, "关闭预览", Modifier.size(19.dp)) }
            }
            SettingsPreviewSurface(initial.copy(collapseMode = pending, desktopExitHoldMs = previewHold, lockscreenSuccessHoldMs = previewResultHold, previewResult = result), replay, visible, overlayState,
                onReplay = { replay++ }, overlay = {
                    val shape = RoundedCornerShape(12.dp)
                    Column(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)
                        .width(IntrinsicSize.Max).border(1.dp, MiuixTheme.colorScheme.dividerLine, shape).clip(shape)
                        .background(MiuixTheme.colorScheme.surface)) {
                        listOf("success" to "成功", "failure" to "失败").forEachIndexed { index, (value, label) ->
                            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(MiuixTheme.colorScheme.dividerLine))
                            val selected = result == value
                            Box(Modifier.widthIn(min = 62.dp).heightIn(min = 42.dp)
                                .background(if (selected) MiuixTheme.colorScheme.primaryContainer else MiuixTheme.colorScheme.surface)
                                .semantics { this.selected = selected }
                                .clickable(role = Role.RadioButton, onClick = { if (visible) result = value })
                                .padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(label, style = MiuixTheme.textStyles.body1,
                                    color = if (selected) MiuixTheme.colorScheme.onPrimaryContainer else MiuixTheme.colorScheme.onSurface)
                            }
                        }
                    }
                })
            val buttons: @Composable (Modifier) -> Unit = { modifier ->
                listOf(LockscreenCollapseMode.AFTER_RESULT to "识别后收起", LockscreenCollapseMode.AFTER_DESKTOP to "桌面后收起").forEach { (value, label) ->
                    val selected = pending == value
                    val shape = RoundedCornerShape(24.dp)
                    Card(modifier = modifier.border(1.5.dp, if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine, shape)
                        .semantics { this.selected = selected }, cornerRadius = 24.dp, insideMargin = PaddingValues(0.dp),
                        onClick = { if (visible) pending = value }) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 59.dp).padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, style = MiuixTheme.textStyles.body1, color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface)
                            if (selected) Icon(MiuixIcons.Ok, null, Modifier.size(16.dp), tint = MiuixTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (stack) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) { buttons(Modifier.fillMaxWidth()) }
            else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { buttons(Modifier.weight(1f)) }
            if (pending == LockscreenCollapseMode.AFTER_RESULT) {
                SliderPreference(value = resultHold.toFloat(), onValueChange = { if (visible) resultHold = ((it / 100).roundToInt() * 100).toLong().coerceIn(0, 5000) },
                    onValueChangeFinished = { if (visible) previewResultHold = resultHold },
                    title = "识别后保留时长", valueText = "${resultHold}ms", valueRange = 0f..5000f, steps = 49)
                Text("成功或失败动画结束后开始计时", Modifier.padding(horizontal = 16.dp), style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            } else {
                SliderPreference(value = hold.toFloat(), onValueChange = { if (visible) hold = ((it / 100).roundToInt() * 100).toLong().coerceIn(0, 5000) },
                    onValueChangeFinished = { if (visible) previewHold = hold },
                    title = "进入桌面后保留时长", valueText = "${hold}ms", valueRange = 0f..5000f, steps = 49)
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                SketchButton("取消", Modifier.weight(1f), onClick = { visible = false })
                SketchButton("应用", Modifier.weight(1f), primary = true, onClick = {
                    if (visible) { visible = false; onApply(pending, hold, resultHold) }
                })
            }
        }
    }
}

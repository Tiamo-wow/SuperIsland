package com.leon.superisland.ui.preview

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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.leon.superisland.preview.PreviewConfiguration
import com.leon.superisland.settings.MiddleIslandSize
import com.leon.superisland.ui.components.SketchButton
import com.leon.superisland.ui.components.SketchIcon
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 临时调整中岛大小，仅在应用时保存。 */
@Composable
fun MiddleSizePreviewPanel(initial: PreviewConfiguration, savedPercent: Int,
                           onApply: (Int) -> Unit, onDismiss: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var visible by remember { mutableStateOf(true) }
    val overlayState = remember { PreviewOverlayState() }
    var pending by remember { mutableIntStateOf(MiddleIslandSize.normalize(savedPercent)) }
    var replay by remember { mutableIntStateOf(0) }
    val maxPreviewHeight = (LocalConfiguration.current.screenHeightDp * .30f).coerceIn(90f, 240f).dp
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) onDismiss() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    PreviewOverlayDialog(show = visible, state = overlayState, onDismissRequest = { visible = false }, onDismissFinished = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 23.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 15.dp).size(32.dp, 4.dp)
                .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = .28f), RoundedCornerShape(5.dp)))
            Row(Modifier.fillMaxWidth().padding(bottom = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("中岛大小", Modifier.weight(1f), style = MiuixTheme.textStyles.title4)
                Box(Modifier.size(35.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = { visible = false }),
                    contentAlignment = Alignment.Center) { SketchIcon(MiuixIcons.Close, "关闭预览", Modifier.size(19.dp)) }
            }
            SettingsPreviewSurface(initial.copy(middleScalePercent = pending), replay, visible, overlayState,
                onReplay = { replay++ }, maxPreviewHeight = maxPreviewHeight)
            SliderPreference(value = pending.toFloat(), onValueChange = {
                if (visible) pending = MiddleIslandSize.normalize((it / MiddleIslandSize.STEP_PERCENT).roundToInt() * MiddleIslandSize.STEP_PERCENT)
            }, title = "大小", valueText = "$pending%",
                modifier = Modifier.semantics { stateDescription = "$pending%" },
                valueRange = MiddleIslandSize.MIN_PERCENT.toFloat()..MiddleIslandSize.MAX_PERCENT.toFloat(),
                steps = (MiddleIslandSize.MAX_PERCENT - MiddleIslandSize.MIN_PERCENT) / MiddleIslandSize.STEP_PERCENT - 1)
            SketchButton("恢复默认", Modifier.fillMaxWidth().padding(bottom = 12.dp), onClick = {
                if (visible) pending = MiddleIslandSize.DEFAULT_PERCENT
            })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                SketchButton("取消", Modifier.weight(1f), onClick = { visible = false })
                SketchButton("应用", Modifier.weight(1f), primary = true, onClick = {
                    if (visible) { visible = false; onApply(pending) }
                })
            }
        }
    }
}

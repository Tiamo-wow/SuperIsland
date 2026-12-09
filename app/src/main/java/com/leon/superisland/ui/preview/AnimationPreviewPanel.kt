package com.leon.superisland.ui.preview

import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*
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
import com.leon.superisland.ui.components.SketchButton
import com.leon.superisland.ui.components.SketchIcon
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 按草图展示贴底预览面板，候选外观在点击应用后才保存。 */
@Composable
fun AnimationPreviewPanel(title: String, initial: PreviewConfiguration, options: List<Pair<String, String>>,
                          selected: String, onApply: (String) -> Unit, onDismiss: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var visible by remember { mutableStateOf(true) }
    val overlayState = remember { PreviewOverlayState() }
    var pending by remember { mutableStateOf(selected) }
    var replay by remember { mutableIntStateOf(0) }
    val configuration = when (initial.focus) {
        "glyph" -> initial.copy(glyph = pending)
        "lock" -> initial.copy(lockStyle = pending)
        "mode" -> initial.copy(mode = pending)
        "material" -> initial.copy(material = pending)
        else -> initial.copy(background = pending)
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) onDismiss() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val stackOptions = options.size > 2 || LocalDensity.current.fontScale > 1.2f || LocalConfiguration.current.screenWidthDp < 360
    // 先切换显示状态，等待 Miuix 的退出动画结束后再移除面板。
    PreviewOverlayDialog(show = visible, state = overlayState, onDismissRequest = { visible = false }, onDismissFinished = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 23.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 15.dp).size(32.dp, 4.dp)
                .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = .28f), RoundedCornerShape(5.dp)))
            Row(Modifier.fillMaxWidth().padding(bottom = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MiuixTheme.textStyles.title4)
                Box(Modifier.size(35.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = { visible = false }),
                    contentAlignment = Alignment.Center) { SketchIcon(MiuixIcons.Close, "关闭预览", Modifier.size(19.dp)) }
            }
            SettingsPreviewSurface(configuration, replay, visible, overlayState, onReplay = { replay++ })
            val buttons: @Composable (Modifier) -> Unit = { modifier ->
                options.forEach { (value, label) ->
                    val active = pending == value
                    val shape = RoundedCornerShape(24.dp)
                    Card(modifier = modifier.border(1.5.dp, if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine, shape)
                        .semantics { this.selected = active }, cornerRadius = 24.dp, insideMargin = PaddingValues(0.dp), onClick = { if (visible) pending = value }) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 59.dp).padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MiuixTheme.textStyles.body1, color = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface)
                        if (active) Icon(MiuixIcons.Ok, null, Modifier.size(16.dp), tint = MiuixTheme.colorScheme.primary)
                    }
                    }
                }
            }
            if (stackOptions) Column(Modifier.padding(top = 3.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                buttons(Modifier.fillMaxWidth())
            } else Row(Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                buttons(Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                SketchButton("取消", Modifier.weight(1f), onClick = { visible = false })
                SketchButton("应用", Modifier.weight(1f), primary = true, onClick = {
                    if (visible) { visible = false; onApply(pending) }
                })
            }
        }
    }
}

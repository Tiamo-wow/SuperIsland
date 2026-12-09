package com.leon.superisland.ui.preview

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.leon.superisland.ui.components.SketchButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.DialogLayout

/** 在原生预览首帧就绪后统一显示遮罩与抽屉。 */
@Stable
class PreviewOverlayState {
    var ready by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var retry: () -> Unit = {}
    fun failed(message: String) { ready = false; error = message }
}

@Composable
fun PreviewOverlayDialog(show: Boolean, state: PreviewOverlayState,
                         onDismissRequest: () -> Unit, onDismissFinished: () -> Unit,
                         content: @Composable () -> Unit) {
    val hostVisible = remember { mutableStateOf(true) }
    val progress = remember { Animatable(0f) }
    val latestFinished by rememberUpdatedState(onDismissFinished)
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    LaunchedEffect(show, state.ready, state.error) {
        if (!show) {
            progress.animateTo(0f, tween(260))
            hostVisible.value = false
            latestFinished()
        } else if (state.ready || state.error != null) {
            progress.animateTo(1f, spring(dampingRatio = .88f, stiffness = 450f))
        } else {
            progress.animateTo(0f, tween(150))
        }
    }
    BackHandler(enabled = show) { latestDismiss() }
    DialogLayout(visible = hostVisible, enableWindowDim = false,
        enterTransition = EnterTransition.None, exitTransition = ExitTransition.None,
        enableAutoLargeScreen = false) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(MiuixTheme.colorScheme.windowDimming).clickable { latestDismiss() })
            val panelModifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 420.dp)
                .fillMaxWidth().graphicsLayer {
                    translationY = (1f - progress.value) * this@BoxWithConstraints.maxHeight.toPx()
                    alpha = if (state.ready) 1f else 0f
                }
                .then(if (!state.ready) Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
                    awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }
                } else Modifier)
                .pointerInput(Unit) { detectTapGestures { } }
                .squircleSurface(color = MiuixTheme.colorScheme.background, cornerRadius = 28.dp)
            Column(panelModifier) { content() }
            state.error?.let { message ->
                Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 420.dp).fillMaxWidth()
                    .graphicsLayer { translationY = (1f - progress.value) * this@BoxWithConstraints.maxHeight.toPx() }
                    .pointerInput(Unit) { detectTapGestures { } }
                    .squircleSurface(color = MiuixTheme.colorScheme.background, cornerRadius = 28.dp)
                    .navigationBarsPadding().padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("预览加载失败", style = MiuixTheme.textStyles.title4)
                    Text(message, style = MiuixTheme.textStyles.body1)
                    Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        SketchButton("取消", Modifier.weight(1f), onClick = { latestDismiss() })
                        SketchButton("重试", Modifier.weight(1f), primary = true, onClick = {
                            state.error = null
                            state.retry()
                        })
                    }
                }
            }
        }
    }
}

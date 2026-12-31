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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.DialogLayout

/** 短暂等待预览首帧后就绪滑出；超过缓冲上限后强制展示，避免无反应或闪黑。 */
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
    var revealTimedOut by remember { mutableStateOf(false) }
    val latestFinished by rememberUpdatedState(onDismissFinished)
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val revealed = show && (state.ready || state.error != null || revealTimedOut)
    LaunchedEffect(show) {
        if (!show) {
            revealTimedOut = false
            progress.animateTo(0f, tween(260))
            hostVisible.value = false
            latestFinished()
        } else if (!revealTimedOut) {
            delay(220)
            revealTimedOut = true
        }
    }
    LaunchedEffect(show, revealed) {
        if (revealed) {
            progress.animateTo(1f, spring(dampingRatio = .88f, stiffness = 450f))
        }
    }
    BackHandler(enabled = show) { latestDismiss() }
    DialogLayout(visible = hostVisible, enableWindowDim = false,
        enterTransition = EnterTransition.None, exitTransition = ExitTransition.None,
        enableAutoLargeScreen = false) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(MiuixTheme.colorScheme.windowDimming)
                .then(if (revealed) Modifier.clickable { latestDismiss() } else Modifier))
            val panelModifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 420.dp)
                .fillMaxWidth().graphicsLayer {
                    translationY = (1f - progress.value) * this@BoxWithConstraints.maxHeight.toPx()
                }
                .pointerInput(Unit) { detectTapGestures { } }
                .squircleSurface(color = MiuixTheme.colorScheme.background, cornerRadius = 28.dp)
            Column(panelModifier) { content() }
        }
    }
}

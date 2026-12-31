package com.leon.superisland.ui.preview

import android.graphics.Outline
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.leon.superisland.preview.PreviewConfiguration
import com.leon.superisland.preview.SettingsPreviewClient
import com.leon.superisland.ui.components.SketchIcon
import com.leon.superisland.wallpaper.PreviewWallpaper
import com.leon.superisland.wallpaper.RootWallpaperReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 承载壁纸、原生预览连接及状态操作。 */
@Composable
fun SettingsPreviewSurface(configuration: PreviewConfiguration, replay: Int, active: Boolean, overlayState: PreviewOverlayState,
                           onReplay: () -> Unit, maxPreviewHeight: Dp = Dp.Unspecified,
                           overlay: @Composable BoxScope.() -> Unit = {}) {
    val context = LocalContext.current
    var readAttempt by remember { mutableIntStateOf(0) }
    var readingWallpaper by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("正在读取当前壁纸…") }
    var phase by remember { mutableStateOf("识别中") }
    var wallpaper by remember { mutableStateOf<PreviewWallpaper?>(null) }
    var client by remember { mutableStateOf<SettingsPreviewClient?>(null) }
    var showLoadingHint by remember { mutableStateOf(false) }
    val coverAlpha by animateFloatAsState(
        targetValue = if (overlayState.ready) 0f else 1f,
        animationSpec = tween(180),
        label = "预览过渡遮罩",
    )
    LaunchedEffect(overlayState.ready, overlayState.error) {
        if (overlayState.ready || overlayState.error != null) {
            showLoadingHint = false
        } else {
            showLoadingHint = false
            delay(450)
            showLoadingHint = true
        }
    }
    val latestConfiguration by rememberUpdatedState(configuration)
    val latestReplay by rememberUpdatedState(replay)
    val latestActive by rememberUpdatedState(active)
    fun retryPreview() {
        if (!active) return
        overlayState.error = null
        val currentClient = client
        val currentWallpaper = wallpaper
        if (currentClient == null || (currentWallpaper == null && !readingWallpaper)) {
            readAttempt++
        } else if (currentWallpaper != null) {
            currentClient.retry(configuration, currentWallpaper.bytes, replay)
        }
    }
    SideEffect { overlayState.retry = { retryPreview() } }
    LaunchedEffect(readAttempt) {
        readingWallpaper = true
        status = "正在读取当前壁纸…"
        val result = withContext(Dispatchers.IO) {
            RootWallpaperReader.read(context, if (configuration.focus == "middle_size") 240 else 0)
        }
        wallpaper = result.getOrNull()
        result.exceptionOrNull()?.let { status = it.message ?: "壁纸读取失败"; overlayState.failed(status) }
        readingWallpaper = false
    }
    LaunchedEffect(configuration, wallpaper, client, replay, active) {
        if (active) wallpaper?.let { client?.show(configuration, it.bytes, replay) }
    }
    LaunchedEffect(configuration, replay) { phase = "识别中" }
    DisposableEffect(Unit) { onDispose { client?.close(); client = null } }
    val metrics = context.resources.displayMetrics
    val screenWidthDp = (metrics.widthPixels / metrics.density).coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val previewModifier = if (maxPreviewHeight != Dp.Unspecified) {
            // 原生场景按屏幕宽度缩放，尺寸预览固定展示屏幕顶部 240dp。
            val previewWidth = minOf(maxWidth, maxPreviewHeight * (screenWidthDp / 240f))
            Modifier.width(previewWidth).height(previewWidth * (240f / screenWidthDp))
        } else {
            Modifier.fillMaxWidth().aspectRatio(metrics.widthPixels.toFloat() / (metrics.heightPixels / 2f))
        }
        Box(previewModifier.clip(RoundedCornerShape(20.dp)).background(MiuixTheme.colorScheme.surfaceContainer)) {
        AndroidView(modifier = Modifier.matchParentSize(), factory = { viewContext ->
            SurfaceView(viewContext).apply {
                // 首帧提交前保持窗口内容可见，避免空 Surface 显示为黑色。
                alpha = 0f
                setOnTouchListener { _, event -> client?.dispatchTouch(event) ?: false }
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, 20 * view.resources.displayMetrics.density)
                    }
                }
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        if (latestActive) client = SettingsPreviewClient(viewContext, this@apply, { status = it },
                            { _, label -> phase = label }, { overlayState.ready = true; overlayState.error = null },
                            { overlayState.failed(it) })
                    }
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                        if (latestActive) wallpaper?.let { client?.show(latestConfiguration, it.bytes, latestReplay) }
                    }
                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        alpha = 0f
                        if (latestActive) overlayState.ready = false
                        client?.close(); client = null
                    }
                })
            }
        })
        if (overlayState.ready && wallpaper?.isFallback == true) {
            Text("授予 Root 权限后，重新打开预览可尝试显示当前壁纸。",
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                style = MiuixTheme.textStyles.footnote2, color = Color.White, textAlign = TextAlign.Center)
        }
        if (!overlayState.ready && coverAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = coverAlpha }
                    .background(MiuixTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                val errorMessage = overlayState.error
                if (errorMessage != null) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "预览加载失败",
                            style = MiuixTheme.textStyles.subtitle,
                            color = MiuixTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            errorMessage,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            textAlign = TextAlign.Center,
                        )
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.primaryContainer)
                                .clickable(role = Role.Button) { retryPreview() }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "重试",
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                } else if (showLoadingHint) {
                    Text(
                        status,
                        modifier = Modifier.padding(horizontal = 20.dp),
                        style = MiuixTheme.textStyles.subtitle,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        overlay()
        }
    }
    val connected = status.startsWith("原生组件预览") || status.startsWith("原生材质不可用")
    Row(Modifier.fillMaxWidth().heightIn(min = 37.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (connected) {
            val label = if (configuration.focus == "middle_size") "实时预览" else phase
            val hints = listOfNotNull(
                if (status.startsWith("原生材质不可用")) "兼容背景" else null,
                if (status.contains("示意挖孔")) "示意挖孔" else null,
            )
            (listOf(label) + hints).joinToString(" · ")
        } else status, Modifier.weight(1f),
            style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        val isReplaying = connected && overlayState.ready && wallpaper != null && !readingWallpaper
        Row(Modifier.clickable(role = Role.Button) {
            if (active) {
                if (isReplaying) onReplay()
                else retryPreview()
            }
        }.padding(start = 9.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            SketchIcon(MiuixIcons.Refresh, modifier = Modifier.size(13.dp), tintPrimary = true)
            Text(if (isReplaying) "重播" else "重试",
                color = MiuixTheme.colorScheme.primary, fontSize = 12.sp)
        }
    }
}

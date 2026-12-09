package com.leon.superisland.ui.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 页面层级决定转场方向和叠放顺序，返回时由上层页面滑出。 */
data class PageEntry(val destination: AppDestination, val depth: Int)

/** 空闲时逐页准备常用页面，转场时只移动已经测量的页面。 */
@Composable
fun Transition<PageEntry>.PageContent(requested: PageEntry, onReady: (PageEntry) -> Unit,
                                      warmSettings: Boolean,
                                      content: @Composable (AppDestination, Boolean) -> Unit) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val prepared = remember { mutableStateListOf(AppDestination.OVERVIEW) }
    val placed = remember { mutableStateListOf<AppDestination>() }
    val from = currentState
    val to = targetState
    val depthProgress by animateFloat(
        transitionSpec = { tween(280, easing = FastOutSlowInEasing) },
        label = "页面层级",
    ) { it.depth.toFloat() }
    val requestedPlaced = requested.destination in placed
    LaunchedEffect(requested, requestedPlaced, to) {
        if (requested != to && requestedPlaced) {
            withFrameNanos { }
            onReady(requested)
        }
    }
    SideEffect {
        if (to.destination in listOf(AppDestination.OVERVIEW, AppDestination.LOCKSCREEN,
                AppDestination.APP_LOCK, AppDestination.APPEARANCE) && to.destination !in prepared) {
            prepared.add(to.destination)
        }
    }
    LaunchedEffect(from, to, requested, warmSettings) {
        // 概览绘制后优先准备外观页；其余入口在实际点击时准备，避免抢占首次滑动的帧。
        if (warmSettings && from == to && requested == to && to.destination == AppDestination.OVERVIEW
            && AppDestination.APPEARANCE !in prepared) {
            withFrameNanos { }
            prepared.add(AppDestination.APPEARANCE)
        }
    }
    val pages = AppDestination.entries.filter {
        it in prepared || it == from.destination || it == to.destination || it == requested.destination
    }
    Box(Modifier.fillMaxSize().clipToBounds()) {
        pages.forEach { page ->
            key(page) {
                DisposableEffect(page) { onDispose { placed.remove(page) } }
                val visible = page == from.destination || page == to.destination
                val active = page == to.destination
                val depth = (if (page == to.destination) to.depth else from.depth).toFloat() +
                    if (page == to.destination && from.depth == to.depth) .5f else 0f
                val hiddenSemantics = if (visible) Modifier else Modifier.clearAndSetSemantics { }
                Box(Modifier.fillMaxSize().zIndex(depth).then(hiddenSemantics)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            placeable.place(if (visible) 0 else -2 * placeable.width, 0)
                        }
                    }
                    .onPlaced { if (page !in placed) placed.add(page) }
                    .graphicsLayer {
                        val distance = to.depth - from.depth
                        val progress = if (distance == 0) 1f else
                            ((depthProgress - from.depth) / distance).coerceIn(0f, 1f)
                        val position = when {
                            from == to || distance == 0 -> 0f
                            to.depth < from.depth && page == to.destination -> -.25f * (1f - progress)
                            to.depth < from.depth -> progress
                            page == to.destination -> 1f - progress
                            else -> -.25f * progress
                        }
                        translationX = position * direction * size.width
                    }
                    .background(MiuixTheme.colorScheme.surface)) {
                    content(page, active)
                }
            }
        }
    }
}

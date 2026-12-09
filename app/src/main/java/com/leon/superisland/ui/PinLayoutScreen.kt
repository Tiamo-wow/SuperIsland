package com.leon.superisland.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.leon.superisland.settings.PinLayoutConfig
import com.leon.superisland.ui.components.PreferenceGroup
import com.leon.superisland.ui.components.SettingsDivider
import com.leon.superisland.ui.components.SettingsNote
import com.leon.superisland.ui.components.SettingsPage
import com.leon.superisland.ui.components.SettingsSwitch
import com.leon.superisland.ui.components.SketchButton
import com.leon.superisland.ui.preview.PinLayoutPreviewCard
import com.leon.superisland.ui.preview.PinLayoutPreviewConfig
import com.leon.superisland.ui.preview.PinLayoutWallpaperState
import com.leon.superisland.ui.preview.rememberPinLayoutWallpaper
import java.util.Locale
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 数字密码界面布局：上方实时示意图，下方四个增量参数。
 *
 * 关闭总开关时滑块整体禁用，系统键盘与柔光玻璃键盘都保持原有表现。
 * 向下滑动把大示意图滑出视野后，右上角浮出可拖动、可收起的迷你预览。
 */
@Composable
fun PinLayoutScreen(state: SettingsUiState, active: Boolean = true) {
    val values = state.values
    var rowSpacing by remember { mutableIntStateOf(values.pinLayoutRowSpacingDp) }
    var heightDelta by remember { mutableIntStateOf(values.pinLayoutKeyboardHeightDeltaDp) }
    var horizontalMargin by remember { mutableIntStateOf(values.pinLayoutHorizontalMarginDp) }
    var radiusPercent by remember { mutableIntStateOf(values.pinLayoutButtonRadiusPercent) }
    var promptHeightDelta by remember { mutableIntStateOf(values.pinLayoutPromptHeightDeltaDp) }

    // 页面重新进入或右上角重置后，把本地拖动值拉回已保存值。
    LaunchedEffect(values.pinLayoutRowSpacingDp, values.pinLayoutKeyboardHeightDeltaDp,
        values.pinLayoutHorizontalMarginDp, values.pinLayoutButtonRadiusPercent,
        values.pinLayoutPromptHeightDeltaDp) {
        rowSpacing = values.pinLayoutRowSpacingDp
        heightDelta = values.pinLayoutKeyboardHeightDeltaDp
        horizontalMargin = values.pinLayoutHorizontalMarginDp
        radiusPercent = values.pinLayoutButtonRadiusPercent
        promptHeightDelta = values.pinLayoutPromptHeightDeltaDp
    }

    val editable = values.pinLayoutEnabled
    val preview = PinLayoutPreviewConfig(
        enabled = values.pinLayoutEnabled,
        rowSpacingDeltaDp = rowSpacing,
        keyboardHeightDeltaDp = heightDelta,
        horizontalMarginDp = horizontalMargin,
        buttonRadiusPercent = radiusPercent,
        pinGlass = values.pinGlass,
        followPrompt = values.pinLayoutFollowPromptEnabled,
        promptHeightDeltaDp = promptHeightDelta,
    )

    val scrollState = rememberScrollState()
    val wallpaperState = rememberPinLayoutWallpaper()
    val density = LocalDensity.current
    val floatingThresholdPx = remember(density) { with(density) { 240.dp.roundToPx() } }
    // 大示意图基本滑出视野后才浮出小窗，避免两张预览同时出现。
    val showFloating by remember(floatingThresholdPx) {
        derivedStateOf { scrollState.value > floatingThresholdPx }
    }
    var floatingCollapsed by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var floatingSize by remember { mutableStateOf(IntSize.Zero) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val edgePaddingPx = remember(density) { with(density) { 14.dp.toPx() } }

    // 滑回顶部再次看到大示意图时，重置小窗为展开状态。
    LaunchedEffect(showFloating) { if (!showFloating) floatingCollapsed = false }

    // 收起/展开和容器尺寸变化后，把偏移量重新夹在可视范围内。
    LaunchedEffect(containerSize, floatingSize) {
        if (containerSize == IntSize.Zero || floatingSize == IntSize.Zero) return@LaunchedEffect
        val minX = -(containerSize.width - floatingSize.width - edgePaddingPx * 2f).coerceAtLeast(0f)
        val maxY = (containerSize.height - floatingSize.height - edgePaddingPx * 2f).coerceAtLeast(0f)
        dragX = dragX.coerceIn(minX, 0f)
        dragY = dragY.coerceIn(0f, maxY)
    }

    Box(Modifier.fillMaxSize().onSizeChanged { containerSize = it }) {
        SettingsPage(scrollState = scrollState) {
            PinLayoutPreviewCard(preview, wallpaperState = wallpaperState)
            Spacer(Modifier.height(18.dp))
            PreferenceGroup {
                SettingsSwitch(
                    title = "启用自定义布局",
                    checked = values.pinLayoutEnabled,
                    onCheckedChange = { state.update { setPinLayoutEnabled(it) } },
                )
                SettingsDivider()
                SettingsSwitch(
                    title = "提示文字跟随键盘",
                    checked = values.pinLayoutFollowPromptEnabled,
                    enabled = editable,
                    onCheckedChange = { state.update { setPinLayoutFollowPromptEnabled(it) } },
                )
            }
            SettingsNote("开启“提示文字跟随键盘”后，上方提示文字随键盘高度与行间距自动移动；下方“提示文字高度增量”可在此基础上自由调节位置。")
            PreferenceGroup {
                SliderPreference(
                    value = rowSpacing.toFloat(),
                    onValueChange = { if (editable && active) rowSpacing = it.roundToInt() },
                    onValueChangeFinished = {
                        if (editable) state.update {
                            setPinLayoutRowSpacingDp(PinLayoutConfig.normalizeRowSpacing(rowSpacing))
                        }
                    },
                    title = "行间距增量",
                    summary = "正值拉大行距，负值更紧凑，不改变按钮大小",
                    enabled = editable,
                    valueText = signed("dp", rowSpacing),
                    valueRange = PinLayoutConfig.MIN_ROW_SPACING_DP.toFloat()..
                        PinLayoutConfig.MAX_ROW_SPACING_DP.toFloat(),
                    steps = stepsOf(PinLayoutConfig.MIN_ROW_SPACING_DP, PinLayoutConfig.MAX_ROW_SPACING_DP,
                        PinLayoutConfig.STEP_ROW_SPACING_DP),
                )
                SettingsDivider()
                SliderPreference(
                    value = heightDelta.toFloat(),
                    onValueChange = {
                        if (editable && active) {
                            heightDelta = roundToStep(it, PinLayoutConfig.STEP_KEYBOARD_HEIGHT_DELTA_DP)
                        }
                    },
                    onValueChangeFinished = {
                        if (editable) state.update {
                            setPinLayoutKeyboardHeightDeltaDp(
                                PinLayoutConfig.normalizeKeyboardHeightDelta(heightDelta),
                            )
                        }
                    },
                    title = "软键盘高度增量",
                    summary = "负值让键盘整体下沉，正值上移，不改变按钮大小",
                    enabled = editable,
                    valueText = signed("dp", heightDelta),
                    valueRange = PinLayoutConfig.MIN_KEYBOARD_HEIGHT_DELTA_DP.toFloat()..
                        PinLayoutConfig.MAX_KEYBOARD_HEIGHT_DELTA_DP.toFloat(),
                    steps = stepsOf(PinLayoutConfig.MIN_KEYBOARD_HEIGHT_DELTA_DP,
                        PinLayoutConfig.MAX_KEYBOARD_HEIGHT_DELTA_DP,
                        PinLayoutConfig.STEP_KEYBOARD_HEIGHT_DELTA_DP),
                )
                SettingsDivider()
                SliderPreference(
                    value = horizontalMargin.toFloat(),
                    onValueChange = { if (editable && active) horizontalMargin = it.roundToInt() },
                    onValueChangeFinished = {
                        if (editable) state.update {
                            setPinLayoutHorizontalMarginDp(
                                PinLayoutConfig.normalizeHorizontalMargin(horizontalMargin),
                            )
                        }
                    },
                    title = "左右边距",
                    summary = "正值向中间收拢，负值向两侧拓宽",
                    enabled = editable,
                    valueText = signed("dp", horizontalMargin),
                    valueRange = PinLayoutConfig.MIN_HORIZONTAL_MARGIN_DP.toFloat()..
                        PinLayoutConfig.MAX_HORIZONTAL_MARGIN_DP.toFloat(),
                    steps = stepsOf(PinLayoutConfig.MIN_HORIZONTAL_MARGIN_DP,
                        PinLayoutConfig.MAX_HORIZONTAL_MARGIN_DP,
                        PinLayoutConfig.STEP_HORIZONTAL_MARGIN_DP),
                )
                SettingsDivider()
                SliderPreference(
                    value = radiusPercent.toFloat(),
                    onValueChange = {
                        if (editable && active) {
                            radiusPercent = roundToStep(it, PinLayoutConfig.STEP_BUTTON_RADIUS_PERCENT)
                        }
                    },
                    onValueChangeFinished = {
                        if (editable) state.update {
                            setPinLayoutButtonRadiusPercent(
                                PinLayoutConfig.normalizeButtonRadiusPercent(radiusPercent),
                            )
                        }
                    },
                    title = "按钮半径",
                    summary = "同时影响柔光玻璃圆与原生按压波纹",
                    enabled = editable,
                    valueText = String.format(Locale.US, "%.2f", radiusPercent / 100f),
                    valueRange = PinLayoutConfig.MIN_BUTTON_RADIUS_PERCENT.toFloat()..
                        PinLayoutConfig.MAX_BUTTON_RADIUS_PERCENT.toFloat(),
                    steps = stepsOf(PinLayoutConfig.MIN_BUTTON_RADIUS_PERCENT,
                        PinLayoutConfig.MAX_BUTTON_RADIUS_PERCENT,
                        PinLayoutConfig.STEP_BUTTON_RADIUS_PERCENT),
                )
                SettingsDivider()
                SliderPreference(
                    value = promptHeightDelta.toFloat(),
                    onValueChange = {
                        if (editable && active) {
                            promptHeightDelta = roundToStep(it, PinLayoutConfig.STEP_PROMPT_HEIGHT_DELTA_DP)
                        }
                    },
                    onValueChangeFinished = {
                        if (editable) state.update {
                            setPinLayoutPromptHeightDeltaDp(
                                PinLayoutConfig.normalizePromptHeightDelta(promptHeightDelta),
                            )
                        }
                    },
                    title = "提示文字高度增量",
                    summary = "正值让提示文字上移，负值下移；不受“跟随键盘”开关限制",
                    enabled = editable,
                    valueText = signed("dp", promptHeightDelta),
                    valueRange = PinLayoutConfig.MIN_PROMPT_HEIGHT_DELTA_DP.toFloat()..
                        PinLayoutConfig.MAX_PROMPT_HEIGHT_DELTA_DP.toFloat(),
                    steps = stepsOf(PinLayoutConfig.MIN_PROMPT_HEIGHT_DELTA_DP,
                        PinLayoutConfig.MAX_PROMPT_HEIGHT_DELTA_DP,
                        PinLayoutConfig.STEP_PROMPT_HEIGHT_DELTA_DP),
                )
            }
            // 重置入口放在页面内，避开外层概览页右上角的“重启相关进程”。
            SketchButton(
                "恢复默认",
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                enabled = editable,
                onClick = { state.update { resetPinLayoutSettings() } },
            )
        }

        AnimatedVisibility(
            visible = showFloating && active,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 14.dp)
                .offset { IntOffset(dragX.roundToInt(), dragY.roundToInt()) },
            enter = fadeIn() + scaleIn(initialScale = 0.88f),
            exit = fadeOut() + scaleOut(targetScale = 0.88f),
        ) {
            FloatingPinPreview(
                config = preview,
                wallpaperState = wallpaperState,
                collapsed = floatingCollapsed,
                onCollapsedChange = { floatingCollapsed = it },
                onSizeChanged = { floatingSize = it },
                onDrag = { dx, dy ->
                    if (containerSize != IntSize.Zero && floatingSize != IntSize.Zero) {
                        val minX = -(containerSize.width - floatingSize.width - edgePaddingPx * 2f)
                            .coerceAtLeast(0f)
                        val maxY = (containerSize.height - floatingSize.height - edgePaddingPx * 2f)
                            .coerceAtLeast(0f)
                        dragX = (dragX + dx).coerceIn(minX, 0f)
                        dragY = (dragY + dy).coerceIn(0f, maxY)
                    }
                },
            )
        }
    }
}

/** 滑出大示意图后浮在角落的迷你预览，可拖动、可收起成小胶囊。 */
@Composable
private fun FloatingPinPreview(
    config: PinLayoutPreviewConfig,
    wallpaperState: PinLayoutWallpaperState,
    collapsed: Boolean,
    onCollapsedChange: (Boolean) -> Unit,
    onSizeChanged: (IntSize) -> Unit,
    onDrag: (Float, Float) -> Unit,
) {
    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
            change.consume()
            onDrag(dragAmount.x, dragAmount.y)
        }
    }

    if (collapsed) {
        Box(
            Modifier
                .shadow(6.dp, RoundedCornerShape(999.dp))
                .clip(RoundedCornerShape(999.dp))
                .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.96f))
                .border(1.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(999.dp))
                .clickable(role = Role.Button) { onCollapsedChange(false) }
                .then(dragModifier)
                .semantics { contentDescription = "展开预览" }
                .onSizeChanged(onSizeChanged)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("预览", style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurface)
        }
        return
    }

    Box(
        Modifier
            .shadow(10.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.96f))
            .border(1.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(16.dp))
            .then(dragModifier)
            .onSizeChanged(onSizeChanged)
            .padding(5.dp),
    ) {
        PinLayoutPreviewCard(
            config = config,
            previewHeight = 176.dp,
            cornerRadius = 12.dp,
            showFallbackHint = false,
            fillWidth = false,
            wallpaperState = wallpaperState,
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(22.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0x99000000))
                .clickable(role = Role.Button) { onCollapsedChange(true) }
                .semantics { contentDescription = "收起预览" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(MiuixIcons.Close, "收起预览", Modifier.size(12.dp), tint = Color.White)
        }
    }
}

private fun signed(unit: String, value: Int): String =
    (if (value > 0) "+" else "") + "$value$unit"

private fun stepsOf(min: Int, max: Int, step: Int): Int =
    ((max - min) / step - 1).coerceAtLeast(0)

private fun roundToStep(value: Float, step: Int): Int =
    (kotlin.math.round(value / step) * step).toInt()

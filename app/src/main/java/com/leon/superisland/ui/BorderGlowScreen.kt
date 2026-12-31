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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.leon.superisland.settings.BorderGlowConfig
import com.leon.superisland.settings.FaceAnimationMode
import com.leon.superisland.ui.components.*
import com.leon.superisland.ui.preview.BORDER_GLOW_PREVIEW_HEADSUP
import com.leon.superisland.ui.preview.BORDER_GLOW_PREVIEW_MIDDLE
import com.leon.superisland.ui.preview.BORDER_GLOW_PREVIEW_SUPER_CAPSULE
import com.leon.superisland.ui.preview.BORDER_GLOW_PREVIEW_SUPER_EXPANDED
import com.leon.superisland.ui.preview.BorderGlowPreviewCard
import com.leon.superisland.ui.preview.rememberPinLayoutWallpaper
import java.util.Locale
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ColorPalette
import top.yukonga.miuix.kmp.basic.ColorPicker
import top.yukonga.miuix.kmp.basic.ColorSpace
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class BorderGlowEditTarget(val label: String, val previewMode: Int) {
    SUPER("超级岛", BORDER_GLOW_PREVIEW_SUPER_CAPSULE),
    EXPANDED("大卡片", BORDER_GLOW_PREVIEW_SUPER_EXPANDED),
    HEADSUP("悬浮通知", BORDER_GLOW_PREVIEW_HEADSUP),
    MIDDLE("中岛", BORDER_GLOW_PREVIEW_MIDDLE),
}

private data class ColorPickerRequest(
    val index: Int,
    val isNew: Boolean,
    val initialColor: Int,
)

/** 边框光影设置页：顶部实时预览 + 下滑横向悬浮预览窗 + 4 独立开关 + 分开配色 + 原生调色盘。 */
@Composable
fun BorderGlowScreen(state: SettingsUiState, active: Boolean = true) {
    val values = state.values
    val snapshot = values.borderGlow
    val separate = snapshot.colorMode == BorderGlowConfig.MODE_SEPARATE
    val middleAllowed = FaceAnimationMode.usesMiddle(values.mode)

    var editTarget by remember { mutableStateOf(BorderGlowEditTarget.SUPER) }
    var previewMode by remember { mutableIntStateOf(BORDER_GLOW_PREVIEW_SUPER_CAPSULE) }
    var pickerRequest by remember { mutableStateOf<ColorPickerRequest?>(null) }

    val scrollState = rememberScrollState()
    val wallpaperState = rememberPinLayoutWallpaper()
    val density = LocalDensity.current
    val floatingThresholdPx = remember(density) { with(density) { 180.dp.roundToPx() } }
    val showFloating by remember(floatingThresholdPx) {
        derivedStateOf { scrollState.value > floatingThresholdPx }
    }
    var floatingCollapsed by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var floatingSize by remember { mutableStateOf(IntSize.Zero) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val edgePaddingPx = remember(density) { with(density) { 14.dp.toPx() } }

    LaunchedEffect(active) {
        if (!active) pickerRequest = null
    }
    LaunchedEffect(showFloating) {
        if (!showFloating) floatingCollapsed = false
    }
    LaunchedEffect(containerSize, floatingSize) {
        if (containerSize == IntSize.Zero || floatingSize == IntSize.Zero) return@LaunchedEffect
        val minX = -(containerSize.width - floatingSize.width - edgePaddingPx * 2f).coerceAtLeast(0f)
        val maxY = (containerSize.height - floatingSize.height - edgePaddingPx * 2f).coerceAtLeast(0f)
        dragX = dragX.coerceIn(minX, 0f)
        dragY = dragY.coerceIn(0f, maxY)
    }

    val activeStyle: BorderGlowConfig.Style = when {
        !separate -> snapshot.unifiedStyle
        editTarget == BorderGlowEditTarget.SUPER -> snapshot.superStyle
        editTarget == BorderGlowEditTarget.EXPANDED -> snapshot.expandedCardStyle
        editTarget == BorderGlowEditTarget.HEADSUP -> snapshot.headsUpStyle
        else -> snapshot.middleStyle
    }

    fun saveStyle(updated: BorderGlowConfig.Style) {
        state.update {
            when {
                !separate -> setBorderGlowUnifiedStyle(updated)
                editTarget == BorderGlowEditTarget.SUPER -> setBorderGlowSuperStyle(updated)
                editTarget == BorderGlowEditTarget.EXPANDED -> setBorderGlowExpandedStyle(updated)
                editTarget == BorderGlowEditTarget.HEADSUP -> setBorderGlowHeadsUpStyle(updated)
                else -> setBorderGlowMiddleStyle(updated)
            }
        }
    }

    val previewModeLabel = when (previewMode) {
        BORDER_GLOW_PREVIEW_SUPER_CAPSULE -> "超级岛"
        BORDER_GLOW_PREVIEW_SUPER_EXPANDED -> "大卡片"
        BORDER_GLOW_PREVIEW_HEADSUP -> "悬浮通知"
        else -> "中岛"
    }

    Box(Modifier.fillMaxSize().onSizeChanged { containerSize = it }) {
        SettingsPage(scrollState = scrollState) {
            BorderGlowPreviewCard(
                mode = previewMode,
                onModeChange = { previewMode = it },
                superEnabled = snapshot.superEnabled,
                expandedEnabled = snapshot.expandedCardEnabled,
                headsUpEnabled = snapshot.headsUpEnabled,
                middleEnabled = snapshot.middleEnabled && middleAllowed,
                superStyle = snapshot.effectiveSuperStyle(),
                expandedStyle = snapshot.effectiveExpandedCardStyle(),
                headsUpStyle = snapshot.effectiveHeadsUpStyle(),
                middleStyle = snapshot.effectiveMiddleStyle(),
                wallpaperState = wallpaperState,
            )

            PreferenceGroup {
                SettingsSwitch(
                    title = "超级岛边框光影",
                    checked = snapshot.superEnabled,
                    onCheckedChange = { enabled ->
                        state.update { setBorderGlowSuperEnabled(enabled) }
                    },
                )
                SettingsDivider()
                SettingsSwitch(
                    title = "展开大卡片光影",
                    checked = snapshot.expandedCardEnabled,
                    onCheckedChange = { enabled ->
                        state.update { setBorderGlowExpandedEnabled(enabled) }
                    },
                )
                SettingsDivider()
                SettingsSwitch(
                    title = "悬浮通知光影",
                    checked = snapshot.headsUpEnabled,
                    onCheckedChange = { enabled ->
                        state.update { setBorderGlowHeadsUpEnabled(enabled) }
                    },
                )
                SettingsDivider()
                SettingsSwitch(
                    title = "中岛边框光影",
                    checked = snapshot.middleEnabled,
                    enabled = middleAllowed,
                    onCheckedChange = { enabled ->
                        state.update { setBorderGlowMiddleEnabled(enabled) }
                    },
                )
                SettingsDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "配色管理方式",
                        modifier = Modifier.weight(1f),
                        style = MiuixTheme.textStyles.main,
                    )
                    SegmentedChips(
                        options = listOf(
                            BorderGlowConfig.MODE_UNIFIED to "统一管理",
                            BorderGlowConfig.MODE_SEPARATE to "分开管理",
                        ),
                        selected = snapshot.colorMode,
                        onSelect = { mode ->
                            state.update { setBorderGlowColorMode(mode) }
                        },
                    )
                }
            }

            if (!middleAllowed) {
                SettingsNote("当前为“仅超级岛”模式，开启中岛边框光影需先切换为包含中岛的动画呈现方式。")
            } else {
                SettingsNote("悬浮通知光影仅作用于顶部弹出的悬浮通知横幅；展开大通知卡片与超级岛胶囊独立控制。")
            }

            if (separate) {
                PreferenceGroup {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            "分开管理对象",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                        )
                        SegmentedChips(
                            modifier = Modifier.fillMaxWidth(),
                            fillWidth = true,
                            options = BorderGlowEditTarget.entries.map { it.name to it.label },
                            selected = editTarget.name,
                            onSelect = { name ->
                                val next = BorderGlowEditTarget.valueOf(name)
                                editTarget = next
                                previewMode = next.previewMode
                            },
                        )
                    }
                }
            }

            SettingsSectionTitle("精选预设")
            PreferenceGroup {
                val presets = remember { BorderGlowConfig.presets() }
                val presetRows = remember(presets) { listOf(presets.take(4), presets.drop(4)) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presetRows.forEach { rowPresets ->
                        if (rowPresets.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                rowPresets.forEach { preset ->
                                    val selected = activeStyle.presetId == preset.id
                                    val shape = RoundedCornerShape(14.dp)
                                    Row(
                                        modifier = Modifier
                                            .clip(shape)
                                            .background(
                                                if (selected) MiuixTheme.colorScheme.primaryContainer
                                                else MiuixTheme.colorScheme.secondaryContainer,
                                            )
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) MiuixTheme.colorScheme.primary
                                                else MiuixTheme.colorScheme.dividerLine,
                                                shape = shape,
                                            )
                                            .clickable(role = Role.RadioButton) {
                                                saveStyle(
                                                    BorderGlowConfig.Style.fromPreset(
                                                        preset.id,
                                                        activeStyle.flowEnabled,
                                                        activeStyle.intensity,
                                                    ),
                                                )
                                            }
                                            .semantics { this.selected = selected }
                                            .padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        val presetColors = remember(preset.id) {
                                            val list = (0 until preset.colorCount()).map { Color(preset.colorAt(it)) }
                                            if (list.size == 1) listOf(list[0], list[0]) else list + list[0]
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Brush.sweepGradient(presetColors)),
                                        )
                                        Text(
                                            text = preset.title,
                                            style = MiuixTheme.textStyles.body2,
                                            color = if (selected) MiuixTheme.colorScheme.onPrimaryContainer
                                            else MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                        if (selected) {
                                            Icon(
                                                imageVector = MiuixIcons.Ok,
                                                contentDescription = "已选",
                                                modifier = Modifier.size(14.dp),
                                                tint = MiuixTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SettingsSectionTitle("多点自定义颜色（${activeStyle.colorCount()}/${BorderGlowConfig.MAX_COLORS}）")
            PreferenceGroup {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    val colors = activeStyle.colorsCopy()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        colors.forEachIndexed { index, colorInt ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier.size(46.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(Color(colorInt))
                                            .border(
                                                width = 1.5.dp,
                                                color = MiuixTheme.colorScheme.dividerLine,
                                                shape = CircleShape,
                                            )
                                            .clickable(role = Role.Button) {
                                                pickerRequest = ColorPickerRequest(
                                                    index = index,
                                                    isNew = false,
                                                    initialColor = colorInt,
                                                )
                                            },
                                    )
                                    if (colors.size > 1) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .align(Alignment.TopEnd)
                                                .clip(CircleShape)
                                                .background(MiuixTheme.colorScheme.secondaryContainer)
                                                .border(
                                                    width = 1.dp,
                                                    color = MiuixTheme.colorScheme.dividerLine,
                                                    shape = CircleShape,
                                                )
                                                .clickable(role = Role.Button) {
                                                    val remaining = colors.filterIndexed { idx, _ ->
                                                        idx != index
                                                    }.toIntArray()
                                                    if (remaining.isNotEmpty()) {
                                                        saveStyle(
                                                            BorderGlowConfig.Style.custom(
                                                                remaining,
                                                                activeStyle.flowEnabled,
                                                                activeStyle.intensity,
                                                            ),
                                                        )
                                                    }
                                                }
                                                .semantics { contentDescription = "删除色点" },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = MiuixIcons.Close,
                                                contentDescription = null,
                                                modifier = Modifier.size(11.dp),
                                                tint = MiuixTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = formatHex6(colorInt),
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        if (colors.size < BorderGlowConfig.MAX_COLORS) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.secondaryContainer)
                                        .border(
                                            width = 1.dp,
                                            color = MiuixTheme.colorScheme.dividerLine,
                                            shape = CircleShape,
                                        )
                                        .clickable(role = Role.Button) {
                                            pickerRequest = ColorPickerRequest(
                                                index = -1,
                                                isNew = true,
                                                initialColor = suggestedNewColor(colors),
                                            )
                                        }
                                        .semantics { contentDescription = "添加色点" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "+",
                                        style = MiuixTheme.textStyles.title4,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                Text(
                                    text = "添加",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "点击色点打开调色盘；超过 1 个色点可点右上角 × 直接删除；添加时由你自由选色。",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            SettingsSectionTitle("动效与强度")
            PreferenceGroup {
                SettingsSwitch(
                    title = "流光旋转",
                    checked = activeStyle.flowEnabled,
                    onCheckedChange = { enabled ->
                        saveStyle(
                            BorderGlowConfig.Style(
                                activeStyle.presetId,
                                activeStyle.colorsCopy(),
                                enabled,
                                activeStyle.intensity,
                            ),
                        )
                    },
                )
                SettingsDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "光影强度",
                        modifier = Modifier.weight(1f),
                        style = MiuixTheme.textStyles.main,
                    )
                    SegmentedChips(
                        options = listOf(
                            BorderGlowConfig.INTENSITY_SOFT to "柔和",
                            BorderGlowConfig.INTENSITY_STANDARD to "标准",
                            BorderGlowConfig.INTENSITY_VIVID to "醒目",
                        ),
                        selected = activeStyle.intensity,
                        onSelect = { intensity ->
                            saveStyle(
                                BorderGlowConfig.Style(
                                    activeStyle.presetId,
                                    activeStyle.colorsCopy(),
                                    activeStyle.flowEnabled,
                                    intensity,
                                ),
                            )
                        },
                    )
                }
            }

            SketchButton(
                text = "恢复默认边框光影",
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                onClick = {
                    state.update { resetBorderGlowSettings() }
                },
            )
        }

        AnimatedVisibility(
            visible = showFloating && active,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 10.dp, end = 14.dp)
                .offset { IntOffset(dragX.roundToInt(), dragY.roundToInt()) },
            enter = fadeIn() + scaleIn(initialScale = 0.88f),
            exit = fadeOut() + scaleOut(targetScale = 0.88f),
        ) {
            FloatingBorderGlowPreview(
                mode = previewMode,
                modeLabel = previewModeLabel,
                onCycleMode = {
                    previewMode = when (previewMode) {
                        BORDER_GLOW_PREVIEW_SUPER_CAPSULE -> BORDER_GLOW_PREVIEW_SUPER_EXPANDED
                        BORDER_GLOW_PREVIEW_SUPER_EXPANDED -> BORDER_GLOW_PREVIEW_HEADSUP
                        BORDER_GLOW_PREVIEW_HEADSUP -> BORDER_GLOW_PREVIEW_MIDDLE
                        else -> BORDER_GLOW_PREVIEW_SUPER_CAPSULE
                    }
                },
                snap = snapshot,
                middleAllowed = middleAllowed,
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

    val request = pickerRequest?.takeIf { active }
    if (request != null) {
        val colors = activeStyle.colorsCopy()
        ColorPointPickerDialog(
            initialColor = request.initialColor,
            isNew = request.isNew,
            allowDelete = !request.isNew && colors.size > 1,
            onApply = { picked ->
                val updated = if (request.isNew) {
                    colors + picked
                } else {
                    colors.copyOf().also { it[request.index] = picked }
                }
                saveStyle(
                    BorderGlowConfig.Style.custom(
                        updated,
                        activeStyle.flowEnabled,
                        activeStyle.intensity,
                    ),
                )
                pickerRequest = null
            },
            onDelete = {
                val remaining = colors.filterIndexed { idx, _ -> idx != request.index }.toIntArray()
                if (remaining.isNotEmpty()) {
                    saveStyle(
                        BorderGlowConfig.Style.custom(
                            remaining,
                            activeStyle.flowEnabled,
                            activeStyle.intensity,
                        ),
                    )
                }
                pickerRequest = null
            },
            onDismiss = { pickerRequest = null },
        )
    }
}

/** 滑出大预览后浮在右上角的横向悬浮实时预览小窗，支持拖动、切换形态和收起成小胶囊。 */
@Composable
private fun FloatingBorderGlowPreview(
    mode: Int,
    modeLabel: String,
    onCycleMode: () -> Unit,
    snap: BorderGlowConfig.Snapshot,
    middleAllowed: Boolean,
    wallpaperState: com.leon.superisland.ui.preview.PinLayoutWallpaperState,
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
            .width(214.dp)
            .shadow(10.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.96f))
            .border(1.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(16.dp))
            .then(dragModifier)
            .onSizeChanged(onSizeChanged)
            .padding(4.dp),
    ) {
        BorderGlowPreviewCard(
            mode = mode,
            onModeChange = null,
            superEnabled = snap.superEnabled,
            expandedEnabled = snap.expandedCardEnabled,
            headsUpEnabled = snap.headsUpEnabled,
            middleEnabled = snap.middleEnabled && middleAllowed,
            superStyle = snap.effectiveSuperStyle(),
            expandedStyle = snap.effectiveExpandedCardStyle(),
            headsUpStyle = snap.effectiveHeadsUpStyle(),
            middleStyle = snap.effectiveMiddleStyle(),
            wallpaperState = wallpaperState,
            compact = true,
            height = 92.dp,
            cornerRadius = 12.dp,
            showModeChips = false,
        )
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xAA000000))
                .clickable(role = Role.Button, onClick = onCycleMode)
                .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Text(
                text = modeLabel,
                style = MiuixTheme.textStyles.footnote2,
                color = Color.White,
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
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

@Composable
private fun SegmentedChips(
    options: List<Pair<String, String>>,
    selected: String,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.secondaryContainer)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, label) ->
            val isSelected = selected == value
            Box(
                modifier = Modifier
                    .then(if (fillWidth) Modifier.weight(1f) else Modifier.weight(1f, fill = false))
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) MiuixTheme.colorScheme.primary else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(value) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (isSelected) MiuixTheme.colorScheme.onPrimary
                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ColorPointPickerDialog(
    initialColor: Int,
    isNew: Boolean,
    allowDelete: Boolean,
    onApply: (Int) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedColorInt by remember(initialColor) {
        mutableIntStateOf(initialColor or 0xFF000000.toInt())
    }
    var hexInput by remember(initialColor) {
        mutableStateOf(formatHex6(selectedColorInt))
    }
    var hexInvalid by remember(initialColor) { mutableStateOf(false) }
    var pickerMode by remember { mutableIntStateOf(0) } // 0=二维调色板, 1=渐变滑块

    fun updateFromColor(argb: Int) {
        val normalized = argb or 0xFF000000.toInt()
        selectedColorInt = normalized
        hexInput = formatHex6(normalized)
        hexInvalid = false
    }

    val previewColor = Color(selectedColorInt)

    SketchDialog(
        show = true,
        title = if (isNew) "添加色点" else "编辑色点",
        summary = "请使用调色板、渐变条或输入 HEX 自由选择颜色",
        onDismiss = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(previewColor)
                    .border(1.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(12.dp)),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.secondaryContainer)
                    .border(
                        width = 1.dp,
                        color = if (hexInvalid) MiuixTheme.colorScheme.error
                        else MiuixTheme.colorScheme.dividerLine,
                        shape = RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                BasicTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val normalized = raw.uppercase(Locale.US).take(7)
                        hexInput = normalized
                        val parsed = parseHex6(normalized)
                        if (parsed != null) {
                            selectedColorInt = parsed
                            hexInvalid = false
                        } else {
                            hexInvalid = true
                        }
                    },
                    singleLine = true,
                    textStyle = MiuixTheme.textStyles.body1.copy(
                        color = MiuixTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            SegmentedChips(
                options = listOf("0" to "二维调色板", "1" to "彩虹渐变条"),
                selected = pickerMode.toString(),
                onSelect = { pickerMode = it.toInt() },
            )
        }

        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 196.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (pickerMode == 0) {
                ColorPalette(
                    color = previewColor,
                    onColorChanged = { picked -> updateFromColor(picked.toArgb()) },
                    modifier = Modifier.fillMaxWidth(),
                    rows = 7,
                    hueColumns = 12,
                    includeGrayColumn = true,
                    showPreview = false,
                    cornerRadius = 10.dp,
                    indicatorRadius = 8.dp,
                )
            } else {
                ColorPicker(
                    color = previewColor,
                    onColorChanged = { picked -> updateFromColor(picked.toArgb()) },
                    modifier = Modifier.fillMaxWidth(),
                    showPreview = false,
                    colorSpace = ColorSpace.HSV,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (allowDelete) {
                SketchButton(
                    text = "删除",
                    modifier = Modifier.weight(1f),
                    danger = true,
                    onClick = onDelete,
                )
            }
            SketchButton(
                text = "取消",
                modifier = Modifier.weight(1f),
                onClick = onDismiss,
            )
            SketchButton(
                text = if (isNew) "添加" else "确定",
                modifier = Modifier.weight(1f),
                primary = true,
                onClick = { onApply(selectedColorInt) },
            )
        }
    }
}

private fun suggestedNewColor(existing: IntArray): Int {
    val candidates = intArrayOf(
        0xFF38BDF8.toInt(),
        0xFFA855F7.toInt(),
        0xFFEC4899.toInt(),
        0xFFFFB36B.toInt(),
        0xFF5EEAD4.toInt(),
    )
    val used = existing.toSet()
    return candidates.firstOrNull { it !in used } ?: 0xFF8ED8FF.toInt()
}

private fun formatHex6(color: Int): String =
    String.format(Locale.US, "#%06X", color and 0xFFFFFF)

private fun parseHex6(raw: String): Int? {
    val hex = raw.trim().removePrefix("#")
    if (hex.length != 6) return null
    return try {
        Integer.parseInt(hex, 16) or 0xFF000000.toInt()
    } catch (_: NumberFormatException) {
        null
    }
}

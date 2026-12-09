package com.leon.superisland.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.leon.superisland.settings.PinLayoutConfig
import com.leon.superisland.ui.components.PreferenceGroup
import com.leon.superisland.ui.components.SettingsDivider
import com.leon.superisland.ui.components.SettingsPage
import com.leon.superisland.ui.components.SettingsSwitch
import com.leon.superisland.ui.components.SketchButton
import com.leon.superisland.ui.preview.PinLayoutPreviewCard
import com.leon.superisland.ui.preview.PinLayoutPreviewConfig
import java.util.Locale
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 数字密码界面布局：上方实时示意图，下方四个增量参数。
 *
 * 关闭总开关时滑块整体禁用，系统键盘与柔光玻璃键盘都保持原有表现。
 */
@Composable
fun PinLayoutScreen(state: SettingsUiState, active: Boolean = true) {
    val values = state.values
    var rowSpacing by remember { mutableIntStateOf(values.pinLayoutRowSpacingDp) }
    var heightDelta by remember { mutableIntStateOf(values.pinLayoutKeyboardHeightDeltaDp) }
    var horizontalMargin by remember { mutableIntStateOf(values.pinLayoutHorizontalMarginDp) }
    var radiusPercent by remember { mutableIntStateOf(values.pinLayoutButtonRadiusPercent) }

    // 页面重新进入或右上角重置后，把本地拖动值拉回已保存值。
    LaunchedEffect(values.pinLayoutRowSpacingDp, values.pinLayoutKeyboardHeightDeltaDp,
        values.pinLayoutHorizontalMarginDp, values.pinLayoutButtonRadiusPercent) {
        rowSpacing = values.pinLayoutRowSpacingDp
        heightDelta = values.pinLayoutKeyboardHeightDeltaDp
        horizontalMargin = values.pinLayoutHorizontalMarginDp
        radiusPercent = values.pinLayoutButtonRadiusPercent
    }

    val editable = values.pinLayoutEnabled
    val preview = PinLayoutPreviewConfig(
        enabled = values.pinLayoutEnabled,
        rowSpacingDeltaDp = rowSpacing,
        keyboardHeightDeltaDp = heightDelta,
        horizontalMarginDp = horizontalMargin,
        buttonRadiusPercent = radiusPercent,
        pinGlass = values.pinGlass,
    )

    SettingsPage {
        PinLayoutPreviewCard(preview)
        Spacer(Modifier.height(18.dp))
        PreferenceGroup {
            SettingsSwitch(
                title = "启用自定义布局",
                checked = values.pinLayoutEnabled,
                onCheckedChange = { state.update { setPinLayoutEnabled(it) } },
            )
        }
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
        }
        // 重置入口放在页面内，避开外层概览页右上角的“重启相关进程”。
        SketchButton(
            "恢复默认",
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            enabled = editable,
            onClick = { state.update { resetPinLayoutSettings() } },
        )
    }
}

private fun signed(unit: String, value: Int): String =
    (if (value > 0) "+" else "") + "$value$unit"

private fun stepsOf(min: Int, max: Int, step: Int): Int =
    ((max - min) / step - 1).coerceAtLeast(0)

private fun roundToStep(value: Float, step: Int): Int =
    (kotlin.math.round(value / step) * step).toInt()

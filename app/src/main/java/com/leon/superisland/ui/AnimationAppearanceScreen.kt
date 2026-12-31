package com.leon.superisland.ui

import androidx.compose.runtime.*
import com.leon.superisland.preview.PreviewConfiguration
import com.leon.superisland.settings.LockStyle
import com.leon.superisland.settings.FaceAnimationMode
import com.leon.superisland.settings.MaterialBackgroundMode
import com.leon.superisland.settings.MaterialStyle
import com.leon.superisland.settings.SettingsStore
import com.leon.superisland.ui.components.*
import com.leon.superisland.ui.preview.AnimationPreviewPanel
import com.leon.superisland.ui.preview.MiddleSizePreviewPanel
import com.leon.superisland.ui.components.SettingsSwitch

/** 集中管理共用外观，选择面板使用临时配置展示原生组件。 */
@Composable
fun AnimationAppearanceScreen(state: SettingsUiState, active: Boolean = true, onBorderGlow: () -> Unit = {}) {
    var choosing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(active) { if (!active) choosing = null }
    val values = state.values
    val definitions = mapOf(
        "glyph" to ("解锁成功图案" to listOf(SettingsStore.SUCCESS_GLYPH_MODE_SMILE to "笑脸", SettingsStore.SUCCESS_GLYPH_MODE_CHECK to "对勾", SettingsStore.SUCCESS_GLYPH_MODE_DYNAMIC_LOOP to "动态光环（人脸/指纹）")),
        "lock" to ("锁头样式" to listOf(LockStyle.CLASSIC to "经典", LockStyle.ROUNDED to "圆角")),
        "mode" to ("动画呈现方式" to listOf(FaceAnimationMode.SUPER_ONLY to "仅超级岛", FaceAnimationMode.MIDDLE_PLUS_SUPER to "中岛与超级岛", FaceAnimationMode.MIDDLE_ONLY to "仅中岛")),
        "material" to ("中岛质感" to listOf(MaterialStyle.SOFT_GLASS to "柔光玻璃", MaterialStyle.LIGHT_FROST to "轻透磨砂")),
        "background" to ("中岛明暗" to listOf(MaterialBackgroundMode.LIGHT to "浅色", MaterialBackgroundMode.DARK to "深色")),
    )
    val current = mapOf("glyph" to values.glyph, "lock" to values.lockStyle, "mode" to values.mode, "material" to values.material, "background" to values.background)
    SettingsPage {
        SettingsNote("以下设置同时应用于锁屏和应用锁")
        PreferenceGroup {
            SettingsLink("边框光影", value = values.borderGlowSummary(), summary = "自定义超级岛与中岛光影边框及流光效果", onClick = onBorderGlow)
            SettingsDivider()
            definitions.entries.forEachIndexed { index, (key, definition) ->
                if (index > 0) SettingsDivider()
                val disabled = values.mode == FaceAnimationMode.SUPER_ONLY && key in listOf("material", "background")
                SettingsLink(definition.first, value = definition.second.first { it.first == current[key] }.second,
                    summary = when {
                        disabled -> "使用中岛时可调整"
                        key == "lock" -> "用于超级岛左侧锁头"
                        key == "glyph" -> "按人脸或指纹来源播放对应循环动画"
                        else -> null
                    }, enabled = !disabled) { choosing = key }
            }
        }
        SettingsSectionTitle("尺寸")
        PreferenceGroup {
            val middleEnabled = FaceAnimationMode.usesMiddle(values.mode)
            SettingsLink("中岛大小", value = "${values.middleScalePercent}%",
                summary = if (middleEnabled) null else "使用中岛时可调整", enabled = middleEnabled) { choosing = "middle_size" }
            SettingsDivider()
            SettingsSlider("超级岛宽度", values.width, 80..140, 5, "%", enabled = FaceAnimationMode.allowsSuper(values.mode)) { state.update { setWidthPercent(it) } }
            SettingsDivider()
            SettingsSlider("图标边距调整", values.edge, -8..8, 1, "dp", "正值靠近外缘，负值靠近中心", enabled = FaceAnimationMode.allowsSuper(values.mode)) { state.update { setIconEdgeOffsetDp(it) } }
        }
        PreferenceGroup {
            SettingsSwitch(title = "在状态栏预览", checked = values.preview, enabled = FaceAnimationMode.allowsSuper(values.mode),
                onCheckedChange = { state.update { setDebugPreviewEnabled(it) } })
        }
    }
    if (active && choosing == "middle_size") {
        MiddleSizePreviewPanel(PreviewConfiguration.from(values, "middle_size"), values.middleScalePercent,
            onApply = { selected -> state.update { setMiddleScalePercent(selected) } },
            onDismiss = { choosing = null })
    }
    choosing?.takeIf { active && it != "middle_size" }?.let { key ->
        val definition = definitions.getValue(key)
        AnimationPreviewPanel(definition.first, PreviewConfiguration.from(values, key), definition.second, current.getValue(key), onApply = { selected ->
            state.update {
                when (key) {
                    "glyph" -> setSuccessGlyphMode(selected)
                    "lock" -> setLockStyle(selected)
                    "mode" -> setFaceAnimationMode(selected)
                    "material" -> setMaterialStyle(selected)
                    else -> setMaterialBackgroundMode(selected)
                }
            }
        }, onDismiss = { choosing = null })
    }
}

package com.leon.superisland.preview

import android.os.Bundle
import com.leon.superisland.ui.ModuleUiSettings
import com.leon.superisland.settings.MiddleIslandSize

/** 候选外观快照，只传递给预览实例。 */
data class PreviewConfiguration(val glyph: String, val mode: String, val material: String,
                                val background: String, val width: Int, val focus: String, val middleOnlyAutoCollapse: Boolean, val lockStyle: String,
                                val middleScalePercent: Int = MiddleIslandSize.DEFAULT_PERCENT,
                                val collapseMode: String = com.leon.superisland.settings.LockscreenCollapseMode.DEFAULT,
                                val desktopExitHoldMs: Long = 800L, val previewResult: String = "success",
                                val lockscreenSuccessHoldMs: Long = 0L) {
    fun toBundle() = Bundle().apply {
        putString("glyph", glyph); putString("mode", mode); putString("material", material)
        putString("background", background); putInt("widthPercent", width); putString("focus", focus)
        putBoolean("middleOnlyAutoCollapse", middleOnlyAutoCollapse)
        putString("lockStyle", lockStyle)
        putInt("middleScalePercent", MiddleIslandSize.normalize(middleScalePercent))
        putString("collapseMode", collapseMode); putLong("desktopExitHoldMs", desktopExitHoldMs)
        putString("previewResult", previewResult)
        putLong("lockscreen_success_hold_ms", lockscreenSuccessHoldMs.coerceIn(0L, 5000L))
    }

    companion object {
        fun from(values: ModuleUiSettings, focus: String) = PreviewConfiguration(values.glyph, values.mode, values.material, values.background, values.width, focus, values.middleOnlyAutoCollapse, values.lockStyle, values.middleScalePercent, values.collapseMode, values.lockHold, lockscreenSuccessHoldMs = values.lockscreenSuccessHoldMs)
    }
}

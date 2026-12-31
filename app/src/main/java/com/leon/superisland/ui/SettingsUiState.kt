package com.leon.superisland.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.leon.superisland.settings.AppThemeMode
import com.leon.superisland.settings.BorderGlowConfig
import com.leon.superisland.settings.SettingsStore
import com.leon.superisland.settings.MiddleIslandSize
import com.leon.superisland.diagnostics.DiagnosticLogStore

/** 为设置页面提供一次读取的完整配置，正式保存继续复用现有存储。 */
class SettingsUiState(val store: SettingsStore, private val diagnosticLogStore: DiagnosticLogStore) {
    var values by mutableStateOf(read())
        private set

    fun update(change: SettingsStore.() -> Unit) {
        val before = values
        store.change()
        reload()
        if (values.logs && before != values && before.logs == values.logs) {
            val previous = before.diagnosticValues()
            val changed = values.diagnosticValues().filter { (name, value) -> previous[name] != value }
            diagnosticLogStore.append("设置已更新", details = changed.map { (name, value) -> "$name：${previous[name]} → $value" })
        }
    }

    fun reload() { values = read() }

    private fun read() = ModuleUiSettings(
        enabled = store.isEnabled(), lockscreen = store.isLockscreenEnabled(),
        pinGlass = store.isPinGlassEnabled(), pinSwipe = store.isPinSwipeEnabled(),
        pinLayoutEnabled = store.isPinLayoutEnabled(),
        pinLayoutRowSpacingDp = store.getPinLayoutRowSpacingDp(),
        pinLayoutKeyboardHeightDeltaDp = store.getPinLayoutKeyboardHeightDeltaDp(),
        pinLayoutHorizontalMarginDp = store.getPinLayoutHorizontalMarginDp(),
        pinLayoutButtonRadiusPercent = store.getPinLayoutButtonRadiusPercent(),
        pinLayoutFollowPromptEnabled = store.isPinLayoutFollowPromptEnabled(),
        pinLayoutPromptHeightDeltaDp = store.getPinLayoutPromptHeightDeltaDp(),
        wallpaperBlurDisabled = store.isWallpaperBlurDisabled(),
        appLock = store.isAppLockEnabled(), logs = store.isDiagnosticEnabled(),
        preview = store.isDebugPreviewEnabled(), glyph = store.getSuccessGlyphMode(), lockStyle = store.getLockStyle(),
        mode = store.getFaceAnimationMode(), middleOnlyAutoCollapse = store.isMiddleOnlyAutoCollapseEnabled(),
        aodFingerprintMiddle = store.isAodFingerprintMiddleEnabled(), material = store.getMaterialStyle(),
        background = store.getMaterialBackgroundMode(), width = store.getWidthPercent(),
        edge = store.getIconEdgeOffsetDp(), lockHold = store.getDesktopExitHoldMs(), collapseMode = store.getLockscreenCollapseMode(),
        lockscreenSuccessHoldMs = store.getLockscreenSuccessHoldMs(),
        appHold = store.getAppLockExitHoldMs(), hideSuccess = store.isAppLockSuccessIslandHidden(),
        hideFingerprint = store.isFingerprintIslandHidden(), hideIcon = store.isLauncherIconHidden(),
        theme = store.getAppThemeMode(), middleScalePercent = store.getMiddleScalePercent(),
        borderGlow = store.getBorderGlowSnapshot(),
    )
}

/** 已保存配置的页面快照，临时预览配置由选择面板单独管理。 */
data class ModuleUiSettings(
    val enabled: Boolean, val lockscreen: Boolean, val pinGlass: Boolean, val pinSwipe: Boolean, val wallpaperBlurDisabled: Boolean,
    val pinLayoutEnabled: Boolean, val pinLayoutRowSpacingDp: Int, val pinLayoutKeyboardHeightDeltaDp: Int,
    val pinLayoutHorizontalMarginDp: Int, val pinLayoutButtonRadiusPercent: Int,
    val pinLayoutFollowPromptEnabled: Boolean,
    val pinLayoutPromptHeightDeltaDp: Int,
    val appLock: Boolean, val logs: Boolean,
    val preview: Boolean, val glyph: String, val lockStyle: String, val mode: String, val middleOnlyAutoCollapse: Boolean,
    val aodFingerprintMiddle: Boolean, val material: String,
    val background: String, val width: Int, val edge: Int, val lockHold: Long, val collapseMode: String,
    val appHold: Long, val hideSuccess: Boolean, val hideFingerprint: Boolean,
    val hideIcon: Boolean, val theme: AppThemeMode,
    val middleScalePercent: Int = MiddleIslandSize.DEFAULT_PERCENT,
    val lockscreenSuccessHoldMs: Long = 0L,
    val borderGlow: BorderGlowConfig.Snapshot = BorderGlowConfig.Snapshot.defaultSnapshot(),
) {
    fun borderGlowSummary(): String = borderGlow.summaryText()

    /** 日志只记录实际可调设置，排除租约和通信内部状态。 */
    fun diagnosticValues(): Map<String, Any> = mapOf(
        "模块总开关" to enabled, "锁屏动画" to lockscreen, "柔光玻璃键盘" to pinGlass, "滑动输入 PIN" to pinSwipe, "应用锁动画" to appLock,
        "数字密码布局" to pinLayoutEnabled, "PIN 行间距" to pinLayoutRowSpacingDp,
        "PIN 键盘高度" to pinLayoutKeyboardHeightDeltaDp, "PIN 左右边距" to pinLayoutHorizontalMarginDp,
        "PIN 按钮半径" to pinLayoutButtonRadiusPercent,
        "PIN 提示文字跟随键盘" to pinLayoutFollowPromptEnabled,
        "PIN 提示文字高度" to pinLayoutPromptHeightDeltaDp,
        "关闭锁屏壁纸模糊" to wallpaperBlurDisabled,
        "状态栏预览" to preview, "成功图案" to glyph, "锁头样式" to lockStyle, "动画呈现" to mode, "应用锁仅中岛自动收起" to middleOnlyAutoCollapse,
        "息屏指纹显示中岛" to aodFingerprintMiddle,
        "中岛大小" to middleScalePercent, "中岛质感" to material, "中岛明暗" to background, "宽度百分比" to width,
        "图标边距" to edge, "锁屏收起方式" to collapseMode, "桌面保留时长" to lockHold, "识别后保留时长" to lockscreenSuccessHoldMs, "应用锁保留时长" to appHold,
        "成功后隐藏" to hideSuccess, "指纹后隐藏" to hideFingerprint,
        "隐藏桌面图标" to hideIcon, "应用外观" to theme.title,
        "超级岛边框光影" to borderGlow.superEnabled,
        "展开大卡片边框光影" to borderGlow.expandedCardEnabled,
        "悬浮通知边框光影" to borderGlow.headsUpEnabled,
        "中岛边框光影" to borderGlow.middleEnabled,
        "边框配色管理" to borderGlow.colorMode,
        "边框统一样式" to borderGlow.unifiedStyle.serialize(),
        "超级岛边框样式" to borderGlow.superStyle.serialize(),
        "展开卡片边框样式" to borderGlow.expandedCardStyle.serialize(),
        "悬浮通知边框样式" to borderGlow.headsUpStyle.serialize(),
        "中岛边框样式" to borderGlow.middleStyle.serialize(),
    )
}

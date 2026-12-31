package com.leon.superisland.settings

import android.content.Context

/** 保存模块开关、超级岛外观设置和首次使用状态。 */
class SettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    init {
        synchronized(syncLock) {
            if (!preferences.getBoolean(KEY_LOCKSCREEN_COLLAPSE_MIGRATED, false)) {
                val editor = preferences.edit()
                if (getFaceAnimationMode() == FaceAnimationMode.MIDDLE_ONLY) {
                    val auto = isMiddleOnlyAutoCollapseEnabled()
                    editor.putString(KEY_LOCKSCREEN_COLLAPSE_MODE, if (auto) LockscreenCollapseMode.AFTER_RESULT else LockscreenCollapseMode.AFTER_DESKTOP)
                    if (!auto) editor.putLong(KEY_DESKTOP_EXIT_HOLD_MS, 0L)
                }
                editor.putLong(KEY_LOCKSCREEN_SUCCESS_HOLD_MS, 0L)
                    .putBoolean(KEY_LOCKSCREEN_COLLAPSE_MIGRATED, true).apply()
            }
            if (getSuccessGlyphMode() == SUCCESS_GLYPH_MODE_DYNAMIC_LOOP) {
                applyDynamicLoopHoldDefault()
            }
        }
    }

    /** 动态光环档成功时定格一帧，旧配置里的 0ms 会让定格根本看不见，这里补一次 600ms。 */
    private fun applyDynamicLoopHoldDefault() {
        if (preferences.getBoolean(KEY_DYNAMIC_LOOP_HOLD_MIGRATED, false)) return
        if (getLockscreenSuccessHoldMs() != 0L) return
        preferences.edit().putLong(KEY_LOCKSCREEN_SUCCESS_HOLD_MS, DYNAMIC_LOOP_HOLD_MS)
            .putBoolean(KEY_DYNAMIC_LOOP_HOLD_MIGRATED, true).apply()
    }

    fun hasAcceptedDisclaimer(): Boolean = preferences.getBoolean(KEY_DISCLAIMER, false)

    fun acceptDisclaimer() {
        preferences.edit().putBoolean(KEY_DISCLAIMER, true).apply()
        syncRemote()
    }

    fun isEnabled(): Boolean = preferences.getBoolean(KEY_ENABLED, false)

    /** 旧版本缺少锁屏独立键时，沿用已存在的锁屏动画能力。 */
    fun isLockscreenEnabled(): Boolean = preferences.getBoolean(KEY_LOCKSCREEN_ENABLED, true)

    /** 旧安装缺少该键时保持系统原有键盘。 */
    fun isPinGlassEnabled(): Boolean = preferences.getBoolean(KEY_PIN_GLASS_ENABLED, false)

    fun setPinGlassEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_PIN_GLASS_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取普通锁屏 PIN 滑动输入开关，旧安装默认关闭。 */
    fun isPinSwipeEnabled(): Boolean = preferences.getBoolean(KEY_PIN_SWIPE_ENABLED, false)

    fun setPinSwipeEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_PIN_SWIPE_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取数字密码界面布局开关，旧安装默认关闭并完全保留系统键盘。 */
    fun isPinLayoutEnabled(): Boolean =
        preferences.getBoolean(KEY_PIN_LAYOUT_ENABLED, PinLayoutConfig.DEFAULT_ENABLED)

    fun setPinLayoutEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_PIN_LAYOUT_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取数字键行间距增量，范围外的历史值按边界收敛。 */
    fun getPinLayoutRowSpacingDp(): Int = PinLayoutConfig.normalizeRowSpacing(
        preferences.getInt(KEY_PIN_LAYOUT_ROW_SPACING_DP, PinLayoutConfig.DEFAULT_ROW_SPACING_DP),
    )

    fun setPinLayoutRowSpacingDp(dp: Int) {
        preferences.edit()
            .putInt(KEY_PIN_LAYOUT_ROW_SPACING_DP, PinLayoutConfig.normalizeRowSpacing(dp))
            .apply()
        syncRemote()
    }

    /** 读取像素键盘高度增量，负值让键盘变矮并自然下沉。 */
    fun getPinLayoutKeyboardHeightDeltaDp(): Int = PinLayoutConfig.normalizeKeyboardHeightDelta(
        preferences.getInt(KEY_PIN_LAYOUT_HEIGHT_DELTA_DP, PinLayoutConfig.DEFAULT_KEYBOARD_HEIGHT_DELTA_DP),
    )

    fun setPinLayoutKeyboardHeightDeltaDp(dp: Int) {
        preferences.edit()
            .putInt(KEY_PIN_LAYOUT_HEIGHT_DELTA_DP, PinLayoutConfig.normalizeKeyboardHeightDelta(dp))
            .apply()
        syncRemote()
    }

    /** 读取数字键左右边距，正值把三列按键向中间收拢。 */
    fun getPinLayoutHorizontalMarginDp(): Int = PinLayoutConfig.normalizeHorizontalMargin(
        preferences.getInt(KEY_PIN_LAYOUT_HORIZONTAL_MARGIN_DP, PinLayoutConfig.DEFAULT_HORIZONTAL_MARGIN_DP),
    )

    fun setPinLayoutHorizontalMarginDp(dp: Int) {
        preferences.edit()
            .putInt(KEY_PIN_LAYOUT_HORIZONTAL_MARGIN_DP, PinLayoutConfig.normalizeHorizontalMargin(dp))
            .apply()
        syncRemote()
    }

    /** 读取按钮半径百分比，界面显示为 0.70 ~ 1.30。 */
    fun getPinLayoutButtonRadiusPercent(): Int = PinLayoutConfig.normalizeButtonRadiusPercent(
        preferences.getInt(KEY_PIN_LAYOUT_BUTTON_RADIUS_PERCENT, PinLayoutConfig.DEFAULT_BUTTON_RADIUS_PERCENT),
    )

    fun setPinLayoutButtonRadiusPercent(percent: Int) {
        preferences.edit()
            .putInt(KEY_PIN_LAYOUT_BUTTON_RADIUS_PERCENT, PinLayoutConfig.normalizeButtonRadiusPercent(percent))
            .apply()
        syncRemote()
    }

    /** 读取提示文字跟随键盘开关，旧安装默认关闭。 */
    fun isPinLayoutFollowPromptEnabled(): Boolean =
        preferences.getBoolean(KEY_PIN_LAYOUT_FOLLOW_PROMPT_ENABLED, PinLayoutConfig.DEFAULT_FOLLOW_PROMPT_ENABLED)

    fun setPinLayoutFollowPromptEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_PIN_LAYOUT_FOLLOW_PROMPT_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取提示文字手动高度增量，正值上移、负值下移。 */
    fun getPinLayoutPromptHeightDeltaDp(): Int = PinLayoutConfig.normalizePromptHeightDelta(
        preferences.getInt(KEY_PIN_LAYOUT_PROMPT_HEIGHT_DELTA_DP, PinLayoutConfig.DEFAULT_PROMPT_HEIGHT_DELTA_DP),
    )

    fun setPinLayoutPromptHeightDeltaDp(dp: Int) {
        preferences.edit()
            .putInt(KEY_PIN_LAYOUT_PROMPT_HEIGHT_DELTA_DP, PinLayoutConfig.normalizePromptHeightDelta(dp))
            .apply()
        syncRemote()
    }

    /** 一键恢复四个布局参数，不改变自定义布局总开关。 */
    fun resetPinLayoutSettings() {
        preferences.edit()
            .putInt(KEY_PIN_LAYOUT_ROW_SPACING_DP, PinLayoutConfig.DEFAULT_ROW_SPACING_DP)
            .putInt(KEY_PIN_LAYOUT_HEIGHT_DELTA_DP, PinLayoutConfig.DEFAULT_KEYBOARD_HEIGHT_DELTA_DP)
            .putInt(KEY_PIN_LAYOUT_HORIZONTAL_MARGIN_DP, PinLayoutConfig.DEFAULT_HORIZONTAL_MARGIN_DP)
            .putInt(KEY_PIN_LAYOUT_BUTTON_RADIUS_PERCENT, PinLayoutConfig.DEFAULT_BUTTON_RADIUS_PERCENT)
            .putInt(KEY_PIN_LAYOUT_PROMPT_HEIGHT_DELTA_DP, PinLayoutConfig.DEFAULT_PROMPT_HEIGHT_DELTA_DP)
            .apply()
        syncRemote()
    }

    /** 读取整个锁屏壁纸的模糊关闭开关，旧安装默认保留原样。 */
    fun isWallpaperBlurDisabled(): Boolean = preferences.getBoolean(KEY_WALLPAPER_BLUR_DISABLED, false)

    /** 保存锁屏壁纸模糊设置，并同步到目标进程。 */
    fun setWallpaperBlurDisabled(disabled: Boolean) {
        preferences.edit().putBoolean(KEY_WALLPAPER_BLUR_DISABLED, disabled).apply()
        syncRemote()
    }

    fun setLockscreenEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_LOCKSCREEN_ENABLED, enabled).apply()
        syncRemote()
    }

    fun getAppThemeMode(): AppThemeMode = AppThemeMode.fromStored(preferences.getString(KEY_THEME_MODE, null))

    fun setAppThemeMode(mode: AppThemeMode) {
        preferences.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun setEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取应用锁独立开关，升级后的默认值为关闭。 */
    fun isAppLockEnabled(): Boolean = preferences.getBoolean(KEY_APP_LOCK_ENABLED, false)

    fun setAppLockEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取应用锁成功后隐藏超级岛的独立开关。 */
    fun isAppLockSuccessIslandHidden(): Boolean =
        preferences.getBoolean(KEY_APP_LOCK_SUCCESS_ISLAND_HIDDEN, false)

    fun setAppLockSuccessIslandHidden(hidden: Boolean) {
        preferences.edit().putBoolean(KEY_APP_LOCK_SUCCESS_ISLAND_HIDDEN, hidden).apply()
        syncRemote()
    }

    fun getAppLockExitHoldMs(): Long = preferences.getLong(KEY_APP_LOCK_EXIT_HOLD_MS, 800L)
        .coerceIn(0L, 5_000L)

    fun setAppLockExitHoldMs(holdMs: Long) {
        preferences.edit().putLong(KEY_APP_LOCK_EXIT_HOLD_MS, holdMs.coerceIn(0L, 5_000L)).apply()
        syncRemote()
    }

    fun isDiagnosticEnabled(): Boolean = preferences.getBoolean(KEY_DIAGNOSTIC, false)

    fun setDiagnosticEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_DIAGNOSTIC, enabled).apply()
        syncRemote()
    }

    fun isDebugPreviewEnabled(): Boolean =
        preferences.getBoolean(KEY_DEBUG_PREVIEW_ENABLED, false)

    fun setDebugPreviewEnabled(enabled: Boolean) {
        preferences.edit()
            .putBoolean(KEY_DEBUG_PREVIEW_ENABLED, enabled)
            .putLong(KEY_DEBUG_PREVIEW_LEASE_UNTIL, if (enabled) {
                preferences.getLong(KEY_DEBUG_PREVIEW_LEASE_UNTIL, 0L)
            } else {
                0L
            })
            .apply()
        syncRemote()
    }

    /** 在设置应用前台期间续租预览状态，避免应用异常退出后预览残留。 */
    fun refreshDebugPreviewLease(nowMs: Long = System.currentTimeMillis()) {
        val leaseUntil = if (isDebugPreviewEnabled()) {
            nowMs + DEBUG_PREVIEW_LEASE_MS
        } else {
            0L
        }
        preferences.edit().putLong(KEY_DEBUG_PREVIEW_LEASE_UNTIL, leaseUntil).apply()
        syncRemote()
    }

    fun clearDebugPreviewLease() {
        preferences.edit().putLong(KEY_DEBUG_PREVIEW_LEASE_UNTIL, 0L).apply()
        syncRemote()
    }

    /** 读取中岛比例；旧配置或读取异常使用默认值。 */
    fun getMiddleScalePercent(): Int = try {
        MiddleIslandSize.normalize(preferences.getInt(KEY_MIDDLE_SCALE_PERCENT, MiddleIslandSize.DEFAULT_PERCENT))
    } catch (_: Throwable) {
        MiddleIslandSize.DEFAULT_PERCENT
    }

    /** 保存中岛比例并同步到目标进程。 */
    fun setMiddleScalePercent(percent: Int) {
        preferences.edit().putInt(KEY_MIDDLE_SCALE_PERCENT, MiddleIslandSize.normalize(percent)).apply()
        syncRemote()
    }

    fun getWidthPercent(): Int = preferences.getInt(KEY_WIDTH_PERCENT, DEFAULT_WIDTH_PERCENT)
        .coerceIn(MIN_WIDTH_PERCENT, MAX_WIDTH_PERCENT)

    fun setWidthPercent(percent: Int) {
        preferences.edit()
            .putInt(KEY_WIDTH_PERCENT, percent.coerceIn(MIN_WIDTH_PERCENT, MAX_WIDTH_PERCENT))
            .apply()
        syncRemote()
    }

    fun getIconEdgeOffsetDp(): Int = preferences.getInt(
        KEY_ICON_EDGE_OFFSET_DP,
        DEFAULT_ICON_EDGE_OFFSET_DP,
    ).coerceIn(MIN_ICON_EDGE_OFFSET_DP, MAX_ICON_EDGE_OFFSET_DP)

    fun setIconEdgeOffsetDp(offsetDp: Int) {
        preferences.edit()
            .putInt(
                KEY_ICON_EDGE_OFFSET_DP,
                offsetDp.coerceIn(MIN_ICON_EDGE_OFFSET_DP, MAX_ICON_EDGE_OFFSET_DP),
            )
            .apply()
        syncRemote()
    }

    /** 读取进入桌面后的超级岛保留时长，并限制在允许范围内。 */
    fun getDesktopExitHoldMs(): Long = preferences.getLong(
        KEY_DESKTOP_EXIT_HOLD_MS,
        DEFAULT_DESKTOP_EXIT_HOLD_MS,
    ).coerceIn(MIN_DESKTOP_EXIT_HOLD_MS, MAX_DESKTOP_EXIT_HOLD_MS)

    /** 保存进入桌面后的超级岛保留时长，并同步到目标进程。 */
    fun setDesktopExitHoldMs(holdMs: Long) {
        preferences.edit()
            .putLong(
                KEY_DESKTOP_EXIT_HOLD_MS,
                holdMs.coerceIn(MIN_DESKTOP_EXIT_HOLD_MS, MAX_DESKTOP_EXIT_HOLD_MS),
            )
            .apply()
        syncRemote()
    }

    /** 读取锁屏收起方式，缺失或读取异常沿用原有桌面收起。 */
    fun getLockscreenCollapseMode(): String = try {
        LockscreenCollapseMode.normalize(preferences.getString(KEY_LOCKSCREEN_COLLAPSE_MODE, LockscreenCollapseMode.DEFAULT))
    } catch (_: Throwable) { LockscreenCollapseMode.DEFAULT }

    /** 读取成功和失败共用的额外保留时长，沿用旧配置名称兼容已保存的值。 */
    fun getLockscreenSuccessHoldMs(): Long = try {
        preferences.getLong(KEY_LOCKSCREEN_SUCCESS_HOLD_MS, 0L).coerceIn(0L, 5_000L)
    } catch (_: Throwable) { 0L }

    /** 一次保存收起方式和两种保留时长，再发布完整配置。 */
    fun setLockscreenCollapse(mode: String, holdMs: Long, successHoldMs: Long = getLockscreenSuccessHoldMs()) {
        synchronized(syncLock) {
            preferences.edit().putString(KEY_LOCKSCREEN_COLLAPSE_MODE, LockscreenCollapseMode.normalize(mode))
                .putLong(KEY_DESKTOP_EXIT_HOLD_MS, holdMs.coerceIn(MIN_DESKTOP_EXIT_HOLD_MS, MAX_DESKTOP_EXIT_HOLD_MS))
                .putLong(KEY_LOCKSCREEN_SUCCESS_HOLD_MS, successHoldMs.coerceIn(0L, 5_000L)).apply()
            syncRemote()
        }
    }

    /** 读取指纹解锁后的超级岛显示开关。 */
    fun isFingerprintIslandHidden(): Boolean =
        preferences.getBoolean(KEY_FINGERPRINT_ISLAND_HIDDEN, DEFAULT_FINGERPRINT_ISLAND_HIDDEN)

    /** 保存指纹解锁后的超级岛显示开关，并同步到目标进程。 */
    fun setFingerprintIslandHidden(hidden: Boolean) {
        preferences.edit().putBoolean(KEY_FINGERPRINT_ISLAND_HIDDEN, hidden).apply()
        syncRemote()
    }

    /** 读取锁头样式，缺失或未知值使用经典样式。 */
    fun getLockStyle(): String = LockStyle.normalize(
        preferences.getString(KEY_LOCK_STYLE, LockStyle.DEFAULT),
    )

    /** 保存锁头样式并同步到目标进程。 */
    fun setLockStyle(style: String) {
        preferences.edit().putString(KEY_LOCK_STYLE, LockStyle.normalize(style)).apply()
        syncRemote()
    }

    fun getSuccessGlyphMode(): String =
        normalizeSuccessGlyphMode(preferences.getString(KEY_SUCCESS_GLYPH_MODE, DEFAULT_SUCCESS_GLYPH_MODE))

    fun setSuccessGlyphMode(mode: String) {
        preferences.edit().putString(KEY_SUCCESS_GLYPH_MODE, normalizeSuccessGlyphMode(mode)).apply()
        if (normalizeSuccessGlyphMode(mode) == SUCCESS_GLYPH_MODE_DYNAMIC_LOOP) applyDynamicLoopHoldDefault()
        syncRemote()
    }

    private fun normalizeSuccessGlyphMode(mode: String?): String = when (mode) {
        SUCCESS_GLYPH_MODE_CHECK -> SUCCESS_GLYPH_MODE_CHECK
        SUCCESS_GLYPH_MODE_DYNAMIC_LOOP, SUCCESS_GLYPH_MODE_LEGACY_DYNAMIC_LOOP -> SUCCESS_GLYPH_MODE_DYNAMIC_LOOP
        else -> SUCCESS_GLYPH_MODE_SMILE
    }

    /** 读取人脸解锁动画模式；未知值回退到中岛与超级岛组合模式。 */
    fun getFaceAnimationMode(): String = FaceAnimationMode.normalize(
        preferences.getString(KEY_FACE_ANIMATION_MODE, FaceAnimationMode.DEFAULT),
    )

    /** 保存人脸解锁动画模式，并同步到目标进程。 */
    fun setFaceAnimationMode(mode: String) {
        preferences.edit()
            .putString(KEY_FACE_ANIMATION_MODE, FaceAnimationMode.normalize(mode))
            .apply()
        syncRemote()
    }

    /** 读取仅中岛结果播放后的自动收起设置。 */
    fun isMiddleOnlyAutoCollapseEnabled(): Boolean =
        preferences.getBoolean(KEY_MIDDLE_ONLY_AUTO_COLLAPSE_ENABLED, true)

    /** 保存并同步仅中岛自动收起设置。 */
    fun setMiddleOnlyAutoCollapseEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_MIDDLE_ONLY_AUTO_COLLAPSE_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取息屏指纹解锁显示中岛设置，默认关闭。 */
    fun isAodFingerprintMiddleEnabled(): Boolean =
        preferences.getBoolean(KEY_AOD_FINGERPRINT_MIDDLE_ENABLED, false)

    /** 保存并同步息屏指纹解锁显示中岛设置。 */
    fun setAodFingerprintMiddleEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_AOD_FINGERPRINT_MIDDLE_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取自定义人脸中岛的材质风格。 */
    fun getMaterialStyle(): String = MaterialStyle.normalize(
        preferences.getString(KEY_MATERIAL_STYLE, MaterialStyle.DEFAULT),
    )

    /** 保存材质风格，并同步到目标进程。 */
    fun setMaterialStyle(style: String) {
        preferences.edit()
            .putString(KEY_MATERIAL_STYLE, MaterialStyle.normalize(style))
            .apply()
        syncRemote()
    }

    /** 读取固定的中岛背景明暗模式。 */
    fun getMaterialBackgroundMode(): String = MaterialBackgroundMode.normalize(
        preferences.getString(KEY_MATERIAL_BACKGROUND_MODE, MaterialBackgroundMode.DEFAULT),
    )

    /** 保存中岛背景选择，并同步到目标进程。 */
    fun setMaterialBackgroundMode(mode: String) {
        preferences.edit()
            .putString(KEY_MATERIAL_BACKGROUND_MODE, MaterialBackgroundMode.normalize(mode))
            .apply()
        syncRemote()
    }

    /** 读取超级岛边框光影开关。 */
    fun isBorderGlowSuperEnabled(): Boolean =
        preferences.getBoolean(KEY_BORDER_GLOW_SUPER_ENABLED, false)

    fun setBorderGlowSuperEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_BORDER_GLOW_SUPER_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取中岛边框光影开关。 */
    fun isBorderGlowMiddleEnabled(): Boolean =
        preferences.getBoolean(KEY_BORDER_GLOW_MIDDLE_ENABLED, false)

    fun setBorderGlowMiddleEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_BORDER_GLOW_MIDDLE_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取展开大卡片边框光影开关。 */
    fun isBorderGlowExpandedEnabled(): Boolean =
        preferences.getBoolean(KEY_BORDER_GLOW_EXPANDED_ENABLED, false)

    fun setBorderGlowExpandedEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_BORDER_GLOW_EXPANDED_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取顶部悬浮通知横幅光影开关。 */
    fun isBorderGlowHeadsUpEnabled(): Boolean =
        preferences.getBoolean(KEY_BORDER_GLOW_HEADSUP_ENABLED, false)

    fun setBorderGlowHeadsUpEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_BORDER_GLOW_HEADSUP_ENABLED, enabled).apply()
        syncRemote()
    }

    /** 读取配色管理方式：统一管理或分开管理。 */
    fun getBorderGlowColorMode(): String = BorderGlowConfig.normalizeMode(
        preferences.getString(KEY_BORDER_GLOW_COLOR_MODE, BorderGlowConfig.MODE_UNIFIED),
    )

    /** 切换配色管理方式；首次切到分开管理时继承当前统一配置，之后分别保留各套样式。 */
    fun setBorderGlowColorMode(mode: String) {
        val normalized = BorderGlowConfig.normalizeMode(mode)
        val editor = preferences.edit().putString(KEY_BORDER_GLOW_COLOR_MODE, normalized)
        if (normalized == BorderGlowConfig.MODE_SEPARATE &&
            !preferences.getBoolean(KEY_BORDER_GLOW_SEPARATE_INITIALIZED, false)
        ) {
            val currentUnified = getBorderGlowUnifiedStyle().serialize()
            editor.putString(KEY_BORDER_GLOW_SUPER_STYLE, currentUnified)
                .putString(KEY_BORDER_GLOW_EXPANDED_STYLE, currentUnified)
                .putString(KEY_BORDER_GLOW_HEADSUP_STYLE, currentUnified)
                .putString(KEY_BORDER_GLOW_MIDDLE_STYLE, currentUnified)
                .putBoolean(KEY_BORDER_GLOW_SEPARATE_INITIALIZED, true)
        }
        editor.apply()
        syncRemote()
    }

    fun getBorderGlowUnifiedStyle(): BorderGlowConfig.Style =
        BorderGlowConfig.Style.parse(preferences.getString(KEY_BORDER_GLOW_UNIFIED_STYLE, null))

    fun setBorderGlowUnifiedStyle(style: BorderGlowConfig.Style) {
        preferences.edit().putString(KEY_BORDER_GLOW_UNIFIED_STYLE, style.serialize()).apply()
        syncRemote()
    }

    private fun readBorderStyle(key: String): BorderGlowConfig.Style {
        if (!preferences.contains(key)) {
            return if (preferences.contains(KEY_BORDER_GLOW_UNIFIED_STYLE)) {
                getBorderGlowUnifiedStyle()
            } else {
                BorderGlowConfig.Style.defaultStyle()
            }
        }
        return BorderGlowConfig.Style.parse(preferences.getString(key, null))
    }

    private fun writeBorderStyle(key: String, style: BorderGlowConfig.Style) {
        preferences.edit()
            .putString(key, style.serialize())
            .putBoolean(KEY_BORDER_GLOW_SEPARATE_INITIALIZED, true)
            .apply()
        syncRemote()
    }

    fun getBorderGlowSuperStyle(): BorderGlowConfig.Style = readBorderStyle(KEY_BORDER_GLOW_SUPER_STYLE)

    fun setBorderGlowSuperStyle(style: BorderGlowConfig.Style) = writeBorderStyle(KEY_BORDER_GLOW_SUPER_STYLE, style)

    fun getBorderGlowExpandedStyle(): BorderGlowConfig.Style = readBorderStyle(KEY_BORDER_GLOW_EXPANDED_STYLE)

    fun setBorderGlowExpandedStyle(style: BorderGlowConfig.Style) = writeBorderStyle(KEY_BORDER_GLOW_EXPANDED_STYLE, style)

    fun getBorderGlowHeadsUpStyle(): BorderGlowConfig.Style = readBorderStyle(KEY_BORDER_GLOW_HEADSUP_STYLE)

    fun setBorderGlowHeadsUpStyle(style: BorderGlowConfig.Style) = writeBorderStyle(KEY_BORDER_GLOW_HEADSUP_STYLE, style)

    fun getBorderGlowMiddleStyle(): BorderGlowConfig.Style = readBorderStyle(KEY_BORDER_GLOW_MIDDLE_STYLE)

    fun setBorderGlowMiddleStyle(style: BorderGlowConfig.Style) = writeBorderStyle(KEY_BORDER_GLOW_MIDDLE_STYLE, style)

    fun getBorderGlowSnapshot(): BorderGlowConfig.Snapshot = BorderGlowConfig.Snapshot(
        isBorderGlowSuperEnabled(),
        isBorderGlowExpandedEnabled(),
        isBorderGlowHeadsUpEnabled(),
        isBorderGlowMiddleEnabled(),
        getBorderGlowColorMode(),
        getBorderGlowUnifiedStyle(),
        getBorderGlowSuperStyle(),
        getBorderGlowExpandedStyle(),
        getBorderGlowHeadsUpStyle(),
        getBorderGlowMiddleStyle(),
    )

    fun resetBorderGlowSettings() {
        val defaultStyle = BorderGlowConfig.Style.defaultStyle().serialize()
        preferences.edit()
            .putBoolean(KEY_BORDER_GLOW_SUPER_ENABLED, false)
            .putBoolean(KEY_BORDER_GLOW_EXPANDED_ENABLED, false)
            .putBoolean(KEY_BORDER_GLOW_HEADSUP_ENABLED, false)
            .putBoolean(KEY_BORDER_GLOW_MIDDLE_ENABLED, false)
            .putString(KEY_BORDER_GLOW_COLOR_MODE, BorderGlowConfig.MODE_UNIFIED)
            .putString(KEY_BORDER_GLOW_UNIFIED_STYLE, defaultStyle)
            .putString(KEY_BORDER_GLOW_SUPER_STYLE, defaultStyle)
            .putString(KEY_BORDER_GLOW_EXPANDED_STYLE, defaultStyle)
            .putString(KEY_BORDER_GLOW_HEADSUP_STYLE, defaultStyle)
            .putString(KEY_BORDER_GLOW_MIDDLE_STYLE, defaultStyle)
            .putBoolean(KEY_BORDER_GLOW_SEPARATE_INITIALIZED, false)
            .apply()
        syncRemote()
    }

    /** 请求系统界面组件显示一次原生 face_recognition 诊断条目。 */
    fun requestNativeFacePreview(nowMs: Long = System.currentTimeMillis()) {
        val nextRequest = preferences.getLong(KEY_NATIVE_FACE_PREVIEW_REQUEST, 0L) + 1L
        preferences.edit()
            .putLong(KEY_NATIVE_FACE_PREVIEW_REQUEST, nextRequest)
            .putLong(KEY_NATIVE_FACE_PREVIEW_UNTIL_MS, nowMs + NATIVE_FACE_PREVIEW_DURATION_MS)
            .apply()
        syncRemote()
    }

    /** 请求模块使用组件原生素材显示一次本地中岛预览。 */
    fun requestLocalFacePreview(nowMs: Long = System.currentTimeMillis()) {
        val nextRequest = preferences.getLong(KEY_LOCAL_FACE_PREVIEW_REQUEST, 0L) + 1L
        preferences.edit()
            .putLong(KEY_LOCAL_FACE_PREVIEW_REQUEST, nextRequest)
            .putLong(KEY_LOCAL_FACE_PREVIEW_UNTIL_MS, nowMs + LOCAL_FACE_PREVIEW_DURATION_MS)
            .apply()
        syncRemote()
    }

    fun resetSuperIslandSettings() {
        preferences.edit()
            .putInt(KEY_WIDTH_PERCENT, DEFAULT_WIDTH_PERCENT)
            .putInt(KEY_MIDDLE_SCALE_PERCENT, MiddleIslandSize.DEFAULT_PERCENT)
            .putInt(KEY_ICON_EDGE_OFFSET_DP, DEFAULT_ICON_EDGE_OFFSET_DP)
            .putLong(KEY_DESKTOP_EXIT_HOLD_MS, DEFAULT_DESKTOP_EXIT_HOLD_MS)
            .putString(KEY_LOCKSCREEN_COLLAPSE_MODE, LockscreenCollapseMode.DEFAULT)
            .putLong(KEY_LOCKSCREEN_SUCCESS_HOLD_MS, 0L)
            .putBoolean(KEY_LOCKSCREEN_COLLAPSE_MIGRATED, true)
            .putLong(KEY_APP_LOCK_EXIT_HOLD_MS, 800L)
            .putBoolean(KEY_APP_LOCK_SUCCESS_ISLAND_HIDDEN, false)
            .putBoolean(KEY_FINGERPRINT_ISLAND_HIDDEN, DEFAULT_FINGERPRINT_ISLAND_HIDDEN)
            .putString(KEY_SUCCESS_GLYPH_MODE, DEFAULT_SUCCESS_GLYPH_MODE)
            .putString(KEY_LOCK_STYLE, LockStyle.DEFAULT)
            .putString(KEY_FACE_ANIMATION_MODE, FaceAnimationMode.DEFAULT)
            .putBoolean(KEY_MIDDLE_ONLY_AUTO_COLLAPSE_ENABLED, true)
            .putBoolean(KEY_AOD_FINGERPRINT_MIDDLE_ENABLED, false)
            .putString(KEY_MATERIAL_STYLE, MaterialStyle.DEFAULT)
            .putString(KEY_MATERIAL_BACKGROUND_MODE, MaterialBackgroundMode.DEFAULT)
            .putBoolean(KEY_BORDER_GLOW_SUPER_ENABLED, false)
            .putBoolean(KEY_BORDER_GLOW_EXPANDED_ENABLED, false)
            .putBoolean(KEY_BORDER_GLOW_HEADSUP_ENABLED, false)
            .putBoolean(KEY_BORDER_GLOW_MIDDLE_ENABLED, false)
            .putString(KEY_BORDER_GLOW_COLOR_MODE, BorderGlowConfig.MODE_UNIFIED)
            .putString(KEY_BORDER_GLOW_UNIFIED_STYLE, BorderGlowConfig.Style.defaultStyle().serialize())
            .putString(KEY_BORDER_GLOW_SUPER_STYLE, BorderGlowConfig.Style.defaultStyle().serialize())
            .putString(KEY_BORDER_GLOW_EXPANDED_STYLE, BorderGlowConfig.Style.defaultStyle().serialize())
            .putString(KEY_BORDER_GLOW_HEADSUP_STYLE, BorderGlowConfig.Style.defaultStyle().serialize())
            .putString(KEY_BORDER_GLOW_MIDDLE_STYLE, BorderGlowConfig.Style.defaultStyle().serialize())
            .putBoolean(KEY_BORDER_GLOW_SEPARATE_INITIALIZED, false)
            .apply()
        syncRemote()
    }

    fun isLauncherIconHidden(): Boolean = preferences.getBoolean(KEY_LAUNCHER_HIDDEN, false)

    fun setLauncherIconHidden(hidden: Boolean) {
        preferences.edit().putBoolean(KEY_LAUNCHER_HIDDEN, hidden).apply()
    }

    fun shouldShowHomeTooltip(): Boolean = preferences.getString(KEY_TOOLTIP_VERSION, null) != TOOLTIP_VERSION

    fun markHomeTooltipShown() {
        preferences.edit().putString(KEY_TOOLTIP_VERSION, TOOLTIP_VERSION).apply()
    }

    fun syncRemote() = synchronized(syncLock) {
        RemoteSettingsBridge.sync(
            RemoteSettingsBridge.SettingsSnapshot(
                disclaimerAccepted = hasAcceptedDisclaimer(),
                enabled = isEnabled(),
                lockscreenEnabled = isLockscreenEnabled(),
                pinGlassEnabled = isPinGlassEnabled(),
                pinSwipeEnabled = isPinSwipeEnabled(),
                pinLayoutEnabled = isPinLayoutEnabled(),
                pinLayoutRowSpacingDp = getPinLayoutRowSpacingDp(),
                pinLayoutKeyboardHeightDeltaDp = getPinLayoutKeyboardHeightDeltaDp(),
                pinLayoutHorizontalMarginDp = getPinLayoutHorizontalMarginDp(),
                pinLayoutButtonRadiusPercent = getPinLayoutButtonRadiusPercent(),
                pinLayoutFollowPromptEnabled = isPinLayoutFollowPromptEnabled(),
                pinLayoutPromptHeightDeltaDp = getPinLayoutPromptHeightDeltaDp(),
                wallpaperBlurDisabled = isWallpaperBlurDisabled(),
                appLockEnabled = isAppLockEnabled(),
                appLockExitHoldMs = getAppLockExitHoldMs(),
                appLockSuccessIslandHidden = isAppLockSuccessIslandHidden(),
                diagnosticEnabled = isDiagnosticEnabled(),
                debugPreviewEnabled = isDebugPreviewEnabled(),
                debugPreviewLeaseUntil = preferences.getLong(KEY_DEBUG_PREVIEW_LEASE_UNTIL, 0L),
                widthPercent = getWidthPercent(),
                middleScalePercent = getMiddleScalePercent(),
                iconEdgeOffsetDp = getIconEdgeOffsetDp(),
                desktopExitHoldMs = getDesktopExitHoldMs(),
                lockscreenCollapseMode = getLockscreenCollapseMode(),
                lockscreenSuccessHoldMs = getLockscreenSuccessHoldMs(),
                fingerprintIslandHidden = isFingerprintIslandHidden(),
                successGlyphMode = getSuccessGlyphMode(),
                lockStyle = getLockStyle(),
                faceAnimationMode = getFaceAnimationMode(),
                middleOnlyAutoCollapseEnabled = isMiddleOnlyAutoCollapseEnabled(),
                aodFingerprintMiddleEnabled = isAodFingerprintMiddleEnabled(),
                materialStyle = getMaterialStyle(),
                materialBackgroundMode = getMaterialBackgroundMode(),
                borderGlowSuperEnabled = isBorderGlowSuperEnabled(),
                borderGlowExpandedEnabled = isBorderGlowExpandedEnabled(),
                borderGlowHeadsUpEnabled = isBorderGlowHeadsUpEnabled(),
                borderGlowMiddleEnabled = isBorderGlowMiddleEnabled(),
                borderGlowColorMode = getBorderGlowColorMode(),
                borderGlowUnifiedStyle = getBorderGlowUnifiedStyle().serialize(),
                borderGlowSuperStyle = getBorderGlowSuperStyle().serialize(),
                borderGlowExpandedStyle = getBorderGlowExpandedStyle().serialize(),
                borderGlowHeadsUpStyle = getBorderGlowHeadsUpStyle().serialize(),
                borderGlowMiddleStyle = getBorderGlowMiddleStyle().serialize(),
                nativeFacePreviewRequest = preferences.getLong(KEY_NATIVE_FACE_PREVIEW_REQUEST, 0L),
                nativeFacePreviewUntilMs = preferences.getLong(KEY_NATIVE_FACE_PREVIEW_UNTIL_MS, 0L),
                localFacePreviewRequest = preferences.getLong(KEY_LOCAL_FACE_PREVIEW_REQUEST, 0L),
                localFacePreviewUntilMs = preferences.getLong(KEY_LOCAL_FACE_PREVIEW_UNTIL_MS, 0L),
            ),
        )
    }

    companion object {
        private val syncLock = Any()
        const val FILE_NAME = "super_island_settings"
        const val KEY_DISCLAIMER = "disclaimer_accepted"
        const val KEY_ENABLED = "module_enabled"
        const val KEY_LOCKSCREEN_ENABLED = "lockscreen_enabled"
        const val KEY_PIN_GLASS_ENABLED = "lockscreen_pin_glass_enabled"
        const val KEY_PIN_SWIPE_ENABLED = "lockscreen_pin_swipe_enabled"
        const val KEY_PIN_LAYOUT_ENABLED = "lockscreen_pin_layout_enabled"
        const val KEY_PIN_LAYOUT_ROW_SPACING_DP = "lockscreen_pin_layout_row_spacing_dp"
        const val KEY_PIN_LAYOUT_HEIGHT_DELTA_DP = "lockscreen_pin_layout_height_delta_dp"
        const val KEY_PIN_LAYOUT_HORIZONTAL_MARGIN_DP = "lockscreen_pin_layout_horizontal_margin_dp"
        const val KEY_PIN_LAYOUT_BUTTON_RADIUS_PERCENT = "lockscreen_pin_layout_button_radius_percent"
        const val KEY_PIN_LAYOUT_FOLLOW_PROMPT_ENABLED = "lockscreen_pin_layout_follow_prompt_enabled"
        const val KEY_PIN_LAYOUT_PROMPT_HEIGHT_DELTA_DP = "lockscreen_pin_layout_prompt_height_delta_dp"
        const val KEY_WALLPAPER_BLUR_DISABLED = "lockscreen_wallpaper_blur_disabled"
        const val KEY_THEME_MODE = "app_theme_mode"
        const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        const val KEY_APP_LOCK_EXIT_HOLD_MS = "app_lock_exit_hold_ms"
        const val KEY_APP_LOCK_SUCCESS_ISLAND_HIDDEN = "app_lock_success_island_hidden"
        const val KEY_DIAGNOSTIC = "diagnostic_enabled"
        const val KEY_DEBUG_PREVIEW_ENABLED = "debug_preview_enabled"
        const val KEY_DEBUG_PREVIEW_LEASE_UNTIL = "debug_preview_lease_until"
        const val KEY_MIDDLE_SCALE_PERCENT = "middle_island_scale_percent"
        const val KEY_WIDTH_PERCENT = "super_island_width_percent"
        const val KEY_ICON_EDGE_OFFSET_DP = "super_island_icon_edge_offset_dp"
        const val KEY_LOCKSCREEN_COLLAPSE_MODE = "lockscreen_collapse_mode"
        const val KEY_LOCKSCREEN_SUCCESS_HOLD_MS = "lockscreen_success_hold_ms"
        const val KEY_LOCKSCREEN_COLLAPSE_MIGRATED = "lockscreen_collapse_migrated"
        const val KEY_DESKTOP_EXIT_HOLD_MS = "super_island_desktop_exit_hold_ms"
        const val KEY_FINGERPRINT_ISLAND_HIDDEN = "super_island_fingerprint_island_hidden"
        const val KEY_SUCCESS_GLYPH_MODE = "success_glyph_mode"
        const val KEY_LOCK_STYLE = "lock_style"
        const val KEY_FACE_ANIMATION_MODE = "face_animation_mode"
        const val KEY_MIDDLE_ONLY_AUTO_COLLAPSE_ENABLED = "middle_only_auto_collapse_enabled"
        const val KEY_AOD_FINGERPRINT_MIDDLE_ENABLED = "middle_only_aod_fingerprint_enabled"
        const val KEY_MATERIAL_STYLE = "island_material_style"
        const val KEY_MATERIAL_BACKGROUND_MODE = "island_material_background_mode"
        const val KEY_BORDER_GLOW_SUPER_ENABLED = "border_glow_super_enabled"
        const val KEY_BORDER_GLOW_EXPANDED_ENABLED = "border_glow_expanded_enabled"
        const val KEY_BORDER_GLOW_HEADSUP_ENABLED = "border_glow_headsup_enabled"
        const val KEY_BORDER_GLOW_MIDDLE_ENABLED = "border_glow_middle_enabled"
        const val KEY_BORDER_GLOW_COLOR_MODE = "border_glow_color_mode"
        const val KEY_BORDER_GLOW_UNIFIED_STYLE = "border_glow_unified_style"
        const val KEY_BORDER_GLOW_SUPER_STYLE = "border_glow_super_style"
        const val KEY_BORDER_GLOW_EXPANDED_STYLE = "border_glow_expanded_style"
        const val KEY_BORDER_GLOW_HEADSUP_STYLE = "border_glow_headsup_style"
        const val KEY_BORDER_GLOW_MIDDLE_STYLE = "border_glow_middle_style"
        const val KEY_BORDER_GLOW_SEPARATE_INITIALIZED = "border_glow_separate_initialized"
        const val KEY_NATIVE_FACE_PREVIEW_REQUEST = "native_face_preview_request"
        const val KEY_NATIVE_FACE_PREVIEW_UNTIL_MS = "native_face_preview_until_ms"
        const val KEY_LOCAL_FACE_PREVIEW_REQUEST = "local_face_preview_request"
        const val KEY_LOCAL_FACE_PREVIEW_UNTIL_MS = "local_face_preview_until_ms"
        const val KEY_LAUNCHER_HIDDEN = "launcher_icon_hidden"
        const val KEY_TOOLTIP_VERSION = "home_tooltip_version"
        const val DEFAULT_WIDTH_PERCENT = 100
        const val MIN_WIDTH_PERCENT = 80
        const val MAX_WIDTH_PERCENT = 140
        const val DEFAULT_ICON_EDGE_OFFSET_DP = 0
        const val MIN_ICON_EDGE_OFFSET_DP = -8
        const val MAX_ICON_EDGE_OFFSET_DP = 8
        const val DEFAULT_DESKTOP_EXIT_HOLD_MS = 800L
        const val DEFAULT_FINGERPRINT_ISLAND_HIDDEN = false
        const val MIN_DESKTOP_EXIT_HOLD_MS = 0L
        const val MAX_DESKTOP_EXIT_HOLD_MS = 5_000L
        const val DESKTOP_EXIT_HOLD_STEP_MS = 100L
        const val SUCCESS_GLYPH_MODE_SMILE = "smile"
        const val SUCCESS_GLYPH_MODE_CHECK = "check"
        const val SUCCESS_GLYPH_MODE_DYNAMIC_LOOP = "dynamic_loop"
        /** 0.6.x 存档值，只在归一化时识别。 */
        private const val SUCCESS_GLYPH_MODE_LEGACY_DYNAMIC_LOOP = "ios27"
        const val DYNAMIC_LOOP_HOLD_MS = 600L
        /** 键名保持旧值，避免升级后重复迁移把用户时长改回 600ms。 */
        const val KEY_DYNAMIC_LOOP_HOLD_MIGRATED = "ios27_hold_migrated"
        const val DEFAULT_SUCCESS_GLYPH_MODE = SUCCESS_GLYPH_MODE_SMILE
        const val DEBUG_PREVIEW_LEASE_MS = 2_000L
        const val DEBUG_PREVIEW_HEARTBEAT_MS = 500L
        const val NATIVE_FACE_PREVIEW_DURATION_MS = 5_000L
        const val LOCAL_FACE_PREVIEW_DURATION_MS = 5_000L
        const val TOOLTIP_VERSION = "0.3"
    }
}

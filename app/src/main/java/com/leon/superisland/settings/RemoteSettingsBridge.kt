package com.leon.superisland.settings

import io.github.libxposed.service.XposedService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** 将设置页保存的开关同步到 LSPosed 远程设置。 */
object RemoteSettingsBridge {
    private val connectionState = MutableStateFlow(false)
    val connected = connectionState.asStateFlow()
    private val lockscreenAppearanceSyncState = MutableStateFlow(false)
    val lockscreenAppearanceSynced = lockscreenAppearanceSyncState.asStateFlow()
    @Volatile
    private var service: XposedService? = null
    private val syncExecutor = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "SuperIslandSettingsSync").apply { isDaemon = true }
    }
    private var latestSnapshot: SettingsSnapshot? = null
    private var retry: ScheduledFuture<*>? = null
    private var retryTicket = 0L

    /** 首次提交与重试使用同一把锁，始终按保存顺序发送完整配置。 */
    @Synchronized
    fun sync(snapshot: SettingsSnapshot) {
        latestSnapshot = snapshot
        retry?.cancel(false)
        retry = null
        retryTicket++
        val currentService = service ?: return
        if (!syncNow(currentService, snapshot)) scheduleRetry()
    }

    @Synchronized
    private fun scheduleRetry() {
        if (service == null || latestSnapshot == null || retry != null) return
        val ticket = ++retryTicket
        retry = syncExecutor.schedule({
            synchronized(this) {
                if (ticket != retryTicket) return@schedule
                retry = null
                val currentService = service ?: return@synchronized
                val snapshot = latestSnapshot ?: return@synchronized
                if (!syncNow(currentService, snapshot)) scheduleRetry()
            }
        }, 2000L, TimeUnit.MILLISECONDS)
    }

    @Synchronized
    fun bind(service: XposedService) {
        this.service = service
        lockscreenAppearanceSyncState.value = false
        connectionState.value = true
        latestSnapshot?.let { if (!syncNow(service, it)) scheduleRetry() }
    }

    @Synchronized
    fun unbind(service: XposedService) {
        if (this.service === service) {
            this.service = null
            retryTicket++
            retry?.cancel(false)
            retry = null
            lockscreenAppearanceSyncState.value = false
            connectionState.value = false
        }
    }

    private fun syncNow(currentService: XposedService, snapshot: SettingsSnapshot): Boolean {
        try {
            val snapshotCommitted = currentService.getRemotePreferences(SettingsStore.FILE_NAME)
                .edit()
                .putBoolean(SettingsStore.KEY_DISCLAIMER, snapshot.disclaimerAccepted)
                .putBoolean(SettingsStore.KEY_ENABLED, snapshot.enabled)
                .putBoolean(SettingsStore.KEY_PIN_GLASS_ENABLED, snapshot.pinGlassEnabled)
                .putBoolean(SettingsStore.KEY_PIN_SWIPE_ENABLED, snapshot.pinSwipeEnabled)
                .putBoolean(SettingsStore.KEY_PIN_LAYOUT_ENABLED, snapshot.pinLayoutEnabled)
                .putInt(SettingsStore.KEY_PIN_LAYOUT_ROW_SPACING_DP, snapshot.pinLayoutRowSpacingDp)
                .putInt(SettingsStore.KEY_PIN_LAYOUT_HEIGHT_DELTA_DP, snapshot.pinLayoutKeyboardHeightDeltaDp)
                .putInt(SettingsStore.KEY_PIN_LAYOUT_HORIZONTAL_MARGIN_DP, snapshot.pinLayoutHorizontalMarginDp)
                .putInt(SettingsStore.KEY_PIN_LAYOUT_BUTTON_RADIUS_PERCENT, snapshot.pinLayoutButtonRadiusPercent)
                .putBoolean(SettingsStore.KEY_PIN_LAYOUT_FOLLOW_PROMPT_ENABLED, snapshot.pinLayoutFollowPromptEnabled)
                .putInt(SettingsStore.KEY_PIN_LAYOUT_PROMPT_HEIGHT_DELTA_DP, snapshot.pinLayoutPromptHeightDeltaDp)
                .putBoolean(SettingsStore.KEY_WALLPAPER_BLUR_DISABLED, snapshot.wallpaperBlurDisabled)
                .putBoolean(SettingsStore.KEY_LOCKSCREEN_ENABLED, snapshot.lockscreenEnabled)
                .putBoolean(SettingsStore.KEY_APP_LOCK_ENABLED, snapshot.appLockEnabled)
                .putLong(SettingsStore.KEY_APP_LOCK_EXIT_HOLD_MS, snapshot.appLockExitHoldMs)
                .putBoolean(SettingsStore.KEY_APP_LOCK_SUCCESS_ISLAND_HIDDEN, snapshot.appLockSuccessIslandHidden)
                .putBoolean(SettingsStore.KEY_DIAGNOSTIC, snapshot.diagnosticEnabled)
                .putBoolean(SettingsStore.KEY_DEBUG_PREVIEW_ENABLED, snapshot.debugPreviewEnabled)
                .putLong(SettingsStore.KEY_DEBUG_PREVIEW_LEASE_UNTIL, snapshot.debugPreviewLeaseUntil)
                .putInt(SettingsStore.KEY_WIDTH_PERCENT, snapshot.widthPercent)
                .putInt(SettingsStore.KEY_MIDDLE_SCALE_PERCENT, snapshot.middleScalePercent)
                .putInt(SettingsStore.KEY_ICON_EDGE_OFFSET_DP, snapshot.iconEdgeOffsetDp)
                .putLong(SettingsStore.KEY_DESKTOP_EXIT_HOLD_MS, snapshot.desktopExitHoldMs)
                .putString(SettingsStore.KEY_LOCKSCREEN_COLLAPSE_MODE, snapshot.lockscreenCollapseMode)
                .putLong(SettingsStore.KEY_LOCKSCREEN_SUCCESS_HOLD_MS, snapshot.lockscreenSuccessHoldMs)
                .putBoolean(SettingsStore.KEY_LOCKSCREEN_COLLAPSE_MIGRATED, true)
                .putBoolean(SettingsStore.KEY_FINGERPRINT_ISLAND_HIDDEN, snapshot.fingerprintIslandHidden)
                .putString(SettingsStore.KEY_SUCCESS_GLYPH_MODE, snapshot.successGlyphMode)
                .putString(SettingsStore.KEY_LOCK_STYLE, snapshot.lockStyle)
                .putString(SettingsStore.KEY_FACE_ANIMATION_MODE, snapshot.faceAnimationMode)
                .putBoolean(SettingsStore.KEY_MIDDLE_ONLY_AUTO_COLLAPSE_ENABLED, snapshot.middleOnlyAutoCollapseEnabled)
                .putBoolean(SettingsStore.KEY_AOD_FINGERPRINT_MIDDLE_ENABLED, snapshot.aodFingerprintMiddleEnabled)
                .putString(SettingsStore.KEY_MATERIAL_STYLE, snapshot.materialStyle)
                .putString(SettingsStore.KEY_MATERIAL_BACKGROUND_MODE, snapshot.materialBackgroundMode)
                .putBoolean(SettingsStore.KEY_BORDER_GLOW_SUPER_ENABLED, snapshot.borderGlowSuperEnabled)
                .putBoolean(SettingsStore.KEY_BORDER_GLOW_EXPANDED_ENABLED, snapshot.borderGlowExpandedEnabled)
                .putBoolean(SettingsStore.KEY_BORDER_GLOW_HEADSUP_ENABLED, snapshot.borderGlowHeadsUpEnabled)
                .putBoolean(SettingsStore.KEY_BORDER_GLOW_MIDDLE_ENABLED, snapshot.borderGlowMiddleEnabled)
                .putString(SettingsStore.KEY_BORDER_GLOW_COLOR_MODE, snapshot.borderGlowColorMode)
                .putString(SettingsStore.KEY_BORDER_GLOW_UNIFIED_STYLE, snapshot.borderGlowUnifiedStyle)
                .putString(SettingsStore.KEY_BORDER_GLOW_SUPER_STYLE, snapshot.borderGlowSuperStyle)
                .putString(SettingsStore.KEY_BORDER_GLOW_EXPANDED_STYLE, snapshot.borderGlowExpandedStyle)
                .putString(SettingsStore.KEY_BORDER_GLOW_HEADSUP_STYLE, snapshot.borderGlowHeadsUpStyle)
                .putString(SettingsStore.KEY_BORDER_GLOW_MIDDLE_STYLE, snapshot.borderGlowMiddleStyle)
                .putLong(
                    SettingsStore.KEY_NATIVE_FACE_PREVIEW_REQUEST,
                    snapshot.nativeFacePreviewRequest,
                )
                .putLong(
                    SettingsStore.KEY_NATIVE_FACE_PREVIEW_UNTIL_MS,
                    snapshot.nativeFacePreviewUntilMs,
                )
                .putLong(
                    SettingsStore.KEY_LOCAL_FACE_PREVIEW_REQUEST,
                    snapshot.localFacePreviewRequest,
                )
                .putLong(
                    SettingsStore.KEY_LOCAL_FACE_PREVIEW_UNTIL_MS,
                    snapshot.localFacePreviewUntilMs,
                )
                .commit()
            val success = snapshotCommitted
            lockscreenAppearanceSyncState.value = success
            return success
        } catch (_: Throwable) {
            // 保存本地设置，后台重试会发送最新完整快照。
            lockscreenAppearanceSyncState.value = false
            return false
        }
    }

    data class SettingsSnapshot(
        val disclaimerAccepted: Boolean,
        val enabled: Boolean,
        val lockscreenEnabled: Boolean,
        val pinGlassEnabled: Boolean,
        val pinSwipeEnabled: Boolean,
        val pinLayoutEnabled: Boolean = PinLayoutConfig.DEFAULT_ENABLED,
        val pinLayoutRowSpacingDp: Int = PinLayoutConfig.DEFAULT_ROW_SPACING_DP,
        val pinLayoutKeyboardHeightDeltaDp: Int = PinLayoutConfig.DEFAULT_KEYBOARD_HEIGHT_DELTA_DP,
        val pinLayoutHorizontalMarginDp: Int = PinLayoutConfig.DEFAULT_HORIZONTAL_MARGIN_DP,
        val pinLayoutButtonRadiusPercent: Int = PinLayoutConfig.DEFAULT_BUTTON_RADIUS_PERCENT,
        val wallpaperBlurDisabled: Boolean,
        val appLockEnabled: Boolean,
        val appLockExitHoldMs: Long,
        val appLockSuccessIslandHidden: Boolean,
        val diagnosticEnabled: Boolean,
        val debugPreviewEnabled: Boolean,
        val debugPreviewLeaseUntil: Long,
        val widthPercent: Int,
        val iconEdgeOffsetDp: Int,
        val desktopExitHoldMs: Long,
        val lockscreenCollapseMode: String,
        val lockscreenSuccessHoldMs: Long = 0L,
        val fingerprintIslandHidden: Boolean,
        val successGlyphMode: String,
        val lockStyle: String,
        val faceAnimationMode: String,
        val middleOnlyAutoCollapseEnabled: Boolean,
        val aodFingerprintMiddleEnabled: Boolean,
        val materialStyle: String,
        val materialBackgroundMode: String,
        val borderGlowSuperEnabled: Boolean = false,
        val borderGlowExpandedEnabled: Boolean = false,
        val borderGlowHeadsUpEnabled: Boolean = false,
        val borderGlowMiddleEnabled: Boolean = false,
        val borderGlowColorMode: String = BorderGlowConfig.MODE_UNIFIED,
        val borderGlowUnifiedStyle: String = BorderGlowConfig.Style.defaultStyle().serialize(),
        val borderGlowSuperStyle: String = BorderGlowConfig.Style.defaultStyle().serialize(),
        val borderGlowExpandedStyle: String = BorderGlowConfig.Style.defaultStyle().serialize(),
        val borderGlowHeadsUpStyle: String = BorderGlowConfig.Style.defaultStyle().serialize(),
        val borderGlowMiddleStyle: String = BorderGlowConfig.Style.defaultStyle().serialize(),
        val nativeFacePreviewRequest: Long,
        val nativeFacePreviewUntilMs: Long,
        val localFacePreviewRequest: Long,
        val localFacePreviewUntilMs: Long,
        val middleScalePercent: Int = MiddleIslandSize.DEFAULT_PERCENT,
        val pinLayoutFollowPromptEnabled: Boolean = PinLayoutConfig.DEFAULT_FOLLOW_PROMPT_ENABLED,
        val pinLayoutPromptHeightDeltaDp: Int = PinLayoutConfig.DEFAULT_PROMPT_HEIGHT_DELTA_DP,
    )
}

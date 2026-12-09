package com.leon.superisland.ui

import androidx.compose.runtime.*
import com.leon.superisland.preview.PreviewConfiguration
import com.leon.superisland.settings.LockscreenCollapseMode
import com.leon.superisland.ui.preview.LockscreenCollapsePreviewPanel
import com.leon.superisland.settings.FaceAnimationMode
import com.leon.superisland.ui.components.*
import com.leon.superisland.ui.components.SettingsSwitch

/** 独立管理锁屏动画开关及解锁后的显示行为。 */
@Composable
fun LockscreenScreen(state: SettingsUiState, active: Boolean = true, onAppearance: () -> Unit,
                     onPinLayout: () -> Unit) {
    val values = state.values
    var choosingCollapse by remember { mutableStateOf(false) }
    LaunchedEffect(active) { if (!active) choosingCollapse = false }
    SettingsPage {
        PreferenceGroup {
            SettingsSwitch(title = "启用锁屏动画", checked = values.lockscreen,
                onCheckedChange = { state.update { setLockscreenEnabled(it) } })
        }
        PreferenceGroup {
            SettingsSwitch(title = "柔光玻璃键盘", checked = values.pinGlass,
                onCheckedChange = { state.update { setPinGlassEnabled(it) } })
            SettingsDivider()
            SettingsSwitch(title = "滑动输入 PIN", checked = values.pinSwipe,
                onCheckedChange = { state.update { setPinSwipeEnabled(it) } })
            SettingsDivider()
            SettingsLink("数字密码界面布局",
                value = if (values.pinLayoutEnabled) "已开启" else "默认",
                onClick = onPinLayout)
            SettingsDivider()
            SettingsSwitch(title = "关闭锁屏壁纸模糊", checked = values.wallpaperBlurDisabled,
                onCheckedChange = { state.update { setWallpaperBlurDisabled(it) } })
        }
        if (values.lockscreen) {
            if (values.mode == FaceAnimationMode.MIDDLE_ONLY) {
                PreferenceGroup {
                    SettingsSwitch(title = "息屏指纹解锁显示中岛", checked = values.aodFingerprintMiddle,
                        onCheckedChange = { state.update { setAodFingerprintMiddleEnabled(it) } })
                }
                SettingsNote("控制息屏显示（AOD）指纹解锁后的中岛；亮屏指纹解锁保持原有显示方式。")
            }
            PreferenceGroup {
                SettingsLink("收起方式", value = if (values.collapseMode == LockscreenCollapseMode.AFTER_RESULT) "识别后收起 · ${values.lockscreenSuccessHoldMs}ms" else "桌面后收起 · ${values.lockHold}ms") { choosingCollapse = true }
                SettingsDivider()
                SettingsSwitch(title = "指纹解锁后隐藏超级岛", checked = values.hideFingerprint, enabled = FaceAnimationMode.allowsSuper(values.mode),
                    onCheckedChange = { state.update { setFingerprintIslandHidden(it) } })
            }
            SettingsNote("收起设置从下一轮锁屏生效。指纹隐藏设置同时影响应用锁的指纹成功显示。")
            PreferenceGroup { SettingsLink("动画与外观", summary = "锁屏与应用锁共用", onClick = onAppearance) }
        }
    }
    if (active && choosingCollapse) {
        LockscreenCollapsePreviewPanel(PreviewConfiguration.from(values, "collapse"),
            onApply = { mode, hold, successHold -> state.update { setLockscreenCollapse(mode, hold, successHold) } },
            onDismiss = { choosingCollapse = false })
    }
}

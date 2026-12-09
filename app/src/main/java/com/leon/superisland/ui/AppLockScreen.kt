package com.leon.superisland.ui

import androidx.compose.runtime.Composable
import com.leon.superisland.settings.FaceAnimationMode
import com.leon.superisland.ui.components.*
import com.leon.superisland.ui.components.SettingsSwitch

/** 三个应用锁入口共用独立开关、成功隐藏和保留时长。 */
@Composable
fun AppLockScreen(state: SettingsUiState, onAppearance: () -> Unit) {
    val values = state.values
    SettingsPage {
        PreferenceGroup {
            SettingsSwitch(title = "启用应用锁动画", checked = values.appLock,
                onCheckedChange = { state.update { setAppLockEnabled(it) } })
        }
        if (values.appLock) {
            if (values.mode == FaceAnimationMode.MIDDLE_ONLY) {
                PreferenceGroup {
                    SettingsSwitch(title = "识别结束后自动收起", checked = values.middleOnlyAutoCollapse,
                        onCheckedChange = { state.update { setMiddleOnlyAutoCollapseEnabled(it) } })
                }
                SettingsNote("开启时，成功或失败动画结束后收起；关闭时保留到退出认证界面。失败后点击挖孔区域可重新识别人脸。")
            }
            SettingsSectionTitle("解锁后的显示")
            PreferenceGroup {
                SettingsSwitch(title = "解锁成功后隐藏超级岛", checked = values.hideSuccess, enabled = FaceAnimationMode.allowsSuper(values.mode),
                    onCheckedChange = { state.update { setAppLockSuccessIslandHidden(it) } })
                if (!values.hideSuccess || !FaceAnimationMode.allowsSuper(values.mode)) {
                    SettingsDivider()
                    SettingsSlider("成功后保留时长", values.appHold.toInt(), 0..5000, 100, "ms",
                        summary = if (values.appHold == 0L) "成功后立即隐藏" else null, enabled = FaceAnimationMode.allowsSuper(values.mode)) {
                        state.update { setAppLockExitHoldMs(it.toLong()) }
                    }
                }
            }
            SettingsNote(if (FaceAnimationMode.allowsSuper(values.mode)) "应用于加锁应用、应用锁管理和隐藏应用。指纹隐藏沿用锁屏页的共用设置。" else "应用于加锁应用、应用锁管理和隐藏应用。仅中岛模式不使用超级岛隐藏和保留时长设置，原值会保留。")
            PreferenceGroup { SettingsLink("动画与外观", summary = "锁屏与应用锁共用", onClick = onAppearance) }
            SettingsNote("首次启用需在 LSPosed 勾选安全中心并重启相关进程。")
        }
    }
}

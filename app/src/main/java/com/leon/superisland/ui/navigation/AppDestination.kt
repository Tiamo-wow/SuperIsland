package com.leon.superisland.ui.navigation

/** 一级 Dock 与详情页面的导航目标。 */
enum class AppDestination(val title: String, val isTopLevel: Boolean = false) {
    OVERVIEW("SuperIsland", true), LOGS("日志", true), SETTINGS("设置", true),
    LOCKSCREEN("锁屏"), APP_LOCK("应用锁"), APPEARANCE("动画与外观"),
    BORDER_GLOW("边框光影"),
    PIN_LAYOUT("数字密码界面布局"),
    LICENSES("第三方开源许可"), LICENSE_DETAIL("组件详情"),
}

package com.leon.superisland.settings

/** 设置应用的主题模式，与中岛背景明暗分别保存。 */
enum class AppThemeMode(val title: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色");

    companion object {
        fun fromStored(value: String?): AppThemeMode = entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

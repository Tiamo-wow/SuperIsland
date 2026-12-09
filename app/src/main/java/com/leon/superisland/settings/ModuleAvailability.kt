package com.leon.superisland.settings

/** 页面配置能力与异常说明，连接成功不代表目标进程全部挂接。 */
data class ModuleAvailability(val canConfigure: Boolean, val title: String = "", val message: String = "", val appLockAvailable: Boolean = true) {
    companion object {
        fun from(snapshot: EnvironmentSnapshot?, connected: Boolean, connecting: Boolean): ModuleAvailability {
            if (snapshot == null) return ModuleAvailability(false, "正在读取系统状态")
            if (snapshot.hyperOsMajor < 0) return ModuleAvailability(false, "暂时无法识别当前系统", "当前读取结果为 ${snapshot.hyperOsVersion}")
            if (snapshot.hyperOsMajor != 4) return ModuleAvailability(false, "当前系统不支持", "当前为 ${snapshot.hyperOsVersion}，仅支持 HyperOS 4。")
            if (!snapshot.ready) return ModuleAvailability(false, "系统组件暂不可用", "请确认系统界面和系统界面组件可用。")
            if (connected) return ModuleAvailability(true, appLockAvailable = snapshot.appLockAvailable)
            return if (connecting) ModuleAvailability(false, "正在连接 LSPosed")
            else ModuleAvailability(false, "模块尚未激活或连接", "请在 LSPosed 中启用模块并勾选作用域，随后重启相关进程。")
        }
    }
}

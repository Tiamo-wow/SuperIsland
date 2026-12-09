package com.leon.superisland.system

/** 定义可重启的固定宿主进程，安全中心先于系统界面处理。 */
enum class RestartTarget(val displayName: String, private val processName: String) {
    SECURITY_CENTER("安全中心", "com.miui.securitycenter"),
    SYSTEM_UI("系统界面", "com.android.systemui");

    /** 仅结束所选包在指定 Android 用户中的主进程。 */
    fun command(userId: Int): String {
        require(userId >= 0)
        return """
            found=0
            for target_pid in ${'$'}(pidof $processName 2>/dev/null); do
                target_uid=${'$'}(stat -c %u "/proc/${'$'}target_pid") || continue
                if [ "${'$'}((target_uid / 100000))" -eq $userId ]; then
                    kill "${'$'}target_pid" || exit 1
                    found=1
                    echo "restarted ${'$'}target_pid"
                fi
            done
            if [ "${'$'}found" -eq 0 ]; then
                echo "not-running"
            fi
            exit 0
        """.trimIndent()
    }
}

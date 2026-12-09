package com.leon.superisland.system

/** 执行用户勾选的宿主重启，并分别记录各项结果。 */
object RootController {
    fun restartSystemUi(): RootCommandResult {
        return restart(setOf(RestartTarget.SYSTEM_UI), 0)
    }

    /** 在后台依次处理目标，一个目标失败后继续收集其他目标的结果。 */
    fun restart(targets: Set<RestartTarget>, userId: Int): RootCommandResult {
        if (targets.isEmpty() || userId < 0) {
            return RootCommandResult(false, "请至少选择一个重启目标", emptyList())
        }
        val details = mutableListOf<String>()
        var successful = true
        targets.sortedBy { it.ordinal }.forEach { target ->
            val result = RootShell.execute(target.command(userId), timeoutSeconds = 3)
            successful = successful && result.success
            details += "${target.displayName}${if (result.success) "已处理" else "处理失败"}"
            details += "退出码 ${result.exitCode ?: "无"}"
            details += result.output.trim().ifBlank { "无输出" }
            if (result.timedOut) details += "Root 命令超时"
        }
        val message = if (successful) {
            "已处理所选进程，将由系统重新拉起或在下次使用时加载"
        } else {
            "部分进程重启失败，请查看日志"
        }
        return RootCommandResult(successful, message, details)
    }
}

/** Root 操作的结果，保留有限命令结果供诊断日志使用。 */
data class RootCommandResult(
    val success: Boolean,
    val message: String,
    val details: List<String>,
)

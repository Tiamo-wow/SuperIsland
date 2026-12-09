package com.leon.superisland.diagnostics

import com.leon.superisland.system.RootCommandStream
import java.io.File

/** 单个日志来源的采集结果。 */
data class CollectedLog(val name: String, val file: File?, val status: String, val message: String?)

/** 采集并过滤属于本模块的日志。 */
class RootLogCollector internal constructor(private val currentPath: String, private val previousPath: String) {
    constructor() : this("/data/adb/lspd/log", "/data/adb/lspd/log.old")
    private val root = RootCommandStream()

    fun collectTo(directory: File, onProgress: (String) -> Unit = {}): List<CollectedLog> {
        directory.mkdirs()
        return listOf(
            collectLsposed(directory, "lsposed-current.log", currentPath, onProgress),
            collectLsposed(directory, "lsposed-previous.log", previousPath, onProgress),
            collectLogcat(directory, "module-runtime.log", onProgress, false),
            collectLogcat(directory, "module-crashes.log", onProgress, true),
        )
    }

    private fun collectLsposed(directory: File, name: String, path: String, progress: (String) -> Unit): CollectedLog {
        progress(name)
        val files = mutableListOf<String>()
        val quoted = RootCommandStream.quote(path)
        val listing = root.run("if [ \"\$(id -u)\" != 0 ]; then exit 13; fi; if [ ! -d $quoted ]; then exit 3; fi; if [ ! -r $quoted ] || [ ! -x $quoted ]; then exit 4; fi; for f in $quoted/modules_*.log $quoted/verbose_*.log; do [ -f \"\$f\" ] && printf '%s\\n' \"\$f\"; done; exit 0") { input ->
            input.bufferedReader().useLines { lines -> lines.forEach { files.add(it) } }
        }
        if (!listing.success) return CollectedLog(name, null, if (listing.exitCode == 3) "not_present" else "failed", listing.error ?: if (listing.exitCode == 3) "日志目录不存在" else "读取日志目录失败：${listing.exitCode ?: "超时"}")
        if (files.isEmpty()) return CollectedLog(name, null, "not_present", "没有日志文件")
        val output = File(directory, name)
        var succeeded = 0
        val failures = mutableListOf<String>()
        return try {
            output.bufferedWriter().use { writer ->
                files.forEach { file ->
                    // 每条命令使用独立暂存文件；超时的读取线程不能继续写入已归档的数据。
                    val staged = File.createTempFile("lsposed-", ".tmp", directory)
                    try {
                        val result = root.run("cat -- ${RootCommandStream.quote(file)}") { input ->
                            staged.bufferedWriter().use { target ->
                                ModuleLogFilter.filter(input.reader(Charsets.UTF_8), target, ModuleLogFilter.Format.LSPOSED)
                            }
                        }
                        if (result.consumerFinished) staged.bufferedReader().use { it.copyTo(writer) }
                        if (result.success) succeeded++ else failures.add("${File(file).name}: ${result.error ?: if (result.timedOut) "超时" else "退出码 ${result.exitCode}"}")
                    } finally {
                        staged.delete()
                    }
                }
            }
            if (hasRecordingFailure(output)) failures.add("运行时日志曾发生队列溢出或写入失败")
            val status = if (failures.isEmpty()) "complete" else if (succeeded == 0 && output.length() == 0L) "failed" else "partial"
            CollectedLog(name, if (status == "failed") null else output, status, failures.joinToString("; ").ifEmpty { null })
        } catch (error: Exception) { CollectedLog(name, null, "failed", error.message ?: error.javaClass.simpleName) }
    }

    private fun collectLogcat(directory: File, name: String, progress: (String) -> Unit, crashes: Boolean): CollectedLog {
        progress(name)
        val file = File(directory, name)
        return try {
            val args = if (crashes) "-b crash -d -v threadtime -s AndroidRuntime:E '*:S'"
                else "-d -v threadtime -s SuperIsland:V SuperIslandFaceTrace:V SuperIslandMaterial:V SuperIslandPreview:V SuperIslandLog:V '*:S'"
            val result = root.run("if [ \"\$(id -u)\" != 0 ]; then exit 13; fi; logcat $args") { input ->
                file.bufferedWriter().use { writer ->
                    if (crashes) ModuleCrashLogFilter.filter(input.reader(Charsets.UTF_8), writer)
                    else ModuleLogFilter.filter(input.reader(Charsets.UTF_8), writer, ModuleLogFilter.Format.LOGCAT)
                }
            }
            val recordingFailure = !crashes && result.consumerFinished && hasRecordingFailure(file)
            val status = if (result.success && !recordingFailure) "complete" else if (result.consumerFinished && file.length() > 0) "partial" else "failed"
            val message = if (recordingFailure) "运行时日志曾发生队列溢出或写入失败" else if (result.success) null
                else result.error ?: if (result.timedOut) "读取超时" else "读取失败：${result.exitCode}"
            CollectedLog(name, if (status == "failed") null else file, status, message)
        } catch (error: Exception) { CollectedLog(name, null, "failed", error.message ?: error.javaClass.simpleName) }
    }

    private fun hasRecordingFailure(file: File): Boolean = file.isFile && file.useLines { lines ->
        lines.any { line -> line.contains("模块日志记录不完整") || line.contains("模块日志队列已满") ||
            line.contains("写入 LSPosed 模块日志失败") || line.contains("模块日志不可用：模块尚未绑定") ||
            line.contains("无法写入诊断日志") }
    }
}

package com.leon.superisland.diagnostics

import android.content.Context
import android.os.Build
import android.util.Log
import com.leon.superisland.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 应用日志快照的复制结果。 */
data class AppLogSnapshotResult(val success: Boolean, val message: String?, val historyTruncated: Boolean, val fileCount: Int, val bytes: Long)

/** 保存带有版本、设备和事件详情的本地诊断记录。 */
class DiagnosticLogStore(context: Context) {
    private val logFile = File(context.filesDir, "diagnostics/super-island.log")
    private val storage = DiagnosticFileStore(logFile, MAX_FILE_BYTES, BACKUP_COUNT)

    fun append(event: String, level: String = "INFO", source: String = "应用", details: List<String> = emptyList()) = synchronized(fileLock) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date())
            val builder = StringBuilder().append(timestamp).append(" [").append(level).append("] [")
                .append(source).append("] ").append(event).append('\n')
            details.flatMap { it.lines() }.forEach { builder.append("    ").append(it).append('\n') }
            storage.append(header(), builder.toString())
        }.onFailure { Log.e(TAG, "无法写入诊断日志", it) }
        Unit
    }

    fun appendException(event: String, error: Throwable, source: String = "应用") {
        val trace = DiagnosticFileStore.exceptionTrace(error)
        append(event, "ERROR", source, listOf(trace.trimEnd()))
    }

    /** 错误事件不受日志开关控制，导出失败等原因需要留下痕迹。 */
    fun appendError(event: String, error: Throwable? = null, source: String = "应用", details: List<String> = emptyList()) {
        append(event, "ERROR", source, if (error == null) details else details + error.stackTraceToString())
    }

    /** 在同一进程锁内按时间顺序复制日志；无文件时返回明确的空状态。 */
    fun writeSnapshot(output: OutputStream): AppLogSnapshotResult = synchronized(fileLock) {
        try {
            val snapshot = storage.snapshot(output)
            AppLogSnapshotResult(true, if (snapshot.fileCount == 0) "暂无应用日志" else null,
                snapshot.truncated, snapshot.fileCount, snapshot.bytes)
        } catch (error: Exception) {
            AppLogSnapshotResult(false, "应用日志快照失败：${error.message ?: error.javaClass.simpleName}", false, 0, 0)
        }
    }

    fun readResult(): Result<String> = synchronized(fileLock) { runCatching {
        val output = ByteArrayOutputStream()
        val snapshot = storage.snapshot(output)
        if (snapshot.fileCount == 0) header() + "暂无记录\n" else output.toString(Charsets.UTF_8.name())
    } }

    fun read(): String = readResult().getOrElse { error ->
        header() + "日志读取失败：${error.message ?: error::class.java.simpleName}\n"
    }

    fun clear(): Boolean = synchronized(fileLock) {
        runCatching { storage.clear(); true }.onFailure { Log.e(TAG, "无法清除诊断日志", it) }.getOrDefault(false)
    }

    private fun header(): String = listOf(
        "===== 超级岛诊断日志 =====",
        "应用版本：${BuildConfig.VERSION_NAME}（versionCode ${BuildConfig.VERSION_CODE}）",
        "设备：${Build.MANUFACTURER} ${Build.MODEL}",
        "Android：${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）",
        "系统构建：${Build.DISPLAY}",
        "说明：应用日志包含应用状态、环境检查和操作结果；导出时会尝试通过 Root 合并 LSPosed 和系统日志。",
        "===== 事件记录 =====",
    ).joinToString("\n") + "\n"

    private companion object {
        val fileLock = Any()
        const val TAG = "SuperIslandLog"
        const val MAX_FILE_BYTES = 1024L * 1024L
        const val BACKUP_COUNT = 4
    }
}

package com.leon.superisland.diagnostics

import com.leon.superisland.system.RootCommandStream
import java.io.IOException

/** 通过 Root 读取 LSPosed 模块日志尾部，转换成日志页可展示的条目。 */
class RootModuleLogReader {

    fun read(limit: Int = 2000): List<DiagnosticLogEntry> {
        val lines = ArrayList<String>(limit)
        val command = "if [ \"\$(id -u)\" != 0 ]; then exit 13; fi; " +
            "f=\$(ls -t /data/adb/lspd/log/modules_*.log 2>/dev/null | head -1); " +
            "[ -n \"\$f\" ] || exit 3; tail -n $limit \"\$f\""
        val result = RootCommandStream().run(command) { input ->
            input.bufferedReader().useLines { reader -> reader.forEach { lines.add(it) } }
        }
        if (!result.success) {
            throw IOException(result.error ?: "读取模块日志失败：退出码 ${result.exitCode ?: "超时"}")
        }
        return lines.mapNotNull { parse(it) }.sortedByDescending { it.timestamp }
    }

    private fun parse(line: String): DiagnosticLogEntry? {
        val match = LINE.matchEntire(line) ?: return null
        val timestamp = match.groupValues[1].replace('T', ' ')
        val level = when (match.groupValues[2]) {
            "E" -> "ERROR"
            "W" -> "WARN"
            else -> "INFO"
        }
        val packageName = match.groupValues[3]
        val tag = match.groupValues[4]
        // 人脸追踪的 INFO 每秒数十条，页面只保留它的问题记录。
        if (tag == "SuperIslandFaceTrace" && level == "INFO") return null
        val message = match.groupValues[5].trim()
        if (message.isEmpty()
            || message.startsWith("at ")
            || message.startsWith("Caused by")
            || message.startsWith("...")
        ) return null
        return DiagnosticLogEntry(
            timestamp,
            level,
            "模块·$tag",
            message,
            listOf("来源：$packageName", "原始：${line.trim()}").joinToString("\n")
        )
    }

    private companion object {
        val LINE = Regex(
            "^\\[\\s*([0-9T:.\\-]+)\\s+\\d+:\\s*\\d+:\\s*\\d+\\s+([VDIWE])/LSPosedFramework\\s*\\]\\s+" +
                "\\(([^)]*)\\)\\[com\\.leon\\.superisland,([^,]+),[^]]*\\]\\s?(.*)$"
        )
    }
}

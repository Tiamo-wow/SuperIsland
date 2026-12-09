package com.leon.superisland.diagnostics

import java.io.Reader
import java.io.Writer

/** 按日志事件过滤，保留属于已匹配事件的异常堆栈及其他续行。 */
internal object ModuleLogFilter {
    enum class Format { LSPOSED, LOGCAT }

    private val lsposedHeader = Regex("^\\s*\\[(?:\\s*\\d{4}-\\d{2}-\\d{2}[^]\\r\\n]*|\\s*[A-Z]/LSPosed[^]\\r\\n]*)\\]")
    private val logcatHeader = Regex("^\\s*(?:\\d{4}-)?\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}\\.\\d+\\s+\\d+\\s+\\d+\\s+[VDIWEFAS]\\s+([^:]+):")
    private val moduleMarker = Regex("^\\s*\\[[^]\\r\\n]*\\]\\s*(?:\\([^)]*\\)\\s*)?\\[com\\.leon\\.superisland(?:,[^]\\r\\n]*)?\\]")
    private val tags = setOf("SuperIsland", "SuperIslandFaceTrace", "SuperIslandMaterial", "SuperIslandPreview", "SuperIslandLog")

    fun filter(input: Reader, output: Writer, format: Format) {
        var selected = false
        input.buffered().useLines { lines ->
            lines.forEach { line ->
                when (format) {
                    Format.LSPOSED -> if (lsposedHeader.containsMatchIn(line)) selected = moduleMarker.containsMatchIn(line)
                    Format.LOGCAT -> logcatHeader.find(line)?.let { selected = it.groupValues[1].trim() in tags }
                }
                if (selected) { output.write(line); output.write("\n") }
            }
        }
    }
}

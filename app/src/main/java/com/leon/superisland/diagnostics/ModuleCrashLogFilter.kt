package com.leon.superisland.diagnostics

import java.io.Reader
import java.io.Writer

/** 仅保留包含模块堆栈或模块进程的完整 Android 崩溃事件。 */
internal object ModuleCrashLogFilter {
    private val header = Regex("^\\s*(?:\\d{4}-)?\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}\\.\\d+\\s+(\\d+)\\s+(\\d+)\\s+[VDIWEFAS]\\s+AndroidRuntime:\\s?(.*)$")
    private val moduleFrame = Regex("^\\s*at\\s+(?:com\\.leon\\.superisland|com\\.android\\.systemui\\.faceisland)\\.")
    private val moduleProcess = Regex("^Process:\\s*com\\.leon\\.superisland(?:[:,\\s]|$)")

    private class Event {
        val text = StringBuilder()
        var belongsToModule = false
    }

    fun filter(input: Reader, output: Writer) {
        val events = linkedMapOf<String, Event>()
        var lastKey: String? = null
        fun finish(key: String) {
            events.remove(key)?.let { if (it.belongsToModule) output.write(it.text.toString()) }
        }
        input.buffered().useLines { lines ->
            lines.forEach { line ->
                val match = header.matchEntire(line)
                if (match == null) {
                    lastKey?.let { events[it]?.text?.append(line)?.append('\n') }
                } else {
                    val key = "${match.groupValues[1]}:${match.groupValues[2]}"
                    val message = match.groupValues[3]
                    if (message.startsWith("FATAL EXCEPTION:") || message.startsWith("*** FATAL EXCEPTION IN SYSTEM PROCESS:")) {
                        finish(key)
                        events[key] = Event()
                    }
                    events[key]?.let { event ->
                        event.text.append(line).append('\n')
                        if (moduleFrame.containsMatchIn(message) || moduleProcess.containsMatchIn(message)) event.belongsToModule = true
                    }
                    lastKey = key
                }
            }
        }
        events.keys.toList().forEach(::finish)
    }
}

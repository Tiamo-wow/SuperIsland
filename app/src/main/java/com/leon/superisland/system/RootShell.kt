package com.leon.superisland.system

import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** 统一执行需要 Root 的命令，供重启系统界面和读取诊断日志使用。 */
internal object RootShell {
    fun execute(command: String, timeoutSeconds: Long): RootShellResult {
        return runCatching {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = StringBuilder()
            val reader = thread(
                start = true,
                isDaemon = true,
                name = "super-island-root-reader",
            ) {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(output) {
                            if (output.length < MAX_OUTPUT_CHARS) {
                                val remaining = MAX_OUTPUT_CHARS - output.length
                                output.append(line.take(remaining.coerceAtLeast(0)))
                                if (output.length < MAX_OUTPUT_CHARS) output.append('\n')
                            }
                        }
                    }
                }
            }
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                reader.join(1_000)
                val collectedOutput = synchronized(output) { output.toString() }
                return@runCatching RootShellResult(
                    success = false,
                    exitCode = null,
                    output = collectedOutput,
                    timedOut = true,
                    outputLimitReached = collectedOutput.length >= MAX_OUTPUT_CHARS,
                )
            }
            reader.join(1_000)
            val collectedOutput = synchronized(output) { output.toString() }
            RootShellResult(
                success = process.exitValue() == 0,
                exitCode = process.exitValue(),
                output = collectedOutput,
                timedOut = false,
                outputLimitReached = collectedOutput.length >= MAX_OUTPUT_CHARS,
            )
        }.getOrElse { error ->
            RootShellResult(
                success = false,
                exitCode = null,
                output = "异常：${error.message ?: error::class.java.simpleName}\n",
                timedOut = false,
            )
        }
    }

    private const val MAX_OUTPUT_CHARS = 6_000_000
}

/** Root 命令执行结果。 */
internal data class RootShellResult(
    val success: Boolean,
    val exitCode: Int?,
    val output: String,
    val timedOut: Boolean,
    val outputLimitReached: Boolean = false,
)

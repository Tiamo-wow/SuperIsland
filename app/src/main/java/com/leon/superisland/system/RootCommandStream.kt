package com.leon.superisland.system

import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** Root 命令流的执行状态。 */
data class RootStreamResult(val exitCode: Int?, val timedOut: Boolean, val error: String?, val consumerFinished: Boolean = true) {
    val success: Boolean get() = exitCode == 0 && !timedOut && error == null && consumerFinished
}

/** 流式读取标准输出，错误输出与数据分开处理。 */
class RootCommandStream {
    fun run(command: String, timeoutSeconds: Long = 90, consumer: (InputStream) -> Unit): RootStreamResult {
        var process: Process? = null
        return try {
            val running = ProcessBuilder("su", "-c", command).start()
            process = running
            val errors = StringBuilder()
            val consumerError = AtomicReference<Throwable?>()
            val outputThread = thread(isDaemon = true, name = "root-output") {
                try { running.inputStream.use(consumer) } catch (error: Throwable) {
                    consumerError.set(error)
                    running.destroyForcibly()
                }
            }
            val errorThread = thread(isDaemon = true, name = "root-error") {
                try {
                    running.errorStream.bufferedReader().use { reader ->
                        val buffer = CharArray(4096)
                        while (true) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            if (errors.length < 16384) errors.append(buffer, 0, minOf(count, 16384 - errors.length))
                        }
                    }
                } catch (_: Exception) { }
            }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds.coerceAtLeast(0))
            val finished = running.waitFor(timeoutSeconds.coerceAtLeast(0), TimeUnit.SECONDS)
            if (!finished) running.destroyForcibly()
            val remainingMs = TimeUnit.NANOSECONDS.toMillis((deadline - System.nanoTime()).coerceAtLeast(0))
            outputThread.join(remainingMs.coerceAtLeast(1))
            val timedOut = !finished || outputThread.isAlive
            if (timedOut) {
                running.destroyForcibly()
                thread(isDaemon = true, name = "root-output-close") {
                    try { running.inputStream.close() } catch (_: Exception) { }
                }
                outputThread.join(1000)
            }
            errorThread.join(1000)
            val exception = consumerError.get()
            val error = when {
                exception != null -> exception.message ?: exception.javaClass.simpleName
                finished && running.exitValue() != 0 && !errorThread.isAlive -> errors.toString().trim().ifEmpty { null }
                else -> null
            }
            RootStreamResult(if (finished) running.exitValue() else null, timedOut, error, !outputThread.isAlive)
        } catch (error: Exception) {
            process?.destroyForcibly()
            RootStreamResult(null, false, error.message ?: error.javaClass.simpleName)
        }
    }

    companion object {
        /** 安全拼接单个 shell 参数。 */
        fun quote(path: String): String = "'" + path.replace("'", "'\\''") + "'"
    }
}

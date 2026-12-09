package com.leon.superisland.diagnostics

import java.io.Closeable
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 已写入归档的文件长度和摘要。 */
data class DiagnosticArchiveFile(val bytes: Long, val sha256: String)

/** 逐文件流式写入诊断归档。 */
class DiagnosticArchiveWriter(output: OutputStream) : Closeable {
    private val zip = ZipOutputStream(output.buffered())

    fun addFile(name: String, file: File): DiagnosticArchiveFile {
        val digest = MessageDigest.getInstance("SHA-256")
        var length = 0L
        file.inputStream().buffered().use { input ->
            zip.putNextEntry(ZipEntry(name))
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                zip.write(buffer, 0, count)
                digest.update(buffer, 0, count)
                length += count
            }
            zip.closeEntry()
        }
        return DiagnosticArchiveFile(length, digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) })
    }

    fun addText(name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    override fun close() = zip.close()
}

package com.leon.superisland.diagnostics

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.leon.superisland.BuildConfig
import com.leon.superisland.settings.SettingsStore
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** 将诊断资料流式保存为 ZIP。 */
class DiagnosticLogExporter(private val context: Context) {
    fun export(store: DiagnosticLogStore, includeApks: Boolean, onProgress: (String) -> Unit = {}): LogExportResult {
        val name = "super-island-diagnostics-v${BuildConfig.VERSION_NAME}-${SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(Date())}.zip"
        val temporaryDirectory = File(context.cacheDir, "diagnostic-${java.util.UUID.randomUUID()}")
        val warnings = mutableListOf<String>()
        return try {
            val collectedAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.ROOT).format(Date())
            val settings = runCatching { settingsSnapshot() }.getOrElse {
                warnings.add("无法读取当前设置：${it.message ?: it.javaClass.simpleName}")
                JSONObject().put("status", "failed").put("message", it.message ?: it.javaClass.simpleName)
            }
            check(temporaryDirectory.mkdir()) { "无法创建临时目录" }
            onProgress("正在收集应用日志")
            val applicationFile = File(temporaryDirectory, "application.log")
            val snapshot = applicationFile.outputStream().buffered().use { store.writeSnapshot(it) }
            if (snapshot.success && snapshot.fileCount == 0) warnings.add("没有应用日志")
            if (!snapshot.success) warnings.add("应用日志读取失败：${snapshot.message ?: "未知错误"}")
            if (snapshot.historyTruncated) warnings.add("应用历史日志已截断")
            onProgress("正在收集系统日志")
            val rootLogs = RootLogCollector().collectTo(temporaryDirectory, onProgress)
            val applicationWriteFailure = rootLogs.firstOrNull { it.name == "module-runtime.log" }?.file?.let { log ->
                log.useLines { lines -> lines.any { it.contains("无法写入诊断日志") } }
            } == true
            if (applicationWriteFailure) warnings.add("应用日志曾发生写入失败")
            for (log in rootLogs) {
                if (log.status == "failed" || log.status == "partial" || (log.status == "not_present" && log.name != "lsposed-previous.log")) {
                    warnings.add("${log.name}：${log.message ?: log.status}")
                }
            }
            onProgress("正在保存诊断压缩包")
            val path = publish(name) { output ->
                DiagnosticArchiveWriter(output).use { writer ->
                    val sources = JSONArray()
                    val application = JSONObject().put("name", "application.log")
                        .put("status", if (!snapshot.success) "failed" else if (snapshot.fileCount == 0) "not_present" else if (snapshot.historyTruncated || applicationWriteFailure) "partial" else "complete")
                        .put("collectionComplete", snapshot.success)
                        .put("historyTruncatedByCurrentRotation", if (snapshot.success) snapshot.historyTruncated else JSONObject.NULL)
                        .put("writeFailureDetected", applicationWriteFailure).put("fileCount", snapshot.fileCount)
                        .put("historyCoverage", "旧版本裁剪和手动清除无法判断；轮转标记只反映当前版本发现的覆盖")
                    snapshot.message?.let { application.put("message", it) }
                    if (applicationFile.isFile) {
                        val saved = writer.addFile("logs/application.log", applicationFile)
                        application.put("bytes", saved.bytes).put("sha256", saved.sha256)
                    }
                    sources.put(application)
                    for (log in rootLogs) {
                        val source = JSONObject().put("name", log.name).put("status", log.status)
                            .put("collectionComplete", log.status == "complete")
                            .put("historyTruncated", JSONObject.NULL)
                            .put("historyCoverage", "仅包含导出时可读取的内容；系统或 LSPosed 以前清除、轮转的历史无法判断")
                        log.message?.let { source.put("message", it) }
                        if (log.file?.isFile == true) {
                            val saved = writer.addFile("logs/${log.name}", log.file)
                            source.put("bytes", saved.bytes).put("sha256", saved.sha256)
                        }
                        sources.put(source)
                    }
                    val apks = if (includeApks) TargetApkCollector(context, temporaryDirectory).collect(writer, onProgress) else JSONArray()
                    for (index in 0 until apks.length()) {
                        val apk = apks.getJSONObject(index)
                        if (apk.optString("status") != "complete") warnings.add("应用 ${apk.optString("package")}：${apk.optString("message", apk.optString("status"))}")
                    }
                    val report = JSONObject().put("collectedAt", collectedAt).put("moduleVersion", BuildConfig.VERSION_NAME)
                        .put("moduleVersionCode", BuildConfig.VERSION_CODE)
                        .put("device", JSONObject().put("manufacturer", Build.MANUFACTURER).put("model", Build.MODEL)
                            .put("androidVersion", Build.VERSION.RELEASE).put("sdk", Build.VERSION.SDK_INT).put("build", Build.DISPLAY))
                        .put("settings", settings).put("sources", sources).put("apksSelected", includeApks).put("apks", apks)
                    writer.addText("report.json", report.toString(2))
                }
            }
            LogExportResult(true, path, null, warnings.takeIf { it.isNotEmpty() }?.joinToString("；"))
        } catch (error: Exception) {
            LogExportResult(false, "", error.message ?: error.javaClass.simpleName, warnings.takeIf { it.isNotEmpty() }?.joinToString("；"))
        } finally {
            temporaryDirectory.deleteRecursively()
        }
    }

    /** 只导出模块的用户可调配置，不读取其他应用的数据。 */
    private fun settingsSnapshot(): JSONObject {
        val settings = SettingsStore(context)
        return JSONObject().put("status", "complete")
            .put("moduleEnabled", settings.isEnabled()).put("lockscreenEnabled", settings.isLockscreenEnabled())
            .put("appLockEnabled", settings.isAppLockEnabled()).put("diagnosticEnabled", settings.isDiagnosticEnabled())
            .put("previewEnabled", settings.isDebugPreviewEnabled()).put("successGlyph", settings.getSuccessGlyphMode())
            .put("animationMode", settings.getFaceAnimationMode()).put("materialStyle", settings.getMaterialStyle())
            .put("materialBackground", settings.getMaterialBackgroundMode()).put("widthPercent", settings.getWidthPercent())
            .put("iconEdgeOffsetDp", settings.getIconEdgeOffsetDp()).put("desktopExitHoldMs", settings.getDesktopExitHoldMs())
            .put("appLockExitHoldMs", settings.getAppLockExitHoldMs()).put("appLockSuccessHidden", settings.isAppLockSuccessIslandHidden())
            .put("fingerprintIslandHidden", settings.isFingerprintIslandHidden()).put("launcherIconHidden", settings.isLauncherIconHidden())
            .put("appTheme", settings.getAppThemeMode().name)
    }

    private fun publish(fileName: String, write: (OutputStream) -> Unit): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val directory = "${Environment.DIRECTORY_DOWNLOADS}/超级岛"
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, directory)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }) ?: error("无法创建 Download 文件")
            try {
                resolver.openOutputStream(uri)?.use(write) ?: error("无法打开 Download 文件")
                check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) > 0) { "无法完成文件发布" }
                return "$directory/$fileName"
            } catch (error: Exception) {
                resolver.delete(uri, null, null)
                throw error
            }
        }
        @Suppress("DEPRECATION")
        val directory = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "超级岛")
        check(directory.isDirectory || directory.mkdirs()) { "无法创建 Download/超级岛目录" }
        val file = File(directory, fileName)
        try {
            file.outputStream().use(write)
            return file.absolutePath
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }
}

/** 日志导出结果。 */
data class LogExportResult(val success: Boolean, val displayPath: String, val errorMessage: String?, val warningMessage: String? = null)

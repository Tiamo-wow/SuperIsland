package com.leon.superisland.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import com.leon.superisland.system.RootCommandStream
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** 收集当前设备已安装的目标 APK。 */
class TargetApkCollector(private val context: Context, private val temporaryDirectory: File) {
    fun collect(writer: DiagnosticArchiveWriter, progress: (String) -> Unit): JSONArray {
        val packages = JSONArray()
        for (packageName in listOf("com.android.systemui", "miui.systemui.plugin", "com.miui.securitycenter")) {
            progress("正在收集应用：$packageName")
            val item = JSONObject().put("package", packageName)
            val files = JSONArray()
            item.put("files", files)
            packages.put(item)
            val info = try {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            } catch (_: PackageManager.NameNotFoundException) {
                item.put("status", "not_present").put("message", "未找到应用")
                continue
            } catch (error: Exception) {
                item.put("status", "failed").put("message", "读取应用信息失败：${error.message ?: error.javaClass.simpleName}")
                continue
            }
            item.put("versionName", info.versionName ?: "")
            @Suppress("DEPRECATION")
            item.put("versionCode", if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong())
            val app = info.applicationInfo
            if (app == null || app.sourceDir.isNullOrBlank()) {
                item.put("status", "failed").put("message", "缺少 APK 路径")
                continue
            }
            val paths = listOf(app.sourceDir) + (app.splitSourceDirs?.toList() ?: emptyList())
            var failures = 0
            for ((index, path) in paths.withIndex()) {
                progress("正在收集应用：$packageName（${File(path).name}）")
                val entry = JSONObject().put("sourceFileName", File(path).name)
                files.put(entry)
                val safeName = if (index == 0) "base.apk" else "split-$index-${File(path).name.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
                val temporaryFile = File(temporaryDirectory, "target-apk.tmp")
                try {
                    val root = RootCommandStream()
                    val quoted = RootCommandStream.quote(path)
                    var statText = ""
                    val stat = root.run("test -f $quoted && stat -c %s $quoted") { input -> statText = input.bufferedReader().readText().trim() }
                    val expected = statText.toLongOrNull()
                    if (!stat.success || expected == null) {
                        failures++
                        entry.put("status", "failed").put("message", "文件不存在或无法读取大小：${stat.error ?: path}")
                        continue
                    }
                    entry.put("expectedBytes", expected)
                    val result = root.run("cat $quoted") { input -> temporaryFile.outputStream().buffered().use { input.copyTo(it) } }
                    val actualBytes = temporaryFile.length()
                    if (!TargetApkStaging.validate(temporaryFile, expected, result.success)) {
                        failures++
                        entry.put("status", "partial").put("message", "读取失败或长度不一致：${result.error ?: "${actualBytes}/$expected"}")
                        continue
                    }
                    val archivePath = "apks/$packageName/$safeName"
                    val saved = writer.addFile(archivePath, temporaryFile)
                    entry.put("status", "complete").put("archivePath", archivePath).put("bytes", saved.bytes).put("sha256", saved.sha256)
                } finally {
                    temporaryFile.delete()
                }
            }
            item.put("status", if (failures == 0) "complete" else if (failures == paths.size) "failed" else "partial")
            if (failures > 0) {
                val messages = (0 until files.length()).map { files.getJSONObject(it) }
                    .filter { it.optString("status") != "complete" }
                    .map { "${it.optString("sourceFileName")}：${it.optString("message")}" }
                item.put("message", messages.joinToString("；"))
            }
        }
        return packages
    }
}

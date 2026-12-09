package com.leon.superisland.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.roundToInt

/** 壁纸数据以及是否使用备用预览背景。 */
data class PreviewWallpaper(val bytes: ByteArray, val isFallback: Boolean)

/** 从当前用户壁纸生成顶部快照，并覆盖预览要求的最低视域。 */
object RootWallpaperReader {
    /** 读取壁纸，无法读取时返回备用背景。 */
    fun read(context: Context, minimumHeightDp: Int = 0): Result<PreviewWallpaper> = runCatching {
        val user = android.os.Process.myUid() / 100000
        val command = "for f in /data/system/users/$user/wallpaper_lock /data/system/users/$user/wallpaper; do if [ -s \"\$f\" ]; then cat \"\$f\"; exit; fi; done; exit 4"
        val process = try {
            ProcessBuilder("su", "-c", command).start()
        } catch (_: IOException) {
            return@runCatching fallback(context, minimumHeightDp)
        } catch (_: SecurityException) {
            return@runCatching fallback(context, minimumHeightDp)
        }
        val output = ByteArrayOutputStream()
        var readError: Throwable? = null
        val reader = thread(name = "wallpaper-binary-reader", isDaemon = true) {
            try {
                process.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    var count = input.read(buffer)
                    while (count >= 0) {
                        if (output.size() + count > 32 * 1024 * 1024) error("壁纸文件超过读取上限")
                        output.write(buffer, 0, count)
                        count = input.read(buffer)
                    }
                }
            } catch (error: Throwable) { readError = error; process.destroyForcibly() }
        }
        val errors = thread(name = "wallpaper-error-reader", isDaemon = true) {
            runCatching { process.errorStream.use { it.copyTo(java.io.OutputStream.nullOutputStream()) } }
        }
        try {
            if (!process.waitFor(12, TimeUnit.SECONDS)) return@runCatching fallback(context, minimumHeightDp)
            reader.join(1500)
            check(!reader.isAlive) { "壁纸读取尚未完成" }
            readError?.let { throw it }
            if (process.exitValue() != 0 || output.size() == 0) return@runCatching fallback(context, minimumHeightDp)
        } finally {
            process.destroyForcibly()
            errors.join(300)
        }
        val bytes = output.toByteArray()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        check(bounds.outWidth > 0 && bounds.outHeight > 0) { "当前壁纸未提供可读取的静态画面" }
        val options = BitmapFactory.Options().apply { inSampleSize = 1 }
        while (bounds.outWidth / options.inSampleSize > 2160 || bounds.outHeight / options.inSampleSize > 4608) options.inSampleSize *= 2
        val original = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: error("壁纸解码失败")
        val metrics = context.resources.displayMetrics
        val targetWidth = 720
        val targetHeight = (targetWidth * metrics.heightPixels.toFloat() / metrics.widthPixels).roundToInt()
        val scale = max(targetWidth.toFloat() / original.width, targetHeight.toFloat() / original.height)
        val scaled = Bitmap.createScaledBitmap(original, (original.width * scale).roundToInt(), (original.height * scale).roundToInt(), true)
        val minimumHeight = (minimumHeightDp * metrics.density * targetWidth / metrics.widthPixels).roundToInt()
        val cropHeight = max(targetHeight / 2, minimumHeight).coerceAtMost(targetHeight)
        val crop = Bitmap.createBitmap(scaled, ((scaled.width - targetWidth) / 2).coerceAtLeast(0), ((scaled.height - targetHeight) / 2).coerceAtLeast(0), targetWidth, cropHeight)
        val encoded = ByteArrayOutputStream()
        crop.compress(Bitmap.CompressFormat.JPEG, 80, encoded)
        if (crop !== scaled) crop.recycle()
        if (scaled !== original) scaled.recycle()
        original.recycle()
        check(encoded.size() < 500_000) { "壁纸预览过大，请使用较小的静态壁纸重试" }
        PreviewWallpaper(encoded.toByteArray(), isFallback = false)
    }

    private fun fallback(context: Context, minimumHeightDp: Int) =
        PreviewWallpaper(PreviewFallbackWallpaper.create(context, minimumHeightDp), isFallback = true)
}

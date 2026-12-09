package com.leon.superisland.wallpaper

import android.content.Context
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 生成无法读取壁纸时使用的中性灰渐变背景。 */
internal object PreviewFallbackWallpaper {
    private const val WIDTH = 256

    fun create(context: Context, minimumHeightDp: Int): ByteArray {
        val metrics = context.resources.displayMetrics
        val screenWidth = metrics.widthPixels.coerceAtLeast(1)
        val requiredHeight = max(metrics.heightPixels.coerceAtLeast(1) / 2.0,
            minimumHeightDp.coerceAtLeast(0).toDouble() * metrics.density.coerceAtLeast(0f))
        val height = ceil(WIDTH * requiredHeight / screenWidth).toInt().coerceIn(1, 2048)
        val pixels = IntArray(WIDTH * height)
        val directionX = .42261827f
        val directionY = .9063078f
        val gradientLength = WIDTH * directionX + height * directionY
        for (y in 0 until height) {
            val vertical = (y + .5f) / height
            for (x in 0 until WIDTH) {
                val horizontal = (x + .5f) / WIDTH
                // 按预览图中的斜向渐变及两处柔和亮纹生成中性灰。
                val position = (.5f + ((horizontal - .5f) * WIDTH * directionX +
                    (vertical - .5f) * height * directionY) / gradientLength).coerceIn(0f, 1f)
                var gray = if (position <= .48f) 104f - 8f * position / .48f
                    else 96f - 16f * (position - .48f) / .52f
                val rightLight = glow(horizontal, vertical, .91f, .42f, .60f, .75f)
                gray += (170f - gray) * rightLight
                val leftLight = glow(horizontal, vertical, .12f, .95f, .80f, .70f)
                gray += (212f - gray) * leftLight
                val channel = gray.roundToInt().coerceIn(0, 255)
                pixels[y * WIDTH + x] = -0x1000000 or (channel shl 16) or (channel shl 8) or channel
            }
        }
        val bitmap = Bitmap.createBitmap(pixels, WIDTH, height, Bitmap.Config.ARGB_8888)
        val encoded = ByteArrayOutputStream()
        try {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, encoded)) { "预览背景生成失败" }
        } finally {
            bitmap.recycle()
        }
        check(encoded.size() < 500_000) { "预览背景过大" }
        return encoded.toByteArray()
    }

    private fun glow(x: Float, y: Float, centerX: Float, centerY: Float, radiusX: Float, radiusY: Float): Float {
        val dx = (x - centerX) / radiusX
        val dy = (y - centerY) / radiusY
        return (1f - sqrt(dx * dx + dy * dy) / .75f).coerceIn(0f, 1f) * .14f
    }
}

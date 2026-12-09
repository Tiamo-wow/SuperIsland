package com.leon.superisland.ui.preview

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leon.superisland.settings.PinLayoutConfig
import com.leon.superisland.wallpaper.RootWallpaperReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 预览用的一次性布局参数，直接来自面板当前选中项。 */
data class PinLayoutPreviewConfig(
    val enabled: Boolean = PinLayoutConfig.DEFAULT_ENABLED,
    val rowSpacingDeltaDp: Int = PinLayoutConfig.DEFAULT_ROW_SPACING_DP,
    val keyboardHeightDeltaDp: Int = PinLayoutConfig.DEFAULT_KEYBOARD_HEIGHT_DELTA_DP,
    val horizontalMarginDp: Int = PinLayoutConfig.DEFAULT_HORIZONTAL_MARGIN_DP,
    val buttonRadiusPercent: Int = PinLayoutConfig.DEFAULT_BUTTON_RADIUS_PERCENT,
    val pinGlass: Boolean = false,
    val followPrompt: Boolean = PinLayoutConfig.DEFAULT_FOLLOW_PROMPT_ENABLED,
    val promptHeightDeltaDp: Int = PinLayoutConfig.DEFAULT_PROMPT_HEIGHT_DELTA_DP,
)

/** 预览需要展示的壁纸，页面内多个预览卡片共享同一份解码结果。 */
data class PinLayoutWallpaperState(
    val bitmap: ImageBitmap? = null,
    val isFallback: Boolean = false,
)

/** 只读取一次锁屏壁纸，供大预览和悬浮小窗共用。 */
@Composable
fun rememberPinLayoutWallpaper(): PinLayoutWallpaperState {
    val context = LocalContext.current
    var state by remember { mutableStateOf(PinLayoutWallpaperState()) }
    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { RootWallpaperReader.read(context, 0) }
        val preview = result.getOrNull() ?: return@LaunchedEffect
        state = PinLayoutWallpaperState(
            bitmap = runCatching {
                BitmapFactory.decodeByteArray(preview.bytes, 0, preview.bytes.size)?.asImageBitmap()
            }.getOrNull(),
            isFallback = preview.isFallback,
        )
    }
    return state
}

/**
 * 锁屏密码页的等比示意图。
 *
 * <p>几何直接对齐 HyperOS 4 屏下指纹机型的 {@code KeyguardPINView}：容器宽 310dp、
 * 6 行等权、行高 62dp（FOD 下容器高约 474.8dp）。四个参数互不影响：
 * 行间距增高时容器同步增高，行高与按钮直径不变；纵向位置只移动整块键盘；
 * 左右边距改容器宽度；按钮直径只跟“按钮半径”走。</p>
 */
@Composable
fun PinLayoutPreviewCard(
    config: PinLayoutPreviewConfig,
    modifier: Modifier = Modifier,
    previewHeight: Dp = 300.dp,
    cornerRadius: Dp = 18.dp,
    showFallbackHint: Boolean = true,
    fillWidth: Boolean = true,
    wallpaperState: PinLayoutWallpaperState = rememberPinLayoutWallpaper(),
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val metrics = context.resources.displayMetrics
    val screenWidth = metrics.widthPixels.coerceAtLeast(1).toFloat()
    val screenHeight = metrics.heightPixels.coerceAtLeast(1).toFloat()
    val measurer = rememberTextMeasurer()
    val previewModifier = Modifier.height(previewHeight).aspectRatio(screenWidth / screenHeight)
        .clip(RoundedCornerShape(cornerRadius)).background(Color(0xFF232326))
    // 限高保证开关、滑块与重置按钮能同屏看到；悬浮小窗只包住预览本身。
    Box(if (fillWidth) modifier.fillMaxWidth() else modifier, contentAlignment = Alignment.Center) {
        Box(previewModifier) {
            wallpaperState.bitmap?.let { image ->
                Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
            Canvas(Modifier.matchParentSize()) {
                drawPreview(config, density.density, density.fontScale, screenWidth, screenHeight, measurer)
            }
            if (showFallbackHint && wallpaperState.isFallback) {
                Column(
                    Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp, start = 10.dp, end = 10.dp),
                ) {
                    Text(
                        "授予 Root 权限后可显示当前壁纸",
                        style = MiuixTheme.textStyles.footnote2,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        fontSize = 10.sp,
                    )
                }
            }
        }
    }
}

private const val ROW_HEIGHT_DP = 62f
private const val ROW0_MARGIN_DP = 27f
private const val ROW_1_3_MARGIN_DP = 5.33f
private const val ROW4_MARGIN_DP = 32f
private const val ROW5_MARGIN_DP = 0f
private const val BASE_BOTTOM_SPACE_DP = 64f
private const val BASE_CONTAINER_WIDTH_DP = 310f
private const val MIN_CONTAINER_WIDTH_DP = 180f
/** 关闭自定义布局且开启柔光玻璃时，现版的整体抬高与逐行偏移。 */
private val LEGACY_SHIFT_DP = floatArrayOf(76f, 60f, 40f, 20f, 0f, 0f)

private fun DrawScope.drawPreview(
    config: PinLayoutPreviewConfig,
    densityScale: Float,
    fontScale: Float,
    screenWidthPx: Float,
    screenHeightPx: Float,
    measurer: TextMeasurer,
) {
    val scale = size.width / screenWidthPx
    val unit = densityScale * scale
    fun px(dp: Float) = dp * unit
    fun textSize(pixel: Float): TextUnit = (pixel / (densityScale * fontScale)).sp

    drawRect(Color(0x59000000))
    val white = Color.White

    val legacy = !config.enabled && config.pinGlass
    val shift = if (legacy) LEGACY_SHIFT_DP else FloatArray(6)

    val spacing = if (config.enabled) config.rowSpacingDeltaDp.toFloat() else 0f
    val margins = floatArrayOf(
        ROW0_MARGIN_DP,
        (ROW_1_3_MARGIN_DP + spacing).coerceAtLeast(0f),
        (ROW_1_3_MARGIN_DP + spacing).coerceAtLeast(0f),
        (ROW_1_3_MARGIN_DP + spacing).coerceAtLeast(0f),
        ROW4_MARGIN_DP,
        ROW5_MARGIN_DP,
    )
    // 行间距多占的高度由容器补足，所以行高恒为 62dp。
    var containerHeightDp = ROW_HEIGHT_DP * 6f
    for (margin in margins) containerHeightDp += margin
    // 系统基准容器高度，用于换算提示文字跟随时的纵向位移。
    val baseContainerHeightDp = ROW_HEIGHT_DP * 6f + ROW0_MARGIN_DP + ROW_1_3_MARGIN_DP * 3f +
        ROW4_MARGIN_DP + ROW5_MARGIN_DP

    var bottomSpaceDp = BASE_BOTTOM_SPACE_DP
    var sinkDp = 0f
    if (config.enabled) {
        val desired = BASE_BOTTOM_SPACE_DP + config.keyboardHeightDeltaDp
        if (desired < 0f) {
            sinkDp = (-desired).coerceAtMost(28f)
            bottomSpaceDp = 0f
        } else {
            bottomSpaceDp = desired.coerceAtMost(220f)
        }
    }

    val screenWidthDp = screenWidthPx / densityScale
    val containerWidthDp = if (config.enabled) {
        (BASE_CONTAINER_WIDTH_DP - 2f * config.horizontalMarginDp)
            .coerceIn(MIN_CONTAINER_WIDTH_DP, screenWidthDp)
    } else BASE_CONTAINER_WIDTH_DP

    val containerWidth = px(containerWidthDp)
    val containerHeight = px(containerHeightDp)
    val containerLeft = (size.width - containerWidth) / 2f
    val containerTop = size.height - px(bottomSpaceDp) - containerHeight + px(sinkDp)

    val rowHeight = px(ROW_HEIGHT_DP)
    fun rowTop(index: Int): Float {
        var offset = containerTop
        for (i in 0 until index) offset += rowHeight + px(margins[i])
        return offset - px(shift[index])
    }

    // 顶部：锁头 + “输入密码”，与真实 bouncer 一致，不画时钟与日期。
    // 跟随开关按 pin_container 顶边位移联动；手动高度增量在其基础上再叠加（正值上移）。
    val baseContainerTop = size.height - px(BASE_BOTTOM_SPACE_DP) - px(baseContainerHeightDp)
    val baseHeaderCenterY = baseContainerTop - px(96f)
    val promptShift = (if (config.enabled && config.followPrompt) containerTop - baseContainerTop else 0f) -
        px(if (config.enabled) config.promptHeightDeltaDp.toFloat() else 0f)
    val headerCenterY = if (config.enabled && (config.followPrompt || config.promptHeightDeltaDp != 0)) {
        val lowest = px(58f)
        val highest = (containerTop - px(46f)).coerceAtLeast(lowest)
        (baseHeaderCenterY + promptShift).coerceIn(lowest, highest)
    } else baseHeaderCenterY
    drawLockIcon(Offset(size.width / 2f, headerCenterY), px(11f), white.copy(alpha = .92f), px(1.6f))
    drawCentered(
        measurer, "输入密码", textSize(px(15f)),
        size.width / 2f, headerCenterY + px(30f), white.copy(alpha = .92f), FontWeight.Normal,
    )

    // 密码圆点。
    val dotRadius = px(6.5f)
    val dotGap = px(17f)
    val dotTotal = dotRadius * 12f + dotGap * 5f
    val dotCenterY = rowTop(0) + rowHeight / 2f
    for (i in 0 until 6) {
        val center = Offset(
            (size.width - dotTotal) / 2f + dotRadius + i * (dotRadius * 2f + dotGap),
            dotCenterY,
        )
        if (i < 2) drawCircle(white, dotRadius, center)
        else drawCircle(white.copy(alpha = .32f), dotRadius, center, style = Stroke(px(2f)))
    }

    // 按钮直径只由“按钮半径”决定：基准 62dp × 系数。
    val radiusScale = if (config.enabled) {
        PinLayoutConfig.buttonRadiusScale(config.buttonRadiusPercent)
    } else 1.1f
    val diameter = px(ROW_HEIGHT_DP) * radiusScale
    val cellWidth = containerWidth / 3f
    val letters = arrayOf(
        arrayOf("", "ABC", "DEF"),
        arrayOf("GHI", "JKL", "MNO"),
        arrayOf("PQRS", "TUV", "WXYZ"),
    )

    for (row in 1..4) {
        val top = rowTop(row)
        for (col in 0 until 3) {
            val centerX = containerLeft + cellWidth * (col + .5f)
            val centerY = top + rowHeight / 2f
            val isDelete = row == 4 && col == 2
            val isEmptyCell = row == 4 && col == 0
            val label = when {
                row < 4 -> ((row - 1) * 3 + col + 1).toString()
                col == 1 -> "0"
                else -> ""
            }
            if (!isEmptyCell && !isDelete) {
                if (config.pinGlass) {
                    drawCircle(white.copy(alpha = .15f), diameter / 2f, Offset(centerX, centerY))
                    drawCircle(white.copy(alpha = .30f), diameter / 2f, Offset(centerX, centerY),
                        style = Stroke(px(1.2f)))
                } else {
                    drawCircle(white.copy(alpha = .20f), diameter / 2f, Offset(centerX, centerY),
                        style = Stroke(px(1.1f)))
                }
            }
            if (isDelete) {
                val halfWidth = diameter * .15f
                val halfHeight = diameter * .10f
                drawRoundRect(
                    color = white.copy(alpha = .88f),
                    topLeft = Offset(centerX - halfWidth, centerY - halfHeight),
                    size = Size(halfWidth * 2f, halfHeight * 2f),
                    cornerRadius = CornerRadius(halfHeight * .45f),
                    style = Stroke(px(1.5f)),
                )
                continue
            }
            if (label.isEmpty()) continue
            drawCentered(measurer, label, textSize(diameter * .33f), centerX, centerY,
                white, FontWeight.Light)
            val hint = if (row < 4) letters[row - 1][col] else ""
            if (hint.isNotEmpty()) {
                drawCentered(measurer, hint, textSize(diameter * .105f),
                    centerX, centerY + diameter * .30f, white.copy(alpha = .62f), FontWeight.Medium)
            }
        }
    }

    // 底部功能行：左“紧急呼叫”、右“取消”，与容器边缘对齐。
    val ecaCenterY = rowTop(5) + rowHeight / 2f
    val ecaSize = textSize(rowHeight * .22f)
    drawLeftAligned(measurer, "紧急呼叫", ecaSize, containerLeft, ecaCenterY,
        white.copy(alpha = .76f), FontWeight.Medium)
    drawRightAligned(measurer, "取消", ecaSize, containerLeft + containerWidth, ecaCenterY,
        white.copy(alpha = .76f), FontWeight.Medium)
}

/** 简化锁头轮廓：上半圆环 + 下半圆角矩形。 */
private fun DrawScope.drawLockIcon(center: Offset, radius: Float, color: Color, stroke: Float) {
    val bodyWidth = radius * 1.7f
    val bodyHeight = radius * 1.35f
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - bodyWidth / 2f, center.y - bodyHeight * .18f),
        size = Size(bodyWidth, bodyHeight),
        cornerRadius = CornerRadius(radius * .32f),
        style = Stroke(stroke),
    )
    drawArc(
        color = color,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(center.x - radius * .52f, center.y - bodyHeight * .18f - radius * .62f),
        size = Size(radius * 1.04f, radius * 1.24f),
        style = Stroke(stroke),
    )
}

private fun DrawScope.drawCentered(
    measurer: TextMeasurer,
    text: String,
    fontSize: TextUnit,
    centerX: Float,
    centerY: Float,
    color: Color,
    weight: FontWeight,
) {
    val measured = measurer.measure(text, TextStyle(color = color, fontSize = fontSize, fontWeight = weight))
    drawText(measured, topLeft = Offset(centerX - measured.size.width / 2f,
        centerY - measured.size.height / 2f))
}

private fun DrawScope.drawLeftAligned(
    measurer: TextMeasurer,
    text: String,
    fontSize: TextUnit,
    left: Float,
    centerY: Float,
    color: Color,
    weight: FontWeight,
) {
    val measured = measurer.measure(text, TextStyle(color = color, fontSize = fontSize, fontWeight = weight))
    drawText(measured, topLeft = Offset(left, centerY - measured.size.height / 2f))
}

private fun DrawScope.drawRightAligned(
    measurer: TextMeasurer,
    text: String,
    fontSize: TextUnit,
    right: Float,
    centerY: Float,
    color: Color,
    weight: FontWeight,
) {
    val measured = measurer.measure(text, TextStyle(color = color, fontSize = fontSize, fontWeight = weight))
    drawText(measured, topLeft = Offset(right - measured.size.width, centerY - measured.size.height / 2f))
}

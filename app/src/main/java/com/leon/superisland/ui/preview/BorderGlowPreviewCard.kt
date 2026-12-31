package com.leon.superisland.ui.preview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.leon.superisland.borderglow.IslandBorderGlowPainter
import com.leon.superisland.settings.BorderGlowConfig
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

const val BORDER_GLOW_PREVIEW_SUPER_CAPSULE = 0
const val BORDER_GLOW_PREVIEW_SUPER_EXPANDED = 1
const val BORDER_GLOW_PREVIEW_HEADSUP = 2
const val BORDER_GLOW_PREVIEW_MIDDLE = 3

/** 实时预览超级岛胶囊、展开大卡片、悬浮通知横幅与中岛的彩色边框光影及流光旋转。 */
@Composable
fun BorderGlowPreviewCard(
    mode: Int,
    onModeChange: ((Int) -> Unit)? = null,
    superEnabled: Boolean,
    expandedEnabled: Boolean,
    headsUpEnabled: Boolean,
    middleEnabled: Boolean,
    superStyle: BorderGlowConfig.Style,
    expandedStyle: BorderGlowConfig.Style,
    headsUpStyle: BorderGlowConfig.Style,
    middleStyle: BorderGlowConfig.Style,
    wallpaperState: PinLayoutWallpaperState? = null,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    height: Dp = if (compact) 94.dp else 190.dp,
    cornerRadius: Dp = if (compact) 12.dp else 20.dp,
    showModeChips: Boolean = true,
) {
    Card(
        modifier = modifier.fillMaxWidth().padding(bottom = if (compact) 0.dp else 14.dp),
        cornerRadius = cornerRadius,
        insideMargin = PaddingValues(0.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(height)) {
            val fallbackBrush = remember {
                Brush.linearGradient(
                    listOf(
                        Color(0xFF12256E),
                        Color(0xFF2244B8),
                        Color(0xFF152C8A),
                    ),
                )
            }
            Box(Modifier.matchParentSize().background(fallbackBrush))
            wallpaperState?.bitmap?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(Modifier.matchParentSize().background(Color(0x38000000)))
            }
            AndroidView(
                factory = { context -> BorderGlowPreviewView(context) },
                update = { view ->
                    view.updateState(
                        mode = mode,
                        superEnabled = superEnabled,
                        expandedEnabled = expandedEnabled,
                        headsUpEnabled = headsUpEnabled,
                        middleEnabled = middleEnabled,
                        superStyle = superStyle,
                        expandedStyle = expandedStyle,
                        headsUpStyle = headsUpStyle,
                        middleStyle = middleStyle,
                    )
                },
                modifier = Modifier.matchParentSize(),
            )
            if (showModeChips && onModeChange != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0x88000000))
                        .padding(horizontal = 3.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val chips = listOf(
                        BORDER_GLOW_PREVIEW_SUPER_CAPSULE to "超级岛",
                        BORDER_GLOW_PREVIEW_SUPER_EXPANDED to "大卡片",
                        BORDER_GLOW_PREVIEW_HEADSUP to "悬浮通知",
                        BORDER_GLOW_PREVIEW_MIDDLE to "中岛",
                    )
                    chips.forEach { (value, label) ->
                        val active = mode == value
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) Color(0xCCFFFFFF) else Color.Transparent)
                                .clickable(role = Role.Tab) { onModeChange(value) }
                                .semantics { selected = active }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MiuixTheme.textStyles.footnote2,
                                color = if (active) Color(0xFF16161A) else Color(0xE6FFFFFF),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("ViewConstructor")
private class BorderGlowPreviewView(context: Context) : View(context) {
    private val painter = IslandBorderGlowPainter()
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = AndroidColor.parseColor("#18181C")
    }
    private val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = AndroidColor.parseColor("#38FFFFFF")
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * context.resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
        color = AndroidColor.parseColor("#A6E6FF")
    }
    private val appDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = AndroidColor.parseColor("#FF5B9BFF")
    }
    private val rect = RectF()

    private var mode = BORDER_GLOW_PREVIEW_SUPER_CAPSULE
    private var superEnabled = false
    private var expandedEnabled = false
    private var headsUpEnabled = false
    private var middleEnabled = false
    private var superStyle: BorderGlowConfig.Style = BorderGlowConfig.Style.defaultStyle()
    private var expandedStyle: BorderGlowConfig.Style = BorderGlowConfig.Style.defaultStyle()
    private var headsUpStyle: BorderGlowConfig.Style = BorderGlowConfig.Style.defaultStyle()
    private var middleStyle: BorderGlowConfig.Style = BorderGlowConfig.Style.defaultStyle()
    private var flowScheduled = false
    private val flowCallback = Choreographer.FrameCallback { onFlowFrame() }

    fun updateState(
        mode: Int,
        superEnabled: Boolean,
        expandedEnabled: Boolean,
        headsUpEnabled: Boolean,
        middleEnabled: Boolean,
        superStyle: BorderGlowConfig.Style,
        expandedStyle: BorderGlowConfig.Style,
        headsUpStyle: BorderGlowConfig.Style,
        middleStyle: BorderGlowConfig.Style,
    ) {
        this.mode = mode
        this.superEnabled = superEnabled
        this.expandedEnabled = expandedEnabled
        this.headsUpEnabled = headsUpEnabled
        this.middleEnabled = middleEnabled
        this.superStyle = superStyle
        this.expandedStyle = expandedStyle
        this.headsUpStyle = headsUpStyle
        this.middleStyle = middleStyle
        syncFlow()
        invalidate()
    }

    private fun activeStyle(): BorderGlowConfig.Style? {
        return when (mode) {
            BORDER_GLOW_PREVIEW_SUPER_CAPSULE -> if (superEnabled) superStyle else null
            BORDER_GLOW_PREVIEW_SUPER_EXPANDED -> if (expandedEnabled) expandedStyle else null
            BORDER_GLOW_PREVIEW_HEADSUP -> if (headsUpEnabled) headsUpStyle else null
            BORDER_GLOW_PREVIEW_MIDDLE -> if (middleEnabled) middleStyle else null
            else -> null
        }
    }

    private fun syncFlow() {
        val shouldFlow = isAttachedToWindow && activeStyle()?.flowEnabled == true
        if (shouldFlow && !flowScheduled) {
            flowScheduled = true
            Choreographer.getInstance().postFrameCallback(flowCallback)
        } else if (!shouldFlow && flowScheduled) {
            flowScheduled = false
            Choreographer.getInstance().removeFrameCallback(flowCallback)
        }
    }

    private fun onFlowFrame() {
        flowScheduled = false
        if (!isAttachedToWindow || activeStyle()?.flowEnabled != true) return
        invalidate()
        if (!flowScheduled) {
            flowScheduled = true
            Choreographer.getInstance().postFrameCallback(flowCallback)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncFlow()
    }

    override fun onDetachedFromWindow() {
        if (flowScheduled) {
            flowScheduled = false
            Choreographer.getInstance().removeFrameCallback(flowCallback)
        }
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val d = resources.displayMetrics.density
        val style = activeStyle()
        val phaseDeg = if (style?.flowEnabled == true) {
            IslandBorderGlowPainter.phaseDegrees(SystemClock.uptimeMillis())
        } else {
            0f
        }
        val compact = h < 130f * d

        when (mode) {
            BORDER_GLOW_PREVIEW_SUPER_CAPSULE -> {
                val cw = ((if (compact) 166f else 184f) * d).coerceAtMost(w - 28f * d)
                val ch = (if (compact) 38f else 42f) * d
                val cx = w * 0.5f
                val cy = if (compact) h * 0.5f else h * 0.45f
                rect.set(cx - cw * 0.5f, cy - ch * 0.5f, cx + cw * 0.5f, cy + ch * 0.5f)
                val radius = ch * 0.5f
                if (style != null) {
                    painter.drawOuterGlow(canvas, rect, radius, style, phaseDeg, 1f, d)
                }
                drawCapsuleMock(canvas, rect, radius, d)
                if (style != null) {
                    painter.drawCrispRim(canvas, rect, radius, style, phaseDeg, 1f, d)
                }
            }
            BORDER_GLOW_PREVIEW_SUPER_EXPANDED -> {
                val cw = ((if (compact) 194f else 242f) * d).coerceAtMost(w - 24f * d)
                val ch = (if (compact) 72f else 124f) * d
                val cx = w * 0.5f
                val cy = if (compact) h * 0.5f else h * 0.43f
                rect.set(cx - cw * 0.5f, cy - ch * 0.5f, cx + cw * 0.5f, cy + ch * 0.5f)
                val radius = (if (compact) 16f else 22f) * d
                if (style != null) {
                    painter.drawOuterGlow(canvas, rect, radius, style, phaseDeg, 1f, d)
                }
                drawExpandedCardMock(canvas, rect, radius, d, compact)
                if (style != null) {
                    painter.drawCrispRim(canvas, rect, radius, style, phaseDeg, 1f, d)
                }
            }
            BORDER_GLOW_PREVIEW_HEADSUP -> {
                val cw = ((if (compact) 196f else 250f) * d).coerceAtMost(w - 20f * d)
                val ch = (if (compact) 68f else 84f) * d
                val cx = w * 0.5f
                val cy = if (compact) h * 0.5f else h * 0.45f
                rect.set(cx - cw * 0.5f, cy - ch * 0.5f, cx + cw * 0.5f, cy + ch * 0.5f)
                val radius = (if (compact) 16f else 20f) * d
                if (style != null) {
                    painter.drawOuterGlow(canvas, rect, radius, style, phaseDeg, 1f, d)
                }
                drawHeadsUpMock(canvas, rect, radius, d)
                if (style != null) {
                    painter.drawCrispRim(canvas, rect, radius, style, phaseDeg, 1f, d)
                }
            }
            BORDER_GLOW_PREVIEW_MIDDLE -> {
                val size = (if (compact) 68f else 80f) * d
                val cx = w * 0.5f
                val cy = if (compact) h * 0.5f else h * 0.44f
                rect.set(cx - size * 0.5f, cy - size * 0.5f, cx + size * 0.5f, cy + size * 0.5f)
                val radius = (if (compact) 18f else 22f) * d
                if (style != null) {
                    painter.drawOuterGlow(canvas, rect, radius, style, phaseDeg, 1f, d)
                }
                drawMiddleMock(canvas, rect, radius, d)
                if (style != null) {
                    painter.drawCrispRim(canvas, rect, radius, style, phaseDeg, 1f, d)
                }
            }
        }
    }

    private fun drawCapsuleMock(canvas: Canvas, r: RectF, radius: Float, d: Float) {
        shapePaint.color = AndroidColor.parseColor("#16161A")
        canvas.drawRoundRect(r, radius, radius, shapePaint)
        detailPaint.color = AndroidColor.parseColor("#2CFFFFFF")
        val lockR = 4.2f * d
        val lx = r.left + 24f * d
        val ly = r.centerY()
        canvas.drawCircle(lx, ly, lockR, detailPaint)
        detailPaint.color = AndroidColor.parseColor("#28FFFFFF")
        val barLeft = lx + 14f * d
        canvas.drawRoundRect(
            barLeft, ly - 3.2f * d, barLeft + 38f * d, ly + 3.2f * d,
            3.2f * d, 3.2f * d, detailPaint,
        )
        canvas.drawRoundRect(
            r.right - 52f * d, ly - 5.5f * d, r.right - 20f * d, ly + 5.5f * d,
            5.5f * d, 5.5f * d, detailPaint,
        )
    }

    private fun drawExpandedCardMock(canvas: Canvas, r: RectF, radius: Float, d: Float, compact: Boolean) {
        shapePaint.color = AndroidColor.parseColor("#EB1A1A1F")
        canvas.drawRoundRect(r, radius, radius, shapePaint)
        detailPaint.color = AndroidColor.parseColor("#38FFFFFF")
        val left = r.left + 16f * d
        val right = r.right - 16f * d
        val top = r.top + (if (compact) 14f else 20f) * d
        val iconR = (if (compact) 7f else 9f) * d
        canvas.drawCircle(left + iconR, top + iconR, iconR, detailPaint)
        detailPaint.color = AndroidColor.parseColor("#2EFFFFFF")
        canvas.drawRoundRect(
            left + iconR * 2f + 8f * d, top + iconR * 0.4f,
            left + iconR * 2f + 88f * d, top + iconR * 1.5f,
            4f * d, 4f * d, detailPaint,
        )
        if (compact) {
            detailPaint.color = AndroidColor.parseColor("#1EFFFFFF")
            val cardTop = top + 24f * d
            canvas.drawRoundRect(left, cardTop, right, cardTop + 20f * d, 8f * d, 8f * d, detailPaint)
            detailPaint.color = AndroidColor.parseColor("#26FFFFFF")
            canvas.drawRoundRect(
                left + 8f * d, cardTop + 7f * d, left + 96f * d, cardTop + 13f * d,
                3f * d, 3f * d, detailPaint,
            )
        } else {
            detailPaint.color = AndroidColor.parseColor("#1EFFFFFF")
            val cardTop = top + 28f * d
            val cardH = 26f * d
            canvas.drawRoundRect(left, cardTop, right, cardTop + cardH, 10f * d, 10f * d, detailPaint)
            detailPaint.color = AndroidColor.parseColor("#26FFFFFF")
            canvas.drawRoundRect(
                left + 10f * d, cardTop + 9f * d, left + 86f * d, cardTop + 16f * d,
                3.5f * d, 3.5f * d, detailPaint,
            )
            detailPaint.color = AndroidColor.parseColor("#1EFFFFFF")
            val card2Top = cardTop + cardH + 8f * d
            canvas.drawRoundRect(left, card2Top, right, card2Top + cardH, 10f * d, 10f * d, detailPaint)
            detailPaint.color = AndroidColor.parseColor("#26FFFFFF")
            canvas.drawRoundRect(
                left + 10f * d, card2Top + 9f * d, left + 132f * d, card2Top + 16f * d,
                3.5f * d, 3.5f * d, detailPaint,
            )
        }
    }

    private fun drawHeadsUpMock(canvas: Canvas, r: RectF, radius: Float, d: Float) {
        shapePaint.color = AndroidColor.parseColor("#F01D1F26")
        canvas.drawRoundRect(r, radius, radius, shapePaint)
        val iconSize = 30f * d
        val left = r.left + 14f * d
        val top = r.top + (r.height() - iconSize) * 0.5f
        canvas.drawRoundRect(left, top, left + iconSize, top + iconSize, 9f * d, 9f * d, appDotPaint)
        val textLeft = left + iconSize + 10f * d
        val textRight = r.right - 14f * d
        detailPaint.color = AndroidColor.parseColor("#42FFFFFF")
        canvas.drawRoundRect(textLeft, top + 2f * d, textLeft + 64f * d, top + 10f * d, 4f * d, 4f * d, detailPaint)
        detailPaint.color = AndroidColor.parseColor("#28FFFFFF")
        canvas.drawRoundRect(textLeft, top + 16f * d, textRight, top + 23f * d, 3.5f * d, 3.5f * d, detailPaint)
        canvas.drawRoundRect(
            textLeft, top + 27f * d, textLeft + (textRight - textLeft) * 0.62f, top + 34f * d,
            3.5f * d, 3.5f * d, detailPaint,
        )
    }

    private fun drawMiddleMock(canvas: Canvas, r: RectF, radius: Float, d: Float) {
        shapePaint.color = AndroidColor.parseColor("#18181C")
        canvas.drawRoundRect(r, radius, radius, shapePaint)
        detailPaint.color = AndroidColor.parseColor("#26FFFFFF")
        canvas.drawCircle(r.centerX(), r.centerY(), r.width() * 0.24f, detailPaint)
        val ring = RectF(
            r.centerX() - r.width() * 0.16f,
            r.centerY() - r.width() * 0.16f,
            r.centerX() + r.width() * 0.16f,
            r.centerY() + r.width() * 0.16f,
        )
        canvas.drawArc(ring, -55f, 225f, false, accentPaint)
    }
}

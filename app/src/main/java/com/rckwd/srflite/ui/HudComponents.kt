package com.rckwd.srflite.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object LitePalette {
    val Bg = Color(0xFF050C18)
    val BgDeep = Color(0xFF030812)
    val Surface = Color(0xFF0B1628)
    val SurfaceAlt = Color(0xFF0F2038)
    val Cyan = Color(0xFF22D3EE)
    val Blue = Color(0xFF0EA5E9)
    val Green = Color(0xFF22C55E)
    val GreenDeep = Color(0xFF059669)
    val Amber = Color(0xFFFBBF24)
    val Red = Color(0xFFEF4444)
    val TextMain = Color(0xFFF1F5F9)
    val TextSub = Color(0xFF94A3B8)
    val BorderDim = Color(0xFF1E3A5F)
}

@Composable
fun BevelCard(
    modifier: Modifier = Modifier,
    borderColor: Color = LitePalette.Cyan,
    fillColors: List<Color> = listOf(Color(0xFF0C1D33), Color(0xFF071222)),
    cut: Dp = 10.dp,
    strokeWidth: Dp = 1.2.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val clickMod = if (onClick != null) modifier.clickable { onClick() } else modifier
    Box(
        modifier = clickMod.drawBehind {
            val c = cut.toPx()
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(c, 0f)
                lineTo(w - c, 0f)
                lineTo(w, c)
                lineTo(w, h - c)
                lineTo(w - c, h)
                lineTo(c, h)
                lineTo(0f, h - c)
                lineTo(0f, c)
                close()
            }
            drawPath(path, brush = Brush.verticalGradient(fillColors))
            drawPath(path, color = borderColor.copy(alpha = 0.25f), style = Stroke(width = strokeWidth.toPx() * 2.5f))
            drawPath(path, color = borderColor, style = Stroke(width = strokeWidth.toPx()))
        },
        content = content
    )
}

@Composable
fun RobotMascotBadge(modifier: Modifier = Modifier.size(64.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Soft cyan aura
        drawCircle(
            brush = Brush.radialGradient(
                listOf(LitePalette.Cyan.copy(alpha = 0.35f), Color.Transparent)
            ),
            radius = w * 0.56f,
            center = Offset(w * 0.5f, h * 0.5f)
        )
        // Ears
        drawRoundRect(Color(0xFF0EA5E9), topLeft = Offset(w * 0.08f, h * 0.38f), size = Size(w * 0.14f, h * 0.24f), cornerRadius = CornerRadius(8f, 8f))
        drawRoundRect(Color(0xFF0EA5E9), topLeft = Offset(w * 0.78f, h * 0.38f), size = Size(w * 0.14f, h * 0.24f), cornerRadius = CornerRadius(8f, 8f))
        // Head shell
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1))),
            topLeft = Offset(w * 0.16f, h * 0.18f),
            size = Size(w * 0.68f, h * 0.64f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
        )
        // Visor
        drawRoundRect(
            color = Color(0xFF061326),
            topLeft = Offset(w * 0.24f, h * 0.32f),
            size = Size(w * 0.52f, h * 0.34f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        // Glowing eyes
        drawCircle(LitePalette.Cyan, radius = w * 0.075f, center = Offset(w * 0.39f, h * 0.49f))
        drawCircle(Color.White, radius = w * 0.028f, center = Offset(w * 0.41f, h * 0.46f))
        drawCircle(LitePalette.Cyan, radius = w * 0.075f, center = Offset(w * 0.61f, h * 0.49f))
        drawCircle(Color.White, radius = w * 0.028f, center = Offset(w * 0.63f, h * 0.46f))
        // Antenna
        drawLine(Color(0xFF94A3B8), Offset(w * 0.5f, h * 0.18f), Offset(w * 0.5f, h * 0.08f), strokeWidth = w * 0.045f, cap = StrokeCap.Round)
        drawCircle(LitePalette.Green, radius = w * 0.055f, center = Offset(w * 0.5f, h * 0.07f))
    }
}

@Composable
fun CubeModeIcon(color: Color, modifier: Modifier = Modifier.size(26.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val top = Path().apply {
            moveTo(w * 0.5f, h * 0.10f)
            lineTo(w * 0.88f, h * 0.30f)
            lineTo(w * 0.5f, h * 0.50f)
            lineTo(w * 0.12f, h * 0.30f)
            close()
        }
        val left = Path().apply {
            moveTo(w * 0.12f, h * 0.30f)
            lineTo(w * 0.5f, h * 0.50f)
            lineTo(w * 0.5f, h * 0.90f)
            lineTo(w * 0.12f, h * 0.70f)
            close()
        }
        val right = Path().apply {
            moveTo(w * 0.88f, h * 0.30f)
            lineTo(w * 0.5f, h * 0.50f)
            lineTo(w * 0.5f, h * 0.90f)
            lineTo(w * 0.88f, h * 0.70f)
            close()
        }
        drawPath(top, color.copy(alpha = 0.95f))
        drawPath(left, color.copy(alpha = 0.65f))
        drawPath(right, color.copy(alpha = 0.80f))
        drawPath(top, Color.White.copy(alpha = 0.35f), style = Stroke(width = 1.4f))
    }
}

@Composable
fun LaserScanOverlay(accent: Color) {
    val inf = rememberInfiniteTransition(label = "laser")
    val pos by inf.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing), RepeatMode.Reverse),
        label = "pos"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val padX = w * 0.12f
        val padY = h * 0.14f
        val bw = w - padX * 2
        val bh = h - padY * 2
        val corner = bw * 0.16f
        val sw = 5.dp.toPx()

        // Corner glow + crisp brackets
        fun drawCorners(c: Color, widthPx: Float) {
            // Top-left
            drawLine(c, Offset(padX, padY), Offset(padX + corner, padY), widthPx, StrokeCap.Round)
            drawLine(c, Offset(padX, padY), Offset(padX, padY + corner), widthPx, StrokeCap.Round)
            // Top-right
            drawLine(c, Offset(padX + bw, padY), Offset(padX + bw - corner, padY), widthPx, StrokeCap.Round)
            drawLine(c, Offset(padX + bw, padY), Offset(padX + bw, padY + corner), widthPx, StrokeCap.Round)
            // Bottom-left
            drawLine(c, Offset(padX, padY + bh), Offset(padX + corner, padY + bh), widthPx, StrokeCap.Round)
            drawLine(c, Offset(padX, padY + bh), Offset(padX, padY + bh - corner), widthPx, StrokeCap.Round)
            // Bottom-right
            drawLine(c, Offset(padX + bw, padY + bh), Offset(padX + bw - corner, padY + bh), widthPx, StrokeCap.Round)
            drawLine(c, Offset(padX + bw, padY + bh), Offset(padX + bw, padY + bh - corner), widthPx, StrokeCap.Round)
        }
        drawCorners(accent.copy(alpha = 0.25f), sw * 2.2f)
        drawCorners(accent, sw)

        // Sweeping laser beam
        val y = h * pos
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Transparent, accent.copy(alpha = 0.30f), accent, accent.copy(alpha = 0.30f), Color.Transparent),
                startY = y - 22f,
                endY = y + 22f
            ),
            topLeft = Offset(padX * 0.6f, y - 22f),
            size = Size(w - padX * 1.2f, 44f)
        )
        drawLine(Color.White.copy(alpha = 0.9f), Offset(padX * 0.7f, y), Offset(w - padX * 0.7f, y), strokeWidth = 2.2f)
    }
}

@Composable
fun ActivityBarChart(
    inByBucket: IntArray,
    outByBucket: IntArray,
    modifier: Modifier = Modifier.fillMaxWidth().height(120.dp)
) {
    Canvas(modifier = modifier.background(Color.Transparent)) {
        val buckets = inByBucket.size.coerceAtLeast(1)
        val maxVal = maxOf(
            inByBucket.maxOrNull() ?: 1,
            outByBucket.maxOrNull() ?: 1,
            1
        )
        val w = size.width
        val h = size.height - 14.dp.toPx()
        // Baseline grid
        listOf(0f, 0.5f, 1f).forEach { frac ->
            val gy = h * frac
            drawLine(Color(0xFF1E3A5F).copy(alpha = 0.55f), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
        }
        val groupW = w / buckets
        val barW = (groupW * 0.30f).coerceAtLeast(4f)
        for (i in 0 until buckets) {
            val gx = i * groupW + groupW * 0.16f
            val hIn = (inByBucket[i].toFloat() / maxVal) * (h - 6f)
            val hOut = (outByBucket[i].toFloat() / maxVal) * (h - 6f)
            if (hIn > 0f) {
                drawRoundRect(
                    color = LitePalette.Cyan,
                    topLeft = Offset(gx, h - hIn),
                    size = Size(barW, hIn),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
            if (hOut > 0f) {
                drawRoundRect(
                    color = LitePalette.Green,
                    topLeft = Offset(gx + barW + 3f, h - hOut),
                    size = Size(barW, hOut),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.TurquoiseBright
import com.example.ui.theme.TurquoisePrimary

/**
 * Custom vector/Canvas CS Logo matching the reference CS scanner emblem:
 * Dark Navy rounded shield, Turquoise scanner corner brackets, bold white CS monogram,
 * and optional animated horizontal scanner laser line.
 */
@Composable
fun CsBrandLogo(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    animateScanLine: Boolean = false
) {
    val textMeasurer = rememberTextMeasurer()
    val infiniteTransition = rememberInfiniteTransition(label = "cs_scan_beam")
    val beamProgress by infiniteTransition.animateFloat(
        initialValue = 0.24f,
        targetValue = 0.76f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beam_y"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cornerR = w * 0.24f

        // Background rounded badge
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF0E2342), NavyDeep),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            cornerRadius = CornerRadius(cornerR, cornerR)
        )

        // Subtle border
        drawRoundRect(
            color = TurquoisePrimary.copy(alpha = 0.35f),
            cornerRadius = CornerRadius(cornerR, cornerR),
            style = Stroke(width = w * 0.025f)
        )

        // Four Turquoise Scanner Corner Brackets
        val pad = w * 0.17f
        val arm = w * 0.16f
        val strokeW = w * 0.055f

        val bracketPath = Path().apply {
            // Top-Left
            moveTo(pad, pad + arm)
            lineTo(pad, pad)
            lineTo(pad + arm, pad)
            // Top-Right
            moveTo(w - pad - arm, pad)
            lineTo(w - pad, pad)
            lineTo(w - pad, pad + arm)
            // Bottom-Right
            moveTo(w - pad, h - pad - arm)
            lineTo(w - pad, h - pad)
            lineTo(w - pad - arm, h - pad)
            // Bottom-Left
            moveTo(pad + arm, h - pad)
            lineTo(pad, h - pad)
            lineTo(pad, h - pad - arm)
        }
        drawPath(
            path = bracketPath,
            color = TurquoisePrimary,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Bold "CS" Monogram
        val fontSizePx = (w * 0.36f)
        val measured = textMeasurer.measure(
            text = "CS",
            style = TextStyle(
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (fontSizePx / density).sp,
                letterSpacing = (-1).sp,
                color = Color.White
            )
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(
                (w - measured.size.width) / 2f,
                (h - measured.size.height) / 2f
            )
        )

        // Turquoise horizontal scanner laser beam
        val beamY = if (animateScanLine) h * beamProgress else h * 0.5f
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, TurquoisePrimary.copy(alpha = 0.28f), Color.Transparent),
                startY = beamY - h * 0.07f,
                endY = beamY + h * 0.07f
            ),
            topLeft = Offset(pad * 0.85f, beamY - h * 0.07f),
            size = Size(w - pad * 1.7f, h * 0.14f)
        )
        drawLine(
            color = TurquoiseBright,
            start = Offset(pad * 0.85f, beamY),
            end = Offset(w - pad * 0.85f, beamY),
            strokeWidth = (w * 0.028f).coerceAtLeast(1.5f),
            cap = StrokeCap.Round
        )
    }
}

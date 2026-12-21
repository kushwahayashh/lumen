package com.lumen.tv.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumen.tv.ui.theme.LumenColors

/**
 * Minimal ring spinner matching `.spinner` in the web UI.
 *
 * Insets the stroke by half its width so rounded caps never clip against
 * offscreen alpha layers during fade-in/out, and reads the animated angle
 * purely in draw phase with zero per-frame recompositions.
 */
@Composable
fun LumenSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    strokeWidth: Dp = 2.5.dp,
    color: Color = LumenColors.Text,
) {
    val transition = rememberInfiniteTransition(label = "spinner")
    val angleState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "angle",
    )

    Canvas(modifier = modifier.size(size)) {
        val strokePx = strokeWidth.toPx()
        val halfStroke = strokePx / 2f
        val diameter = (this.size.minDimension - strokePx).coerceAtLeast(0f)
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
        drawCircle(
            color = color.copy(alpha = 0.2f),
            radius = diameter / 2f,
            style = stroke,
        )
        rotate(degrees = angleState.value) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 95f,
                useCenter = false,
                topLeft = Offset(halfStroke, halfStroke),
                size = Size(diameter, diameter),
                style = stroke,
            )
        }
    }
}

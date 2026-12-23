package io.github.domity.cybertheme.molecules

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.domity.cybertheme.foundation.CyberTheme

@Composable
fun CyberLoading(size: Dp = 48.dp) {
    val color = CyberTheme.colors.primary
    val progress by rememberInfiniteTransition().animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing))
    )

    Spacer(
        modifier = Modifier
            .size(size)
            .drawBehind {
                val width = this.size.width
                val stroke = 3.dp.toPx()
                val thin = Stroke(stroke / 2, cap = StrokeCap.Butt)
                val cycle = progress * 5 % 1f
                val wave = if (cycle < 0.5f) cycle * 2 else (1 - cycle) * 2

                rotate(progress * 4 % 1f * 360f) {
                    val arcSize = Size(width - stroke * 2, width - stroke * 2)
                    val topLeft = Offset(stroke, stroke)
                    drawArc(color, 0f, 90f, false, topLeft, arcSize, style = thin)
                    drawArc(color, 120f, 90f, false, topLeft, arcSize, style = thin)
                    drawArc(color.copy(0.5f), 240f, 60f, false, topLeft, arcSize, style = thin)
                }
                rotate(360f - progress * 8 % 1f * 360f) {
                    val inner = width / 1.5f
                    val offset = (width - inner) / 2
                    drawArc(
                        color = color,
                        startAngle = 0f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(offset, offset),
                        size = Size(inner, inner),
                        style = Stroke(stroke, cap = StrokeCap.Square)
                    )
                }

                drawCircle(color.copy(alpha = 0.3f + wave * 0.7f), radius = width / 10)
                val reach = width / 4
                val line = color.copy(alpha = 0.3f)
                drawLine(line, Offset(center.x - reach, center.y), Offset(center.x + reach, center.y), 2f)
                drawLine(line, Offset(center.x, center.y - reach), Offset(center.x, center.y + reach), 2f)
            }
    )
}

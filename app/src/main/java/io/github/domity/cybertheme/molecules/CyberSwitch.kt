package io.github.domity.cybertheme.molecules

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.domity.cybertheme.atoms.cutRect
import io.github.domity.cybertheme.foundation.CyberTheme

private fun mix(start: Color, end: Color, fraction: Float) = Color(
    red = start.red + (end.red - start.red) * fraction,
    green = start.green + (end.green - start.green) * fraction,
    blue = start.blue + (end.blue - start.blue) * fraction,
    alpha = start.alpha + (end.alpha - start.alpha) * fraction
)

@Composable
fun CyberSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val progress by animateFloatAsState(if (checked) 1f else 0f)
    val primary = CyberTheme.colors.primary
    val surface = CyberTheme.colors.surface
    val off = CyberTheme.colors.textDim

    Spacer(
        modifier = Modifier
            .size(48.dp, 24.dp)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
                indication = null,
                interactionSource = null
            )
            .drawWithCache {
                val path = Path()
                val thumb = 16.dp.toPx()
                val padding = 4.dp.toPx()
                onDrawBehind {
                    val active = mix(off, primary, progress)
                    path.cutRect(0f, 0f, size.width, size.height, 4.dp.toPx())
                    drawPath(path, mix(surface, primary.copy(alpha = 0.2f), progress))
                    drawPath(path, active, style = Stroke(1.dp.toPx()))

                    val left = padding + (size.width - thumb - 2 * padding) * progress
                    val x = left + thumb / 2
                    path.cutRect(left, (size.height - thumb) / 2, thumb, thumb, 2.dp.toPx())
                    if (checked) drawPath(path, primary.copy(alpha = 0.4f), style = Stroke(3.dp.toPx()))
                    drawPath(path, active)
                    drawLine(
                        Color.Black.copy(0.5f),
                        start = Offset(x, center.y - 4.dp.toPx()),
                        end = Offset(x, center.y + 4.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
    )
}

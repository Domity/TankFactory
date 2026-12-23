package io.github.domity.cybertheme.molecules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.atoms.cutRect
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.foundation.CyberTypography

@Composable
fun CyberButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = true,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val base = if (isPrimary) CyberTheme.colors.primary else CyberTheme.colors.secondary
    val strength = if (enabled) 1f else 0.4f
    val solid = base.copy(alpha = strength)
    val core = base.copy(alpha = 0.6f * strength)
    val halo = base.copy(alpha = 0.3f * strength)
    val fill = base.copy(alpha = 0.2f * strength)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .drawWithCache {
                val path = Path().apply { cutRect(0f, 0f, size.width, size.height, 8.dp.toPx()) }
                val wide = Stroke(3.dp.toPx())
                val thin = Stroke(1.dp.toPx())
                onDrawBehind {
                    scale(if (pressed) 0.95f else 1f) {
                        if (pressed) drawPath(path, fill)
                        if (enabled) drawPath(path, halo, style = wide)
                        drawPath(path, if (pressed) solid else core, style = thin)
                    }
                }
            }
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        CyberText(text = text.uppercase(), style = CyberTypography.button, color = solid)
    }
}

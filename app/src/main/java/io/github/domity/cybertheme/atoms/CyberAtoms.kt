package io.github.domity.cybertheme.atoms

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.foundation.CyberTypography

@Composable
fun CyberText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = CyberTypography.body,
    color: Color = CyberTheme.colors.text
) {
    BasicText(text = text, modifier = modifier, style = style, color = { color })
}

@Composable
fun CyberSurface(
    modifier: Modifier = Modifier,
    color: Color = CyberTheme.colors.surface,
    shape: Shape = RectangleShape,
    borderColor: Color = Color.Unspecified,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val stroke = Stroke(1.dp.toPx())
            onDrawBehind {
                drawOutline(outline, color)
                if (borderColor.isSpecified) drawOutline(outline, borderColor, style = stroke)
            }
        },
        content = content
    )
}

fun Path.cutRect(left: Float, top: Float, width: Float, height: Float, cut: Float) {
    val right = left + width
    val bottom = top + height
    rewind()
    moveTo(left + cut, top)
    lineTo(right - cut, top)
    lineTo(right, top + cut)
    lineTo(right, bottom - cut)
    lineTo(right - cut, bottom)
    lineTo(left + cut, bottom)
    lineTo(left, bottom - cut)
    lineTo(left, top + cut)
    close()
}

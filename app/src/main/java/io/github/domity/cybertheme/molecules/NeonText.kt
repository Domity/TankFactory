package io.github.domity.cybertheme.molecules

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.random.Random

@Composable
fun NeonText(text: String, neonColor: Color, style: TextStyle) {
    var alpha by remember { mutableFloatStateOf(1f) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(1000, 5000))
            repeat(Random.nextInt(3, 8)) {
                alpha = if (Random.nextBoolean()) 0f else 0.3f
                delay(Random.nextLong(20, 150))
                alpha = 1f
                delay(Random.nextLong(20, 100))
            }
            if (Random.nextFloat() < 0.1f) {
                alpha = 0f
                delay(Random.nextLong(300, 800))
                alpha = 1f
            }
        }
    }

    BasicText(
        text = text,
        style = style.copy(color = Color.Transparent),
        onTextLayout = { layout = it },
        modifier = Modifier.drawBehind {
            val paragraph = layout?.multiParagraph ?: return@drawBehind
            val glow = alpha
            drawIntoCanvas { canvas ->
                paragraph.paint(
                    canvas = canvas,
                    color = Color.Gray.copy(alpha = 0.3f),
                    drawStyle = Stroke(1.dp.toPx())
                )
                if (glow > 0f) {
                    paragraph.paint(
                        canvas = canvas,
                        color = neonColor.copy(alpha = 0.6f * glow),
                        shadow = Shadow(neonColor.copy(alpha = glow), Offset.Zero, 10.dp.toPx() * glow),
                        drawStyle = Stroke(2.dp.toPx())
                    )
                    paragraph.paint(
                        canvas = canvas,
                        color = Color.White.copy(alpha = 0.9f * glow),
                        shadow = Shadow(neonColor, Offset.Zero, 3.dp.toPx() * glow)
                    )
                }
            }
        }
    )
}

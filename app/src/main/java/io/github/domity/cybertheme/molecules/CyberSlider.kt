package io.github.domity.cybertheme.molecules

import android.graphics.Paint
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.github.domity.cybertheme.foundation.CyberTheme
import kotlin.math.roundToInt

val ThumbWidth = 12.dp
val ThumbHeight = 24.dp
val TrackHeight = 8.dp
val CutSize = 2.dp

@Composable
fun CyberSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0
) {
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentRange by rememberUpdatedState(range)
    val currentSteps by rememberUpdatedState(steps)
    val primaryColor = CyberTheme.colors.primary
    val trackColor = CyberTheme.colors.surface
    val borderColor = CyberTheme.colors.border
    val path = remember { Path() }

    val shadowPaint = remember {
        Paint().apply {
            color = android.graphics.Color.BLACK
            style = Paint.Style.FILL
        }
    }

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(Unit) {
                val thumbWidthPx = ThumbWidth.toPx()

                fun emit(rawFraction: Float) {
                    val start = currentRange.start
                    val end = currentRange.endInclusive
                    var newValue = start + rawFraction * (end - start)
                    if (currentSteps > 0) {
                        val stepSize = (end - start) / (currentSteps + 1)
                        val stepIndex = ((newValue - start) / stepSize).roundToInt()
                        newValue = start + stepIndex * stepSize
                    }
                    if (newValue != currentValue) currentOnChange(newValue)
                }
                fun emitAt(xPos: Float) {
                    val drawableWidth = size.width - thumbWidthPx
                    if (drawableWidth <= 0f) return
                    emit(((xPos - thumbWidthPx / 2f) / drawableWidth).coerceIn(0f, 1f))
                }

                awaitEachGesture {
                    val down = awaitFirstDown()
                    emitAt(down.position.x)
                    drag(down.id) { change ->
                        change.consume()
                        emitAt(change.position.x)
                    }
                }
            }
            .drawBehind {
                val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                val thumbW = ThumbWidth.toPx()
                val thumbH = ThumbHeight.toPx()
                val trackH = TrackHeight.toPx()
                val trackTop = center.y - trackH / 2

                fun buildCutPath(rectSize: Size, offset: Offset, cut: Float) {
                    path.rewind()
                    val w = rectSize.width
                    val h = rectSize.height
                    val x = offset.x
                    val y = offset.y
                    path.moveTo(x + cut, y)
                    path.lineTo(x + w - cut, y)
                    path.lineTo(x + w, y + cut)
                    path.lineTo(x + w, y + h - cut)
                    path.lineTo(x + w - cut, y + h)
                    path.lineTo(x + cut, y + h)
                    path.lineTo(x, y + h - cut)
                    path.lineTo(x, y + cut)
                    path.close()
                }

                buildCutPath(Size(size.width, trackH), Offset(0f, trackTop), CutSize.toPx())
                drawPath(path, trackColor)
                drawPath(path, borderColor, style = Stroke(1.dp.toPx()))

                val draggableWidth = size.width - thumbW
                val thumbX = draggableWidth * fraction
                val activeWidth = thumbX + thumbW / 2f
                if (activeWidth > 0f) {
                    path.rewind()
                    path.addRect(Rect(0f, trackTop, activeWidth, trackTop + trackH))
                    drawPath(
                        path,
                        brush = Brush.horizontalGradient(
                            listOf(primaryColor.copy(alpha = 0.2f), primaryColor),
                            startX = 0f,
                            endX = activeWidth
                        )
                    )
                }

                val thumbTop = center.y - thumbH / 2
                buildCutPath(Size(thumbW, thumbH), Offset(thumbX, thumbTop), CutSize.toPx())

                drawIntoCanvas { canvas ->
                    shadowPaint.setShadowLayer(
                        8.dp.toPx(),
                        0f, 0f,
                        primaryColor.toArgb()
                    )
                    // 阴影
                    canvas.nativeCanvas.drawPath(path.asAndroidPath(), shadowPaint)
                }

                // 滑块主体
                drawPath(path, Color.Black)

                // 滑块边框
                drawPath(path, primaryColor, style = Stroke(1.dp.toPx()))

                // 亮线
                drawLine(
                    Color.White,
                    start = Offset(thumbX + thumbW / 2, center.y - 6.dp.toPx()),
                    end = Offset(thumbX + thumbW / 2, center.y + 6.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )
            }
    )
}
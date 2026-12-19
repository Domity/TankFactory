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
import kotlin.math.abs
import kotlin.math.roundToInt

enum class RangeHighlight {
    INSIDE, OUTSIDE,
}

@Composable
fun CyberRangeSlider(
    start: Float,
    end: Float,
    onValueChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    minGap: Float = 0f,
    highlight: RangeHighlight = RangeHighlight.INSIDE
) {
    val currentStart by rememberUpdatedState(minOf(start, end))
    val currentEnd by rememberUpdatedState(maxOf(start, end))
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentRange by rememberUpdatedState(range)
    val currentSteps by rememberUpdatedState(steps)
    val currentMinGap by rememberUpdatedState(minGap)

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

                fun toFraction(xPos: Float): Float {
                    val drawableWidth = size.width - thumbWidthPx
                    if (drawableWidth <= 0f) return 0f
                    return ((xPos - thumbWidthPx / 2f) / drawableWidth).coerceIn(0f, 1f)
                }

                fun quantize(fraction: Float): Float {
                    val s = currentRange.start
                    val e = currentRange.endInclusive
                    var value = s + fraction * (e - s)
                    if (currentSteps > 0) {
                        val stepSize = (e - s) / (currentSteps + 1)
                        value = s + ((value - s) / stepSize).roundToInt() * stepSize
                    }
                    return value
                }

                fun emit(xPos: Float, draggingStart: Boolean) {
                    val picked = quantize(toFraction(xPos))
                    if (draggingStart) {
                        val next = picked
                            .coerceAtMost(currentEnd - currentMinGap)
                            .coerceAtLeast(currentRange.start)
                        if (next != currentStart) currentOnChange(next, currentEnd)
                    } else {
                        val next = picked
                            .coerceAtLeast(currentStart + currentMinGap)
                            .coerceAtMost(currentRange.endInclusive)
                        if (next != currentEnd) currentOnChange(currentStart, next)
                    }
                }

                fun thumbCenter(fraction: Float): Float =
                    (size.width - thumbWidthPx) * fraction + thumbWidthPx / 2f

                awaitEachGesture {
                    val down = awaitFirstDown()
                    val downX = down.position.x
                    val startX = thumbCenter(fractionOf(currentStart, currentRange))
                    val endX = thumbCenter(fractionOf(currentEnd, currentRange))
                    var draggingStart: Boolean? = if (endX - startX < thumbWidthPx) {
                        null
                    } else {
                        abs(downX - startX) <= abs(downX - endX)
                    }
                    draggingStart?.let { emit(downX, it) }
                    drag(down.id) { change ->
                        change.consume()
                        val target = draggingStart ?: run {
                            val moved = change.position.x - downX
                            if (moved == 0f) return@drag
                            (moved < 0f).also { draggingStart = it }
                        }
                        emit(change.position.x, target)
                    }
                }
            }
            .drawBehind {
                val lowFraction = fractionOf(minOf(start, end), range)
                val highFraction = fractionOf(maxOf(start, end), range)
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

                fun thumbCenterX(fraction: Float): Float =
                    (size.width - thumbW) * fraction + thumbW / 2f

                buildCutPath(Size(size.width, trackH), Offset(0f, trackTop), CutSize.toPx())
                drawPath(path, trackColor)
                drawPath(path, borderColor, style = Stroke(1.dp.toPx()))

                val left = thumbCenterX(lowFraction)
                val right = thumbCenterX(highFraction)

                fun paintSegment(from: Float, to: Float, fadeLeftToRight: Boolean) {
                    if (to <= from) return
                    path.rewind()
                    path.addRect(Rect(from, trackTop, to, trackTop + trackH))
                    val dim = primaryColor.copy(alpha = 0.2f)
                    val colors = if (fadeLeftToRight) listOf(dim, primaryColor) else listOf(primaryColor, dim)
                    drawPath(
                        path,
                        brush = Brush.horizontalGradient(colors, startX = from, endX = to)
                    )
                }

                when (highlight) {
                    RangeHighlight.INSIDE -> {
                        val mid = (left + right) / 2f
                        paintSegment(left, mid, fadeLeftToRight = false)
                        paintSegment(mid, right, fadeLeftToRight = true)
                    }
                    RangeHighlight.OUTSIDE -> {
                        paintSegment(0f, left, fadeLeftToRight = true)
                        paintSegment(right, size.width, fadeLeftToRight = false)
                    }
                }

                val thumbTop = center.y - thumbH / 2
                for (fraction in listOf(lowFraction, highFraction)) {
                    val thumbX = (size.width - thumbW) * fraction
                    buildCutPath(Size(thumbW, thumbH), Offset(thumbX, thumbTop), CutSize.toPx())
                    drawIntoCanvas { canvas ->
                        shadowPaint.setShadowLayer(8.dp.toPx(), 0f, 0f, primaryColor.toArgb())
                        canvas.nativeCanvas.drawPath(path.asAndroidPath(), shadowPaint)
                    }
                    drawPath(path, Color.Black)
                    drawPath(path, primaryColor, style = Stroke(1.dp.toPx()))
                    drawLine(
                        Color.White,
                        start = Offset(thumbX + thumbW / 2, center.y - 6.dp.toPx()),
                        end = Offset(thumbX + thumbW / 2, center.y + 6.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
    )
}

private fun fractionOf(value: Float, range: ClosedFloatingPointRange<Float>): Float {
    val span = range.endInclusive - range.start
    if (span == 0f) return 0f
    return ((value - range.start) / span).coerceIn(0f, 1f)
}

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.github.domity.cybertheme.atoms.cutRect
import io.github.domity.cybertheme.foundation.CyberTheme
import kotlin.math.abs
import kotlin.math.roundToInt

private val ThumbWidth = 12.dp
private val ThumbHeight = 24.dp
private val TrackHeight = 8.dp
private val CutSize = 2.dp

private typealias FloatRange = ClosedFloatingPointRange<Float>

private class SliderPainter(val color: Color, val track: Color, val border: Color) {
    private val path = Path()
    private val glow = Paint()

    fun DrawScope.track() {
        path.cutRect(0f, top(), size.width, TrackHeight.toPx(), CutSize.toPx())
        drawPath(path, track)
        drawPath(path, border, style = Stroke(1.dp.toPx()))
    }

    fun DrawScope.segment(from: Float, to: Float, brightEnd: Boolean) {
        val dim = color.copy(alpha = 0.2f)
        path.rewind()
        path.addRect(Rect(from, top(), to, top() + TrackHeight.toPx()))
        drawPath(
            path,
            Brush.horizontalGradient(if (brightEnd) listOf(dim, color) else listOf(color, dim), from, to)
        )
    }

    fun DrawScope.thumb(fraction: Float) {
        val width = ThumbWidth.toPx()
        val height = ThumbHeight.toPx()
        val left = (size.width - width) * fraction
        val x = left + width / 2
        path.cutRect(left, center.y - height / 2, width, height, CutSize.toPx())
        glow.setShadowLayer(8.dp.toPx(), 0f, 0f, color.toArgb())
        drawIntoCanvas { it.nativeCanvas.drawPath(path.asAndroidPath(), glow) }
        drawPath(path, Color.Black)
        drawPath(path, color, style = Stroke(1.dp.toPx()))
        drawLine(
            Color.White,
            start = Offset(x, center.y - 6.dp.toPx()),
            end = Offset(x, center.y + 6.dp.toPx()),
            strokeWidth = 2.dp.toPx()
        )
    }

    private fun DrawScope.top() = center.y - TrackHeight.toPx() / 2
}

@Composable
private fun rememberPainter(): SliderPainter {
    val colors = CyberTheme.colors
    return remember(colors) { SliderPainter(colors.primary, colors.surface, colors.border) }
}

private fun FloatRange.fractionOf(value: Float) = (value - start) / (endInclusive - start)

private fun PointerInputScope.thumbCenter(fraction: Float) =
    (size.width - ThumbWidth.toPx()) * fraction + ThumbWidth.toPx() / 2

private fun PointerInputScope.valueAt(x: Float, range: FloatRange, steps: Int): Float {
    val thumb = ThumbWidth.toPx()
    val fraction = ((x - thumb / 2) / (size.width - thumb)).coerceIn(0f, 1f)
    val span = range.endInclusive - range.start
    val value = range.start + fraction * span
    if (steps == 0) return value
    val step = span / (steps + 1)
    return range.start + ((value - range.start) / step).roundToInt() * step
}

@Composable
fun CyberSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    range: FloatRange = 0f..1f,
    steps: Int = 0
) {
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val painter = rememberPainter()

    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(range, steps) {
                fun emit(x: Float) {
                    val picked = valueAt(x, range, steps)
                    if (picked != currentValue) currentOnChange(picked)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    emit(down.position.x)
                    drag(down.id) { change ->
                        change.consume()
                        emit(change.position.x)
                    }
                }
            }
            .drawBehind {
                val fraction = range.fractionOf(value)
                with(painter) {
                    track()
                    segment(0f, (size.width - ThumbWidth.toPx()) * fraction + ThumbWidth.toPx() / 2, true)
                    thumb(fraction)
                }
            }
    )
}

@Composable
fun CyberRangeSlider(
    start: Float,
    end: Float,
    onValueChange: (Float, Float) -> Unit,
    range: FloatRange,
    minGap: Float,
    highlightInside: Boolean
) {
    val currentStart by rememberUpdatedState(start)
    val currentEnd by rememberUpdatedState(end)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val painter = rememberPainter()

    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(range, minGap) {
                fun emit(x: Float, draggingStart: Boolean) {
                    val picked = valueAt(x, range, 0)
                    if (draggingStart) {
                        val next = picked.coerceAtMost(currentEnd - minGap).coerceAtLeast(range.start)
                        if (next != currentStart) currentOnChange(next, currentEnd)
                    } else {
                        val next = picked.coerceAtLeast(currentStart + minGap).coerceAtMost(range.endInclusive)
                        if (next != currentEnd) currentOnChange(currentStart, next)
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val downX = down.position.x
                    val startX = thumbCenter(range.fractionOf(currentStart))
                    val endX = thumbCenter(range.fractionOf(currentEnd))
                    var draggingStart = if (endX - startX < ThumbWidth.toPx()) {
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
                val low = range.fractionOf(start)
                val high = range.fractionOf(end)
                val thumb = ThumbWidth.toPx()
                val left = (size.width - thumb) * low + thumb / 2
                val right = (size.width - thumb) * high + thumb / 2
                with(painter) {
                    track()
                    if (highlightInside) {
                        val middle = (left + right) / 2
                        segment(left, middle, false)
                        segment(middle, right, true)
                    } else {
                        segment(0f, left, true)
                        segment(right, size.width, false)
                    }
                    thumb(low)
                    thumb(high)
                }
            }
    )
}

package io.github.domity.tankfactory.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class ViewTransform(val scale: Double, val tx: Double, val ty: Double)

private fun fitTransform(content: IntSize, view: IntSize, capAtOne: Boolean): ViewTransform {
    var scale = min(
        view.width.toDouble() / content.width,
        view.height.toDouble() / content.height,
    )
    if (capAtOne && scale > 1.0) scale = 1.0
    return ViewTransform(
        scale,
        (view.width - content.width * scale) / 2.0,
        (view.height - content.height * scale) / 2.0,
    )
}

private fun ViewTransform.gesture(
    pan: Offset,
    zoom: Float,
    centroid: Offset,
    content: IntSize,
    view: IntSize,
    minScale: Double,
): ViewTransform {
    val target = (scale * zoom).coerceIn(minScale, max(1.0, minScale) * 32.0)
    val ratio = target / scale
    val width = content.width * target
    val height = content.height * target
    return ViewTransform(
        target,
        if (width <= view.width) {
            (view.width - width) / 2.0
        } else {
            (centroid.x - (centroid.x - tx) * ratio + pan.x).coerceIn(view.width - width, 0.0)
        },
        if (height <= view.height) {
            (view.height - height) / 2.0
        } else {
            (centroid.y - (centroid.y - ty) * ratio + pan.y).coerceIn(view.height - height, 0.0)
        },
    )
}

@Composable
private fun ZoomCanvas(
    content: IntSize,
    modifier: Modifier,
    resetKey: Any?,
    capFitAtOne: Boolean,
    onTransform: ((left: Double, top: Double, scale: Double, width: Int, height: Int) -> Unit)?,
    draw: DrawScope.(ViewTransform) -> Unit,
) {
    var view by remember { mutableStateOf(IntSize.Zero) }
    var transform by remember(content, view, resetKey) {
        mutableStateOf(fitTransform(content, view, capFitAtOne))
    }
    if (onTransform != null && view != IntSize.Zero) {
        LaunchedEffect(content, view, resetKey) {
            snapshotFlow { transform }.collect {
                onTransform(-it.tx / it.scale, -it.ty / it.scale, it.scale, view.width, view.height)
            }
        }
    }

    Canvas(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { view = it }
            .pointerInput(content, view, resetKey, capFitAtOne) {
                val fit = fitTransform(content, view, capFitAtOne).scale
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed > 0 && (zoom != 1f || pan != Offset.Zero) &&
                            (pressed >= 2 || transform.scale > fit + 1e-4)
                        ) {
                            transform = transform.gesture(
                                pan, zoom, event.calculateCentroid(useCurrent = false), content, view, fit,
                            )
                            event.changes.forEach { it.consume() }
                        }
                    } while (pressed > 0)
                }
            }
    ) { draw(transform) }
}

@Composable
fun ZoomableBitmap(
    bitmap: ImageBitmap,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
    pixelated: Boolean = false,
) {
    ZoomCanvas(IntSize(bitmap.width, bitmap.height), modifier, resetKey, pixelated, null) {
        drawImage(
            image = bitmap,
            dstOffset = IntOffset(it.tx.roundToInt(), it.ty.roundToInt()),
            dstSize = IntSize(
                (bitmap.width * it.scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * it.scale).roundToInt().coerceAtLeast(1),
            ),
            filterQuality = if (pixelated || it.scale >= 1.0) FilterQuality.None else FilterQuality.Low,
        )
    }
}

@Composable
fun ViewportImage(session: ViewportRenderSession, sourceSize: IntSize, modifier: Modifier = Modifier) {
    val frame = session.frame
    val image = remember(frame) { frame?.bitmap?.asImageBitmap() }
    ZoomCanvas(sourceSize, modifier, null, false, session::renderViewport) {
        if (frame == null || image == null) return@ZoomCanvas
        val ratio = it.scale / frame.scale
        drawImage(
            image = image,
            dstOffset = IntOffset(
                (frame.left * it.scale + it.tx).roundToInt(),
                (frame.top * it.scale + it.ty).roundToInt(),
            ),
            dstSize = IntSize(
                (image.width * ratio).roundToInt().coerceAtLeast(1),
                (image.height * ratio).roundToInt().coerceAtLeast(1),
            ),
            filterQuality = FilterQuality.None,
        )
    }
}

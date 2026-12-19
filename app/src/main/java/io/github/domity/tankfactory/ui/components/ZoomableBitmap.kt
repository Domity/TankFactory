package io.github.domity.tankfactory.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

@Composable
fun ZoomableBitmap(
    bitmap: ImageBitmap,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
    capFitAtOne: Boolean = false,
    pixelated: Boolean = false,
) {
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var transform by remember(bitmap.width, bitmap.height, viewSize, resetKey) {
        mutableStateOf(fitTransform(bitmap, viewSize, capFitAtOne))
    }

    Canvas(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { viewSize = it }
            .pointerInput(bitmap.width, bitmap.height, viewSize) {
                awaitEachGesture {
                    awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.isEmpty()) break

                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount > 0 && (zoom != 1f || pan != Offset.Zero)) {
                            if (centroid.x.isFinite() && centroid.y.isFinite()) {
                                val fit = fitTransform(bitmap, viewSize, capFitAtOne)
                                val isZoomedIn = transform.scale > fit.scale + 1e-4
                                if (pressedCount >= 2 || isZoomedIn) {
                                    transform = applyViewGesture(
                                        current = transform,
                                        panX = pan.x.toDouble(),
                                        panY = pan.y.toDouble(),
                                        zoom = zoom.toDouble(),
                                        centroidX = centroid.x.toDouble(),
                                        centroidY = centroid.y.toDouble(),
                                        contentWidth = bitmap.width,
                                        contentHeight = bitmap.height,
                                        viewWidth = viewSize.width,
                                        viewHeight = viewSize.height,
                                        minScale = fit.scale,
                                        maxScale = maxViewScale(fit.scale),
                                    )
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
    ) {
        val dstLeft = transform.tx.roundToInt()
        val dstTop = transform.ty.roundToInt()
        val dstWidth = (bitmap.width * transform.scale).roundToInt().coerceAtLeast(1)
        val dstHeight = (bitmap.height * transform.scale).roundToInt().coerceAtLeast(1)
        val quality = if (pixelated || transform.scale >= 1.0) {
            FilterQuality.None
        } else {
            FilterQuality.Low
        }
        drawImage(
            image = bitmap,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(bitmap.width, bitmap.height),
            dstOffset = IntOffset(dstLeft, dstTop),
            dstSize = IntSize(dstWidth, dstHeight),
            filterQuality = quality,
        )
    }
}

private fun fitTransform(
    bitmap: ImageBitmap,
    viewSize: IntSize,
    capAtOne: Boolean,
): ViewTransform = fitViewTransform(
    bitmap.width, bitmap.height,
    viewSize.width, viewSize.height,
    capAtOne = capAtOne,
)

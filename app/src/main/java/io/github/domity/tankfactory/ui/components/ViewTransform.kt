package io.github.domity.tankfactory.ui.components

import kotlin.math.min

data class ViewTransform(val scale: Double, val tx: Double, val ty: Double) {
    val left: Double get() = -tx / scale
    val top: Double get() = -ty / scale
}

fun fitViewTransform(
    contentWidth: Int,
    contentHeight: Int,
    viewWidth: Int,
    viewHeight: Int,
    capAtOne: Boolean = false,
): ViewTransform {
    if (contentWidth <= 0 || contentHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
        return ViewTransform(1.0, 0.0, 0.0)
    }
    var scale = min(
        viewWidth.toDouble() / contentWidth,
        viewHeight.toDouble() / contentHeight,
    )
    if (capAtOne && scale > 1.0) scale = 1.0
    val tx = (viewWidth - contentWidth * scale) / 2.0
    val ty = (viewHeight - contentHeight * scale) / 2.0
    return ViewTransform(scale, tx, ty)
}

fun applyViewGesture(
    current: ViewTransform,
    panX: Double,
    panY: Double,
    zoom: Double,
    centroidX: Double,
    centroidY: Double,
    contentWidth: Int,
    contentHeight: Int,
    viewWidth: Int,
    viewHeight: Int,
    minScale: Double,
    maxScale: Double,
): ViewTransform {
    if (contentWidth <= 0 || contentHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
        return current
    }
    val safeZoom = if (zoom.isFinite() && zoom > 0.0) zoom else 1.0
    val targetScale = (current.scale * safeZoom).coerceIn(minScale, maxScale)
    val ratio = targetScale / current.scale
    var tx = centroidX - (centroidX - current.tx) * ratio + panX
    var ty = centroidY - (centroidY - current.ty) * ratio + panY

    val contentPixelWidth = contentWidth * targetScale
    val contentPixelHeight = contentHeight * targetScale
    tx = if (contentPixelWidth <= viewWidth) {
        (viewWidth - contentPixelWidth) / 2.0
    } else {
        tx.coerceIn(viewWidth - contentPixelWidth, 0.0)
    }
    ty = if (contentPixelHeight <= viewHeight) {
        (viewHeight - contentPixelHeight) / 2.0
    } else {
        ty.coerceIn(viewHeight - contentPixelHeight, 0.0)
    }
    return ViewTransform(targetScale, tx, ty)
}

fun maxViewScale(fitScale: Double): Double = maxOf(1.0, fitScale) * 32.0

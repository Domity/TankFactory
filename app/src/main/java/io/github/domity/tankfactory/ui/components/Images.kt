package io.github.domity.tankfactory.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import androidx.core.graphics.scale
import androidx.core.graphics.createBitmap

fun Context.displayName(uri: Uri): String? =
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }

fun Context.imageSize(uri: Uri): IntSize {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    return IntSize(bounds.outWidth, bounds.outHeight)
}

fun sampleSizeFor(extent: Int, target: Int): Int {
    var sample = 1
    while (extent / (sample * 2) >= target) sample *= 2
    return sample
}

fun Context.decodeBitmap(uri: Uri, sampleSize: Int = 1, mutable: Boolean = false): Bitmap {
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inMutable = mutable
    }
    return contentResolver.openInputStream(uri)!!.use {
        BitmapFactory.decodeStream(it, null, options)!!
    }.toArgb(mutable)
}

fun Bitmap.toArgb(mutable: Boolean = false): Bitmap =
    if (config == Bitmap.Config.ARGB_8888) this else copy(Bitmap.Config.ARGB_8888, mutable).also { recycle() }

fun Context.decodeSampled(uri: Uri, target: Int): Bitmap {
    val size = imageSize(uri)
    return decodeBitmap(uri, sampleSizeFor(min(size.width, size.height), target))
}

fun newBitmap(width: Int, height: Int): Bitmap =
    createBitmap(width, height)

private fun fitToCanvas(source: Bitmap, width: Int, height: Int): Bitmap {
    if (source.width == width && source.height == height && !source.hasAlpha()) {
        return source.copy(Bitmap.Config.ARGB_8888, true)
    }
    val ratio = min(width.toFloat() / source.width, height.toFloat() / source.height)
    val scaledWidth = max(1, (source.width * ratio).toInt())
    val scaledHeight = max(1, (source.height * ratio).toInt())
    val scaled = source.scale(scaledWidth, scaledHeight)
    val result = newBitmap(width, height)
    Canvas(result).run {
        drawColor(Color.BLACK)
        drawBitmap(scaled, (width - scaledWidth) / 2f, (height - scaledHeight) / 2f, null)
    }
    if (scaled !== source) scaled.recycle()
    return result
}

fun fitPair(
    first: Bitmap,
    second: Bitmap,
    width: Int = max(first.width, second.width),
    height: Int = max(first.height, second.height),
): Pair<Bitmap, Bitmap> {
    val fitted = fitToCanvas(first, width, height) to fitToCanvas(second, width, height)
    first.recycle()
    second.recycle()
    return fitted
}

@Composable
fun rememberUriImage(uri: Uri): ImageBitmap? {
    val context = LocalContext.current
    return key(uri) {
        produceState<ImageBitmap?>(null) {
            value = withContext(Dispatchers.IO) { context.decodeSampled(uri, 500).asImageBitmap() }
        }.value
    }
}

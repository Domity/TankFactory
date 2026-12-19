package io.github.domity.tankfactory.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.prismtank.PrismMetadata
import io.github.domity.tankfactory.prismtank.PrismPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream

enum class ImageFormat {
    PNG, WEBP
}

private data class ImageEncoding(
    val mimeType: String,
    val compressFormat: Bitmap.CompressFormat,
    val extension: String,
    val quality: Int,
    val metadataKey: String,
)

suspend fun saveImageToDownload(
    context: Context,
    bitmap: Bitmap,
    filename: String,
    format: ImageFormat = ImageFormat.WEBP,
    preset: PrismPreset? = null,
) {
    var success = false
    val encoding = encodingOf(format)
    val finalFilename = if (filename.endsWith(".png") || filename.endsWith(".webp")) {
        filename.substringBeforeLast('.') + encoding.extension
    } else {
        filename + encoding.extension
    }

    try {
        withContext(Dispatchers.IO) {
            val source = if (preset != null) {
                PrismMetadata.attach(bitmap, encoding.metadataKey, preset, context.cacheDir)
            } else null
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, finalFilename)
                put(MediaStore.MediaColumns.MIME_TYPE, encoding.mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)?.let { uri ->
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    BufferedOutputStream(stream, 65536).use { output ->
                        if (source != null) {
                            source.inputStream().use { it.copyTo(output) }
                        } else {
                            bitmap.compress(encoding.compressFormat, encoding.quality, output)
                        }
                        output.flush()
                        success = true
                    }
                }
            }
            source?.delete()
        }

        withContext(Dispatchers.Main) {
            if (success) {
                Toast.makeText(
                    context,
                    context.getString(R.string.save_success),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
        withContext(Dispatchers.Main) {
            Toast.makeText(
                context,
                context.getString(R.string.save_failed, e.message),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

private fun encodingOf(format: ImageFormat): ImageEncoding = when (format) {
    ImageFormat.PNG -> ImageEncoding("image/png", Bitmap.CompressFormat.PNG, ".png", 0, "png")
    ImageFormat.WEBP -> ImageEncoding(
        "image/webp", Bitmap.CompressFormat.WEBP_LOSSLESS, ".webp", 0, "webp"
    )
}

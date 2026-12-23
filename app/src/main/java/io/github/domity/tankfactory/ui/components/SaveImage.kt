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
import java.io.OutputStream

enum class ImageFormat(val mimeType: String, val compressFormat: Bitmap.CompressFormat) {
    PNG("image/png", Bitmap.CompressFormat.PNG),
    WEBP("image/webp", Bitmap.CompressFormat.WEBP_LOSSLESS);

    val extension get() = ".${name.lowercase()}"
}

suspend fun saveToDownloads(
    context: Context,
    name: String,
    mimeType: String,
    write: (OutputStream) -> Unit,
) {
    val message = try {
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
            BufferedOutputStream(resolver.openOutputStream(uri)!!, 65536).use(write)
        }
        context.getString(R.string.save_success)
    } catch (e: Exception) {
        context.getString(R.string.save_failed, e.message)
    }
    withContext(Dispatchers.Main) { Toast.makeText(context, message, Toast.LENGTH_LONG).show() }
}

suspend fun saveImageToDownload(
    context: Context,
    bitmap: Bitmap,
    name: String,
    format: ImageFormat,
    preset: PrismPreset? = null,
) = saveToDownloads(context, name + format.extension, format.mimeType) { output ->
    if (preset == null) {
        bitmap.compress(format.compressFormat, 0, output)
    } else {
        PrismMetadata.write(bitmap, format, preset, context.cacheDir, output)
    }
}

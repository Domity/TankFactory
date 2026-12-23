package io.github.domity.tankfactory.prismtank

import android.graphics.Bitmap
import android.media.ExifInterface
import io.github.domity.tankfactory.ui.components.ImageFormat
import java.io.File
import java.io.InputStream
import java.io.OutputStream

object PrismMetadata {
    private const val PRESET_TAG = ExifInterface.TAG_IMAGE_DESCRIPTION

    fun write(bitmap: Bitmap, format: ImageFormat, preset: PrismPreset, workDir: File, output: OutputStream) {
        val file = File.createTempFile("prism_", format.extension, workDir)
        try {
            file.outputStream().use { bitmap.compress(format.compressFormat, 100, it) }
            ExifInterface(file.path).run {
                setAttribute(PRESET_TAG, preset.serialize())
                saveAttributes()
            }
            file.inputStream().use { it.copyTo(output) }
        } finally {
            file.delete()
        }
    }

    fun read(stream: InputStream): PrismPreset? = try {
        ExifInterface(stream).getAttribute(PRESET_TAG)?.let(PrismPreset::parse)
    } catch (_: Exception) {
        null
    }
}

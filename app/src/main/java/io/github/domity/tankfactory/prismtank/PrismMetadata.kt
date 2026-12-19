package io.github.domity.tankfactory.prismtank

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream

object PrismMetadata {
    private const val PRESET_TAG = ExifInterface.TAG_IMAGE_DESCRIPTION
    fun attach(bitmap: Bitmap, formatKey: String, preset: PrismPreset, workDir: File): File? {
        val extension = if (formatKey == "png") ".png" else ".webp"
        val compressFormat = if (formatKey == "png") {
            Bitmap.CompressFormat.PNG
        } else {
            Bitmap.CompressFormat.WEBP_LOSSLESS
        }
        var target: File? = null
        try {
            target = File.createTempFile("prism_", extension, workDir)
            FileOutputStream(target).use { stream ->
                if (!bitmap.compress(compressFormat, 100, stream)) return null
            }
            val exif = ExifInterface(target.absolutePath)
            exif.setAttribute(PRESET_TAG, preset.serialize())
            exif.saveAttributes()
            return target
        } catch (_: Exception) {
            target?.delete()
            return null
        }
    }

    fun read(file: File): PrismPreset? = try {
        ExifInterface(file.absolutePath).getAttribute(PRESET_TAG)?.let(PrismPreset::parse)
    } catch (_: Exception) {
        null
    }
}

package io.github.domity.tankfactory.prismtank

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.viewModelScope
import io.github.domity.tankfactory.BaseUriViewModel
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.decodeBitmap
import io.github.domity.tankfactory.ui.components.fitPair
import io.github.domity.tankfactory.ui.components.imageSize
import io.github.domity.tankfactory.ui.components.newBitmap
import io.github.domity.tankfactory.ui.components.sampleSizeFor
import io.github.domity.tankfactory.ui.components.saveImageToDownload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max

class PrismTankMakerViewModel(application: Application) : BaseUriViewModel(application) {
    var coverUri by mutableStateOf<Uri?>(null)
        private set
    var secretUri by mutableStateOf<Uri?>(null)
        private set
    var levels by mutableStateOf(PrismLevels())
        private set
    var preview by mutableStateOf<ImageBitmap?>(null)
        private set
    var isSaving by mutableStateOf(false)
        private set

    private val mutex = Mutex()
    private var inputs: Triple<Bitmap, Bitmap, Bitmap>? = null
    private var boxWidth = 720
    private var boxHeight = 720

    @Volatile
    private var inputVersion = 0

    @Volatile
    private var request = 0

    fun setCover(uri: Uri?) = withValidUri(uri) {
        coverUri = it
        reload()
    }

    fun setSecret(uri: Uri?) = withValidUri(uri) {
        secretUri = it
        reload()
    }

    fun setPreviewBounds(width: Int, height: Int) {
        if (width == boxWidth && height == boxHeight) return
        boxWidth = width
        boxHeight = height
        reload()
    }

    fun update(next: PrismLevels) {
        if (next == levels) return
        levels = next
        if (inputs == null) return
        val current = ++request
        val version = inputVersion
        viewModelScope.launch(Dispatchers.Default) {
            mutex.withLock {
                if (version == inputVersion && current == request) encode()
            }
        }
    }

    fun save(format: ImageFormat, writePreset: Boolean) {
        val cover = coverUri!!
        val secret = secretUri!!
        val current = levels
        isSaving = true
        viewModelScope.launch {
            try {
                val encoded = withContext(Dispatchers.IO) {
                    val (first, second) = fitPair(app.decodeBitmap(cover), app.decodeBitmap(secret))
                    newBitmap(first.width, first.height).also {
                        PrismTankCoder.encode(first, second, it, current)
                        first.recycle()
                        second.recycle()
                    }
                }
                val preset = if (writePreset) {
                    PrismPreset(
                        levelLow = current.low,
                        levelHigh = current.high,
                        reverse = current.reverse,
                        lowerThreshold = if (current.reverse) 255 - current.low else 0,
                        upperThreshold = if (current.reverse) 255 else current.low,
                        fillMode = 0,
                        iterations = 16,
                    )
                } else {
                    null
                }
                saveImageToDownload(app, encoded, "PrismTank_${System.currentTimeMillis()}", format, preset)
                encoded.recycle()
            } catch (_: OutOfMemoryError) {
                toastTooLarge()
            } catch (_: Exception) {
            } finally {
                isSaving = false
            }
        }
    }

    private fun reload() {
        val cover = coverUri ?: return
        val secret = secretUri ?: return
        val version = ++inputVersion
        val boxWidth = boxWidth
        val boxHeight = boxHeight
        viewModelScope.launch(Dispatchers.IO) {
            mutex.withLock {
                if (version != inputVersion) return@withLock
                val coverSize = app.imageSize(cover)
                val secretSize = app.imageSize(secret)
                val fullWidth = max(coverSize.width, secretSize.width)
                val fullHeight = max(coverSize.height, secretSize.height)
                val ratio = minOf(boxWidth.toFloat() / fullWidth, boxHeight.toFloat() / fullHeight, 1f)
                val width = max(1, (fullWidth * ratio).toInt())
                val height = max(1, (fullHeight * ratio).toInt())
                val edge = max(width, height)
                val (first, second) = fitPair(
                    app.decodeBitmap(cover, sampleSizeFor(max(coverSize.width, coverSize.height), edge)),
                    app.decodeBitmap(secret, sampleSizeFor(max(secretSize.width, secretSize.height), edge)),
                    width,
                    height,
                )
                inputs = Triple(first, second, newBitmap(width, height))
                encode()
            }
        }
    }

    private fun encode() {
        val (cover, secret, output) = inputs!!
        PrismTankCoder.encode(cover, secret, output, levels)
        preview = output.asImageBitmap()
    }
}

package io.github.domity.tankfactory.prismtank

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.widget.Toast
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.lifecycle.viewModelScope
import io.github.domity.tankfactory.BaseUriViewModel
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.saveImageToDownload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds

class PrismTankMakerViewModel(application: Application) : BaseUriViewModel(application) {

    companion object {
        const val DEFAULT_LEVEL_LOW = 24
        const val DEFAULT_LEVEL_HIGH = 42
        const val DEFAULT_CONTRAST = 0
        const val DEFAULT_ITERATIONS = 16
        const val MIN_LEVEL = 0
        const val MAX_LEVEL = 255
        private const val PREVIEW_EDGE = 720
    }

    data class MakerParams(
        val levelLow: Int,
        val levelHigh: Int,
        val contrast: Int,
        val reverse: Boolean,
    )

    private val _coverUri = MutableStateFlow<Uri?>(null)
    val coverUri: StateFlow<Uri?> = _coverUri

    private val _secretUri = MutableStateFlow<Uri?>(null)
    val secretUri: StateFlow<Uri?> = _secretUri

    private val _previewTrigger = MutableStateFlow(0)
    val previewTrigger: StateFlow<Int> = _previewTrigger

    var previewOutputBmp: Bitmap? = null
        private set

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice

    private var params = MakerParams(DEFAULT_LEVEL_LOW, DEFAULT_LEVEL_HIGH, DEFAULT_CONTRAST, false)
    private var coverPreview: Bitmap? = null
    private var secretPreview: Bitmap? = null
    private var previewBoxWidth = PREVIEW_EDGE
    private var previewBoxHeight = PREVIEW_EDGE

    private val workMutex = Mutex()
    private var inputVersion = 0L
    private var latestRequest = 0L

    fun onMakerScreenEntered() {
        _coverUri.value = null
        _secretUri.value = null
        _notice.value = null
        params = MakerParams(DEFAULT_LEVEL_LOW, DEFAULT_LEVEL_HIGH, DEFAULT_CONTRAST, false)
        inputVersion++
        latestRequest++
        viewModelScope.launch(Dispatchers.IO) {
            workMutex.withLock { recyclePreviews() }
        }
    }

    fun setCoverUri(uri: Uri?) {
        withValidUri(uri) { valid ->
            _coverUri.value = valid
            if (_secretUri.value != null) reloadInputs()
        }
    }

    fun setSecretUri(uri: Uri?) {
        withValidUri(uri) { valid ->
            _secretUri.value = valid
            if (_coverUri.value != null) reloadInputs()
        }
    }

    fun setPreviewBounds(width: Int, height: Int) {
        if (width == previewBoxWidth && height == previewBoxHeight) return
        previewBoxWidth = width
        previewBoxHeight = height
        if (_coverUri.value != null && _secretUri.value != null) reloadInputs()
    }

    private fun reloadInputs() {
        _notice.value = null
        val version = ++inputVersion
        latestRequest++
        val coverUri = _coverUri.value!!
        val secretUri = _secretUri.value!!
        val app = getApplication<Application>()
        val boxWidth = previewBoxWidth
        val boxHeight = previewBoxHeight

        viewModelScope.launch(Dispatchers.IO) {
            workMutex.withLock {
                if (version != inputVersion) return@withLock
                val (width, height) = previewCanvasSize(app, coverUri, secretUri, boxWidth, boxHeight)
                val edge = max(width, height)
                val cover = decodeWithEdge(app, coverUri, edge)
                val secret = decodeWithEdge(app, secretUri, edge)
                if (version != inputVersion) {
                    cover.recycle()
                    secret.recycle()
                    return@withLock
                }
                recyclePreviews()
                coverPreview = fitToCanvas(cover, width, height)
                secretPreview = fitToCanvas(secret, width, height)
                if (cover !== coverPreview) cover.recycle()
                if (secret !== secretPreview) secret.recycle()
                previewOutputBmp = createBitmap(width, height, Bitmap.Config.ARGB_8888)
                encodePreview(params)
            }
        }
    }

    fun requestPreview(levelLow: Int, levelHigh: Int, contrast: Int, reverse: Boolean) {
        params = MakerParams(
            levelLow = levelLow.coerceIn(MIN_LEVEL, MAX_LEVEL),
            levelHigh = levelHigh.coerceIn(MIN_LEVEL, MAX_LEVEL),
            contrast = contrast.coerceIn(PrismPreset.MIN_CONTRAST, PrismPreset.MAX_CONTRAST),
            reverse = reverse,
        )
        val request = ++latestRequest
        val version = inputVersion
        viewModelScope.launch(Dispatchers.Default) {
            workMutex.withLock {
                if (version != inputVersion || request != latestRequest) return@withLock
                encodePreview(params)
            }
        }
    }

    private fun encodePreview(current: MakerParams) {
        val cover = coverPreview ?: return
        val secret = secretPreview ?: return
        val output = previewOutputBmp ?: return
        val pair = levelPairOf(current)
        PrismTankCoder.encode(cover, secret, output, pair.first, pair.second, current.contrast)
        _notice.value = null
        _previewTrigger.value++
    }

    private fun levelPairOf(current: MakerParams): Pair<PrismTankCoder.Levels, PrismTankCoder.Levels> {
        val low = min(current.levelLow, current.levelHigh)
        val high = max(current.levelLow, current.levelHigh)
        return if (current.reverse) {
            PrismTankCoder.Levels(MIN_LEVEL, MAX_LEVEL - high) to
                PrismTankCoder.Levels(MAX_LEVEL - low, MAX_LEVEL)
        } else {
            PrismTankCoder.Levels(high, MAX_LEVEL) to
                PrismTankCoder.Levels(MIN_LEVEL, low)
        }
    }

    fun save(
        levelLow: Int,
        levelHigh: Int,
        contrast: Int,
        reverse: Boolean,
        lowerThreshold: Int,
        upperThreshold: Int,
        fillMode: PrismTankCoder.FillMode,
        iterations: Int,
        format: ImageFormat,
        writePreset: Boolean,
    ) {
        val coverUri = _coverUri.value!!
        val secretUri = _secretUri.value!!
        val current = MakerParams(
            levelLow = levelLow.coerceIn(MIN_LEVEL, MAX_LEVEL),
            levelHigh = levelHigh.coerceIn(MIN_LEVEL, MAX_LEVEL),
            contrast = contrast.coerceIn(PrismPreset.MIN_CONTRAST, PrismPreset.MAX_CONTRAST),
            reverse = reverse,
        )

        _isSaving.value = true
        viewModelScope.launch {
            val app = getApplication<Application>()
            try {
                val encoded = withContext(Dispatchers.IO) {
                    val cover = decodeWithEdge(app, coverUri, Int.MAX_VALUE)
                    val secret = decodeWithEdge(app, secretUri, Int.MAX_VALUE)
                    val width = max(cover.width, secret.width)
                    val height = max(cover.height, secret.height)
                    val bigCover = fitToCanvas(cover, width, height)
                    val bigSecret = fitToCanvas(secret, width, height)
                    val output = createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    val pair = levelPairOf(current)
                    PrismTankCoder.encode(
                        bigCover,
                        bigSecret,
                        output,
                        pair.first,
                        pair.second,
                        current.contrast,
                    )
                    bigCover.recycle()
                    bigSecret.recycle()
                    cover.recycle()
                    secret.recycle()
                    output
                }
                val preset = if (writePreset) {
                    PrismPreset(
                        levelLow = current.levelLow,
                        levelHigh = current.levelHigh,
                        reverse = current.reverse,
                        lowerThreshold = lowerThreshold,
                        upperThreshold = upperThreshold,
                        fillMode = fillMode.index,
                        iterations = iterations,
                    )
                } else {
                    null
                }
                try {
                    saveImageToDownload(
                        context = app,
                        bitmap = encoded,
                        filename = "PrismTank_${System.currentTimeMillis()}",
                        format = format,
                        preset = preset,
                    )
                } finally {
                    encoded.recycle()
                }
            } catch (_: OutOfMemoryError) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, app.getString(R.string.image_too_large), Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun recyclePreviews() {
        coverPreview?.recycle()
        coverPreview = null
        secretPreview?.recycle()
        secretPreview = null
        previewOutputBmp?.recycle()
        previewOutputBmp = null
    }

    override fun onCleared() {
        super.onCleared()
        inputVersion++
        latestRequest++
        runBlocking {
            withTimeoutOrNull(2000.milliseconds) {
                workMutex.withLock { recyclePreviews() }
            }
        }
    }

    private fun fitToCanvas(source: Bitmap, width: Int, height: Int): Bitmap {
        if (source.width == width && source.height == height && !source.hasAlpha()) {
            return source.copy(Bitmap.Config.ARGB_8888, true) ?: source
        }
        val ratio = min(width.toFloat() / source.width, height.toFloat() / source.height)
        val scaledWidth = max(1, (source.width * ratio).toInt())
        val scaledHeight = max(1, (source.height * ratio).toInt())
        val result = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.BLACK)
        val scaled = source.scale(scaledWidth, scaledHeight)
        canvas.drawBitmap(scaled, (width - scaledWidth) / 2f, (height - scaledHeight) / 2f, null)
        if (scaled !== source) scaled.recycle()
        return result
    }

    private fun previewCanvasSize(
        app: Application,
        coverUri: Uri,
        secretUri: Uri,
        boxWidth: Int,
        boxHeight: Int,
    ): Pair<Int, Int> {
        val cover = readSize(app, coverUri)
        val secret = readSize(app, secretUri)
        val fullWidth = max(cover.first, secret.first)
        val fullHeight = max(cover.second, secret.second)
        val ratio = minOf(boxWidth.toFloat() / fullWidth, boxHeight.toFloat() / fullHeight, 1f)
        return max(1, (fullWidth * ratio).toInt()) to max(1, (fullHeight * ratio).toInt())
    }

    private fun readSize(app: Application, uri: Uri): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        return bounds.outWidth to bounds.outHeight
    }

    private fun decodeWithEdge(app: Application, uri: Uri, targetEdge: Int): Bitmap {
        val size = readSize(app, uri)
        val longest = max(size.first, size.second)

        var sample = 1
        while (targetEdge != Int.MAX_VALUE && longest / (sample * 2) >= targetEdge) sample *= 2

        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
            inScaled = false
        }
        return app.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, options)!!
        }
    }
}

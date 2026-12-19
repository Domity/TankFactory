package io.github.domity.tankfactory.prismtank

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.lifecycle.viewModelScope
import io.github.domity.tankfactory.BaseUriViewModel
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.saveImageToDownload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

class PrismTankViewerViewModel(application: Application) : BaseUriViewModel(application) {

    companion object {
        const val DEFAULT_LOWER = 0
        const val DEFAULT_UPPER = 24
        const val DEFAULT_ITERATIONS = 16
    }

    data class ImageSize(val width: Int, val height: Int)

    data class ViewportFrame(
        val bitmap: Bitmap,
        val left: Double,
        val top: Double,
        val scale: Double,
    )

    private data class DecodeParams(
        val lowerThreshold: Int,
        val upperThreshold: Int,
        val contrast: Int,
        val fillMode: PrismTankCoder.FillMode,
        val iterations: Int,
    )

    private class RenderRequest(
        val request: Long,
        val sourceVersion: Long,
        val left: Double,
        val top: Double,
        val scale: Double,
        val viewWidth: Int,
        val viewHeight: Int,
        val low: Int,
        val high: Int,
        val fillMode: PrismTankCoder.FillMode,
        val iterations: Int,
        val paramVersion: Long,
        val tables: ByteArray,
    )

    private val _sourceSize = MutableStateFlow<ImageSize?>(null)
    val sourceSize: StateFlow<ImageSize?> = _sourceSize

    private val _viewportFrame = MutableStateFlow<ViewportFrame?>(null)
    val viewportFrame: StateFlow<ViewportFrame?> = _viewportFrame

    private val _preset = MutableStateFlow<PrismPreset?>(null)
    val preset: StateFlow<PrismPreset?> = _preset

    private val _isDecoding = MutableStateFlow(false)
    val isDecoding: StateFlow<Boolean> = _isDecoding

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice

    private var sourceBitmap: Bitmap? = null
    private var shownViewport: Bitmap? = null
    private var spareViewport: Bitmap? = null
    private var viewportContext = 0L
    private var cachedTablesParams: DecodeParams? = null
    private lateinit var cachedTables: ByteArray
    @Volatile
    private var paramVersion = 0L

    @Volatile
    private var lastParams = DecodeParams(
        lowerThreshold = DEFAULT_LOWER,
        upperThreshold = DEFAULT_UPPER,
        contrast = 0,
        fillMode = PrismTankCoder.FillMode.NEIGHBOR_AVERAGE,
        iterations = DEFAULT_ITERATIONS,
    )

    private val renderChannel = Channel<RenderRequest>(Channel.CONFLATED)
    private val workMutex = Mutex()
    private var sourceVersion = 0L
    private var latestRequest = 0L

    init {
        viewModelScope.launch(Dispatchers.Default) {
            for (request in renderChannel) {
                workMutex.withLock { processRender(request) }
            }
        }
    }

    fun onScreenEntered() {
        _preset.value = null
        _notice.value = null
        sourceVersion++
        latestRequest++
        viewModelScope.launch(Dispatchers.IO) {
            workMutex.withLock { releaseBitmaps() }
        }
    }

    fun setImageUri(uri: Uri?) {
        withValidUri(uri) { valid ->
            _preset.value = null
            _notice.value = null
            val version = ++sourceVersion
            latestRequest++

            viewModelScope.launch(Dispatchers.IO) {
                workMutex.withLock {
                    if (version != sourceVersion) return@withLock
                    val app = getApplication<Application>()
                    releaseBitmaps()

                    val bitmap = loadSource(app, valid)
                    if (version != sourceVersion) {
                        bitmap.recycle()
                        return@withLock
                    }
                    sourceBitmap = bitmap
                    val preset = readPreset(app, valid)
                    if (preset == null) {
                        _notice.value = app.getString(R.string.prism_tank_no_preset)
                    }
                    _preset.value = preset
                    _sourceSize.value = ImageSize(bitmap.width, bitmap.height)
                }
            }
        }
    }

    private fun loadSource(app: Application, uri: Uri): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
            inScaled = false
        }
        return app.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, options)!!
        }
    }

    private fun readPreset(app: Application, uri: Uri): PrismPreset? = try {
        val cached = File.createTempFile("prism_view_", ".img", app.cacheDir)
        try {
            app.contentResolver.openInputStream(uri)?.use { input ->
                cached.outputStream().use { output -> input.copyTo(output) }
            }
            PrismMetadata.read(cached)
        } finally {
            cached.delete()
        }
    } catch (_: Exception) {
        null
    }

    fun renderViewport(
        left: Double,
        top: Double,
        scale: Double,
        viewWidth: Int,
        viewHeight: Int,
        lowerThreshold: Int,
        upperThreshold: Int,
        contrast: Int,
        fillMode: PrismTankCoder.FillMode,
        iterations: Int,
    ) {
        if (viewWidth <= 0 || viewHeight <= 0) return
        val low = minOf(lowerThreshold, upperThreshold).coerceIn(0, 254)
        val high = maxOf(lowerThreshold, upperThreshold).coerceIn(low + 1, 255)
        val params = DecodeParams(low, high, contrast, fillMode, iterations)
        lastParams = params
        val tables = if (cachedTablesParams != params) {
            cachedTablesParams = params
            cachedTables = PrismTankCoder.buildDecodeTables(low, high, contrast)
            paramVersion++
            cachedTables
        } else {
            cachedTables
        }
        val request = RenderRequest(
            request = ++latestRequest,
            sourceVersion = sourceVersion,
            left = left,
            top = top,
            scale = scale,
            viewWidth = viewWidth,
            viewHeight = viewHeight,
            low = low,
            high = high,
            fillMode = fillMode,
            iterations = iterations,
            paramVersion = paramVersion,
            tables = tables,
        )
        _isDecoding.value = true
        renderChannel.trySend(request)
    }

    private fun isCurrent(request: RenderRequest): Boolean =
        request.request == latestRequest && request.sourceVersion == sourceVersion

    private fun finishRender(request: RenderRequest) {
        if (isCurrent(request)) _isDecoding.value = false
    }

    private fun processRender(request: RenderRequest) {
        if (!isCurrent(request)) return
        val source = sourceBitmap!!
        if (viewportContext == 0L) {
            viewportContext = PrismTankCoder.createViewportRenderer()
        }
        val output = acquireViewportTarget(request.viewWidth, request.viewHeight)
        PrismTankCoder.renderViewport(
            source = source,
            output = output,
            contextHandle = viewportContext,
            paramVersion = request.paramVersion,
            left = request.left,
            top = request.top,
            scale = request.scale,
            lowerThreshold = request.low,
            upperThreshold = request.high,
            fillMode = request.fillMode,
            iterations = request.iterations,
            tables = request.tables,
        )
        if (request.sourceVersion == sourceVersion && request.paramVersion == paramVersion) {
            val previous = shownViewport
            shownViewport = output
            spareViewport = previous
            _viewportFrame.value = ViewportFrame(
                bitmap = output,
                left = request.left,
                top = request.top,
                scale = request.scale,
            )
        } else {
            spareViewport = output
        }
        finishRender(request)
    }

    private fun acquireViewportTarget(width: Int, height: Int): Bitmap {
        val spare = spareViewport
        spareViewport = null
        if (spare != null && spare.width == width && spare.height == height) {
            return spare
        }
        spare?.recycle()
        return createBitmap(width, height, Bitmap.Config.ARGB_8888)
    }

    fun saveDecoded(format: ImageFormat) {
        _isSaving.value = true
        viewModelScope.launch(Dispatchers.Default) {
            try {
                workMutex.withLock {
                    val source = sourceBitmap!!
                    val params = lastParams
                    val app = getApplication<Application>()
                    val decoded = try {
                        createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
                    } catch (_: OutOfMemoryError) {
                        _notice.value = app.getString(R.string.image_too_large)
                        return@withLock
                    }
                    PrismTankCoder.decode(
                        source = source,
                        output = decoded,
                        lowerThreshold = params.lowerThreshold,
                        upperThreshold = params.upperThreshold,
                        contrast = params.contrast,
                        fillMode = params.fillMode,
                        iterations = params.iterations,
                    )
                    try {
                        saveImageToDownload(
                            context = app,
                            bitmap = decoded,
                            filename = "PrismTank_Decoded_${System.currentTimeMillis()}",
                            format = format,
                        )
                    } finally {
                        decoded.recycle()
                    }
                }
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun releaseBitmaps() {
        _sourceSize.value = null
        _viewportFrame.value = null
        _isDecoding.value = false
        sourceBitmap?.recycle()
        shownViewport?.recycle()
        spareViewport?.recycle()
        sourceBitmap = null
        shownViewport = null
        spareViewport = null
        if (viewportContext != 0L) {
            PrismTankCoder.destroyViewportRenderer(viewportContext)
            viewportContext = 0L
        }
    }

    override fun onCleared() {
        super.onCleared()
        sourceVersion++
        latestRequest++
        renderChannel.close()
        runBlocking {
            withTimeoutOrNull(2000.milliseconds) {
                workMutex.withLock { releaseBitmaps() }
            }
        }
    }
}

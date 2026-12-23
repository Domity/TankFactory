package io.github.domity.tankfactory.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ViewportFrame(val bitmap: Bitmap, val left: Double, val top: Double, val scale: Double)

object ViewportRenderer {
    init {
        System.loadLibrary("tankfactory")
    }

    external fun render(source: Bitmap, output: Bitmap, left: Double, top: Double, scale: Double)
}

class ViewportRenderSession(
    private val scope: CoroutineScope,
    private val onRelease: () -> Unit = {},
    private val render: (Bitmap, Bitmap, Double, Double, Double) -> Unit = ViewportRenderer::render,
) {
    private class Request(
        val version: Int,
        val left: Double,
        val top: Double,
        val scale: Double,
        val width: Int,
        val height: Int,
    )

    var sourceSize by mutableStateOf<IntSize?>(null)
        private set
    var frame by mutableStateOf<ViewportFrame?>(null)
        private set

    private val requests = Channel<Request>(Channel.CONFLATED)
    private val mutex = Mutex()
    private var source: Bitmap? = null
    private var shown: Bitmap? = null
    private var spare: Bitmap? = null
    private var latest: Request? = null

    @Volatile
    private var version = 0

    init {
        scope.launch(Dispatchers.Default) {
            for (request in requests) mutex.withLock { process(request) }
        }
    }

    fun renderViewport(left: Double, top: Double, scale: Double, width: Int, height: Int) {
        latest = Request(version, left, top, scale, width, height).also(requests::trySend)
    }

    fun refresh() {
        latest?.let(requests::trySend)
    }

    suspend fun load(produce: () -> Bitmap?): Boolean {
        val current = ++version
        sourceSize = null
        frame = null
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                release()
                if (current != version) return@withLock false
                val bitmap = produce() ?: return@withLock false
                source = bitmap
                if (current != version) return@withLock false
                sourceSize = IntSize(bitmap.width, bitmap.height)
                true
            }
        }
    }

    fun clear() {
        scope.launch { load { null } }
    }

    suspend fun withSource(block: suspend (Bitmap) -> Unit) = mutex.withLock { block(source!!) }

    fun close() {
        version++
        CoroutineScope(Dispatchers.IO).launch {
            mutex.withLock {
                release()
                shown?.recycle()
                spare?.recycle()
            }
        }
    }

    private fun release() {
        source?.recycle()
        source = null
        onRelease()
    }

    private fun process(request: Request) {
        val bitmap = source
        if (bitmap == null || request.version != version) return
        var output = spare
        spare = null
        if (output == null || output.width != request.width || output.height != request.height) {
            output?.recycle()
            output = newBitmap(request.width, request.height)
        }
        render(bitmap, output, request.left, request.top, request.scale)
        if (request.version == version) {
            spare = shown
            shown = output
            frame = ViewportFrame(output, request.left, request.top, request.scale)
        } else {
            spare = output
        }
    }
}

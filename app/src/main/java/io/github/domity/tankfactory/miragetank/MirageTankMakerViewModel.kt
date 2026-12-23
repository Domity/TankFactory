package io.github.domity.tankfactory.miragetank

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
import io.github.domity.tankfactory.ui.components.decodeSampled
import io.github.domity.tankfactory.ui.components.fitPair
import io.github.domity.tankfactory.ui.components.newBitmap
import io.github.domity.tankfactory.ui.components.saveImageToDownload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MirageTankMakerViewModel(application: Application) : BaseUriViewModel(application) {
    var coverUri by mutableStateOf<Uri?>(null)
        private set
    var innerUri by mutableStateOf<Uri?>(null)
        private set
    var params by mutableStateOf(MirageParams())
        private set
    var preview by mutableStateOf<ImageBitmap?>(null)
        private set
    var isSaving by mutableStateOf(false)
        private set

    private val mutex = Mutex()
    private var inputs: Triple<Bitmap, Bitmap, Bitmap>? = null

    @Volatile
    private var inputVersion = 0

    @Volatile
    private var request = 0

    fun setCover(uri: Uri?) = withValidUri(uri) {
        coverUri = it
        reload()
    }

    fun setInner(uri: Uri?) = withValidUri(uri) {
        innerUri = it
        reload()
    }

    fun update(next: MirageParams) {
        if (next == params) return
        params = next
        if (inputs == null) return
        val current = ++request
        val version = inputVersion
        viewModelScope.launch(Dispatchers.Default) {
            mutex.withLock {
                if (version == inputVersion && current == request) encode()
            }
        }
    }

    fun save(format: ImageFormat) {
        val cover = coverUri!!
        val inner = innerUri!!
        val current = params
        isSaving = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val (first, second) = fitPair(app.decodeBitmap(cover), app.decodeBitmap(inner))
                    newBitmap(first.width, first.height).also {
                        MirageTankCoder.encode(first, second, it, current)
                        first.recycle()
                        second.recycle()
                    }
                }
                saveImageToDownload(app, result, "MirageTank_${System.currentTimeMillis()}", format)
                result.recycle()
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
        val inner = innerUri ?: return
        val version = ++inputVersion
        viewModelScope.launch(Dispatchers.IO) {
            mutex.withLock {
                if (version != inputVersion) return@withLock
                val (first, second) = fitPair(app.decodeSampled(cover, 600), app.decodeSampled(inner, 600))
                inputs = Triple(first, second, newBitmap(first.width, first.height))
                encode()
            }
        }
    }

    private fun encode() {
        val (cover, inner, output) = inputs!!
        MirageTankCoder.encode(cover, inner, output, params)
        preview = output.asImageBitmap()
    }
}

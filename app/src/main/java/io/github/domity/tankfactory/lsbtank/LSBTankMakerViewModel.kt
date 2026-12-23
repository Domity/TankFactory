package io.github.domity.tankfactory.lsbtank

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import io.github.domity.tankfactory.BaseUriViewModel
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.ViewportRenderSession
import io.github.domity.tankfactory.ui.components.decodeBitmap
import io.github.domity.tankfactory.ui.components.saveImageToDownload
import kotlinx.coroutines.launch

class LSBTankMakerViewModel(application: Application) : BaseUriViewModel(application) {
    var coverUri by mutableStateOf<Uri?>(null)
        private set
    var hiddenUri by mutableStateOf<Uri?>(null)
        private set
    var isGenerating by mutableStateOf(false)
        private set
    var isSaving by mutableStateOf(false)
        private set
    val session = ViewportRenderSession(viewModelScope)

    fun setCover(uri: Uri?) = withValidUri(uri) { coverUri = it }

    fun setHidden(uri: Uri?) = withValidUri(uri) { hiddenUri = it }

    fun generate(compress: Int) {
        val cover = coverUri!!
        val hidden = hiddenUri!!
        isGenerating = true
        viewModelScope.launch {
            try {
                session.load {
                    val first = app.decodeBitmap(cover, mutable = true)
                    val second = app.decodeBitmap(hidden)
                    LsbTankCoder.encode(first, second, compress).also {
                        first.recycle()
                        second.recycle()
                    }
                }
            } catch (_: OutOfMemoryError) {
                toastTooLarge()
            } finally {
                isGenerating = false
            }
        }
    }

    fun save(format: ImageFormat) {
        isSaving = true
        viewModelScope.launch {
            session.withSource {
                saveImageToDownload(app, it, "LSBTank_${System.currentTimeMillis()}", format)
            }
            isSaving = false
        }
    }

    override fun onCleared() = session.close()
}

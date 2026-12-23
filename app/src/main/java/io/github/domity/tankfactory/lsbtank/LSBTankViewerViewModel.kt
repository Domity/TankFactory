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

class LSBTankViewerViewModel(application: Application) : BaseUriViewModel(application) {
    var imageUri by mutableStateOf<Uri?>(null)
        private set
    var isDecoding by mutableStateOf(false)
        private set
    var isSaving by mutableStateOf(false)
        private set
    val session = ViewportRenderSession(viewModelScope)

    fun setImage(uri: Uri?) = withValidUri(uri) {
        imageUri = it
        session.clear()
    }

    fun decode() {
        val uri = imageUri!!
        isDecoding = true
        viewModelScope.launch {
            try {
                session.load {
                    val tank = app.decodeBitmap(uri)
                    LsbTankCoder.decode(tank).also { tank.recycle() }
                }
            } catch (_: Throwable) {
            } finally {
                isDecoding = false
            }
        }
    }

    fun save(format: ImageFormat) {
        isSaving = true
        viewModelScope.launch {
            session.withSource {
                saveImageToDownload(app, it, "LSBTank_Decoded_${System.currentTimeMillis()}", format)
            }
            isSaving = false
        }
    }

    override fun onCleared() = session.close()
}

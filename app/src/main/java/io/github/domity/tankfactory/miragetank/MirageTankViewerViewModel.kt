package io.github.domity.tankfactory.miragetank

import android.app.Application
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import io.github.domity.tankfactory.BaseUriViewModel
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.decodeBitmap
import io.github.domity.tankfactory.ui.components.newBitmap
import io.github.domity.tankfactory.ui.components.saveImageToDownload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MirageTankViewerViewModel(application: Application) : BaseUriViewModel(application) {
    var imageUri by mutableStateOf<Uri?>(null)
        private set
    var isSaving by mutableStateOf(false)
        private set

    fun setImage(uri: Uri?) = withValidUri(uri) { imageUri = it }

    fun save(white: Boolean, format: ImageFormat) {
        val uri = imageUri!!
        isSaving = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val bitmap = app.decodeBitmap(uri)
                    newBitmap(bitmap.width, bitmap.height).also {
                        Canvas(it).run {
                            drawColor(if (white) Color.WHITE else Color.BLACK)
                            drawBitmap(bitmap, 0f, 0f, null)
                        }
                        bitmap.recycle()
                    }
                }
                val layer = if (white) "Surface" else "Inside"
                saveImageToDownload(app, result, "MirageTank_${layer}_${System.currentTimeMillis()}", format)
                result.recycle()
            } catch (_: Exception) {
            } finally {
                isSaving = false
            }
        }
    }
}

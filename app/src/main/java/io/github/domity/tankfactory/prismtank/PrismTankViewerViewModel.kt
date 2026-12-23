package io.github.domity.tankfactory.prismtank

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import io.github.domity.tankfactory.BaseUriViewModel
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.ViewportRenderSession
import io.github.domity.tankfactory.ui.components.decodeBitmap
import io.github.domity.tankfactory.ui.components.newBitmap
import io.github.domity.tankfactory.ui.components.saveImageToDownload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrismTankViewerViewModel(application: Application) : BaseUriViewModel(application) {
    var params by mutableStateOf(PrismDecode())
        private set
    var isSaving by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
        private set

    @Volatile
    private var decoder = PrismTankCoder.Decoder(params, 0)
    private var renderer = 0L

    val session = ViewportRenderSession(
        scope = viewModelScope,
        onRelease = {
            if (renderer != 0L) PrismTankCoder.destroyRenderer(renderer)
            renderer = 0L
        },
    ) { source, output, left, top, scale ->
        if (renderer == 0L) renderer = PrismTankCoder.createRenderer(source.width, source.height)
        decoder.render(renderer, source, output, left, top, scale)
    }

    fun setImage(uri: Uri?) = withValidUri(uri) { valid ->
        notice = null
        viewModelScope.launch {
            var preset: PrismPreset? = null
            val loaded = session.load {
                preset = app.contentResolver.openInputStream(valid)!!.use(PrismMetadata::read)
                app.decodeBitmap(valid)
            }
            val found = preset
            if (!loaded) return@launch
            if (found == null) {
                notice = app.getString(R.string.prism_tank_no_preset)
            } else {
                update(
                    params.copy(
                        lower = found.lowerThreshold,
                        upper = found.upperThreshold,
                        fillMode = PrismTankCoder.FillMode.entries[found.fillMode],
                        iterations = found.iterations,
                    )
                )
            }
        }
    }

    fun update(next: PrismDecode) {
        if (next == params) return
        params = next
        decoder = decoder.next(next)
        session.refresh()
    }

    fun save(format: ImageFormat) {
        isSaving = true
        viewModelScope.launch(Dispatchers.Default) {
            session.withSource { source ->
                try {
                    val decoded = newBitmap(source.width, source.height)
                    decoder.decode(source, decoded)
                    saveImageToDownload(app, decoded, "PrismTank_Decoded_${System.currentTimeMillis()}", format)
                    decoded.recycle()
                } catch (_: OutOfMemoryError) {
                    notice = app.getString(R.string.image_too_large)
                }
            }
            isSaving = false
        }
    }

    override fun onCleared() = session.close()
}

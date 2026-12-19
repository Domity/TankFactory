package io.github.domity.tankfactory

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel

abstract class BaseUriViewModel(application: Application) : AndroidViewModel(application) {
    protected fun withValidUri(uri: Uri?, action: (Uri) -> Unit) {
        if (uri == null) return
        val readable = try {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                it.read() >= 0
            } == true
        } catch (_: Exception) {
            false
        }
        if (readable) action(uri)
    }
}

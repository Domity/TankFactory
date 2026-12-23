package io.github.domity.tankfactory

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel

abstract class BaseUriViewModel(protected val app: Application) : AndroidViewModel(app) {
    protected fun withValidUri(uri: Uri?, action: (Uri) -> Unit) {
        if (uri == null) return
        val readable = try {
            app.contentResolver.openInputStream(uri)!!.use { it.read() >= 0 }
        } catch (_: Exception) {
            false
        }
        if (readable) action(uri)
    }

    protected fun toastTooLarge() {
        Toast.makeText(app, R.string.image_too_large, Toast.LENGTH_LONG).show()
    }
}

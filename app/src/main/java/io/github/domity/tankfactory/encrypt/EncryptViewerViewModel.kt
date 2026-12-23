package io.github.domity.tankfactory.encrypt

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import io.github.domity.tankfactory.BaseUriViewModel
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.displayName
import io.github.domity.tankfactory.ui.components.saveToDownloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class EncryptViewerViewModel(application: Application) : BaseUriViewModel(application) {
    var fileName by mutableStateOf<String?>(null)
        private set
    var isProcessing by mutableStateOf(false)
        private set
    var isDone by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    val decryptedName
        get() = fileName?.let { name ->
            name.removeSuffix(".tankfactory").let { if (it == name) "decrypted_$name" else it }
        }

    private var password: CharArray? = null
    private var encrypted: ByteArray? = null
    private var decrypted: ByteArray? = null

    fun setFile(uri: Uri?) = withValidUri(uri) {
        isDone = false
        errorMessage = null
        encrypted = encrypted.wipe()
        decrypted = decrypted.wipe()
        viewModelScope.launch(Dispatchers.IO) {
            fileName = app.displayName(it)
            encrypted = app.contentResolver.openInputStream(it)!!.use { stream -> stream.readBytes() }
        }
    }

    fun setPassword(value: String) {
        password.wipe()
        password = value.toCharArray()
        errorMessage = null
    }

    fun decrypt() {
        val data = encrypted ?: return
        val secret = password ?: return
        isProcessing = true
        isDone = false
        errorMessage = null
        decrypted = decrypted.wipe()
        viewModelScope.launch(Dispatchers.Default) {
            decrypted = EncryptCoder.decrypt(data, secret)
            password = password.wipe()
            if (decrypted == null) {
                errorMessage = app.getString(R.string.encrypt_viewer_decrypt_failed)
            } else {
                isDone = true
            }
            isProcessing = false
        }
    }

    fun save() {
        val data = decrypted!!
        isProcessing = true
        viewModelScope.launch {
            saveToDownloads(app, decryptedName!!, "application/octet-stream") { it.write(data) }
            isProcessing = false
        }
    }

    override fun onCleared() {
        password = password.wipe()
        encrypted = encrypted.wipe()
        decrypted = decrypted.wipe()
    }
}

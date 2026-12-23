package io.github.domity.tankfactory.encrypt

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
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

class EncryptMakerViewModel(application: Application) : BaseUriViewModel(application) {
    var fileName by mutableStateOf<String?>(null)
        private set
    var isProcessing by mutableStateOf(false)
        private set
    var isDone by mutableStateOf(false)
        private set

    private var password: CharArray? = null
    private var original: ByteArray? = null
    private var encrypted: ByteArray? = null

    fun setFile(uri: Uri?) = withValidUri(uri) {
        isDone = false
        wipe()
        viewModelScope.launch(Dispatchers.IO) {
            fileName = app.displayName(it)
            original = app.contentResolver.openInputStream(it)!!.use { stream -> stream.readBytes() }
        }
    }

    fun encrypt() {
        val data = original ?: return
        isProcessing = true
        isDone = false
        password = password.wipe()
        encrypted = encrypted.wipe()
        viewModelScope.launch(Dispatchers.Default) {
            val generated = EncryptCoder.generatePassword()
            encrypted = EncryptCoder.encrypt(data, generated)
            password = generated
            original = original.wipe()
            isDone = true
            isProcessing = false
        }
    }

    fun copyPassword() {
        val clip = ClipData.newPlainText("tank_password", String(password!!))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        Toast.makeText(app, R.string.encrypt_maker_password_copied, Toast.LENGTH_SHORT).show()
    }

    fun save() {
        val data = encrypted!!
        isProcessing = true
        viewModelScope.launch {
            saveToDownloads(app, "$fileName.tankfactory", "application/octet-stream") { it.write(data) }
            isProcessing = false
        }
    }

    override fun onCleared() = wipe()

    private fun wipe() {
        password = password.wipe()
        original = original.wipe()
        encrypted = encrypted.wipe()
    }
}

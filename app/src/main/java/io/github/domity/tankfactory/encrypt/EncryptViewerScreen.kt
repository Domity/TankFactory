package io.github.domity.tankfactory.encrypt

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.CyberInput
import io.github.domity.cybertheme.molecules.CyberSwitch
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.Panel
import io.github.domity.tankfactory.ui.components.SaveButton
import io.github.domity.tankfactory.ui.components.rememberPicker

@Composable
fun EncryptViewerScreen(viewModel: EncryptViewerViewModel = viewModel()) {
    val isProcessing = viewModel.isProcessing
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    EncryptScaffold(
        fileName = viewModel.fileName,
        placeholder = stringResource(R.string.encrypt_viewer_select_file),
        onPick = rememberPicker("*/*", viewModel::setFile)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CyberInput(
                value = password,
                onValueChange = {
                    password = it
                    viewModel.setPassword(it)
                },
                placeholder = stringResource(R.string.encrypt_viewer_enter_password),
                obscureText = !passwordVisible,
                modifier = Modifier.weight(1f),
                enabled = !isProcessing
            )
            Spacer(Modifier.width(12.dp))
            CyberSwitch(passwordVisible) { passwordVisible = it }
        }
        viewModel.errorMessage?.let {
            Spacer(Modifier.height(12.dp))
            CyberText(text = it, color = CyberTheme.colors.secondary)
        }

        Spacer(Modifier.height(24.dp))
        if (viewModel.isDone) {
            Panel(borderColor = CyberTheme.colors.primary) {
                CyberText(
                    text = stringResource(R.string.encrypt_viewer_decrypt_done, viewModel.decryptedName!!),
                    color = CyberTheme.colors.primary
                )
                Spacer(Modifier.height(12.dp))
                SaveButton(isProcessing, true, Modifier.fillMaxWidth(), true, viewModel::save)
            }
            Spacer(Modifier.height(24.dp))
        } else if (isProcessing) {
            ProcessingIndicator()
        }

        CyberButton(
            text = stringResource(
                if (isProcessing) R.string.encrypt_viewer_decrypting else R.string.encrypt_viewer_decrypt
            ),
            onClick = viewModel::decrypt,
            enabled = viewModel.fileName != null && password.isNotEmpty() && !isProcessing,
            modifier = Modifier.fillMaxWidth(0.5f)
        )

        Spacer(Modifier.height(16.dp))

        CyberText(stringResource(R.string.encrypt_viewer_tips))
    }
}

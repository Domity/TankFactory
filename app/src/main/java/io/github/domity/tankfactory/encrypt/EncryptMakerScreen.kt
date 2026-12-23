package io.github.domity.tankfactory.encrypt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.CyberLoading
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.Panel
import io.github.domity.tankfactory.ui.components.SaveButton
import io.github.domity.tankfactory.ui.components.Slot
import io.github.domity.tankfactory.ui.components.rememberPicker

@Composable
internal fun EncryptScaffold(
    fileName: String?,
    placeholder: String,
    onPick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    CyberScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Slot(fileName != null, onPick, Modifier.fillMaxWidth().height(120.dp), 16.dp) {
                CyberText(
                    text = fileName ?: placeholder,
                    color = if (fileName != null) CyberTheme.colors.text else CyberTheme.colors.textDim
                )
            }
            Spacer(Modifier.height(24.dp))
            content()
        }
    }
}

@Composable
internal fun ProcessingIndicator() {
    Box(modifier = Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
        CyberLoading()
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
fun EncryptMakerScreen(viewModel: EncryptMakerViewModel = viewModel()) {
    val isProcessing = viewModel.isProcessing

    EncryptScaffold(
        fileName = viewModel.fileName,
        placeholder = stringResource(R.string.select_image),
        onPick = rememberPicker(onPicked = viewModel::setFile)
    ) {
        if (viewModel.isDone) {
            Panel(
                borderColor = CyberTheme.colors.primary,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CyberText(
                    text = stringResource(R.string.encrypt_maker_encrypt_done),
                    color = CyberTheme.colors.primary
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CyberButton(
                        text = stringResource(R.string.encrypt_maker_copy_password),
                        onClick = viewModel::copyPassword,
                        isPrimary = false,
                        modifier = Modifier.weight(1f)
                    )
                    SaveButton(isProcessing, true, Modifier.weight(1f), true, viewModel::save)
                }
            }
            Spacer(Modifier.height(24.dp))
        } else if (isProcessing) {
            ProcessingIndicator()
        }
        CyberButton(
            text = stringResource(
                if (isProcessing) R.string.encrypt_maker_encrypting else R.string.encrypt_maker_encrypt
            ),
            onClick = viewModel::encrypt,
            enabled = viewModel.fileName != null && !isProcessing,
            modifier = Modifier.fillMaxWidth(0.5f)
        )

        Spacer(Modifier.height(16.dp))

        CyberText(stringResource(R.string.encrypt_maker_tips))
    }
}

package io.github.domity.tankfactory.lsbtank

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.FormatSwitch
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.ImageSlot
import io.github.domity.tankfactory.ui.components.SaveButton
import io.github.domity.tankfactory.ui.components.ViewportSlot

@Composable
fun LSBTankViewerScreen(viewModel: LSBTankViewerViewModel = viewModel()) {
    var saveFormat by remember { mutableStateOf(ImageFormat.WEBP) }

    CyberScaffold {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth().height(200.dp)) {
                ImageSlot(
                    viewModel.imageUri,
                    stringResource(R.string.select_image),
                    viewModel::setImage,
                    Modifier.weight(2f)
                )
                Spacer(Modifier.width(16.dp))
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    CyberButton(
                        text = stringResource(if (viewModel.isDecoding) R.string.decoding else R.string.decode),
                        onClick = viewModel::decode,
                        enabled = viewModel.imageUri != null && !viewModel.isDecoding,
                        modifier = Modifier.fillMaxWidth()
                    )
                    CyberText(saveFormat.name)
                    FormatSwitch(saveFormat) { saveFormat = it }
                    SaveButton(
                        saving = viewModel.isSaving,
                        enabled = viewModel.session.sourceSize != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { viewModel.save(saveFormat) }
                }
            }
            Spacer(Modifier.height(24.dp))

            ViewportSlot(
                session = viewModel.session,
                loading = viewModel.isDecoding,
                modifier = Modifier.fillMaxWidth().weight(1f),
                loadingSize = 64.dp
            )
            Spacer(Modifier.height(16.dp))

            CyberText(
                text = stringResource(R.string.lsb_tank_viewer_tips),
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
    }
}

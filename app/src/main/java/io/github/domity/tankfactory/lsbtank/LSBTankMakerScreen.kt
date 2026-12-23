package io.github.domity.tankfactory.lsbtank

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.domity.cybertheme.molecules.CyberSlider
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.ImageSlot
import io.github.domity.tankfactory.ui.components.LabeledFormatSwitch
import io.github.domity.tankfactory.ui.components.Panel
import io.github.domity.tankfactory.ui.components.SaveButton
import io.github.domity.tankfactory.ui.components.ViewportSlot
import kotlin.math.roundToInt

@Composable
fun LSBTankMakerScreen(viewModel: LSBTankMakerViewModel = viewModel()) {
    var compress by remember { mutableIntStateOf(4) }
    var saveFormat by remember { mutableStateOf(ImageFormat.WEBP) }

    CyberScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(200.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ImageSlot(
                    viewModel.coverUri,
                    stringResource(R.string.cover_image),
                    viewModel::setCover,
                    Modifier.weight(1f)
                )
                ImageSlot(
                    viewModel.hiddenUri,
                    stringResource(R.string.hidden_image),
                    viewModel::setHidden,
                    Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(24.dp))

            Panel {
                CyberText(stringResource(R.string.lsb_tank_maker_compress_level, compress))
                Spacer(Modifier.height(12.dp))
                CyberSlider(compress.toFloat(), { compress = it.roundToInt() }, 1f..7f, 6)
            }

            Spacer(Modifier.height(24.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ViewportSlot(
                    session = viewModel.session,
                    loading = viewModel.isGenerating,
                    modifier = Modifier.weight(1f).height(200.dp)
                )
                Spacer(Modifier.width(16.dp))
                Column(
                    modifier = Modifier.height(200.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    LabeledFormatSwitch(saveFormat) { saveFormat = it }
                    Spacer(Modifier.height(16.dp))
                    SaveButton(
                        saving = viewModel.isSaving,
                        enabled = viewModel.session.sourceSize != null,
                        modifier = Modifier.width(100.dp)
                    ) { viewModel.save(saveFormat) }
                }
            }

            Spacer(Modifier.height(32.dp))

            CyberButton(
                text = stringResource(if (viewModel.isGenerating) R.string.making else R.string.make),
                onClick = { viewModel.generate(compress) },
                enabled = viewModel.coverUri != null && viewModel.hiddenUri != null && !viewModel.isGenerating,
                modifier = Modifier.fillMaxWidth(0.5f)
            )

            Spacer(Modifier.height(16.dp))

            CyberText(
                text = stringResource(R.string.lsb_tank_maker_tips),
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
    }
}

package io.github.domity.tankfactory.prismtank

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.domity.cybertheme.atoms.CyberSurface
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberRangeSlider
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.ImageSlot
import io.github.domity.tankfactory.ui.components.LabeledFormatSwitch
import io.github.domity.tankfactory.ui.components.LabeledSwitch
import io.github.domity.tankfactory.ui.components.LoadingOverlay
import io.github.domity.tankfactory.ui.components.Panel
import io.github.domity.tankfactory.ui.components.Placeholder
import io.github.domity.tankfactory.ui.components.SaveButton
import io.github.domity.tankfactory.ui.components.ZoomableBitmap
import kotlin.math.roundToInt

@Composable
fun PrismTankMakerScreen(viewModel: PrismTankMakerViewModel = viewModel()) {
    val levels = viewModel.levels
    val preview = viewModel.preview
    var saveFormat by remember { mutableStateOf(ImageFormat.WEBP) }
    var writePreset by remember { mutableStateOf(false) }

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
                    viewModel.secretUri,
                    stringResource(R.string.hidden_image),
                    viewModel::setSecret,
                    Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(24.dp))

            CyberSurface(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                borderColor = if (preview != null) CyberTheme.colors.primary else CyberTheme.colors.border
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                        .onSizeChanged { viewModel.setPreviewBounds(it.width, it.height) },
                    contentAlignment = Alignment.Center
                ) {
                    if (preview != null) {
                        ZoomableBitmap(
                            bitmap = preview,
                            modifier = Modifier.fillMaxSize(),
                            resetKey = viewModel.coverUri to viewModel.secretUri,
                            pixelated = true,
                        )
                    } else {
                        Placeholder(stringResource(R.string.generated_image))
                    }
                    if (viewModel.isSaving) LoadingOverlay()
                }
            }

            Spacer(Modifier.height(24.dp))

            Panel {
                CyberText(stringResource(R.string.prism_tank_level_range, levels.low, levels.high))
                Spacer(Modifier.height(8.dp))
                CyberRangeSlider(
                    start = levels.low.toFloat(),
                    end = levels.high.toFloat(),
                    onValueChange = { low, high ->
                        viewModel.update(levels.copy(low = low.roundToInt(), high = high.roundToInt()))
                    },
                    range = 0f..255f,
                    minGap = 1f,
                    highlightInside = false
                )
            }

            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LabeledSwitch(stringResource(R.string.prism_tank_write_preset), writePreset) { writePreset = it }
                LabeledFormatSwitch(saveFormat) { saveFormat = it }
                LabeledSwitch(stringResource(R.string.prism_tank_reverse), levels.reverse) {
                    viewModel.update(levels.copy(reverse = it))
                }
            }

            Spacer(Modifier.height(24.dp))

            SaveButton(
                saving = viewModel.isSaving,
                enabled = preview != null,
                modifier = Modifier.width(120.dp)
            ) { viewModel.save(saveFormat, writePreset) }

            Spacer(Modifier.height(16.dp))

            CyberText(stringResource(R.string.prism_tank_maker_tips))
        }
    }
}

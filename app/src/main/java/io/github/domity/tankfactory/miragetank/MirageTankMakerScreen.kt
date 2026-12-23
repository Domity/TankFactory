package io.github.domity.tankfactory.miragetank

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.domity.cybertheme.atoms.CyberSurface
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.CyberSwitch
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.FormatSwitch
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.ImageSlot
import io.github.domity.tankfactory.ui.components.LabeledSlider
import io.github.domity.tankfactory.ui.components.LoadingOverlay
import io.github.domity.tankfactory.ui.components.Panel
import io.github.domity.tankfactory.ui.components.Placeholder
import io.github.domity.tankfactory.ui.components.SaveButton
import io.github.domity.tankfactory.ui.components.ZoomableBitmap
import io.github.domity.tankfactory.ui.theme.MirageTankImageTheme

@Composable
fun MirageTankMakerScreen(viewModel: MirageTankMakerViewModel = viewModel()) {
    val params = viewModel.params
    val preview = viewModel.preview
    var whiteBackdrop by remember { mutableStateOf(false) }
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
                    viewModel.innerUri,
                    stringResource(R.string.hidden_image),
                    viewModel::setInner,
                    Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(24.dp))

            Panel {
                if (params.colorMode) {
                    LabeledSlider(
                        stringResource(R.string.scale_cover, params.coverScale), params.coverScale, 0f..1f
                    ) { viewModel.update(params.copy(coverScale = it)) }
                    Spacer(Modifier.height(16.dp))
                    LabeledSlider(
                        stringResource(R.string.scale_inner, params.innerScale), params.innerScale, 0f..1f
                    ) { viewModel.update(params.copy(innerScale = it)) }
                    Spacer(Modifier.height(16.dp))
                    LabeledSlider(
                        stringResource(R.string.desat_cover, params.coverDesat), params.coverDesat, 0f..1f
                    ) { viewModel.update(params.copy(coverDesat = it)) }
                    Spacer(Modifier.height(16.dp))
                    LabeledSlider(
                        stringResource(R.string.desat_inner, params.innerDesat), params.innerDesat, 0f..1f
                    ) { viewModel.update(params.copy(innerDesat = it)) }
                    Spacer(Modifier.height(16.dp))
                    LabeledSlider(
                        stringResource(R.string.weight_inner, params.innerWeight), params.innerWeight, 0f..1f
                    ) { viewModel.update(params.copy(innerWeight = it)) }
                } else {
                    LabeledSlider(
                        stringResource(R.string.mirage_tank_maker_cover_image_brightness, params.coverGain),
                        params.coverGain,
                        0.1f..2f
                    ) { viewModel.update(params.copy(coverGain = it)) }
                    Spacer(Modifier.height(16.dp))
                    LabeledSlider(
                        stringResource(R.string.mirage_tank_maker_hidden_image_brightness, params.innerGain),
                        params.innerGain,
                        0.1f..2f
                    ) { viewModel.update(params.copy(innerGain = it)) }
                    Spacer(Modifier.height(16.dp))
                    LabeledSlider(
                        stringResource(R.string.mirage_tank_maker_threshold, params.threshold.toInt()),
                        params.threshold,
                        1f..250f
                    ) { viewModel.update(params.copy(threshold = it)) }
                }
            }

            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth().height(220.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MirageTankImageTheme(white = whiteBackdrop) {
                    CyberSurface(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        color = CyberTheme.colors.background,
                        borderColor = CyberTheme.colors.border
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (preview != null) {
                                ZoomableBitmap(
                                    bitmap = preview,
                                    modifier = Modifier.fillMaxSize(),
                                    resetKey = viewModel.coverUri to viewModel.innerUri,
                                )
                            } else {
                                Placeholder(stringResource(R.string.generated_image))
                            }
                            if (viewModel.isSaving) LoadingOverlay()
                        }
                    }
                }

                Column(
                    modifier = Modifier.width(120.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CyberSwitch(whiteBackdrop) { whiteBackdrop = it }
                    CyberButton(
                        text = stringResource(R.string.color_mode),
                        onClick = { viewModel.update(params.copy(colorMode = !params.colorMode)) },
                        enabled = !viewModel.isSaving,
                        modifier = Modifier.fillMaxWidth(),
                        isPrimary = params.colorMode
                    )
                    CyberText(saveFormat.name)
                    FormatSwitch(saveFormat) { saveFormat = it }
                    SaveButton(
                        saving = viewModel.isSaving,
                        enabled = viewModel.coverUri != null && viewModel.innerUri != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { viewModel.save(saveFormat) }
                }
            }

            Spacer(Modifier.height(24.dp))

            CyberText(stringResource(R.string.mirage_tank_maker_tips))
        }
    }
}

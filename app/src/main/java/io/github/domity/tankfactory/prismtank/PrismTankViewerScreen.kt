package io.github.domity.tankfactory.prismtank

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.domity.cybertheme.atoms.CyberSurface
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberLoading
import io.github.domity.cybertheme.molecules.CyberRangeSlider
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.LabeledFormatSwitch
import io.github.domity.tankfactory.ui.components.LabeledSlider
import io.github.domity.tankfactory.ui.components.Panel
import io.github.domity.tankfactory.ui.components.Placeholder
import io.github.domity.tankfactory.ui.components.SaveButton
import io.github.domity.tankfactory.ui.components.ViewportImage
import io.github.domity.tankfactory.ui.components.rememberPicker
import kotlin.math.roundToInt

@Composable
fun PrismTankViewerScreen(viewModel: PrismTankViewerViewModel = viewModel()) {
    val params = viewModel.params
    val session = viewModel.session
    val sourceSize = session.sourceSize
    var saveFormat by remember { mutableStateOf(ImageFormat.WEBP) }
    val pick = rememberPicker(onPicked = viewModel::setImage)

    CyberScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CyberSurface(
                modifier = Modifier.fillMaxWidth().height(320.dp).clickable(onClick = pick),
                borderColor = if (sourceSize != null) CyberTheme.colors.primary else CyberTheme.colors.border
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.Center) {
                    if (sourceSize == null) {
                        Placeholder(stringResource(R.string.select_image))
                    } else {
                        ViewportImage(session, sourceSize, Modifier.fillMaxSize())
                        if (session.frame == null) CyberLoading()
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Panel {
                CyberText(stringResource(R.string.prism_tank_threshold, params.lower, params.upper))
                Spacer(Modifier.height(8.dp))
                CyberRangeSlider(
                    start = params.lower.toFloat(),
                    end = params.upper.toFloat(),
                    onValueChange = { lower, upper ->
                        viewModel.update(params.copy(lower = lower.roundToInt(), upper = upper.roundToInt()))
                    },
                    range = 0f..255f,
                    minGap = 1f,
                    highlightInside = true
                )
                Spacer(Modifier.height(16.dp))
                LabeledSlider(
                    stringResource(R.string.prism_tank_contrast, params.contrast),
                    params.contrast.toFloat(),
                    -PrismPreset.MAX_CONTRAST.toFloat()..PrismPreset.MAX_CONTRAST.toFloat()
                ) { viewModel.update(params.copy(contrast = it.roundToInt())) }
                Spacer(Modifier.height(16.dp))
                LabeledSlider(
                    stringResource(R.string.prism_tank_fill_mode, stringResource(params.fillMode.label)),
                    params.fillMode.ordinal.toFloat(),
                    0f..3f,
                    steps = 2
                ) { viewModel.update(params.copy(fillMode = PrismTankCoder.FillMode.entries[it.roundToInt()])) }
                Spacer(Modifier.height(16.dp))
                LabeledSlider(
                    stringResource(R.string.prism_tank_iterations, params.iterations),
                    params.iterations.toFloat(),
                    0f..PrismPreset.MAX_ITERATIONS.toFloat()
                ) { viewModel.update(params.copy(iterations = it.roundToInt())) }
            }

            viewModel.notice?.let {
                Spacer(Modifier.height(12.dp))
                CyberText(text = it, color = CyberTheme.colors.secondary)
            }

            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)
            ) {
                LabeledFormatSwitch(saveFormat) { saveFormat = it }
                SaveButton(
                    saving = viewModel.isSaving,
                    enabled = sourceSize != null,
                    modifier = Modifier.width(120.dp)
                ) { viewModel.save(saveFormat) }
            }

            Spacer(Modifier.height(16.dp))

            CyberText(stringResource(R.string.prism_tank_viewer_tips))
        }
    }
}

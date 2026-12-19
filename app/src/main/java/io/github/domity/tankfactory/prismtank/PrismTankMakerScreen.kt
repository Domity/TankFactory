package io.github.domity.tankfactory.prismtank

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.domity.cybertheme.atoms.CyberSurface
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.CyberLoading
import io.github.domity.cybertheme.molecules.CyberRangeSlider
import io.github.domity.cybertheme.molecules.CyberSwitch
import io.github.domity.cybertheme.molecules.RangeHighlight
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.FastUriImage
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.ZoomableBitmap
import kotlin.math.roundToInt

@Composable
fun PrismTankMakerScreen(
    viewModel: PrismTankMakerViewModel = viewModel()
) {
    LaunchedEffect(Unit) { viewModel.onMakerScreenEntered() }

    val coverUri by viewModel.coverUri.collectAsState()
    val secretUri by viewModel.secretUri.collectAsState()
    val previewTrigger by viewModel.previewTrigger.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val notice by viewModel.notice.collectAsState()

    val previewBitmap = remember(previewTrigger) { viewModel.previewOutputBmp?.asImageBitmap() }
    val previewKey = previewBitmap?.let { it.width to it.height }

    var levelLow by remember { mutableIntStateOf(PrismTankMakerViewModel.DEFAULT_LEVEL_LOW) }
    var levelHigh by remember { mutableIntStateOf(PrismTankMakerViewModel.DEFAULT_LEVEL_HIGH) }
    var saveFormat by remember { mutableStateOf(ImageFormat.WEBP) }
    var writePreset by remember { mutableStateOf(false) }
    var reverse by remember { mutableStateOf(false) }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri -> viewModel.setCoverUri(uri) }
    )
    val secretPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri -> viewModel.setSecretUri(uri) }
    )

    val bothReady = coverUri != null && secretUri != null

    LaunchedEffect(levelLow, levelHigh, reverse, bothReady) {
        if (bothReady) {
            viewModel.requestPreview(levelLow, levelHigh, PrismTankMakerViewModel.DEFAULT_CONTRAST, reverse)
        }
    }

    CyberScaffold(useSafeArea = true) {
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
                PrismImageSlot(
                    modifier = Modifier.weight(1f),
                    uri = coverUri,
                    placeholder = stringResource(R.string.cover_image),
                    onClick = { coverPicker.launch("image/*") }
                )
                PrismImageSlot(
                    modifier = Modifier.weight(1f),
                    uri = secretUri,
                    placeholder = stringResource(R.string.hidden_image),
                    onClick = { secretPicker.launch("image/*") }
                )
            }

            Spacer(Modifier.height(24.dp))

            CyberSurface(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                color = CyberTheme.colors.surface,
                borderWidth = 1.dp,
                borderColor = if (previewBitmap != null) CyberTheme.colors.primary else CyberTheme.colors.border
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                        .onSizeChanged {
                            viewModel.setPreviewBounds(it.width, it.height)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        ZoomableBitmap(
                            bitmap = previewBitmap,
                            modifier = Modifier.fillMaxSize(),
                            resetKey = Triple(previewKey, coverUri, secretUri),
                            capFitAtOne = true,
                            pixelated = true,
                        )
                    } else {
                        CyberText(
                            text = stringResource(R.string.generated_image),
                            color = CyberTheme.colors.textDim,
                            style = CyberTheme.typography.body
                        )
                    }
                    if (isSaving) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(CyberTheme.colors.background.copy(alpha = 0.7f))
                        )
                        CyberLoading(size = 48.dp, color = CyberTheme.colors.primary)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            CyberSurface(
                modifier = Modifier.fillMaxWidth(),
                color = CyberTheme.colors.surface,
                borderWidth = 1.dp,
                borderColor = CyberTheme.colors.border
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    CyberText(
                        text = stringResource(R.string.prism_tank_level_range, levelLow, levelHigh),
                        color = CyberTheme.colors.text,
                        style = CyberTheme.typography.body
                    )
                    Spacer(Modifier.height(8.dp))
                    CyberRangeSlider(
                        start = levelLow.toFloat(),
                        end = levelHigh.toFloat(),
                        onValueChange = { lower, upper ->
                            levelLow = lower.roundToInt()
                            levelHigh = upper.roundToInt()
                        },
                        range = PrismTankMakerViewModel.MIN_LEVEL.toFloat()..
                            PrismTankMakerViewModel.MAX_LEVEL.toFloat(),
                        minGap = 1f,
                        highlight = RangeHighlight.OUTSIDE
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToggleColumn(
                    label = stringResource(R.string.prism_tank_write_preset),
                    checked = writePreset,
                    onCheckedChange = { writePreset = it }
                )
                ToggleColumn(
                    label = if (saveFormat == ImageFormat.PNG) {
                        stringResource(R.string.format_png)
                    } else {
                        stringResource(R.string.format_webp)
                    },
                    checked = saveFormat == ImageFormat.PNG,
                    onCheckedChange = { saveFormat = if (it) ImageFormat.PNG else ImageFormat.WEBP }
                )
                ToggleColumn(
                    label = stringResource(R.string.prism_tank_reverse),
                    checked = reverse,
                    onCheckedChange = { reverse = it }
                )
            }

            Spacer(Modifier.height(24.dp))

            CyberButton(
                text = if (isSaving) stringResource(R.string.saving) else stringResource(R.string.save),
                onClick = {
                    viewModel.save(
                        levelLow = levelLow,
                        levelHigh = levelHigh,
                        contrast = PrismTankMakerViewModel.DEFAULT_CONTRAST,
                        reverse = reverse,
                        lowerThreshold = if (reverse) PrismTankMakerViewModel.MAX_LEVEL - levelLow else 0,
                        upperThreshold = if (reverse) PrismTankMakerViewModel.MAX_LEVEL else levelLow,
                        fillMode = PrismTankCoder.FillMode.NEIGHBOR_AVERAGE,
                        iterations = PrismTankMakerViewModel.DEFAULT_ITERATIONS,
                        format = saveFormat,
                        writePreset = writePreset,
                    )
                },
                enabled = bothReady && previewBitmap != null && !isSaving,
                modifier = Modifier.width(120.dp),
                isPrimary = false
            )

            notice?.let { message ->
                Spacer(Modifier.height(12.dp))
                CyberText(
                    text = message,
                    color = CyberTheme.colors.secondary,
                    style = CyberTheme.typography.body
                )
            }

            Spacer(Modifier.height(16.dp))

            CyberText(
                text = stringResource(R.string.prism_tank_maker_tips),
                color = CyberTheme.colors.text,
                style = CyberTheme.typography.body
            )
        }
    }
}

@Composable
private fun PrismImageSlot(
    modifier: Modifier = Modifier,
    uri: Uri?,
    placeholder: String,
    onClick: () -> Unit
) {
    CyberSurface(
        modifier = modifier.fillMaxHeight().clickable(onClick = onClick),
        color = CyberTheme.colors.surface,
        borderWidth = 1.dp,
        borderColor = if (uri != null) CyberTheme.colors.primary else CyberTheme.colors.border
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.Center) {
            if (uri == null) {
                CyberText(
                    text = placeholder,
                    color = CyberTheme.colors.textDim,
                    style = CyberTheme.typography.body
                )
            } else {
                FastUriImage(uri = uri, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun ToggleColumn(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CyberText(text = label, color = CyberTheme.colors.text, style = CyberTheme.typography.body)
        Spacer(Modifier.height(4.dp))
        CyberSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

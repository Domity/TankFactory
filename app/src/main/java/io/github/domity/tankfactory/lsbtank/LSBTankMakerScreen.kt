package io.github.domity.tankfactory.lsbtank

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.domity.cybertheme.molecules.CyberLoading
import io.github.domity.cybertheme.atoms.CyberSurface
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.CyberSlider
import io.github.domity.cybertheme.molecules.CyberSwitch
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.FastUriImage
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.ZoomableBitmap
import kotlin.math.roundToInt

@Composable
fun LSBTankMakerScreen(
    viewModel: LSBTankMakerViewModel = viewModel()
) {
    LaunchedEffect(Unit) {
        viewModel.onMakerScreenEntered()
    }

    val selectedImage1Uri by viewModel.selectedImage1Uri.collectAsState()
    val selectedImage2Uri by viewModel.selectedImage2Uri.collectAsState()
    val displayBitmap by viewModel.displayBitmap.collectAsState()
    val isTooLarge by viewModel.isResultTooLarge.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val isGenerating by viewModel.isGenerating.collectAsState()
    var compress by remember { mutableIntStateOf(4) }
    var saveFormat by remember { mutableStateOf(ImageFormat.WEBP) }
    val cachedDisplayBitmap = remember(displayBitmap) {
        displayBitmap?.asImageBitmap()
    }

    val imagePickerLauncher1 = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri -> viewModel.setImage1Uri(uri) }
    )
    val imagePickerLauncher2 = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri -> viewModel.setImage2Uri(uri) }
    )
    CyberScaffold(useSafeArea = true) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ImageSelectionSlot(
                    modifier = Modifier.weight(1f),
                    uri = selectedImage1Uri,
                    placeholderText = stringResource(id = R.string.cover_image),
                    onClick = { imagePickerLauncher1.launch("image/*") }
                )

                ImageSelectionSlot(
                    modifier = Modifier.weight(1f),
                    uri = selectedImage2Uri,
                    placeholderText = stringResource(id = R.string.hidden_image),
                    onClick = { imagePickerLauncher2.launch("image/*") }
                )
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
                        text = stringResource(id = R.string.lsb_tank_maker_compress_level, compress),
                        color = CyberTheme.colors.text,
                        style = CyberTheme.typography.body
                    )
                    Spacer(Modifier.height(12.dp))
                    CyberSlider(
                        value = compress.toFloat(),
                        onValueChange = { compress = it.roundToInt() },
                        range = 1f..7f,
                        steps = 6
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CyberSurface(
                    modifier = Modifier
                        .weight(1f)
                        .height(200.dp),
                    color = CyberTheme.colors.surface,
                    borderWidth = 1.dp,
                    borderColor = if (cachedDisplayBitmap != null) CyberTheme.colors.primary else CyberTheme.colors.border
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isTooLarge -> {
                                CyberText(
                                    text = stringResource(id = R.string.image_too_large),
                                    color = CyberTheme.colors.secondary,
                                    modifier = Modifier.padding(8.dp),
                                    style = CyberTheme.typography.body
                                )
                            }
                            cachedDisplayBitmap != null -> {
                                ZoomableBitmap(
                                    bitmap = cachedDisplayBitmap,
                                    modifier = Modifier.fillMaxSize(),
                                    resetKey = displayBitmap,
                                    capFitAtOne = false,
                                    pixelated = false,
                                )
                            }
                            else -> {
                                if (!isGenerating) {
                                    CyberText(
                                        text = stringResource(id = R.string.generated_image),
                                        color = CyberTheme.colors.textDim,
                                        style = CyberTheme.typography.body
                                    )
                                }
                            }
                        }
                        if (isGenerating) {
                            CyberSurface(
                                modifier = Modifier.fillMaxSize(),
                                color = CyberTheme.colors.background.copy(alpha = 0.7f),
                                borderWidth = 0.dp,
                                borderColor = Color.Transparent
                            ) {}
                            CyberLoading(
                                modifier = Modifier.align(Alignment.Center),
                                size = 48.dp,
                                color = CyberTheme.colors.primary
                            )
                        }
                    }
                }

                Spacer(Modifier.width(16.dp))

                Column(
                    modifier = Modifier.height(200.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CyberText(
                        text = if (saveFormat == ImageFormat.PNG) stringResource(id = R.string.format_png) else stringResource(id = R.string.format_webp),
                        color = CyberTheme.colors.text,
                        style = CyberTheme.typography.body
                    )

                    Spacer(Modifier.height(4.dp))

                    CyberSwitch(
                        checked = saveFormat == ImageFormat.PNG,
                        onCheckedChange = { saveFormat = if (it) ImageFormat.PNG else ImageFormat.WEBP }
                    )

                    Spacer(Modifier.height(16.dp))

                    CyberButton(
                        text = if (isSaving) stringResource(id = R.string.saving) else stringResource(id = R.string.save),
                        onClick = { viewModel.saveImageToDownload(saveFormat) },
                        enabled = (cachedDisplayBitmap != null || isTooLarge) && !isSaving,
                        isPrimary = false,
                        modifier = Modifier.width(100.dp)
                    )
                }
            }

            Spacer(Modifier.height(32.dp))

            CyberButton(
                text = if (isGenerating) stringResource(id = R.string.making) else stringResource(id = R.string.make),
                onClick = {
                    viewModel.onPressMakerButton()
                    viewModel.generateLSBTank(compress)
                },
                enabled = selectedImage1Uri != null && selectedImage2Uri != null && !isGenerating,
                modifier = Modifier.fillMaxWidth(0.5f),
                isPrimary = true
            )

            Spacer(Modifier.height(16.dp))

            CyberText(
                text = stringResource(id = R.string.lsb_tank_maker_tips),
                color = CyberTheme.colors.text,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
    }
}

@Composable
private fun ImageSelectionSlot(
    modifier: Modifier = Modifier,
    uri: Uri?,
    placeholderText: String,
    onClick: () -> Unit
) {
    CyberSurface(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick),
        color = CyberTheme.colors.surface,
        borderWidth = 1.dp,
        borderColor = if (uri != null) CyberTheme.colors.primary else CyberTheme.colors.border
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (uri == null) {
                CyberText(
                    text = placeholderText,
                    color = CyberTheme.colors.textDim,
                    style = CyberTheme.typography.body
                )
            } else {
                FastUriImage(
                    uri = uri,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

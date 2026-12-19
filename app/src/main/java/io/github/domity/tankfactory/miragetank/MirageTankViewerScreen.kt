package io.github.domity.tankfactory.miragetank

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.FastUriZoomableImage
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.theme.MirageTankImageTheme
import io.github.domity.cybertheme.atoms.CyberSurface
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.CyberSwitch
import io.github.domity.cybertheme.templates.CyberScaffold

@Composable
fun MirageTankViewerScreen(
    viewModel: MirageTankViewerViewModel = viewModel()
) {
    var isDarkMode by remember { mutableStateOf(false) }
    var saveFormat by remember { mutableStateOf(ImageFormat.WEBP) }

    val isSaving by viewModel.isSaving.collectAsState()
    val selectedImageUri by viewModel.selectedImageUri.collectAsState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri -> viewModel.setImageUri(uri) }
    )

    CyberScaffold(useSafeArea = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MirageTankImageTheme(isDarkMode = isDarkMode) {
                CyberSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.5f)
                        .padding(24.dp)
                        .clickable { photoPickerLauncher.launch("image/*") },
                    color = CyberTheme.colors.background,
                    borderWidth = 1.dp,
                    borderColor = CyberTheme.colors.border
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        val uri = selectedImageUri
                        if (uri == null) {
                            CyberText(
                                text = stringResource(id = R.string.select_image).uppercase(),
                                color = CyberTheme.colors.text,
                                style = CyberTheme.typography.body
                            )
                        } else {
                            FastUriImage(
                                uri = selectedImageUri!!,
                                contentDescription = "Selected Image",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            FastUriZoomableImage(
                                uri = uri,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Column(
                modifier = Modifier.width(220.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CyberSwitch(
                            checked = isDarkMode,
                            onCheckedChange = { isDarkMode = it },
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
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
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                CyberButton(
                    text = if (isSaving) stringResource(id = R.string.saving) else stringResource(id = R.string.save),
                    onClick = { viewModel.saveImage(isDarkMode, saveFormat) },
                    enabled = selectedImageUri != null && !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    isPrimary = false
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            CyberText(
                text = stringResource(id = R.string.mirage_tank_viewer_tips),
                modifier = Modifier.padding(bottom = 16.dp),
                color = CyberTheme.colors.text,
                style = CyberTheme.typography.body
            )
        }
    }
}

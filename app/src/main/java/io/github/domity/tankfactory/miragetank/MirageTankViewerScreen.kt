package io.github.domity.tankfactory.miragetank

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
import io.github.domity.cybertheme.molecules.CyberSwitch
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.LabeledFormatSwitch
import io.github.domity.tankfactory.ui.components.SaveButton
import io.github.domity.tankfactory.ui.components.ZoomableBitmap
import io.github.domity.tankfactory.ui.components.rememberPicker
import io.github.domity.tankfactory.ui.components.rememberUriImage
import io.github.domity.tankfactory.ui.theme.MirageTankImageTheme

@Composable
fun MirageTankViewerScreen(viewModel: MirageTankViewerViewModel = viewModel()) {
    var whiteBackdrop by remember { mutableStateOf(false) }
    var saveFormat by remember { mutableStateOf(ImageFormat.WEBP) }
    val uri = viewModel.imageUri
    val pick = rememberPicker(onPicked = viewModel::setImage)

    CyberScaffold {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MirageTankImageTheme(white = whiteBackdrop) {
                CyberSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.5f)
                        .padding(24.dp)
                        .clickable(onClick = pick),
                    color = CyberTheme.colors.background,
                    borderColor = CyberTheme.colors.border
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (uri == null) {
                            CyberText(stringResource(R.string.select_image))
                        } else {
                            rememberUriImage(uri)?.let { ZoomableBitmap(it, Modifier.fillMaxSize(), uri) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Column(
                modifier = Modifier.width(220.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CyberSwitch(whiteBackdrop) { whiteBackdrop = it }
                    LabeledFormatSwitch(saveFormat) { saveFormat = it }
                }
                Spacer(Modifier.height(24.dp))
                SaveButton(
                    saving = viewModel.isSaving,
                    enabled = uri != null,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { viewModel.save(whiteBackdrop, saveFormat) }
            }

            Spacer(Modifier.height(16.dp))

            CyberText(
                text = stringResource(R.string.mirage_tank_viewer_tips),
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
    }
}

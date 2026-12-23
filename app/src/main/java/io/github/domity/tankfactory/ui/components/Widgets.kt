package io.github.domity.tankfactory.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.domity.cybertheme.atoms.CyberSurface
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.CyberLoading
import io.github.domity.cybertheme.molecules.CyberSlider
import io.github.domity.cybertheme.molecules.CyberSwitch
import io.github.domity.tankfactory.R

@Composable
fun rememberPicker(mimeType: String = "image/*", onPicked: (Uri?) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent(), onPicked)
    return remember(launcher) { { launcher.launch(mimeType) } }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    borderColor: Color = CyberTheme.colors.border,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    CyberSurface(modifier = modifier.fillMaxWidth(), borderColor = borderColor) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = horizontalAlignment,
            content = content
        )
    }
}

@Composable
fun Slot(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    padding: Dp = 4.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    CyberSurface(
        modifier = modifier.clickable(onClick = onClick),
        borderColor = if (selected) CyberTheme.colors.primary else CyberTheme.colors.border
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
fun Placeholder(text: String) {
    CyberText(text = text, color = CyberTheme.colors.textDim)
}

@Composable
fun ImageSlot(uri: Uri?, placeholder: String, onPicked: (Uri?) -> Unit, modifier: Modifier = Modifier) {
    Slot(uri != null, rememberPicker(onPicked = onPicked), modifier.fillMaxHeight()) {
        if (uri == null) {
            Placeholder(placeholder)
        } else {
            rememberUriImage(uri)?.let { Image(it, null, Modifier.fillMaxSize()) }
        }
    }
}

@Composable
fun BoxScope.LoadingOverlay(size: Dp = 48.dp) {
    Box(Modifier.matchParentSize().background(CyberTheme.colors.background.copy(alpha = 0.7f)))
    CyberLoading(size)
}

@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    CyberText(label)
    Spacer(Modifier.height(8.dp))
    CyberSlider(value, onValueChange, range, steps)
}

@Composable
fun LabeledSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CyberText(label)
        Spacer(Modifier.height(4.dp))
        CyberSwitch(checked, onCheckedChange)
    }
}

@Composable
fun FormatSwitch(format: ImageFormat, onChange: (ImageFormat) -> Unit) {
    CyberSwitch(format == ImageFormat.PNG) { onChange(if (it) ImageFormat.PNG else ImageFormat.WEBP) }
}

@Composable
fun LabeledFormatSwitch(format: ImageFormat, onChange: (ImageFormat) -> Unit) {
    LabeledSwitch(format.name, format == ImageFormat.PNG) {
        onChange(if (it) ImageFormat.PNG else ImageFormat.WEBP)
    }
}

@Composable
fun SaveButton(
    saving: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    CyberButton(
        text = stringResource(if (saving) R.string.saving else R.string.save),
        onClick = onClick,
        modifier = modifier,
        isPrimary = primary,
        enabled = enabled && !saving
    )
}

@Composable
fun ViewportSlot(
    session: ViewportRenderSession,
    loading: Boolean,
    modifier: Modifier,
    loadingSize: Dp = 48.dp,
) {
    val size = session.sourceSize
    CyberSurface(
        modifier = modifier,
        borderColor = if (size != null) CyberTheme.colors.primary else CyberTheme.colors.border
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.Center) {
            if (size != null) {
                ViewportImage(session, size, Modifier.fillMaxSize())
            } else if (!loading) {
                Placeholder(stringResource(R.string.generated_image))
            }
            if (loading || (size != null && session.frame == null)) LoadingOverlay(loadingSize)
        }
    }
}

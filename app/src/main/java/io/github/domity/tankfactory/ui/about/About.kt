package io.github.domity.tankfactory.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.foundation.CyberTypography
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.CyberDialog
import io.github.domity.tankfactory.BuildConfig
import io.github.domity.tankfactory.R

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current

    CyberDialog(
        onDismissRequest = onDismiss,
        title = {
            CyberText(
                text = "Tank Factory",
                style = CyberTypography.headline,
                color = CyberTheme.colors.primary
            )
        },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CyberText(stringResource(R.string.about_dialog_description))
                CyberText(stringResource(R.string.about_dialog_developer))
                CyberText(stringResource(R.string.about_dialog_version, BuildConfig.VERSION_NAME))
            }
        },
        buttons = {
            CyberButton(
                text = stringResource(R.string.about_dialog_project_home),
                onClick = { uriHandler.openUri("https://github.com/Domity/TankFactory") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(16.dp))
            CyberButton(
                text = stringResource(R.string.about_dialog_confirm),
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            )
        }
    )
}

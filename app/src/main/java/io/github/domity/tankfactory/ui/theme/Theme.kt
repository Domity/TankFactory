package io.github.domity.tankfactory.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import io.github.domity.cybertheme.foundation.CyberColors
import io.github.domity.cybertheme.foundation.LocalCyberColors

private val BlackBackdrop = CyberColors(
    background = Color.Black,
    surface = Color.Black,
    text = Color.White,
    primary = Color.White,
    secondary = Color.Gray,
    textDim = Color(0xFF666666),
    border = Color.DarkGray
)

private val WhiteBackdrop = CyberColors(
    background = Color.White,
    surface = Color.White,
    text = Color.Black,
    primary = Color.Black,
    secondary = Color.Gray,
    textDim = Color.DarkGray,
    border = Color.LightGray
)

@Composable
fun MirageTankImageTheme(white: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalCyberColors provides if (white) WhiteBackdrop else BlackBackdrop,
        content = content
    )
}
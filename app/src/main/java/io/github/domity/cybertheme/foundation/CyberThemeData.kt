package io.github.domity.cybertheme.foundation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
class CyberColors(
    val background: Color = Color(0xFF050505),
    val surface: Color = Color(0xFF121212),
    val primary: Color = Color(0xFFA5A6FD),
    val secondary: Color = Color(0xFFFF0000),
    val text: Color = Color(0xFFE0E0E0),
    val textDim: Color = Color(0xFF606060),
    val border: Color = Color(0xFF333333)
)

object CyberTypography {
    val headline = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Black,
        fontSize = 28.sp,
        letterSpacing = 2.sp
    )
    val body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp
    )
    val button = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        letterSpacing = 1.sp
    )
}

val LocalCyberColors = staticCompositionLocalOf { CyberColors() }

object CyberTheme {
    val colors: CyberColors
        @Composable get() = LocalCyberColors.current
}

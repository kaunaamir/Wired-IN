package com.wiredin.theftprotection.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

private val WiredInColorScheme = darkColorScheme(
    background = WiredBlack,
    surface = WiredBlack,
    primary = WiredBlue,
    onPrimary = WiredWhite,
    onBackground = WiredWhite,
    onSurface = WiredWhite
)

// Monospace stands in for a pixel-style display font (no network asset fetching allowed);
// letterSpacing is widened on titles to emulate the blocky pixel-title look from the reference.
val PixelTitleStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Bold,
    letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified
)

@Composable
fun WiredInTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WiredInColorScheme,
        typography = MaterialTheme.typography,
        content = content
    )
}

package com.wiredin.theftprotection.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.wiredin.theftprotection.ui.theme.WiredMutedText
import com.wiredin.theftprotection.ui.theme.WiredWhite

@Composable
fun PixelTitle(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = "WIRED IN",
            color = WiredWhite,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Black,
            fontSize = 34.sp,
            letterSpacing = 4.sp
        )
        Text(
            text = "Theft Protection",
            color = WiredMutedText,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            letterSpacing = 1.sp
        )
    }
}

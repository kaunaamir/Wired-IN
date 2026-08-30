package com.wiredin.theftprotection.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * A subtle, dark, dotted world-map-style texture rendered procedurally with a deterministic
 * pseudo-landmass mask, so no network asset is ever fetched (the app must work fully offline).
 * The dots are intentionally low-opacity so the texture stays in the background, exactly
 * as in the reference screenshots.
 */
@Composable
fun MapBackground(modifier: Modifier = Modifier, dotColor: Color = Color(0x14FFFFFF)) {
    val density = LocalDensity.current
    val spacingPx = with(density) { 10.dp.toPx() }
    val dotRadiusPx = with(density) { 1.1.dp.toPx() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val cols = (size.width / spacingPx).toInt() + 2
        val rows = (size.height / spacingPx).toInt() + 2

        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val x = col * spacingPx
                val y = row * spacingPx
                if (isLandmassDot(x / size.width, y / size.height)) {
                    drawCircle(
                        color = dotColor,
                        radius = dotRadiusPx,
                        center = Offset(x, y)
                    )
                }
            }
        }
    }
}

/**
 * Cheap deterministic "landmass" mask made from overlapping sine bands, purely to give the
 * dot field an organic, continent-like distribution rather than a uniform grid - matching the
 * loose world-map impression in the reference art without embedding real geographic data.
 */
private fun isLandmassDot(nx: Float, ny: Float): Boolean {
    val band1 = kotlin.math.sin(nx * 12f + ny * 3f) * 0.5f + 0.5f
    val band2 = kotlin.math.sin(nx * 7f - ny * 9f + 1.3f) * 0.5f + 0.5f
    val band3 = kotlin.math.sin(ny * 15f + nx * 4f) * 0.5f + 0.5f
    val density = (band1 * 0.4f + band2 * 0.35f + band3 * 0.25f)
    return density > 0.52f
}

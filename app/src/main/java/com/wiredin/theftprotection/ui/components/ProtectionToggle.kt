package com.wiredin.theftprotection.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wiredin.theftprotection.ui.theme.WiredWhite

/**
 * Custom-drawn pixel-styled battery/switch control - deliberately NOT androidx Switch.
 * Shape: a thick white pixel-stepped outer outline (like a stylized battery), with a
 * filled white block on the trailing edge (the "battery nub"), matching the reference art.
 * When enabled=true, shows "ENABLED" left-aligned inside the outline with the white block
 * on the right. Tapping toggles protection - this is a real interactive control wired to
 * the protection engine, not a static image.
 */
@Composable
fun ProtectionToggle(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(220.dp)
            .height(90.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onToggle(!enabled) },
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Canvas(modifier = Modifier.width(220.dp).height(90.dp)) {
            val strokeWidth = 6.dp.toPx()
            val step = 10.dp.toPx() // pixel "notch" size for stepped corners
            val w = size.width
            val h = size.height

            // Outer pixel-stepped rectangle outline (battery body), built from straight
            // segments only (no rounded corners) to match the blocky pixel-art look.
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(step, 0f)
                lineTo(w - step, 0f)
                lineTo(w - step, step)
                lineTo(w, step)
                lineTo(w, h - step)
                lineTo(w - step, h - step)
                lineTo(w - step, h)
                lineTo(step, h)
                lineTo(step, h - step)
                lineTo(0f, h - step)
                lineTo(0f, step)
                lineTo(step, step)
                close()
            }
            drawPath(path, color = WiredWhite, style = Stroke(width = strokeWidth))

            // Filled trailing "nub" block representing the battery terminal / enabled marker.
            val nubWidth = w * 0.24f
            drawRect(
                color = WiredWhite,
                topLeft = Offset(w - nubWidth - strokeWidth, strokeWidth * 1.6f),
                size = Size(nubWidth, h - strokeWidth * 3.2f)
            )
        }

        androidx.compose.material3.Text(
            text = if (enabled) "ENABLED" else "DISABLED",
            color = WiredWhite,
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center
            ),
            modifier = Modifier.padding(start = 4.dp, end = 44.dp)
        )
    }
}

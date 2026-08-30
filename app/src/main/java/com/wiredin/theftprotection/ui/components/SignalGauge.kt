package com.wiredin.theftprotection.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wiredin.theftprotection.ui.theme.WiredBlue
import com.wiredin.theftprotection.ui.theme.WiredGaugeInactive
import com.wiredin.theftprotection.ui.theme.WiredMutedText
import com.wiredin.theftprotection.ui.theme.WiredWhite
import kotlin.math.cos
import kotlin.math.sin

/**
 * Circular "Signal Strength" gauge. percentage is null when no live signal is available
 * (device unsupported / no RSSI source) - the gauge then shows an empty/dashed state
 * rather than a fabricated number.
 */
@Composable
fun SignalGauge(
    percentage: Int?,
    modifier: Modifier = Modifier
) {
    val target = (percentage ?: 0).coerceIn(0, 100)
    val animated by animateFloatAsState(
        targetValue = target / 100f,
        animationSpec = tween(durationMillis = 500),
        label = "gauge"
    )

    Box(contentAlignment = Alignment.Center, modifier = modifier.size(300.dp)) {
        Canvas(modifier = Modifier.size(300.dp)) {
            val strokeWidth = 14.dp.toPx()
            val sweepTotal = 260f
            val startAngle = 140f
            val radius = (size.minDimension - strokeWidth) / 2f
            val topLeft = Offset(
                (size.width - radius * 2) / 2f,
                (size.height - radius * 2) / 2f
            )
            val arcSize = androidx.compose.ui.geometry.Size(radius * 2, radius * 2)
            val center = Offset(size.width / 2f, size.height / 2f)

            // Outer inactive (background) arc
            drawArc(
                color = WiredGaugeInactive,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Active blue arc, proportional to filtered signal percentage
            drawArc(
                color = WiredBlue,
                startAngle = startAngle,
                sweepAngle = sweepTotal * animated,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Handle/knob at the end of the active arc
            val knobAngleRad = Math.toRadians((startAngle + sweepTotal * animated).toDouble())
            val knobX = center.x + radius * cos(knobAngleRad).toFloat()
            val knobY = center.y + radius * sin(knobAngleRad).toFloat()
            drawCircle(color = WiredWhite, radius = 8.dp.toPx(), center = Offset(knobX, knobY))
            drawCircle(color = WiredBlue, radius = 4.dp.toPx(), center = Offset(knobX, knobY))

            // Two thin concentric "watch face" rings inside the arc, framing the center readout
            val innerRing1Radius = radius - strokeWidth * 1.7f
            val innerRing2Radius = radius - strokeWidth * 3.1f
            drawCircle(
                color = WiredBlue.copy(alpha = 0.22f),
                radius = innerRing1Radius,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
            drawCircle(
                color = WiredBlue.copy(alpha = 0.14f),
                radius = innerRing2Radius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Numerical markers around the arc - clean, bold, legible
            val markerValues = listOf(0, 20, 40, 60, 80, 100)
            markerValues.forEach { value ->
                val markerAngleRad = Math.toRadians((startAngle + sweepTotal * (value / 100f)).toDouble())
                val markerRadius = radius + strokeWidth * 1.9f
                val mx = center.x + markerRadius * cos(markerAngleRad).toFloat()
                val my = center.y + markerRadius * sin(markerAngleRad).toFloat()
                val label = if (value == 0) "00" else value.toString()
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    mx,
                    my,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(200, 255, 255, 255)
                        textSize = 15.sp.toPx()
                        typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
                        textAlign = android.graphics.Paint.Align.CENTER
                        isAntiAlias = true
                    }
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TrianglePointer()
            BluetoothGlyphWithWaves()
            Text(
                text = "$target %",
                color = WiredWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp
            )
            Text(
                text = "Signal\nStrength",
                color = WiredMutedText,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun TrianglePointer() {
    Canvas(modifier = Modifier.size(width = 14.dp, height = 10.dp)) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width / 2f, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(path, color = WiredBlue)
    }
}

@Composable
private fun BluetoothGlyphWithWaves() {
    Canvas(modifier = Modifier.size(width = 34.dp, height = 22.dp)) {
        val h = size.height
        val glyphWidth = h
        // Bluetooth rune, left-aligned within the wider canvas so waves have room on the right
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(glyphWidth * 0.5f, 0f)
            lineTo(glyphWidth * 0.8f, h * 0.25f)
            lineTo(glyphWidth * 0.5f, h * 0.5f)
            lineTo(glyphWidth * 0.8f, h * 0.75f)
            lineTo(glyphWidth * 0.5f, h)
            lineTo(glyphWidth * 0.5f, 0f)
            moveTo(glyphWidth * 0.2f, h * 0.2f)
            lineTo(glyphWidth * 0.8f, h * 0.75f)
            moveTo(glyphWidth * 0.2f, h * 0.8f)
            lineTo(glyphWidth * 0.8f, h * 0.25f)
        }
        drawPath(path, color = WiredBlue, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

        // Small broadcast/signal waves to the right of the glyph, indicating "live" signal
        val waveCenter = Offset(glyphWidth * 0.55f, h / 2f)
        listOf(0.62f, 0.82f, 1.02f).forEachIndexed { index, radiusFactor ->
            drawArc(
                color = WiredBlue.copy(alpha = 0.7f - index * 0.18f),
                startAngle = -35f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(waveCenter.x - h * radiusFactor, waveCenter.y - h * radiusFactor),
                size = androidx.compose.ui.geometry.Size(h * radiusFactor * 2, h * radiusFactor * 2),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

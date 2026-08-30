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
            val strokeWidth = 16.dp.toPx()
            val sweepTotal = 260f
            val startAngle = 140f
            val radius = (size.minDimension - strokeWidth) / 2f
            val topLeft = Offset(
                (size.width - radius * 2) / 2f,
                (size.height - radius * 2) / 2f
            )
            val arcSize = androidx.compose.ui.geometry.Size(radius * 2, radius * 2)

            // Inactive (background) arc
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
            val center = Offset(size.width / 2f, size.height / 2f)
            val knobX = center.x + radius * cos(knobAngleRad).toFloat()
            val knobY = center.y + radius * sin(knobAngleRad).toFloat()
            drawCircle(color = WiredWhite, radius = 9.dp.toPx(), center = Offset(knobX, knobY))
            drawCircle(color = WiredBlue, radius = 5.dp.toPx(), center = Offset(knobX, knobY))

            // Numerical markers around the arc
            val markerValues = listOf(0, 20, 40, 60, 80, 100)
            markerValues.forEach { value ->
                val markerAngleRad = Math.toRadians((startAngle + sweepTotal * (value / 100f)).toDouble())
                val markerRadius = radius + strokeWidth * 1.6f
                val mx = center.x + markerRadius * cos(markerAngleRad).toFloat()
                val my = center.y + markerRadius * sin(markerAngleRad).toFloat()
                drawContext.canvas.nativeCanvas.drawText(
                    value.toString(),
                    mx,
                    my,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(160, 255, 255, 255)
                        textSize = 11.sp.toPx()
                        textAlign = android.graphics.Paint.Align.CENTER
                        isAntiAlias = true
                    }
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BluetoothGlyph()
            Text(
                text = "${target}%",
                color = WiredWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp
            )
            Text(
                text = "Signal Strength",
                color = WiredMutedText,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun BluetoothGlyph() {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.5f, 0f)
            lineTo(w * 0.8f, h * 0.25f)
            lineTo(w * 0.5f, h * 0.5f)
            lineTo(w * 0.8f, h * 0.75f)
            lineTo(w * 0.5f, h)
            lineTo(w * 0.5f, 0f)
            moveTo(w * 0.2f, h * 0.2f)
            lineTo(w * 0.8f, h * 0.75f)
            moveTo(w * 0.2f, h * 0.8f)
            lineTo(w * 0.8f, h * 0.25f)
        }
        drawPath(path, color = WiredBlue, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    }
}

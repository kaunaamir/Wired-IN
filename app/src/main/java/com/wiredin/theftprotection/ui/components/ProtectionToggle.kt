package com.wiredin.theftprotection.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Pill-style sliding switch, translated from a supplied CSS reference design: a dark gradient
 * track with a lighter gradient knob that slides between left (off) and right (on), flanked by
 * small red/green status LEDs that swap color with the toggle state - red (off) on the left,
 * green (on) on the right, both dimmed to grey on the inactive side. Real, interactive control
 * wired to the protection engine, same as before - only the visual design changed.
 */
@Composable
fun ProtectionToggle(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackWidth = 120.dp
    val trackHeight = 48.dp
    val knobWidth = 53.dp
    val knobHeight = 38.dp
    val knobInset = 3.dp

    val knobOffset by animateDpAsState(
        targetValue = if (enabled) (trackWidth - knobWidth - knobInset) else knobInset,
        animationSpec = tween(220),
        label = "knobOffset"
    )

    val leftDotColor by animateColorAsState(
        targetValue = if (enabled) Color(0xFF6E6E6E) else Color(0xFFFF3A3A),
        label = "leftDot"
    )
    val rightDotColor by animateColorAsState(
        targetValue = if (enabled) Color(0xFF7CFC7C) else Color(0xFF4A4A4A),
        label = "rightDot"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        StatusLed(color = leftDotColor, modifier = Modifier.padding(end = 8.dp))

        Box(
            modifier = Modifier
                .width(trackWidth)
                .height(trackHeight)
                .clip(RoundedCornerShape(30.dp))
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF262626), Color(0xFF141414)))
                )
                .border(1.dp, Color(0xFF3A3A3A).copy(alpha = 0.4f), RoundedCornerShape(30.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggle(!enabled) }
        ) {
            Box(
                modifier = Modifier
                    .padding(start = knobOffset, top = knobInset)
                    .width(knobWidth)
                    .height(knobHeight)
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF585858), Color(0xFF2B2B2B)))
                    )
                    .border(1.dp, Color(0xFF1A1A1A), RoundedCornerShape(30.dp))
            )
        }

        StatusLed(color = rightDotColor, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun StatusLed(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(color, color.copy(alpha = 0.55f))
                )
            )
    )
}

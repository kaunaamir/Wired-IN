package com.wiredin.theftprotection.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wiredin.theftprotection.ui.theme.WiredWhite

@Composable
fun FindEarbudButton(
    isSearching: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(29.dp))
            .background(WiredWhite.copy(alpha = 0.14f))
            .clickable { onClick() }
            .padding(horizontal = 20.dp)
    ) {
        FindIcon()
        Text(
            text = if (isSearching) "Searching…" else "Find My Earbud",
            color = WiredWhite,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}

@Composable
private fun FindIcon() {
    androidx.compose.foundation.Canvas(modifier = Modifier.size(22.dp)) {
        val handleStart = Offset(size.width * 0.62f, size.height * 0.62f)
        val handleEnd = Offset(size.width * 0.95f, size.height * 0.95f)
        drawCircle(
            color = androidx.compose.ui.graphics.Color(0xFF3B9DFF),
            radius = size.minDimension * 0.28f,
            center = Offset(size.width * 0.4f, size.height * 0.4f),
            style = Stroke(width = 2.5.dp.toPx())
        )
        drawLine(
            color = WiredWhite,
            start = handleStart,
            end = handleEnd,
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        // small red location pin accent, echoing the reference icon
        drawCircle(
            color = androidx.compose.ui.graphics.Color(0xFFFF4D4D),
            radius = size.minDimension * 0.08f,
            center = Offset(size.width * 0.4f, size.height * 0.4f)
        )
    }
}

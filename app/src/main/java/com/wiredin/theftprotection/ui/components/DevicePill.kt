package com.wiredin.theftprotection.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wiredin.theftprotection.ui.theme.WiredGreen
import com.wiredin.theftprotection.ui.theme.WiredPillBg
import com.wiredin.theftprotection.ui.theme.WiredWhite

@Composable
fun DevicePill(
    deviceName: String,
    connectionStatus: String,
    isConnected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(WiredPillBg)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(WiredWhite.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            EarbudIcon()
        }

        Column(
            modifier = Modifier
                .padding(start = 10.dp)
                .weight(1f)
        ) {
            Text(
                text = deviceName,
                color = WiredWhite,
                fontSize = 14.sp,
                lineHeight = 16.sp
            )
        }

        Text(
            text = connectionStatus,
            color = if (isConnected) WiredWhite else WiredWhite.copy(alpha = 0.5f),
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp
        )
    }
}

@Composable
private fun EarbudIcon() {
    androidx.compose.foundation.Canvas(modifier = Modifier.size(26.dp)) {
        val r = size.minDimension / 5f
        drawCircle(color = WiredWhite, radius = r, center = androidx.compose.ui.geometry.Offset(size.width * 0.32f, size.height * 0.4f))
        drawCircle(color = WiredWhite, radius = r, center = androidx.compose.ui.geometry.Offset(size.width * 0.68f, size.height * 0.4f))
        drawRect(
            color = WiredWhite,
            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.27f, size.height * 0.55f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.1f, size.height * 0.35f)
        )
        drawRect(
            color = WiredWhite,
            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.63f, size.height * 0.55f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.1f, size.height * 0.35f)
        )
    }
}

package com.wiredin.theftprotection.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Divider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wiredin.theftprotection.protection.BondedStatus
import com.wiredin.theftprotection.ui.theme.WiredBlue
import com.wiredin.theftprotection.ui.theme.WiredCardBg
import com.wiredin.theftprotection.ui.theme.WiredDivider
import com.wiredin.theftprotection.ui.theme.WiredGreen
import com.wiredin.theftprotection.ui.theme.WiredAmber
import com.wiredin.theftprotection.ui.theme.WiredWhite

data class InfoRowData(val label: String, val value: String, val valueColor: Color)

private const val UNAVAILABLE = "Unavailable"

@Composable
fun InfoCard(
    name: String?,
    rssi: Int?,
    signalQualityLabel: String,
    alias: String?,
    macAddress: String?,
    approximateDistanceMeters: Double?,
    bondedStatus: BondedStatus,
    modifier: Modifier = Modifier
) {
    val statusColor = when (bondedStatus) {
        BondedStatus.SAFE -> WiredGreen
        BondedStatus.SUSPICIOUS -> WiredAmber
        BondedStatus.UNKNOWN -> WiredWhite.copy(alpha = 0.6f)
    }
    val statusLabel = when (bondedStatus) {
        BondedStatus.SAFE -> "Safe"
        BondedStatus.SUSPICIOUS -> "Suspicious"
        BondedStatus.UNKNOWN -> "Unknown"
    }

    val rows = listOf(
        InfoRowData("Name", name ?: UNAVAILABLE, WiredBlue),
        InfoRowData("RSSI", rssi?.let { "$it" } ?: UNAVAILABLE, WiredBlue),
        InfoRowData("Signal strength", signalQualityLabel, WiredBlue),
        InfoRowData("Alias", alias ?: name ?: UNAVAILABLE, WiredBlue),
        InfoRowData("Mac Address", macAddress ?: UNAVAILABLE, WiredBlue),
        InfoRowData(
            "Approximate Distance (m)",
            approximateDistanceMeters?.let { String.format("%.1f m", it) } ?: UNAVAILABLE,
            WiredBlue
        ),
        InfoRowData("Bonded To Current Status", statusLabel, statusColor)
    )

    androidx.compose.foundation.layout.Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(WiredCardBg)
    ) {
        rows.forEachIndexed { index, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = row.label, color = WiredWhite.copy(alpha = 0.85f), fontSize = 14.sp)
                Text(
                    text = row.value,
                    color = row.valueColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (index != rows.lastIndex) {
                Divider(color = WiredDivider, thickness = 1.dp)
            }
        }
    }
}

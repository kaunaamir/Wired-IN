package com.wiredin.theftprotection.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Divider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wiredin.theftprotection.ui.MainViewModel
import com.wiredin.theftprotection.ui.CandidateDevice
import com.wiredin.theftprotection.ui.theme.WiredBlack
import com.wiredin.theftprotection.ui.theme.WiredDivider
import com.wiredin.theftprotection.ui.theme.WiredWhite

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DeviceSelectorSheet(
    devices: List<CandidateDevice>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = WiredBlack,
        sheetState = rememberModalBottomSheetState()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                text = "Select TWS",
                color = WiredWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            if (devices.isEmpty()) {
                Text(
                    text = "No paired audio devices found.",
                    color = WiredWhite.copy(alpha = 0.6f),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
            LazyColumn {
                items(devices) { device ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(device.address) }
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                    ) {
                        Text(text = device.displayName, color = WiredWhite, fontSize = 15.sp)
                        Text(text = device.address, color = WiredWhite.copy(alpha = 0.45f), fontSize = 11.sp)
                    }
                    Divider(color = WiredDivider, thickness = 1.dp)
                }
            }
        }
    }
}

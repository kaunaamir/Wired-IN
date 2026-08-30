package com.wiredin.theftprotection.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wiredin.theftprotection.findmyearbud.FindEarbudState
import com.wiredin.theftprotection.protection.ProtectionState
import com.wiredin.theftprotection.signal.SignalMapper
import com.wiredin.theftprotection.ui.components.DevicePill
import com.wiredin.theftprotection.ui.components.DeviceSelectorSheet
import com.wiredin.theftprotection.ui.components.FindEarbudButton
import com.wiredin.theftprotection.ui.components.InfoCard
import com.wiredin.theftprotection.ui.components.MapBackground
import com.wiredin.theftprotection.ui.components.PixelTitle
import com.wiredin.theftprotection.ui.components.ProtectionToggle
import com.wiredin.theftprotection.ui.components.SignalGauge
import com.wiredin.theftprotection.ui.theme.WiredAmber
import com.wiredin.theftprotection.ui.theme.WiredBlack
import com.wiredin.theftprotection.ui.theme.WiredRed
import com.wiredin.theftprotection.ui.theme.WiredWhite

@Composable
fun MainScreen(viewModel: MainViewModel) {
    val state by viewModel.monitoringState.collectAsState()
    val candidateDevices by viewModel.candidateDevices.collectAsState()
    val showSelector by viewModel.showDeviceSelector.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WiredBlack)
    ) {
        MapBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PixelTitle(modifier = Modifier.fillMaxWidth().padding(start = 2.dp))

            Box(modifier = Modifier.fillMaxWidth().padding(top = 28.dp), contentAlignment = Alignment.Center) {
                ProtectionToggle(
                    enabled = state.protectionEnabled,
                    onToggle = { viewModel.setProtectionEnabled(it) }
                )
            }

            DevicePill(
                deviceName = state.device?.alias ?: state.device?.name ?: "No device selected",
                connectionStatus = when {
                    !state.permissionsGranted -> "Grant permission"
                    state.device == null -> "Select"
                    state.isConnected -> "Connected"
                    else -> "Disconnected"
                },
                isConnected = state.isConnected,
                onClick = {
                    if (!state.permissionsGranted) {
                        viewModel.requestPermissions()
                    } else {
                        viewModel.openDeviceSelector()
                    }
                },
                modifier = Modifier.padding(top = 22.dp)
            )

            Box(modifier = Modifier.padding(top = 18.dp)) {
                SignalGauge(percentage = state.signalPercentage)
            }

            ProtectionStatusLine(state.protectionState, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))

            InfoCard(
                name = state.device?.name,
                rssi = state.filteredRssi?.toInt(),
                signalQualityLabel = SignalMapper.qualityLabel(state.signalQuality),
                alias = state.device?.alias,
                macAddress = state.device?.address,
                approximateDistanceMeters = state.approximateDistanceMeters,
                bondedStatus = state.bondedStatus,
                modifier = Modifier.padding(bottom = 22.dp)
            )

            FindEarbudButton(
                isSearching = state.findEarbudState != FindEarbudState.IDLE,
                onClick = {
                    if (state.findEarbudState == FindEarbudState.IDLE) {
                        viewModel.startFindMyEarbud()
                    } else {
                        viewModel.stopFindMyEarbud()
                    }
                }
            )

            if (state.protectionState == ProtectionState.ALARM) {
                AlarmBanner(onDismiss = { viewModel.dismissAlarm() }, modifier = Modifier.padding(top = 18.dp))
            }
        }
    }

    if (showSelector) {
        DeviceSelectorSheet(
            devices = candidateDevices,
            onSelect = { viewModel.selectDevice(it) },
            onDismiss = { viewModel.closeDeviceSelector() }
        )
    }
}

@Composable
private fun ProtectionStatusLine(state: ProtectionState, modifier: Modifier = Modifier) {
    val (label, color) = when (state) {
        ProtectionState.IDLE -> "Protection off" to WiredWhite.copy(alpha = 0.4f)
        ProtectionState.CALIBRATING -> "Learning normal signal range…" to WiredWhite.copy(alpha = 0.7f)
        ProtectionState.PROTECTED -> "Protected" to com.wiredin.theftprotection.ui.theme.WiredGreen
        ProtectionState.POSSIBLE_SEPARATION -> "Possible separation" to WiredAmber
        ProtectionState.WARNING -> "Warning: signal deteriorating" to WiredAmber
        ProtectionState.SUSPICIOUS -> "Suspicious separation" to WiredRed
        ProtectionState.ALARM -> "ALARM" to WiredRed
        ProtectionState.DISCONNECTED -> "Disconnected" to WiredAmber
        ProtectionState.UNSUPPORTED -> "Live signal unsupported for this device" to WiredWhite.copy(alpha = 0.6f)
        ProtectionState.ERROR -> "Calibration error" to WiredRed
    }
    Text(text = label, color = color, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = modifier)
}

@Composable
private fun AlarmBanner(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(WiredRed.copy(alpha = 0.15f))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = "POSSIBLE THEFT DETECTED", color = WiredRed, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            text = "Tap to dismiss the alarm",
            color = WiredWhite,
            fontSize = 13.sp,
            modifier = Modifier
                .padding(top = 8.dp)
                .background(WiredWhite.copy(alpha = 0.1f))
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .then(Modifier)
        )
        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(4.dp))
        androidx.compose.material3.Button(onClick = onDismiss) {
            Text("Dismiss Alarm")
        }
    }
}

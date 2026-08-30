package com.wiredin.theftprotection.service

import com.wiredin.theftprotection.bluetooth.BluetoothDeviceInfo
import com.wiredin.theftprotection.bluetooth.SignalQuality
import com.wiredin.theftprotection.findmyearbud.FindEarbudState
import com.wiredin.theftprotection.protection.BondedStatus
import com.wiredin.theftprotection.protection.ProtectionState

/**
 * The single, honest snapshot of everything the UI needs. Every field defaults to an
 * "unknown/unavailable" representation rather than a fabricated value - the UI is
 * responsible for rendering those placeholders using the existing visual language.
 */
data class MonitoringState(
    val protectionState: ProtectionState = ProtectionState.IDLE,
    val protectionEnabled: Boolean = false,
    val device: BluetoothDeviceInfo? = null,
    val isConnected: Boolean = false,
    val filteredRssi: Double? = null,
    val signalPercentage: Int? = null,
    val signalQuality: SignalQuality = SignalQuality.UNKNOWN,
    val approximateDistanceMeters: Double? = null,
    val bondedStatus: BondedStatus = BondedStatus.UNKNOWN,
    val calibrationProgress: Float = 0f,
    val activeSignalSourceDescription: String? = null,
    val findEarbudState: FindEarbudState = FindEarbudState.IDLE,
    val bluetoothEnabled: Boolean = false,
    val permissionsGranted: Boolean = false,
    val errorMessage: String? = null
)

package com.wiredin.theftprotection.bluetooth

import kotlinx.coroutines.flow.Flow

/**
 * A single raw RSSI observation as reported directly by the Android Bluetooth stack.
 * No filtering/smoothing has been applied yet - that happens in the signal-processing layer.
 */
data class RawRssiSample(
    val rssiDbm: Int,
    val timestampMillis: Long,
    val origin: RssiOrigin
)

enum class RssiOrigin {
    /** RSSI obtained by actively reading a connected BluetoothGatt / BLE link. */
    BLE_CONNECTED,
    /** RSSI obtained passively from BLE advertisement scan results. */
    BLE_SCAN,
}

/**
 * Represents the connectivity of the selected target device as reported by Android,
 * independent of any signal-strength measurement.
 */
enum class LinkState {
    CONNECTED,
    DISCONNECTED,
    UNKNOWN
}

/**
 * Abstraction over "however this particular device exposes its signal to us".
 *
 * Android does NOT provide a universal, continuously-updating RSSI API for every
 * Bluetooth Classic audio device (A2DP/HFP does not expose live RSSI through public APIs).
 * The only public, legitimate ways to obtain a live signal reading are:
 *
 *  1. BluetoothGatt.readRemoteRssi() on an active GATT (BLE) connection.
 *  2. BLE advertisement scan results (ScanResult.rssi) if the device advertises over BLE
 *     (many TWS earbuds do, for companion-app / fast-pair purposes, even while the audio
 *     link itself is Classic).
 *
 * If neither is available for the selected device, this app does NOT fabricate a value;
 * it reports UnsupportedSignalSource and the UI/engine treat the device as unsupported
 * for live-signal purposes (connection state is still tracked and shown honestly).
 */
interface SignalSource {
    /** Human readable description of how this source obtains its data, for diagnostics/UI. */
    val description: String

    /** Continuous stream of raw RSSI samples. Empty/never-emitting if unsupported. */
    fun rssiSamples(): Flow<RawRssiSample>

    /** Continuous stream of link/connection state for the target device. */
    fun linkState(): Flow<LinkState>

    /** Start whatever underlying mechanism (GATT connection, BLE scan, profile listeners). */
    fun start()

    /** Stop and release all underlying Bluetooth resources (scans, GATT, callbacks). */
    fun stop()
}

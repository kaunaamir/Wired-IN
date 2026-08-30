package com.wiredin.theftprotection.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.content.Context
import com.wiredin.theftprotection.util.hasBluetoothConnectPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

/**
 * Obtains live RSSI by opening a BLE GATT connection to the target device and
 * periodically calling BluetoothGatt.readRemoteRssi(). This ONLY works if the device
 * accepts a GATT connection (many TWS earbuds expose a BLE GATT server alongside
 * their Classic audio profile, e.g. for companion-app control / battery reporting).
 *
 * If the GATT connection cannot be established, this source reports itself as
 * unavailable and the caller (SignalSourceSelector) should fall back to
 * BleScanSignalSource or UnsupportedSignalSource - it must never invent a value.
 */
@SuppressLint("MissingPermission")
class ConnectedBluetoothSignalSource(
    private val context: Context,
    private val device: BluetoothDevice,
    private val pollIntervalMillis: Long = 2000L
) : SignalSource {

    override val description: String = "Connected GATT readRemoteRssi() polling"

    private var gatt: BluetoothGatt? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollJob: Job? = null

    private val _linkState = MutableStateFlow(LinkState.UNKNOWN)
    private val rssiFlow = MutableSharedFlow<RawRssiSample>(replay = 0, extraBufferCapacity = 8)

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _linkState.value = LinkState.CONNECTED
                    startPolling(g)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    _linkState.value = LinkState.DISCONNECTED
                    pollJob?.cancel()
                }
            }
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
            if (status == android.bluetooth.BluetoothGatt.GATT_SUCCESS) {
                rssiFlow.tryEmit(
                    RawRssiSample(
                        rssiDbm = rssi,
                        timestampMillis = System.currentTimeMillis(),
                        origin = RssiOrigin.BLE_CONNECTED
                    )
                )
            }
        }
    }

    private fun startPolling(g: BluetoothGatt) {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (true) {
                if (!context.hasBluetoothConnectPermission()) break
                try {
                    g.readRemoteRssi()
                } catch (se: SecurityException) {
                    break
                }
                delay(pollIntervalMillis)
            }
        }
    }

    override fun rssiSamples(): Flow<RawRssiSample> = rssiFlow

    override fun linkState(): Flow<LinkState> = _linkState

    override fun start() {
        if (!context.hasBluetoothConnectPermission()) {
            _linkState.value = LinkState.UNKNOWN
            return
        }
        gatt = device.connectGatt(context, false, gattCallback, android.bluetooth.BluetoothDevice.TRANSPORT_LE)
    }

    override fun stop() {
        pollJob?.cancel()
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (se: SecurityException) {
            // ignore - permission was revoked mid-session
        }
        gatt = null
        _linkState.value = LinkState.UNKNOWN
    }
}

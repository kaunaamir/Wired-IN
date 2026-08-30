package com.wiredin.theftprotection.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import com.wiredin.theftprotection.util.hasBluetoothConnectPermission
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Wraps the public Android Bluetooth APIs used for device discovery and connection status.
 *
 * DESIGN NOTE ON CONNECTION DETECTION (rewritten after repeated bugs in earlier versions):
 * Earlier versions tried to query a specific device's connection state directly via a
 * freshly-opened BluetoothProfile proxy's getConnectionState(device). That approach proved
 * unreliable in practice. This version instead reuses ONE proven mechanism - listing all
 * currently-connected devices on the A2DP profile via BluetoothProfile.ServiceListener +
 * proxy.connectedDevices - and simply checks membership. This is a strictly simpler code
 * path (one proxy, one callback, no per-device query), combined with real-time ACL
 * connect/disconnect broadcasts for live updates. Never fabricates a connection state - if
 * permission is missing or Bluetooth is off, it reports disconnected/unknown honestly.
 */
class BluetoothRepository(private val context: Context) {

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    fun isBluetoothSupported(): Boolean = adapter != null
    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun bondedAudioDevices(): List<BluetoothDevice> {
        if (!context.hasBluetoothConnectPermission()) return emptyList()
        val a = adapter ?: return emptyList()
        if (!a.isEnabled) return emptyList()
        return try {
            a.bondedDevices
                ?.filter { isLikelyAudioDevice(it) }
                ?.toList()
                ?: emptyList()
        } catch (se: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    private fun isLikelyAudioDevice(device: BluetoothDevice): Boolean {
        val majorClass = device.bluetoothClass?.majorDeviceClass
        return majorClass == android.bluetooth.BluetoothClass.Device.Major.AUDIO_VIDEO
    }

    /**
     * Currently-connected devices on the A2DP (music audio) profile. This single method is
     * now the ONE source of truth for "is a given device connected" - both for device
     * auto-selection and the per-device connection-status check below, so there is only
     * one code path to get right instead of several different ones.
     */
    fun connectedA2dpDevices(): Flow<List<BluetoothDevice>> = callbackFlow {
        val a = adapter
        if (a == null || !context.hasBluetoothConnectPermission()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        // Tracks whether we're closing the proxy ourselves (after reading the result) so the
        // resulting onServiceDisconnected callback - which Android fires synchronously as
        // part of closeProfileProxy() - doesn't emit a spurious empty-list value right after
        // the correct one. Same root cause as the isDeviceConnected() bug: closing a profile
        // proxy triggers "disconnected" regardless of whether the real device is connected.
        var closingIntentionally = false
        val listener = object : BluetoothProfile.ServiceListener {
            @SuppressLint("MissingPermission")
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                try {
                    trySend(proxy.connectedDevices)
                } catch (se: SecurityException) {
                    trySend(emptyList())
                }
                closingIntentionally = true
                a.closeProfileProxy(BluetoothProfile.A2DP, proxy)
            }
            override fun onServiceDisconnected(profile: Int) {
                if (!closingIntentionally) trySend(emptyList())
            }
        }
        val obtained = a.getProfileProxy(context, listener, BluetoothProfile.A2DP)
        if (!obtained) trySend(emptyList())
        awaitClose { }
    }.distinctUntilChanged()

    @SuppressLint("MissingPermission")
    fun deviceByAddress(address: String): BluetoothDevice? {
        if (!context.hasBluetoothConnectPermission()) return null
        return try {
            adapter?.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /**
     * Checks whether the given device is currently connected, by listing connected devices
     * on BOTH the A2DP and HEADSET profiles and checking membership on either. Checking
     * A2DP alone was insufficient - some earbuds connect primarily (or only) on the
     * HEADSET/HFP profile depending on firmware/usage, which is why device selection could
     * correctly find "not connected on A2DP" while genuinely being connected via HEADSET.
     */
    @SuppressLint("MissingPermission")
    suspend fun isDeviceConnected(device: BluetoothDevice): Boolean {
        android.util.Log.d("WiredIn.BT", "isDeviceConnected: checking address=${device.address}")
        if (!context.hasBluetoothConnectPermission()) {
            android.util.Log.d("WiredIn.BT", "isDeviceConnected: NO PERMISSION - returning false")
            return false
        }
        val a2dpDevices = connectedDevicesSnapshot(BluetoothProfile.A2DP)
        android.util.Log.d("WiredIn.BT", "isDeviceConnected: A2DP connected list = ${a2dpDevices.map { it.address }}")
        if (a2dpDevices.any { it.address == device.address }) {
            android.util.Log.d("WiredIn.BT", "isDeviceConnected: MATCH on A2DP - returning true")
            return true
        }
        val headsetDevices = connectedDevicesSnapshot(BluetoothProfile.HEADSET)
        android.util.Log.d("WiredIn.BT", "isDeviceConnected: HEADSET connected list = ${headsetDevices.map { it.address }}")
        val result = headsetDevices.any { it.address == device.address }
        android.util.Log.d("WiredIn.BT", "isDeviceConnected: final result = $result")
        return result
    }

    /** One-shot snapshot of currently-connected devices for a given Classic Bluetooth profile. */
    @SuppressLint("MissingPermission")
    private suspend fun connectedDevicesSnapshot(profile: Int): List<BluetoothDevice> {
        val a = adapter ?: return emptyList()
        if (!context.hasBluetoothConnectPermission()) return emptyList()
        return try {
            kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
                val listener = object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                        val devices = try {
                            proxy.connectedDevices
                        } catch (se: SecurityException) {
                            android.util.Log.d("WiredIn.BT", "connectedDevicesSnapshot(profile=$profile): SecurityException reading connectedDevices")
                            emptyList()
                        }
                        android.util.Log.d("WiredIn.BT", "connectedDevicesSnapshot(profile=$profile): onServiceConnected, devices=${devices.map { it.address }}")
                        // CRITICAL ORDER: resume the continuation with the correct result FIRST,
                        // before closing the proxy. closeProfileProxy() synchronously triggers
                        // onServiceDisconnected() below, which also tries to resume the same
                        // continuation (with an empty list, since the connection is being torn
                        // down). Whichever resume() call runs first wins; the proven bug was
                        // that closing-before-resuming let the disconnected callback win the
                        // race every time, silently discarding the correct devices list that
                        // had just been read. Resuming first makes isActive false by the time
                        // onServiceDisconnected fires, so its resume attempt is correctly a
                        // no-op instead of overwriting the real answer.
                        if (continuation.isActive) continuation.resume(devices) {}
                        a.closeProfileProxy(profile, proxy)
                    }
                    override fun onServiceDisconnected(p: Int) {
                        android.util.Log.d("WiredIn.BT", "connectedDevicesSnapshot(profile=$profile): onServiceDisconnected")
                        if (continuation.isActive) continuation.resume(emptyList()) {}
                    }
                }
                val obtained = a.getProfileProxy(context, listener, profile)
                android.util.Log.d("WiredIn.BT", "connectedDevicesSnapshot(profile=$profile): getProfileProxy obtained=$obtained")
                if (!obtained && continuation.isActive) continuation.resume(emptyList()) {}
            }
        } catch (se: SecurityException) {
            android.util.Log.d("WiredIn.BT", "connectedDevicesSnapshot(profile=$profile): SecurityException")
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun toDeviceInfo(device: BluetoothDevice, isConnected: Boolean): BluetoothDeviceInfo {
        val hasPermission = context.hasBluetoothConnectPermission()
        val name = if (hasPermission) safeCall { device.name } else null
        val alias = if (hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            safeCall { device.alias } else null
        val bond = if (hasPermission) {
            when (safeCall { device.bondState }) {
                BluetoothDevice.BOND_BONDED -> BondState.BONDED
                BluetoothDevice.BOND_BONDING -> BondState.BONDING
                BluetoothDevice.BOND_NONE -> BondState.NONE
                else -> BondState.UNKNOWN
            }
        } else BondState.UNKNOWN
        val address = if (hasPermission) device.address else null
        return BluetoothDeviceInfo(
            address = address,
            name = name,
            alias = alias,
            bondState = bond,
            isConnected = isConnected,
            supportsBle = true,
            classicProfileConnected = isConnected
        )
    }

    private inline fun <T> safeCall(block: () -> T): T? = try { block() } catch (se: SecurityException) { null }

    /** Observes ACL connect/disconnect broadcasts for a specific device address. */
    fun observeConnectionState(address: String): Flow<LinkState> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val device: BluetoothDevice? =
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                if (device?.address != address) return
                when (intent.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> trySend(LinkState.CONNECTED)
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> trySend(LinkState.DISCONNECTED)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }
}

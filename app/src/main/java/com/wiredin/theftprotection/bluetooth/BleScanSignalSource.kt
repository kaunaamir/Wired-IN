package com.wiredin.theftprotection.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.wiredin.theftprotection.util.hasBluetoothConnectPermission
import com.wiredin.theftprotection.util.hasBluetoothScanPermission
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Obtains RSSI passively by listening for BLE advertisement packets, using
 * BluetoothLeScanner (public API). Works for devices that broadcast BLE advertisements
 * regardless of whether a Classic audio (A2DP/HFP) link is simultaneously active.
 *
 * IMPORTANT: does NOT filter the scan by the target's Classic Bluetooth MAC address.
 * Many BLE peripherals (including many TWS earbuds) advertise using a rotating/random
 * BLE address for privacy, which is frequently DIFFERENT from the Classic BR/EDR MAC
 * address reported by BluetoothDevice.getAddress() for the same paired device. Filtering
 * ScanFilter.setDeviceAddress() against the Classic address silently matches nothing in
 * that case, even though the device is genuinely advertising the whole time - this was a
 * confirmed real bug, not a theoretical one. Instead, this scans broadly and matches each
 * result against the target by address (works when addresses happen to coincide) OR by
 * advertised/reported device name (works across BLE address rotation, since the name is
 * typically stable). If neither the address nor the name is available/matching, the result
 * is ignored rather than guessed at.
 */
@SuppressLint("MissingPermission")
class BleScanSignalSource(
    private val context: Context,
    private val targetAddress: String,
    private val targetName: String?
) : SignalSource {

    override val description: String = "Passive BLE advertisement scan RSSI"

    private val adapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter

    private val rssiFlow = MutableSharedFlow<RawRssiSample>(replay = 0, extraBufferCapacity = 8)
    private val _linkState = MutableStateFlow(LinkState.UNKNOWN)
    private var scanning = false

    private val callback = object : ScanCallback() {
        private val seenAddresses = mutableSetOf<String>()
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val isMatch = matchesTarget(result)
            val isNewDevice = seenAddresses.add(result.device.address)
            if (isNewDevice || isMatch) {
                android.util.Log.d(
                    "WiredIn.BT",
                    "BLE nearby device: address=${result.device.address} " +
                        "name=${try { result.device.name } catch (se: SecurityException) { "?" }} " +
                        "rssi=${result.rssi} match=$isMatch"
                )
            }
            if (!isMatch) return
            rssiFlow.tryEmit(
                RawRssiSample(
                    rssiDbm = result.rssi,
                    timestampMillis = System.currentTimeMillis(),
                    origin = RssiOrigin.BLE_SCAN
                )
            )
        }

        override fun onScanFailed(errorCode: Int) {
            android.util.Log.d("WiredIn.BT", "BLE scan FAILED, errorCode=$errorCode")
            scanning = false
        }
    }

    private fun matchesTarget(result: ScanResult): Boolean {
        if (result.device.address == targetAddress) return true
        if (targetName.isNullOrBlank()) return false
        val advertisedName = try {
            if (context.hasBluetoothConnectPermission()) result.device.name else null
        } catch (se: SecurityException) {
            null
        } ?: result.scanRecord?.deviceName
        if (advertisedName.isNullOrBlank()) return false

        // Word-level fuzzy match instead of whole-string substring containment. Real-world
        // case that broke the earlier substring-containment approach: Classic Bluetooth name
        // "Airdopes Supreme" vs BLE-advertised name "Supreme_BLE" - neither string is a
        // substring of the other as a whole (one starts with "Airdopes", the other ends with
        // "_BLE"), but they clearly refer to the same physical device and share the
        // meaningful word "Supreme". This splits each name into words on any non-alphanumeric
        // separator (space, underscore, hyphen, etc.), lowercases them, and matches if any
        // sufficiently long word (>=4 chars, to avoid trivial matches like "the" or "ble")
        // appears in both names.
        val targetWords = significantWords(targetName)
        val advertisedWords = significantWords(advertisedName)
        val isMatch = targetWords.any { it in advertisedWords }

        if (isMatch) {
            android.util.Log.d(
                "WiredIn.BT",
                "matchesTarget: FUZZY NAME MATCH target='$targetName' advertised='$advertisedName'"
            )
        }
        return isMatch
    }

    private fun significantWords(name: String): Set<String> =
        name.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 4 }
            .toSet()

    override fun rssiSamples(): Flow<RawRssiSample> = rssiFlow
    override fun linkState(): Flow<LinkState> = _linkState

    override fun start() {
        android.util.Log.d("WiredIn.BT", "BleScanSignalSource.start(): targetAddress=$targetAddress targetName=$targetName")
        val a = adapter
        if (a == null) {
            android.util.Log.d("WiredIn.BT", "BleScanSignalSource.start(): no BluetoothAdapter - aborting")
            return
        }
        if (!context.hasBluetoothScanPermission()) {
            android.util.Log.d("WiredIn.BT", "BleScanSignalSource.start(): no BLUETOOTH_SCAN permission - aborting")
            return
        }
        if (!a.isEnabled) {
            android.util.Log.d("WiredIn.BT", "BleScanSignalSource.start(): adapter not enabled - aborting")
            return
        }
        val scanner = a.bluetoothLeScanner
        if (scanner == null) {
            android.util.Log.d("WiredIn.BT", "BleScanSignalSource.start(): bluetoothLeScanner is null - aborting")
            return
        }
        // No ScanFilter here deliberately - see class doc. Matching happens in
        // matchesTarget() instead, against both address and name.
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
            .build()
        try {
            scanner.startScan(null, settings, callback)
            scanning = true
            android.util.Log.d("WiredIn.BT", "BleScanSignalSource.start(): startScan() called successfully")
        } catch (se: SecurityException) {
            android.util.Log.d("WiredIn.BT", "BleScanSignalSource.start(): SecurityException calling startScan()")
            scanning = false
        }
    }

    override fun stop() {
        if (!scanning) return
        val a = adapter
        try {
            a?.bluetoothLeScanner?.stopScan(callback)
        } catch (se: SecurityException) {
            // ignore
        }
        scanning = false
    }
}


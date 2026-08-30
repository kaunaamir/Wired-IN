package com.wiredin.theftprotection.bluetooth

import android.bluetooth.BluetoothDevice
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

enum class ActiveSignalSourceType { GATT_CONNECTED, BLE_SCAN, UNSUPPORTED, NONE }

/**
 * Tries, in order of preference, each legitimate mechanism for obtaining live RSSI for the
 * selected device:
 *   1. ConnectedBluetoothSignalSource (active GATT readRemoteRssi()) - most accurate & frequent.
 *   2. BleScanSignalSource (passive advertisement RSSI) - works even without a GATT link.
 *   3. UnsupportedSignalSource - honest "no live signal available" fallback.
 *
 * If the preferred source produces no samples within [probeTimeoutMillis], it falls back to
 * the next candidate. Exposes which mechanism ended up active so the UI/diagnostics can be honest
 * about where the numbers are coming from.
 */
class SignalSourceSelector(
    private val context: Context,
    private val device: BluetoothDevice,
    private val probeTimeoutMillis: Long = 6000L
) : SignalSource {

    override val description: String get() = active?.description ?: "No source active"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var probeJob: Job? = null
    private var active: SignalSource? = null

    private val _activeType = MutableStateFlow(ActiveSignalSourceType.NONE)
    val activeType: StateFlow<ActiveSignalSourceType> = _activeType

    private val outSamples = MutableSharedFlow<RawRssiSample>(replay = 0, extraBufferCapacity = 16)
    private val outLinkState = MutableStateFlow(LinkState.UNKNOWN)

    override fun rssiSamples(): Flow<RawRssiSample> = outSamples
    override fun linkState(): Flow<LinkState> = outLinkState

    override fun start() {
        tryGattFirst()
    }

    private fun tryGattFirst() {
        android.util.Log.d("WiredIn.BT", "SignalSourceSelector: trying GATT first")
        val gattSource = ConnectedBluetoothSignalSource(context, device)
        attach(gattSource, ActiveSignalSourceType.GATT_CONNECTED)
        gattSource.start()

        var receivedAny = false
        gattSource.rssiSamples().onEach { receivedAny = true }.launchIn(scope)

        probeJob?.cancel()
        probeJob = scope.launch {
            kotlinx.coroutines.delay(probeTimeoutMillis)
            android.util.Log.d("WiredIn.BT", "SignalSourceSelector: GATT probe timeout, receivedAny=$receivedAny")
            if (!receivedAny) {
                tryBleScanFallback()
            }
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun tryBleScanFallback() {
        android.util.Log.d("WiredIn.BT", "SignalSourceSelector: falling back to BLE scan")
        val address = device.address ?: return fallbackUnsupported()
        active?.stop()
        val name = try {
            device.name
        } catch (se: SecurityException) {
            null
        }
        val bleSource = BleScanSignalSource(context, address, name)
        attach(bleSource, ActiveSignalSourceType.BLE_SCAN)
        bleSource.start()

        var receivedAny = false
        bleSource.rssiSamples().onEach { receivedAny = true }.launchIn(scope)

        probeJob?.cancel()
        probeJob = scope.launch {
            kotlinx.coroutines.delay(probeTimeoutMillis)
            android.util.Log.d("WiredIn.BT", "SignalSourceSelector: BLE scan probe timeout, receivedAny=$receivedAny")
            if (!receivedAny) {
                fallbackUnsupported()
            }
        }
    }

    private fun fallbackUnsupported() {
        android.util.Log.d("WiredIn.BT", "SignalSourceSelector: falling back to UNSUPPORTED")
        active?.stop()
        val unsupported = UnsupportedSignalSource()
        attach(unsupported, ActiveSignalSourceType.UNSUPPORTED)
        unsupported.start()
    }

    private fun attach(source: SignalSource, type: ActiveSignalSourceType) {
        active = source
        _activeType.value = type
        source.rssiSamples().onEach { outSamples.tryEmit(it) }.launchIn(scope)
        source.linkState().onEach { outLinkState.value = it }.launchIn(scope)
    }

    override fun stop() {
        probeJob?.cancel()
        active?.stop()
        active = null
        _activeType.value = ActiveSignalSourceType.NONE
        outLinkState.value = LinkState.UNKNOWN
    }
}

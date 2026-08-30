package com.wiredin.theftprotection.bluetooth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Used when neither a GATT connection nor BLE advertisements can be obtained for the
 * selected device. Emits no RSSI samples, ever. The rest of the app (proximity engine,
 * UI) must treat this honestly as "signal unavailable" rather than pretending.
 */
class UnsupportedSignalSource : SignalSource {
    override val description: String = "No legitimate RSSI source available for this device"

    private val _linkState = MutableStateFlow(LinkState.UNKNOWN)

    override fun rssiSamples() = emptyFlow<RawRssiSample>()
    override fun linkState() = _linkState
    override fun start() { /* nothing to start */ }
    override fun stop() { /* nothing to stop */ }
}

package com.wiredin.theftprotection.signal

import com.wiredin.theftprotection.bluetooth.SignalQuality
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Central, single place that maps a filtered RSSI value onto:
 *  - a 0-100% "signal strength" indicator (a UI representation of quality, not a
 *    literal Bluetooth-protocol percentage - none exists);
 *  - a discrete quality label (Excellent/Good/Fair/Weak/Very weak);
 *  - an approximate distance estimate (log-distance path-loss model), which is only
 *    ever presented as an approximation, optionally refined by device-specific calibration.
 *
 * Kept in one place so thresholds aren't scattered throughout the codebase.
 */
object SignalMapper {

    // Practical Bluetooth LE RSSI bounds used for the percentage mapping.
    private const val RSSI_FLOOR = -95.0   // effectively 0%
    private const val RSSI_CEILING = -40.0 // effectively 100%

    fun percentageFor(filteredRssi: Double): Int {
        val clamped = filteredRssi.coerceIn(RSSI_FLOOR, RSSI_CEILING)
        val pct = (clamped - RSSI_FLOOR) / (RSSI_CEILING - RSSI_FLOOR) * 100.0
        return pct.roundToInt().coerceIn(0, 100)
    }

    fun qualityFor(filteredRssi: Double): SignalQuality = when {
        filteredRssi >= -50 -> SignalQuality.EXCELLENT
        filteredRssi >= -60 -> SignalQuality.GOOD
        filteredRssi >= -70 -> SignalQuality.FAIR
        filteredRssi >= -80 -> SignalQuality.WEAK
        else -> SignalQuality.VERY_WEAK
    }

    fun qualityLabel(quality: SignalQuality): String = when (quality) {
        SignalQuality.EXCELLENT -> "Excellent"
        SignalQuality.GOOD -> "Good"
        SignalQuality.FAIR -> "Fair"
        SignalQuality.WEAK -> "Weak"
        SignalQuality.VERY_WEAK -> "Very weak"
        SignalQuality.UNKNOWN -> "Unknown"
    }

    /**
     * Log-distance path-loss approximation:
     *   distance = 10 ^ ((measuredPowerAt1m - rssi) / (10 * pathLossExponent))
     *
     * measuredPowerAt1m defaults to a typical BLE TX-power-at-1m value (-59 dBm) but is
     * overridden by calibration data once available for the specific device pair, which
     * is far more meaningful than a generic constant. This is always an APPROXIMATION -
     * never presented as exact.
     */
    fun approximateDistanceMeters(
        filteredRssi: Double,
        measuredPowerAt1m: Double = -59.0,
        pathLossExponent: Double = 2.2
    ): Double {
        val ratio = (measuredPowerAt1m - filteredRssi) / (10.0 * pathLossExponent)
        val distance = 10.0.pow(ratio)
        return distance.coerceIn(0.1, 60.0)
    }
}

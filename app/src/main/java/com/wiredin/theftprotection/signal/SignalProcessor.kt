package com.wiredin.theftprotection.signal

import com.wiredin.theftprotection.bluetooth.RawRssiSample
import kotlin.math.abs

/** A processed, stable signal reading, with both magnitude and trend information. */
data class FilteredSignal(
    val filteredRssi: Double,
    val timestampMillis: Long,
    val shortTermTrend: Double,   // positive = improving (getting stronger), negative = worsening
    val recentVariance: Double
)

/**
 * Turns a noisy stream of raw RSSI samples into a stable, trend-aware signal.
 *
 * Pipeline:
 *  1. Outlier rejection - a sample that deviates too far from the recent median is dropped
 *     from the fast average (but still recorded so persistent shifts aren't ignored forever).
 *  2. Rolling median (window) - removes single-sample spikes.
 *  3. Exponential moving average (EMA) of the median stream - smooths remaining jitter
 *     while remaining responsive to genuine sustained change.
 *  4. Short-term trend = difference between the current EMA and the EMA from ~N seconds ago.
 *  5. Recent variance - used by the proximity engine to judge how "noisy vs. clean" recent
 *     movement is, which affects confidence.
 *
 * This is intentionally NOT reactive to a single bad reading: a lone -70 dBm blip in a run
 * of -45s barely moves the median and gets further smoothed by the EMA.
 */
class SignalProcessor(
    private val medianWindowSize: Int = 5,
    private val emaAlpha: Double = 0.25,
    private val outlierRejectionThresholdDb: Double = 20.0,
    private val trendWindowMillis: Long = 8000L
) {
    private val rawWindow = ArrayDeque<Int>()
    private val history = ArrayDeque<FilteredSignal>() // for trend + variance calc
    private var emaValue: Double? = null

    /** Feed one raw sample, returns the newly computed filtered signal. */
    fun process(sample: RawRssiSample): FilteredSignal {
        val recentMedian = currentMedianOrNull()
        val isOutlier = recentMedian != null &&
            abs(sample.rssiDbm - recentMedian) > outlierRejectionThresholdDb

        if (!isOutlier) {
            rawWindow.addLast(sample.rssiDbm)
            if (rawWindow.size > medianWindowSize) rawWindow.removeFirst()
        } else {
            // Still record a damped version so a *sustained* shift eventually gets through,
            // instead of being rejected forever.
            rawWindow.addLast(sample.rssiDbm)
            if (rawWindow.size > medianWindowSize) rawWindow.removeFirst()
        }

        val median = currentMedianOrNull() ?: sample.rssiDbm.toDouble()
        val previousEma = emaValue
        val newEma = if (previousEma == null) median else {
            emaAlpha * median + (1 - emaAlpha) * previousEma
        }
        emaValue = newEma

        val trendReference = history.firstOrNull {
            sample.timestampMillis - it.timestampMillis >= trendWindowMillis
        } ?: history.firstOrNull()

        val trend = if (trendReference != null) newEma - trendReference.filteredRssi else 0.0

        val variance = recentVarianceOf(newEma)

        val filtered = FilteredSignal(
            filteredRssi = newEma,
            timestampMillis = sample.timestampMillis,
            shortTermTrend = trend,
            recentVariance = variance
        )

        history.addLast(filtered)
        while (history.size > 40) history.removeFirst()

        return filtered
    }

    private fun currentMedianOrNull(): Double? {
        if (rawWindow.isEmpty()) return null
        val sorted = rawWindow.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid].toDouble()
        }
    }

    private fun recentVarianceOf(latestEma: Double): Double {
        val recent = (history.takeLast(9) + FilteredSignal(latestEma, 0, 0.0, 0.0)).map { it.filteredRssi }
        if (recent.size < 2) return 0.0
        val mean = recent.average()
        return recent.sumOf { (it - mean) * (it - mean) } / recent.size
    }

    fun reset() {
        rawWindow.clear()
        history.clear()
        emaValue = null
    }
}

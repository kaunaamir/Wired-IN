package com.wiredin.theftprotection.calibration

import kotlin.math.sqrt

/**
 * Learned baseline for a specific phone/TWS pair. Never assumed universally - every
 * device pair gets its own baseline, because typical operating RSSI varies a lot by
 * radio hardware, antenna placement, and body-worn attenuation.
 */
data class CalibrationData(
    val baselineRssi: Double,
    val normalStdDeviation: Double,
    val sampleCount: Int,
    val calibratedAtMillis: Long
) {
    /** Expected normal operating band, generous enough to avoid false positives. */
    val expectedRangeLowerBound: Double get() = baselineRssi - (normalStdDeviation * 3.0 + 4.0)
    val expectedRangeUpperBound: Double get() = baselineRssi + (normalStdDeviation * 3.0 + 4.0)
}

/**
 * Collects a batch of RSSI measurements while the app is in the CALIBRATING state and
 * derives a stable, outlier-resistant baseline + expected natural variation for this
 * specific device pair. Does NOT rely on a single reading.
 */
class CalibrationEngine(
    private val requiredSampleCount: Int = 12,
    private val outlierZScoreThreshold: Double = 2.5
) {
    private val samples = mutableListOf<Double>()

    val isComplete: Boolean get() = samples.size >= requiredSampleCount
    val progress: Float get() = (samples.size.toFloat() / requiredSampleCount).coerceIn(0f, 1f)

    fun addSample(filteredRssi: Double) {
        if (isComplete) return
        samples.add(filteredRssi)
    }

    fun reset() {
        samples.clear()
    }

    /** Finalizes calibration once enough samples have been gathered. */
    fun finalizeCalibration(now: Long): CalibrationData? {
        if (samples.size < 3) return null

        val mean = samples.average()
        val std = stdDev(samples, mean)

        // Reject samples further than N standard deviations from the mean, then recompute.
        val filtered = if (std > 0.0) {
            samples.filter { kotlin.math.abs(it - mean) / std <= outlierZScoreThreshold }
        } else samples

        val finalSet = if (filtered.size >= 3) filtered else samples
        val finalMean = finalSet.average()
        val finalStd = stdDev(finalSet, finalMean).coerceAtLeast(1.0) // never a zero-tolerance baseline

        return CalibrationData(
            baselineRssi = finalMean,
            normalStdDeviation = finalStd,
            sampleCount = finalSet.size,
            calibratedAtMillis = now
        )
    }

    private fun stdDev(values: List<Double>, mean: Double): Double {
        if (values.size < 2) return 0.0
        val variance = values.sumOf { (it - mean) * (it - mean) } / (values.size - 1)
        return sqrt(variance)
    }
}

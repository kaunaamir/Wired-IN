package com.wiredin.theftprotection.proximity

import com.wiredin.theftprotection.calibration.CalibrationData
import com.wiredin.theftprotection.signal.FilteredSignal

/**
 * Result of evaluating one filtered signal update against the learned baseline.
 *
 * separationConfidence is a smoothed 0.0-1.0 score, NOT a single-sample threshold check.
 * It only increases when deterioration is sustained across multiple readings and decreases
 * as the signal recovers, which is what gives the system its false-alarm resistance.
 */
data class ProximityEvaluation(
    val deviationFromBaseline: Double,   // negative = weaker than baseline (moving away)
    val separationConfidence: Double,    // 0.0 (safe) .. 1.0 (certain separation)
    val isRecovering: Boolean
)

/**
 * Sustained-separation detector. Deliberately NOT a single-threshold check
 * ("if RSSI < X: alarm"). Instead it accumulates evidence over time:
 *
 *  - How far the current filtered signal is below the calibrated baseline
 *    (normalized by the device pair's own natural variability, so a "noisy" pair
 *    doesn't trigger on normal jitter).
 *  - Whether the deterioration is a *trend* (consistent worsening) vs. noise
 *    (high variance, no clear direction) - using recentVariance/shortTermTrend
 *    from the signal processor.
 *  - Confidence rises slowly (integrates deviation over successive updates) and
 *    falls faster on recovery, which biases the system toward avoiding false
 *    alarms while still reacting decisively to genuine sustained separation.
 */
class ProximityEngine(
    private val confidenceRiseRate: Double = 0.12,
    private val confidenceFallRate: Double = 0.22,
    private val varianceNoiseGuard: Double = 9.0
) {
    private var confidence: Double = 0.0

    fun reset() {
        confidence = 0.0
    }

    fun evaluate(filtered: FilteredSignal, baseline: CalibrationData): ProximityEvaluation {
        val deviation = filtered.filteredRssi - baseline.baselineRssi // negative when weaker

        // Normalize deviation by the pair's own natural variability so a device pair with
        // naturally noisy RSSI needs a proportionally bigger drop before it counts as evidence.
        val toleranceBand = baseline.normalStdDeviation * 3.0 + 4.0
        val normalizedDeviation = (-deviation) / toleranceBand // positive = evidence of separation

        // Trend confirmation: only count deviation strongly if the short-term trend also
        // points downward (worsening), not just a momentarily-low but stable reading.
        val trendConfirmsWorsening = filtered.shortTermTrend < -1.0

        // High recent variance means the environment is noisy right now (e.g. body-blocking,
        // walking, interference) - dampen how much a single evaluation can move confidence.
        val noiseDamping = if (filtered.recentVariance > varianceNoiseGuard) 0.5 else 1.0

        val isRecovering = normalizedDeviation < 0.15 && filtered.shortTermTrend >= -0.5

        confidence = if (normalizedDeviation > 0.3 || (normalizedDeviation > 0.1 && trendConfirmsWorsening)) {
            val step = confidenceRiseRate * normalizedDeviation.coerceIn(0.0, 2.5) * noiseDamping
            (confidence + step).coerceIn(0.0, 1.0)
        } else {
            val step = confidenceFallRate * (if (isRecovering) 1.0 else 0.4)
            (confidence - step).coerceIn(0.0, 1.0)
        }

        return ProximityEvaluation(
            deviationFromBaseline = deviation,
            separationConfidence = confidence,
            isRecovering = isRecovering
        )
    }

    /** Called when the link is lost - disconnection is treated as escalating evidence over time. */
    fun applyDisconnectionPressure(secondsDisconnected: Double, hadPriorDeterioration: Boolean) {
        val base = (secondsDisconnected / 20.0).coerceIn(0.0, 1.0) // ramps up over ~20s
        val boosted = if (hadPriorDeterioration) (base * 1.4).coerceAtMost(1.0) else base
        confidence = maxOf(confidence, boosted)
    }

    fun applyReconnectionRecovery() {
        confidence = (confidence * 0.4).coerceIn(0.0, 1.0)
    }

    val currentConfidence: Double get() = confidence
}

package com.wiredin.theftprotection.proximity

import com.wiredin.theftprotection.calibration.CalibrationData
import com.wiredin.theftprotection.signal.FilteredSignal
import org.junit.Assert.assertTrue
import org.junit.Test

class ProximityEngineTest {

    private val baseline = CalibrationData(
        baselineRssi = -45.0,
        normalStdDeviation = 2.0,
        sampleCount = 10,
        calibratedAtMillis = 0L
    )

    private fun filtered(rssi: Double, trend: Double, t: Long, variance: Double = 1.0) =
        FilteredSignal(rssi, t, trend, variance)

    @Test
    fun `sustained deterioration raises confidence over time`() {
        val engine = ProximityEngine()
        val readings = listOf(-46.0, -47.0, -49.0, -51.0, -53.0, -55.0, -57.0)
        var confidence = 0.0
        readings.forEachIndexed { i, rssi ->
            val trend = if (i > 0) rssi - readings[i - 1] else 0.0
            val eval = engine.evaluate(filtered(rssi, trend, i * 2000L), baseline)
            confidence = eval.separationConfidence
        }
        assertTrue("confidence should rise substantially with sustained separation", confidence > 0.3)
    }

    @Test
    fun `noisy fluctuation without trend does not spike confidence`() {
        val engine = ProximityEngine()
        val readings = listOf(-45.0, -53.0, -46.0, -51.0, -45.0)
        var maxConfidence = 0.0
        readings.forEachIndexed { i, rssi ->
            val eval = engine.evaluate(filtered(rssi, 0.0, i * 2000L, variance = 15.0), baseline)
            maxConfidence = maxOf(maxConfidence, eval.separationConfidence)
        }
        assertTrue("noisy non-trending fluctuation should stay low confidence", maxConfidence < 0.5)
    }

    @Test
    fun `recovery reduces confidence back down`() {
        val engine = ProximityEngine()
        val deteriorating = listOf(-45.0, -50.0, -54.0, -57.0)
        deteriorating.forEachIndexed { i, rssi ->
            engine.evaluate(filtered(rssi, -3.0, i * 2000L), baseline)
        }
        val afterDeterioration = engine.currentConfidence

        val recovering = listOf(-52.0, -48.0, -46.0)
        recovering.forEachIndexed { i, rssi ->
            engine.evaluate(filtered(rssi, 3.0, (i + 4) * 2000L), baseline)
        }
        assertTrue(engine.currentConfidence < afterDeterioration)
    }
}

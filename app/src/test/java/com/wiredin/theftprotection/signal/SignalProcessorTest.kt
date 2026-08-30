package com.wiredin.theftprotection.signal

import com.wiredin.theftprotection.bluetooth.RawRssiSample
import com.wiredin.theftprotection.bluetooth.RssiOrigin
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalProcessorTest {

    private fun sample(rssi: Int, t: Long) =
        RawRssiSample(rssi, t, RssiOrigin.BLE_CONNECTED)

    @Test
    fun `stable signal stays stable`() {
        val processor = SignalProcessor()
        val values = listOf(-45, -46, -45, -47, -46)
        var last: FilteredSignal? = null
        values.forEachIndexed { i, v -> last = processor.process(sample(v, i * 1000L)) }
        assertTrue(last!!.filteredRssi in -48.0..-44.0)
    }

    @Test
    fun `gradual separation is reflected in downward trend`() {
        val processor = SignalProcessor()
        val values = listOf(-45, -47, -49, -51, -54, -57, -60)
        var last: FilteredSignal? = null
        values.forEachIndexed { i, v -> last = processor.process(sample(v, i * 2000L)) }
        // filtered value should have moved meaningfully below the starting baseline
        assertTrue(last!!.filteredRssi < -48.0)
    }

    @Test
    fun `single outlier does not dominate the filtered value`() {
        val processor = SignalProcessor()
        val values = listOf(-45, -46, -45, -90, -46, -45)
        var last: FilteredSignal? = null
        values.forEachIndexed { i, v -> last = processor.process(sample(v, i * 1000L)) }
        assertTrue(last!!.filteredRssi > -60.0)
    }

    @Test
    fun `noisy environment stays within a bounded range`() {
        val processor = SignalProcessor()
        val values = listOf(-45, -54, -46, -52, -47, -50, -45)
        val results = values.mapIndexed { i, v -> processor.process(sample(v, i * 1000L)) }
        val spread = results.maxOf { it.filteredRssi } - results.minOf { it.filteredRssi }
        assertTrue("filtered spread should be damped relative to raw spread", spread < 9.0)
    }
}

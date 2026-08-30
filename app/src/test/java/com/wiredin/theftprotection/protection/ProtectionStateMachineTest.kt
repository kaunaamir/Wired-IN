package com.wiredin.theftprotection.protection

import com.wiredin.theftprotection.bluetooth.LinkState
import com.wiredin.theftprotection.proximity.ProximityEvaluation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ProtectionStateMachineTest {

    private fun eval(confidence: Double) = ProximityEvaluation(0.0, confidence, false)

    @Test
    fun `starts idle and moves through calibration to protected`() {
        val sm = ProtectionStateMachine()
        assertEquals(ProtectionState.IDLE, sm.state.value)
        sm.beginCalibration()
        assertEquals(ProtectionState.CALIBRATING, sm.state.value)
        sm.calibrationComplete()
        assertEquals(ProtectionState.PROTECTED, sm.state.value)
    }

    @Test
    fun `single brief high-confidence spike does not immediately alarm`() {
        val sm = ProtectionStateMachine()
        sm.beginCalibration()
        sm.calibrationComplete()
        var t = 0L
        sm.onProximityEvaluation(eval(0.95), t)
        // Only one evaluation at time t - persistence window hasn't elapsed, must not be ALARM yet.
        assertNotEquals(ProtectionState.ALARM, sm.state.value)
    }

    @Test
    fun `sustained high confidence over persistence window escalates to alarm`() {
        val sm = ProtectionStateMachine()
        sm.beginCalibration()
        sm.calibrationComplete()
        var t = 0L
        repeat(6) {
            sm.onProximityEvaluation(eval(0.95), t)
            t += 1000L
        }
        assertEquals(ProtectionState.ALARM, sm.state.value)
    }

    @Test
    fun `brief disconnection does not immediately mark disconnected`() {
        val sm = ProtectionStateMachine()
        sm.beginCalibration()
        sm.calibrationComplete()
        sm.onLinkStateChanged(LinkState.DISCONNECTED, 0L)
        sm.tickDisconnectionCheck(1000L) // well under grace period
        assertNotEquals(ProtectionState.DISCONNECTED, sm.state.value)
    }

    @Test
    fun `prolonged disconnection escalates to disconnected state`() {
        val sm = ProtectionStateMachine()
        sm.beginCalibration()
        sm.calibrationComplete()
        sm.onLinkStateChanged(LinkState.DISCONNECTED, 0L)
        sm.tickDisconnectionCheck(ProtectionStateMachine.DISCONNECT_GRACE_MILLIS + 500L)
        assertEquals(ProtectionState.DISCONNECTED, sm.state.value)
    }

    @Test
    fun `reconnection after disconnect returns toward possible separation not straight to protected`() {
        val sm = ProtectionStateMachine()
        sm.beginCalibration()
        sm.calibrationComplete()
        sm.onLinkStateChanged(LinkState.DISCONNECTED, 0L)
        sm.tickDisconnectionCheck(ProtectionStateMachine.DISCONNECT_GRACE_MILLIS + 500L)
        assertEquals(ProtectionState.DISCONNECTED, sm.state.value)
        sm.onLinkStateChanged(LinkState.CONNECTED, ProtectionStateMachine.DISCONNECT_GRACE_MILLIS + 1000L)
        assertEquals(ProtectionState.POSSIBLE_SEPARATION, sm.state.value)
    }
}

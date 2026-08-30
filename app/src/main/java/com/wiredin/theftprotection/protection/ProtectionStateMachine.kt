package com.wiredin.theftprotection.protection

import com.wiredin.theftprotection.bluetooth.LinkState
import com.wiredin.theftprotection.proximity.ProximityEvaluation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Central protection state machine. Consumes:
 *  - proximity evaluations (separationConfidence over time)
 *  - link state (connected/disconnected)
 *  - calibration progress
 *
 * and produces one of the ProtectionState values, using PERSISTENCE (a condition must
 * hold for a minimum duration) and HYSTERESIS (different thresholds for escalating vs.
 * de-escalating) to resist false positives from single bad readings, momentary
 * obstructions, or brief disconnects - while still escalating decisively for genuine
 * sustained separation.
 *
 * Thresholds are named constants with documented rationale rather than being scattered
 * magic numbers.
 */
class ProtectionStateMachine {

    companion object {
        // separationConfidence must exceed these to move to the given state...
        private const val POSSIBLE_SEPARATION_THRESHOLD = 0.25
        private const val WARNING_THRESHOLD = 0.5
        private const val SUSPICIOUS_THRESHOLD = 0.75
        private const val ALARM_THRESHOLD = 0.92

        // ...and must persist for at least this long before the transition is committed,
        // so a single noisy spike in confidence can't jump straight to a high state.
        private const val MIN_PERSISTENCE_MILLIS = 2500L

        // De-escalation requires confidence to drop below threshold minus this margin
        // (hysteresis), so the state doesn't flicker back and forth at the boundary.
        private const val DEESCALATION_MARGIN = 0.12

        // Grace period before a mere disconnect is treated as meaningful separation evidence.
        const val DISCONNECT_GRACE_MILLIS = 6000L
    }

    private val _state = MutableStateFlow(ProtectionState.IDLE)
    val state: StateFlow<ProtectionState> = _state

    private var pendingTargetState: ProtectionState? = null
    private var pendingSinceMillis: Long = 0L
    private var disconnectedSinceMillis: Long? = null
    private var hadPriorDeterioration = false

    fun reset() {
        _state.value = ProtectionState.IDLE
        pendingTargetState = null
        disconnectedSinceMillis = null
        hadPriorDeterioration = false
    }

    fun beginCalibration() {
        _state.value = ProtectionState.CALIBRATING
    }

    fun calibrationComplete() {
        _state.value = ProtectionState.PROTECTED
        hadPriorDeterioration = false
    }

    fun markUnsupported() {
        _state.value = ProtectionState.UNSUPPORTED
    }

    fun markError() {
        _state.value = ProtectionState.ERROR
    }

    fun onLinkStateChanged(link: LinkState, now: Long) {
        if (_state.value == ProtectionState.IDLE || _state.value == ProtectionState.CALIBRATING) return
        when (link) {
            LinkState.DISCONNECTED -> {
                if (disconnectedSinceMillis == null) disconnectedSinceMillis = now
            }
            LinkState.CONNECTED -> {
                disconnectedSinceMillis = null
                if (_state.value == ProtectionState.DISCONNECTED) {
                    commitState(ProtectionState.POSSIBLE_SEPARATION, now, force = true)
                }
            }
            LinkState.UNKNOWN -> Unit
        }
    }

    /** Call periodically even without a new sample, so disconnect grace periods can escalate. */
    fun tickDisconnectionCheck(now: Long) {
        val since = disconnectedSinceMillis ?: return
        if (_state.value == ProtectionState.IDLE || _state.value == ProtectionState.CALIBRATING) return
        val elapsed = now - since
        if (elapsed >= DISCONNECT_GRACE_MILLIS) {
            commitState(ProtectionState.DISCONNECTED, now, force = true)
        }
    }

    fun onProximityEvaluation(evaluation: ProximityEvaluation, now: Long) {
        if (_state.value == ProtectionState.IDLE ||
            _state.value == ProtectionState.CALIBRATING ||
            _state.value == ProtectionState.UNSUPPORTED
        ) return

        val confidence = evaluation.separationConfidence
        if (confidence > POSSIBLE_SEPARATION_THRESHOLD) hadPriorDeterioration = true

        val desired = when {
            confidence >= ALARM_THRESHOLD -> ProtectionState.ALARM
            confidence >= SUSPICIOUS_THRESHOLD -> ProtectionState.SUSPICIOUS
            confidence >= WARNING_THRESHOLD -> ProtectionState.WARNING
            confidence >= POSSIBLE_SEPARATION_THRESHOLD -> ProtectionState.POSSIBLE_SEPARATION
            else -> ProtectionState.PROTECTED
        }

        val current = _state.value
        val isEscalation = severityOf(desired) > severityOf(current)

        if (isEscalation) {
            requestTransition(desired, now)
        } else {
            // De-escalating: only move down if confidence has dropped comfortably below
            // the threshold for the *current* state (hysteresis), avoiding flicker.
            val deescalationOk = when (current) {
                ProtectionState.ALARM -> confidence < ALARM_THRESHOLD - DEESCALATION_MARGIN
                ProtectionState.SUSPICIOUS -> confidence < SUSPICIOUS_THRESHOLD - DEESCALATION_MARGIN
                ProtectionState.WARNING -> confidence < WARNING_THRESHOLD - DEESCALATION_MARGIN
                ProtectionState.POSSIBLE_SEPARATION -> confidence < POSSIBLE_SEPARATION_THRESHOLD - DEESCALATION_MARGIN
                else -> false
            }
            if (deescalationOk) {
                requestTransition(desired, now)
            } else {
                pendingTargetState = null
            }
        }
    }

    private fun severityOf(state: ProtectionState): Int = when (state) {
        ProtectionState.PROTECTED -> 0
        ProtectionState.POSSIBLE_SEPARATION -> 1
        ProtectionState.WARNING -> 2
        ProtectionState.SUSPICIOUS -> 3
        ProtectionState.ALARM -> 4
        else -> -1
    }

    private fun requestTransition(target: ProtectionState, now: Long) {
        if (target == _state.value) {
            pendingTargetState = null
            return
        }
        if (pendingTargetState != target) {
            pendingTargetState = target
            pendingSinceMillis = now
            return
        }
        // Same target requested again - check persistence duration before committing.
        // ALARM is allowed to commit faster than other escalations, since by the time
        // confidence is this high, multiple prior evaluations already contributed to it.
        val requiredPersistence = if (target == ProtectionState.ALARM) MIN_PERSISTENCE_MILLIS / 2 else MIN_PERSISTENCE_MILLIS
        if (now - pendingSinceMillis >= requiredPersistence) {
            commitState(target, now)
        }
    }

    private fun commitState(target: ProtectionState, now: Long, force: Boolean = false) {
        _state.value = target
        pendingTargetState = null
        if (target == ProtectionState.PROTECTED) hadPriorDeterioration = false
    }

    fun hasPriorDeterioration(): Boolean = hadPriorDeterioration
}

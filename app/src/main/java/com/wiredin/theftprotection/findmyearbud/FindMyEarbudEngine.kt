package com.wiredin.theftprotection.findmyearbud

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import com.wiredin.theftprotection.signal.FilteredSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class FindEarbudState { IDLE, SEARCHING, SIGNAL_LOST }

/**
 * Drives a continuous "hotter/colder" audio guidance beep from the phone speaker while
 * the user is trying to physically locate the TWS. The phone (not the TWS) produces the
 * sound, since we cannot assume the TWS can play an arbitrary find-me tone.
 *
 * Behavior is driven by a smoothed proximity score derived from the filtered RSSI AND its
 * short-term trend (so the feedback reflects "getting closer / farther", not just absolute
 * signal level), interpolated continuously rather than via a single threshold check.
 */
class FindMyEarbudEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var toneGenerator: ToneGenerator? = null

    private val _state = MutableStateFlow(FindEarbudState.IDLE)
    val state: StateFlow<FindEarbudState> = _state

    // Smoothed proximity score, 0.0 (far/no signal) .. 1.0 (very close).
    private var proximityScore = 0.3
    private var lastSampleAtMillis = 0L

    fun start() {
        if (_state.value != FindEarbudState.IDLE) return
        _state.value = FindEarbudState.SEARCHING
        proximityScore = 0.3
        lastSampleAtMillis = System.currentTimeMillis()
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
        } catch (e: RuntimeException) {
            toneGenerator = null
        }
        job = scope.launch {
            while (isActive && _state.value != FindEarbudState.IDLE) {
                val elapsedSinceSample = System.currentTimeMillis() - lastSampleAtMillis
                if (elapsedSinceSample > SIGNAL_TIMEOUT_MILLIS) {
                    _state.value = FindEarbudState.SIGNAL_LOST
                }
                val interval = intervalForScore(proximityScore)
                val durationMs = (80 + proximityScore * 60).toInt()
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, durationMs)
                delay(interval)
            }
        }
    }

    /** Feed a new filtered signal reading; updates the guidance beep pacing smoothly. */
    fun onSignal(filtered: FilteredSignal) {
        if (_state.value == FindEarbudState.IDLE) return
        _state.value = FindEarbudState.SEARCHING
        lastSampleAtMillis = System.currentTimeMillis()

        // Map RSSI to a raw 0..1 target score (same domain idea as SignalMapper, but
        // Find My Earbud favors a slightly wider useful band since users are actively moving).
        val rawScore = ((filtered.filteredRssi + 95.0) / 55.0).coerceIn(0.0, 1.0)

        // Trend nudges the target score further in the direction of travel so the user
        // gets a clear "getting warmer/colder" cue, not just an absolute-level readout.
        val trendNudge = (filtered.shortTermTrend / 20.0).coerceIn(-0.15, 0.15)
        val target = (rawScore + trendNudge).coerceIn(0.0, 1.0)

        // Smooth toward the target so one noisy reading can't flip the feedback instantly.
        proximityScore = (proximityScore * 0.7 + target * 0.3).coerceIn(0.0, 1.0)
    }

    private fun intervalForScore(score: Double): Long {
        // Very far ~1800ms between beeps, very close ~180ms - smooth interpolation.
        val minInterval = 180.0
        val maxInterval = 1800.0
        return (maxInterval - (maxInterval - minInterval) * score).toLong()
    }

    fun stop() {
        _state.value = FindEarbudState.IDLE
        job?.cancel()
        job = null
        toneGenerator?.release()
        toneGenerator = null
    }

    companion object {
        private const val SIGNAL_TIMEOUT_MILLIS = 5000L
    }
}

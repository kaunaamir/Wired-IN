package com.wiredin.theftprotection.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Owns the actual anti-theft alarm sound/vibration. Lives independently of any Activity
 * or Compose UI - it is driven entirely by the foreground service and ProtectionStateMachine,
 * so it keeps playing even if the app's UI is not visible or the screen is locked (subject
 * to Android's normal audio/DND restrictions, which this app does not attempt to bypass).
 *
 * Uses AudioManager.STREAM_ALARM so the sound respects (and benefits from) the user's
 * alarm-volume settings and is less likely to be silenced by ringer-mode/media-mute.
 */
class AntiTheftAlarmManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var alarmJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    private val _isAlarming = MutableStateFlow(false)
    val isAlarming: StateFlow<Boolean> = _isAlarming

    fun start() {
        if (_isAlarming.value) return
        _isAlarming.value = true
        alarmJob = scope.launch {
            try {
                toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, MAX_ALARM_VOLUME)
            } catch (e: RuntimeException) {
                toneGenerator = null
            }
            vibrate()
            while (isActive && _isAlarming.value) {
                toneGenerator?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 350)
                delay(450)
                vibrate()
                delay(250)
            }
        }
    }

    fun stop() {
        _isAlarming.value = false
        alarmJob?.cancel()
        alarmJob = null
        toneGenerator?.release()
        toneGenerator = null
        cancelVibration()
    }

    private fun vibrate() {
        val vibrator = obtainVibrator() ?: return
        val effect = VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE)
        vibrator.vibrate(effect)
    }

    private fun cancelVibration() {
        obtainVibrator()?.cancel()
    }

    private fun obtainVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    companion object {
        private const val MAX_ALARM_VOLUME = 100
    }
}

package com.wiredin.theftprotection.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.wiredin.theftprotection.persistence.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restarts the protection foreground service after a device reboot, but ONLY if the user
 * had protection actively enabled beforehand. Never silently starts protection that the
 * user hadn't turned on.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val prefs = AppPreferences(context.applicationContext)
                val wasEnabled = prefs.protectionEnabled.first()
                if (wasEnabled) {
                    val serviceIntent = Intent(context, ProtectionForegroundService::class.java)
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

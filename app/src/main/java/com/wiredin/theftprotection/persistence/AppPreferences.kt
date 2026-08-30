package com.wiredin.theftprotection.persistence

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wiredin.theftprotection.calibration.CalibrationData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "wired_in_prefs")

/**
 * Persists everything the app needs across process death / reboot:
 * selected device address, protection-enabled flag, calibration data, and Find My
 * Earbud / sensitivity settings. No account, no backend - fully local (DataStore).
 */
class AppPreferences(private val context: Context) {

    private object Keys {
        val SELECTED_DEVICE_ADDRESS = stringPreferencesKey("selected_device_address")
        val PROTECTION_ENABLED = booleanPreferencesKey("protection_enabled")
        val BASELINE_RSSI = doublePreferencesKey("baseline_rssi")
        val BASELINE_STD_DEV = doublePreferencesKey("baseline_std_dev")
        val BASELINE_SAMPLE_COUNT = intPreferencesKey("baseline_sample_count")
        val BASELINE_TIMESTAMP = longPreferencesKey("baseline_timestamp")
        val SENSITIVITY = stringPreferencesKey("sensitivity") // LOW / MEDIUM / HIGH
    }

    val selectedDeviceAddress: Flow<String?> =
        context.dataStore.data.map { it[Keys.SELECTED_DEVICE_ADDRESS] }

    val protectionEnabled: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.PROTECTION_ENABLED] ?: false }

    val sensitivity: Flow<String> =
        context.dataStore.data.map { it[Keys.SENSITIVITY] ?: "MEDIUM" }

    suspend fun setSelectedDevice(address: String) {
        context.dataStore.edit { it[Keys.SELECTED_DEVICE_ADDRESS] = address }
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PROTECTION_ENABLED] = enabled }
    }

    suspend fun setSensitivity(value: String) {
        context.dataStore.edit { it[Keys.SENSITIVITY] = value }
    }

    suspend fun saveCalibration(data: CalibrationData) {
        context.dataStore.edit {
            it[Keys.BASELINE_RSSI] = data.baselineRssi
            it[Keys.BASELINE_STD_DEV] = data.normalStdDeviation
            it[Keys.BASELINE_SAMPLE_COUNT] = data.sampleCount
            it[Keys.BASELINE_TIMESTAMP] = data.calibratedAtMillis
        }
    }

    suspend fun loadCalibration(): CalibrationData? {
        val prefs = context.dataStore.data.first()
        val rssi = prefs[Keys.BASELINE_RSSI] ?: return null
        val std = prefs[Keys.BASELINE_STD_DEV] ?: return null
        val count = prefs[Keys.BASELINE_SAMPLE_COUNT] ?: return null
        val ts = prefs[Keys.BASELINE_TIMESTAMP] ?: return null
        return CalibrationData(rssi, std, count, ts)
    }

    suspend fun clearCalibration() {
        context.dataStore.edit {
            it.remove(Keys.BASELINE_RSSI)
            it.remove(Keys.BASELINE_STD_DEV)
            it.remove(Keys.BASELINE_SAMPLE_COUNT)
            it.remove(Keys.BASELINE_TIMESTAMP)
        }
    }
}

package com.cmdzero.bandit.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "bandit_prefs")

data class BanditSettings(
    val savedRingAddress: String? = null,
    val savedRingName: String? = null,
    val darkMode: Boolean = true,
    val autoHrIntervalMinutes: Int = 30,
    val selfieGesture: Boolean = false,
    val autoReconnect: Boolean = true,
    val metricUnits: Boolean = true,
    val syncCadence: String = "30m",
    val syncHeartRate: Boolean = true,
    val syncSpo2: Boolean = true,
    val syncSleep: Boolean = true,
    val syncSteps: Boolean = true,
    val syncCalories: Boolean = false
)

class BanditPreferences(private val context: Context) {
    private object Keys {
        val RING_ADDRESS = stringPreferencesKey("ring_address")
        val RING_NAME = stringPreferencesKey("ring_name")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val AUTO_HR_MIN = intPreferencesKey("auto_hr_min")
        val SELFIE_GESTURE = booleanPreferencesKey("selfie_gesture")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val METRIC_UNITS = booleanPreferencesKey("metric_units")
        val SYNC_CADENCE = stringPreferencesKey("sync_cadence")
        val SYNC_HR = booleanPreferencesKey("sync_hr")
        val SYNC_SPO2 = booleanPreferencesKey("sync_spo2")
        val SYNC_SLEEP = booleanPreferencesKey("sync_sleep")
        val SYNC_STEPS = booleanPreferencesKey("sync_steps")
        val SYNC_CALORIES = booleanPreferencesKey("sync_calories")
    }

    val settingsFlow: Flow<BanditSettings> = context.dataStore.data.map { p ->
        BanditSettings(
            savedRingAddress = p[Keys.RING_ADDRESS],
            savedRingName = p[Keys.RING_NAME],
            darkMode = p[Keys.DARK_MODE] ?: true,
            autoHrIntervalMinutes = p[Keys.AUTO_HR_MIN] ?: 30,
            selfieGesture = p[Keys.SELFIE_GESTURE] ?: false,
            autoReconnect = p[Keys.AUTO_RECONNECT] ?: true,
            metricUnits = p[Keys.METRIC_UNITS] ?: true,
            syncCadence = p[Keys.SYNC_CADENCE] ?: "30m",
            syncHeartRate = p[Keys.SYNC_HR] ?: true,
            syncSpo2 = p[Keys.SYNC_SPO2] ?: true,
            syncSleep = p[Keys.SYNC_SLEEP] ?: true,
            syncSteps = p[Keys.SYNC_STEPS] ?: true,
            syncCalories = p[Keys.SYNC_CALORIES] ?: false
        )
    }

    suspend fun saveRing(address: String, name: String) {
        context.dataStore.edit {
            it[Keys.RING_ADDRESS] = address
            it[Keys.RING_NAME] = name
        }
    }

    suspend fun setDarkMode(dark: Boolean) {
        context.dataStore.edit { it[Keys.DARK_MODE] = dark }
    }

    suspend fun setAutoHrInterval(minutes: Int) {
        context.dataStore.edit { it[Keys.AUTO_HR_MIN] = minutes }
    }

    suspend fun setSelfieGesture(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SELFIE_GESTURE] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setMetricUnits(metric: Boolean) {
        context.dataStore.edit { it[Keys.METRIC_UNITS] = metric }
    }

    suspend fun setSyncCadence(cadence: String) {
        context.dataStore.edit { it[Keys.SYNC_CADENCE] = cadence }
    }

    suspend fun setSyncToggle(key: String, enabled: Boolean) {
        context.dataStore.edit {
            when (key) {
                "hr" -> it[Keys.SYNC_HR] = enabled
                "spo2" -> it[Keys.SYNC_SPO2] = enabled
                "sleep" -> it[Keys.SYNC_SLEEP] = enabled
                "steps" -> it[Keys.SYNC_STEPS] = enabled
                "calories" -> it[Keys.SYNC_CALORIES] = enabled
            }
        }
    }
}

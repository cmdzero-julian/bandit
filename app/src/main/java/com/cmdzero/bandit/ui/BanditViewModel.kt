package com.cmdzero.bandit.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cmdzero.bandit.ble.BanditBleManager
import com.cmdzero.bandit.ble.ConnectionState
import com.cmdzero.bandit.ble.PacketLogEntry
import com.cmdzero.bandit.ble.RingLiveData
import com.cmdzero.bandit.ble.ScannedRing
import com.cmdzero.bandit.ble.SleepStageSample
import com.cmdzero.bandit.data.BanditPreferences
import com.cmdzero.bandit.data.BanditSettings
import com.cmdzero.bandit.health.HealthConnectManager
import com.cmdzero.bandit.health.HealthSyncOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class SyncLogItem(
    val time: String,
    val records: Int,
    val detail: String
)

class BanditViewModel(app: Application) : AndroidViewModel(app) {
    val bleManager = BanditBleManager(app)
    val healthConnect = HealthConnectManager(app)
    private val prefs = BanditPreferences(app)

    val liveData: StateFlow<RingLiveData> = bleManager.liveData
    val scannedDevices: StateFlow<List<ScannedRing>> = bleManager.scannedDevices
    val packetLog: StateFlow<List<PacketLogEntry>> = bleManager.packetLog

    val settings: StateFlow<BanditSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BanditSettings())

    private val _hcAvailable = MutableStateFlow(healthConnect.isAvailable())
    val hcAvailable: StateFlow<Boolean> = _hcAvailable.asStateFlow()

    private val _hcGranted = MutableStateFlow(false)
    val hcGranted: StateFlow<Boolean> = _hcGranted.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncTime = MutableStateFlow("Not synced yet")
    val lastSyncTime: StateFlow<String> = _lastSyncTime.asStateFlow()

    private val _syncHistory = MutableStateFlow<List<SyncLogItem>>(emptyList())
    val syncHistory: StateFlow<List<SyncLogItem>> = _syncHistory.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val shortTimeFmt = DateTimeFormatter.ofPattern("h:mm a")

    init {
        refreshHealthConnectStatus()
    }

    fun refreshHealthConnectStatus() {
        viewModelScope.launch {
            _hcAvailable.value = healthConnect.isAvailable()
            _hcGranted.value = healthConnect.hasAllPermissions()
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
        viewModelScope.launch {
            delay(2800)
            if (_toastMessage.value == msg) {
                _toastMessage.value = null
            }
        }
    }

    fun startScan() {
        bleManager.startScan()
        showToast("Scanning for Anko / JRing devices…")
    }

    fun stopScan() {
        bleManager.stopScan()
    }

    fun connectToRing(ring: ScannedRing) {
        bleManager.connect(ring.address, ring.name)
        viewModelScope.launch {
            prefs.saveRing(ring.address, ring.name)
        }
        showToast("Connecting to ${ring.name}…")
    }

    fun reconnectSavedRing() {
        val s = settings.value
        val addr = s.savedRingAddress
        if (addr != null) {
            bleManager.connect(addr, s.savedRingName ?: "Anko Ring")
            showToast("Reconnecting to ${s.savedRingName ?: addr}…")
        } else {
            startScan()
        }
    }

    fun disconnectRing() {
        bleManager.disconnect()
        showToast("Ring disconnected")
    }

    fun syncToGoogleNow() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            if (liveData.value.connectionState == ConnectionState.CONNECTED) {
                bleManager.pullAllData()
                delay(1200)
            }
            val s = settings.value
            val result = healthConnect.syncRingData(
                data = liveData.value,
                options = HealthSyncOptions(
                    syncHeartRate = s.syncHeartRate,
                    syncSpo2 = s.syncSpo2,
                    syncSleep = s.syncSleep,
                    syncSteps = s.syncSteps,
                    syncCalories = s.syncCalories
                )
            )
            _isSyncing.value = false
            if (result.success) {
                val nowStr = LocalTime.now().format(shortTimeFmt)
                _lastSyncTime.value = nowStr
                if (result.recordsWritten > 0) {
                    _syncHistory.update { cur ->
                        (listOf(SyncLogItem(nowStr, result.recordsWritten, result.summary)) + cur).take(10)
                    }
                }
                showToast(
                    if (result.recordsWritten > 0) "Synced ${result.recordsWritten} records to Health Connect"
                    else result.summary
                )
            } else {
                showToast(result.summary)
            }
        }
    }

    fun toggleDarkMode() {
        viewModelScope.launch { prefs.setDarkMode(!settings.value.darkMode) }
    }

    fun setAutoHrInterval(minutes: Int) {
        viewModelScope.launch { prefs.setAutoHrInterval(minutes) }
        if (liveData.value.connectionState == ConnectionState.CONNECTED) {
            bleManager.setAutoHrInterval(minutes)
        }
        showToast(if (minutes == 0) "Auto HR set to Off" else "Auto HR set to every ${minutes}m")
    }

    fun setSelfieGesture(enabled: Boolean) {
        viewModelScope.launch { prefs.setSelfieGesture(enabled) }
        if (liveData.value.connectionState == ConnectionState.CONNECTED) {
            bleManager.setSelfieGesture(enabled)
        }
        showToast("Wave-to-shutter ${if (enabled) "enabled" else "disabled"}")
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoReconnect(enabled) }
    }

    fun setMetricUnits(metric: Boolean) {
        viewModelScope.launch { prefs.setMetricUnits(metric) }
    }

    fun setSyncCadence(cadence: String) {
        viewModelScope.launch { prefs.setSyncCadence(cadence) }
        showToast("Google sync cadence: $cadence")
    }

    fun setSyncToggle(key: String, enabled: Boolean) {
        viewModelScope.launch { prefs.setSyncToggle(key, enabled) }
    }

    fun buildExportJson(): String {
        val d = liveData.value
        val totalSleepMin = d.sleepBlocks.size * 15
        val deepMin = d.sleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.DEEP } }
        val lightMin = d.sleepBlocks.sumOf { b -> b.samples.count { it == SleepStageSample.LIGHT } }
        return buildString {
            appendLine("{")
            appendLine("  \"app\": \"Bandit\",")
            appendLine("  \"ring\": \"${d.connectedName ?: settings.value.savedRingName ?: "Unpaired"}\",")
            appendLine("  \"address\": \"${d.connectedAddress ?: settings.value.savedRingAddress ?: ""}\",")
            appendLine("  \"batteryPercent\": ${d.batteryPercent ?: -1},")
            appendLine("  \"heartRateBpm\": ${d.heartRateBpm ?: -1},")
            appendLine("  \"spo2Percent\": ${d.spo2Percent ?: -1},")
            appendLine("  \"steps\": ${d.steps},")
            appendLine("  \"distanceMeters\": ${d.distanceMeters},")
            appendLine("  \"calories\": ${d.calories},")
            appendLine("  \"sleep\": { \"totalMinutes\": $totalSleepMin, \"deepMinutes\": $deepMin, \"lightMinutes\": $lightMin }")
            append("}")
        }
    }

    override fun onCleared() {
        super.onCleared()
        bleManager.disconnect()
    }
}

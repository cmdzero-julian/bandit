package com.cmdzero.bandit.ble

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.cmdzero.bandit.MainActivity
import com.cmdzero.bandit.data.BanditPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight connectedDevice foreground service modeled on Gadgetbridge's DeviceCommunicationService:
 * keeps Bandit's BLE GATT link persistently attached, reacts to Bluetooth adapter toggles,
 * and runs a gentle 15-minute liveness/activity check so steps stay fresh without draining battery.
 */
class BanditBleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var collectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var btReceiverRegistered = false

    private val btStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            val ble = BanditBleHolder.get(this@BanditBleService)
            when (state) {
                BluetoothAdapter.STATE_OFF, BluetoothAdapter.STATE_TURNING_OFF -> {
                    ble.onBluetoothOff()
                }
                BluetoothAdapter.STATE_ON -> {
                    scope.launch {
                        val s = BanditPreferences(this@BanditBleService).settingsFlow.first()
                        val addr = s.savedRingAddress
                        if (addr != null && s.autoReconnect) {
                            ble.connect(addr, s.displayRingName(), autoConnect = true)
                        }
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        runCatching {
            registerReceiver(btStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
            btReceiverRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!hasConnectPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotif = buildNotification(
            ringName = "Anko Ring",
            state = ConnectionState.CONNECTING,
            battery = null,
            steps = 0,
            hr = null
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID,
                    initialNotif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIF_ID, initialNotif)
            }
        }.onFailure {
            stopSelf()
            return START_NOT_STICKY
        }

        val ble = BanditBleHolder.get(this)
        val prefs = BanditPreferences(this)

        scope.launch {
            val s = prefs.settingsFlow.first()
            val addr = s.savedRingAddress
            if (addr != null && s.autoReconnect && ble.liveData.value.connectionState == ConnectionState.DISCONNECTED) {
                ble.connect(addr, s.displayRingName(), autoConnect = true)
            }
        }

        collectJob?.cancel()
        collectJob = scope.launch {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ble.liveData.collect { d ->
                val notif = buildNotification(
                    ringName = d.connectedName ?: "Anko Ring",
                    state = d.connectionState,
                    battery = d.batteryPercent,
                    steps = d.steps,
                    hr = d.heartRateBpm
                )
                mgr.notify(NOTIF_ID, notif)
            }
        }

        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            var lastHeartbeatSteps = ble.liveData.value.steps
            while (isActive) {
                delay(15 * 60 * 1000L)
                ble.refreshActivityIfConnected()
                delay(4000L)
                val live = ble.liveData.value
                val isStill = live.steps == lastHeartbeatSteps
                lastHeartbeatSteps = live.steps
                val s = runCatching { prefs.settingsFlow.first() }.getOrNull()
                if (s != null && s.autoSpo2Enabled &&
                    ble.gattReady.value &&
                    isStill &&
                    !live.measuringHr &&
                    !live.measuringSpo2 &&
                    s.activeWorkoutSport == null &&
                    (live.batteryPercent ?: 100) >= 20
                ) {
                    val nowEpoch = java.time.Instant.now().epochSecond
                    val hour = java.time.LocalTime.now().hour
                    val minIntervalSec = if (hour in 0..5) 4 * 3600L else 6 * 3600L
                    if ((nowEpoch - s.lastAutoSpo2Epoch) >= minIntervalSec) {
                        prefs.setLastAutoSpo2Epoch(nowEpoch)
                        ble.startSpo2Measurement()
                        delay(45_000L)
                        if (ble.liveData.value.measuringSpo2) {
                            ble.stopSpo2Measurement()
                        }
                    }
                }
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        if (btReceiverRegistered) {
            runCatching { unregisterReceiver(btStateReceiver) }
            btReceiverRegistered = false
        }
        heartbeatJob?.cancel()
        collectJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Ring Connection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Bandit persistently attached to your smart ring"
                setShowBadge(false)
            }
            mgr.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(
        ringName: String,
        state: ConnectionState,
        battery: Int?,
        steps: Int,
        hr: Int?
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusTitle = when (state) {
            ConnectionState.CONNECTED -> "$ringName · Connected"
            ConnectionState.CONNECTING -> "$ringName · Connecting…"
            ConnectionState.SCANNING -> "$ringName · Scanning…"
            ConnectionState.DISCONNECTED -> "$ringName · Waiting for ring"
        }

        val parts = mutableListOf<String>()
        battery?.let { parts += "$it%" }
        if (steps > 0) parts += "${String.format("%,d", steps)} steps"
        hr?.let { parts += "$it bpm" }
        val body = if (parts.isNotEmpty()) parts.joinToString(" · ") else "Bluetooth keep-alive active"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(statusTitle)
            .setContentText(body)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "bandit_ble_keepalive"
        private const val NOTIF_ID = 4100
        private const val ACTION_STOP = "com.cmdzero.bandit.action.STOP_BLE_SERVICE"

        fun hasConnectPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun start(context: Context) {
            if (!hasConnectPermission(context)) return
            val intent = Intent(context, BanditBleService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BanditBleService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }
        }
    }
}

package com.cmdzero.bandit.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import com.cmdzero.bandit.health.SleepRemEstimator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentLinkedQueue

data class ScannedRing(
    val name: String,
    val address: String,
    val rssi: Int,
    val isLikelyJRing: Boolean
)

data class PacketLogEntry(
    val direction: String, // "TX" or "RX"
    val time: String,
    val hex: String,
    val note: String
)

enum class ConnectionState {
    DISCONNECTED, SCANNING, CONNECTING, CONNECTED
}

data class RingLiveData(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val connectedName: String? = null,
    val connectedAddress: String? = null,
    val batteryPercent: Int? = null,
    val heartRateBpm: Int? = null,
    val restingHeartRateBpm: Int? = null,
    val hrHistory: List<Int> = emptyList(),
    val storedHrHistory: List<Int> = emptyList(),
    val storedHrTimed: List<Pair<Long, Int>> = emptyList(),
    val spo2Percent: Int? = null,
    val steps: Int = 0,
    val distanceMeters: Int = 0,
    val calories: Int = 0,
    val sleepBlocks: List<DecodedPacket.SleepBlock> = emptyList(),
    val stepBlocks: List<DecodedPacket.StepBlock> = emptyList(),
    val measuringHr: Boolean = false,
    val measuringSpo2: Boolean = false,
    val findingRing: Boolean = false,
    val rssiDbm: Int? = null,
    val lastSyncLabel: String = "Not synced yet"
)

private sealed interface GattOp {
    data class Write(val payload: ByteArray, val note: String) : GattOp
    data object ReadBattery : GattOp
}

@SuppressLint("MissingPermission")
class BanditBleManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _liveData = MutableStateFlow(RingLiveData())
    val liveData: StateFlow<RingLiveData> = _liveData.asStateFlow()

    private val _gattReady = MutableStateFlow(false)
    val gattReady: StateFlow<Boolean> = _gattReady.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<ScannedRing>>(emptyList())
    val scannedDevices: StateFlow<List<ScannedRing>> = _scannedDevices.asStateFlow()

    private val _packetLog = MutableStateFlow<List<PacketLogEntry>>(emptyList())
    val packetLog: StateFlow<List<PacketLogEntry>> = _packetLog.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var batteryChar: BluetoothGattCharacteristic? = null

    // Gadgetbridge-style serialized GATT transaction queue (writes + reads never race)
    private val opQueue = ConcurrentLinkedQueue<GattOp>()
    @Volatile private var opInFlight = false
    private var opWatchdogJob: Job? = null

    private var findJob: Job? = null
    @Volatile private var lastLiveHrMs: Long = 0L
    private var reconnectJob: Job? = null
    @Volatile private var consecutiveDrops: Int = 0
    @Volatile private var userDisconnected = false
    @Volatile private var lastTargetAddress: String? = null
    @Volatile private var lastTargetName: String? = null
    @Volatile private var finderTargetAddress: String? = null

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val addr = device.address ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: "Unknown BLE"
            val serviceUuids = result.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty()
            val hasMfg = result.scanRecord?.getManufacturerSpecificData(JRingProtocol.MANUFACTURER_ID) != null
            val likely = name.contains("RING", ignoreCase = true) ||
                name.contains("ANKO", ignoreCase = true) ||
                name.contains("JRING", ignoreCase = true) ||
                serviceUuids.contains(JRingProtocol.SERVICE_UUID) ||
                serviceUuids.contains(JRingProtocol.ADV_SERVICE_UUID) ||
                hasMfg

            val targetAddr = finderTargetAddress
            if (_liveData.value.findingRing && targetAddr != null && addr.equals(targetAddr, ignoreCase = true)) {
                _liveData.update { it.copy(rssiDbm = result.rssi) }
                if (_liveData.value.connectionState == ConnectionState.SCANNING) {
                    connect(addr, name)
                }
            }

            _scannedDevices.update { current ->
                val map = current.associateBy { it.address }.toMutableMap()
                map[addr] = ScannedRing(name, addr, result.rssi, likely)
                map.values.sortedWith(
                    compareByDescending<ScannedRing> { it.isLikelyJRing }
                        .thenByDescending { it.rssi }
                )
            }
        }
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner ?: return
        _scannedDevices.value = emptyList()
        _liveData.update { it.copy(connectionState = ConnectionState.SCANNING) }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        runCatching { scanner.startScan(null, settings, scanCallback) }
        scope.launch {
            delay(12_000)
            stopScan()
        }
    }

    fun stopScan() {
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        _liveData.update {
            if (it.connectionState == ConnectionState.SCANNING) {
                it.copy(connectionState = ConnectionState.DISCONNECTED)
            } else it
        }
    }

    fun isGattActuallyConnected(): Boolean {
        val g = gatt ?: return false
        val mgr = bluetoothManager ?: return false
        return runCatching {
            mgr.getConnectionState(g.device, BluetoothProfile.GATT) == BluetoothProfile.STATE_CONNECTED
        }.getOrDefault(false)
    }

    fun onBluetoothOff() {
        reconnectJob?.cancel()
        reconnectJob = null
        closeGattInternal()
        _liveData.update {
            it.copy(
                connectionState = ConnectionState.DISCONNECTED,
                measuringHr = false,
                measuringSpo2 = false
            )
        }
        addLog("SYS", "--", "Bluetooth adapter turned off; waiting for adapter")
    }

    fun connect(address: String, displayName: String? = null, autoConnect: Boolean = false) {
        stopScan()
        reconnectJob?.cancel()
        reconnectJob = null
        userDisconnected = false
        lastTargetAddress = address
        lastTargetName = displayName
        closeGattInternal()

        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _liveData.update { it.copy(connectionState = ConnectionState.DISCONNECTED) }
            addLog("SYS", "--", "Bluetooth disabled; deferring connect")
            return
        }

        val device = runCatching { btAdapter.getRemoteDevice(address) }.getOrNull() ?: return
        _liveData.update {
            it.copy(
                connectionState = ConnectionState.CONNECTING,
                connectedName = displayName ?: device.name ?: "Anko Ring",
                connectedAddress = address
            )
        }
        gatt = device.connectGatt(context, autoConnect, gattCallback, BluetoothDevice.TRANSPORT_LE)

        // If direct connect hangs (> 12s), fall back to passive autoConnect so Android latches as soon as the ring advertises
        if (!autoConnect) {
            reconnectJob = scope.launch {
                delay(12_000)
                if (!userDisconnected && _liveData.value.connectionState == ConnectionState.CONNECTING) {
                    addLog("SYS", "--", "Direct BLE timeout; switching to persistent autoConnect")
                    connect(address, displayName, autoConnect = true)
                }
            }
        }
    }

    private fun closeGattInternal() {
        opWatchdogJob?.cancel()
        opWatchdogJob = null
        opQueue.clear()
        opInFlight = false
        _gattReady.value = false
        writeChar = null
        batteryChar = null
        runCatching { gatt?.close() }
        gatt = null
    }

    fun disconnect() {
        userDisconnected = true
        consecutiveDrops = 0
        reconnectJob?.cancel()
        reconnectJob = null
        findJob?.cancel()
        findJob = null
        finderTargetAddress = null
        closeGattInternal()
        _liveData.update {
            it.copy(
                connectionState = ConnectionState.DISCONNECTED,
                measuringHr = false,
                measuringSpo2 = false,
                findingRing = false
            )
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                consecutiveDrops = 0
                reconnectJob?.cancel()
                reconnectJob = null
                _liveData.update { it.copy(connectionState = ConnectionState.CONNECTED) }
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (g == gatt) {
                    closeGattInternal()
                } else {
                    runCatching { g.close() }
                }
                _liveData.update {
                    it.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        measuringHr = false,
                        measuringSpo2 = false
                    )
                }
                val addr = lastTargetAddress
                if (!userDisconnected && addr != null && adapter?.isEnabled == true) {
                    consecutiveDrops++
                    // Back off gently on repeated status=133 / link drops (2.5s -> 5s -> 10s -> 15s cap)
                    val backoffMs = when {
                        consecutiveDrops <= 1 -> 2_500L
                        consecutiveDrops == 2 -> 5_000L
                        consecutiveDrops == 3 -> 10_000L
                        else -> 15_000L
                    }
                    reconnectJob?.cancel()
                    reconnectJob = scope.launch {
                        delay(backoffMs)
                        if (!userDisconnected && _liveData.value.connectionState == ConnectionState.DISCONNECTED) {
                            addLog("SYS", "--", "BLE dropped (status=$status); auto-reconnecting…")
                            connect(addr, lastTargetName, autoConnect = true)
                        }
                    }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val mainService = g.getService(JRingProtocol.SERVICE_UUID)
            writeChar = mainService?.getCharacteristic(JRingProtocol.WRITE_CHAR_UUID)
            val notifyChar = mainService?.getCharacteristic(JRingProtocol.NOTIFY_CHAR_UUID)

            batteryChar = g.getService(JRingProtocol.BATTERY_SERVICE_UUID)
                ?.getCharacteristic(JRingProtocol.BATTERY_LEVEL_CHAR_UUID)

            if (notifyChar != null) {
                g.setCharacteristicNotification(notifyChar, true)
                val cccd = notifyChar.getDescriptor(JRingProtocol.CCCD_UUID)
                if (cccd != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        g.writeDescriptor(cccd)
                    }
                    return
                }
            }
            runStartupSequence()
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (descriptor.uuid == JRingProtocol.CCCD_UUID) {
                runStartupSequence()
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                @Suppress("DEPRECATION")
                handleCharacteristicRead(characteristic, characteristic.value ?: ByteArray(0))
            }
            finishCurrentOp()
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _liveData.update { it.copy(rssiDbm = rssi) }
            }
        }

        override fun onCharacteristicRead(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                handleCharacteristicRead(characteristic, value)
            }
            finishCurrentOp()
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            finishCurrentOp()
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            handleNotify(value)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleNotify(value)
        }
    }

    private fun handleCharacteristicRead(char: BluetoothGattCharacteristic, value: ByteArray) {
        if (char.uuid == JRingProtocol.BATTERY_LEVEL_CHAR_UUID && value.isNotEmpty()) {
            val raw = value[0].toInt() and 0xFF
            if (raw > 100) {
                addLog("RX", JRingProtocol.toHex(value), "Battery Service invalid ($raw%) ignored")
                return
            }
            val prev = _liveData.value.batteryPercent
            // A ring actively connected & answering BLE cannot physically be dead (0%).
            // Sudden drop from >15% straight to 0% is a transient LED/ADC voltage sag; ignore it.
            // If genuinely drained low (prev <= 15% or unknown), clamp to 1% while still alive.
            val sanitized = when {
                raw in 1..100 -> raw
                prev != null && prev > 15 -> {
                    addLog("RX", JRingProtocol.toHex(value), "Battery Service 0% (transient sag; keeping $prev%)")
                    return
                }
                else -> 1
            }
            _liveData.update { it.copy(batteryPercent = sanitized) }
            val note = if (raw == 0) "Battery Service 0% (ring still on → 1%)" else "Battery Service $sanitized%"
            addLog("RX", JRingProtocol.toHex(value), note)
        }
    }

    private fun runStartupSequence() {
        _gattReady.value = true
        scope.launch {
            delay(250)
            enqueue(JRingProtocol.statusPacket(), "Query ring status")
            delay(250)
            enqueue(JRingProtocol.timeSyncPacket(), "Sync phone clock")
            delay(250)
            enqueue(JRingProtocol.localePacket(), "Set locale en-US")
            delay(250)
            enqueue(JRingProtocol.autoHrSchedulePacket(enabled = true, intervalMinutes = 10), "Ensure 10m Auto HR schedule")
            delay(300)
            enqueue(JRingProtocol.activityQueryPacket(), "Pull daily steps & burn")
            delay(650)
            enqueue(JRingProtocol.sleepHistoryQueryPacket(0), "Pull today sleep & 15m steps (0x10 d0)")
            delay(1800)
            enqueue(JRingProtocol.sleepHistoryQueryPacket(1), "Pull yesterday pre-midnight sleep (0x10 d1)")
            delay(1600)
            enqueue(JRingProtocol.hrHistoryQueryPacket(), "Pull stored HR history (0x16)")
            delay(1200)
            enqueueBatteryRead()
        }
    }

    fun hydrateCachedStats(
        name: String?,
        address: String?,
        battery: Int?,
        hr: Int?,
        rhr: Int?,
        spo2: Int?,
        steps: Int,
        distMeters: Int,
        calories: Int,
        sleepBlocks: List<DecodedPacket.SleepBlock> = emptyList(),
        storedHrTimed: List<Pair<Long, Int>> = emptyList(),
        stepBlocks: List<DecodedPacket.StepBlock> = emptyList(),
        isSameDay: Boolean = true
    ) {
        _liveData.update { cur ->
            val hydratedTimed = if (cur.storedHrTimed.isEmpty() && storedHrTimed.isNotEmpty()) storedHrTimed else cur.storedHrTimed
            val hydratedHist = if (cur.storedHrHistory.isEmpty() && hydratedTimed.isNotEmpty()) {
                hydratedTimed.map { it.second }
            } else {
                cur.storedHrHistory
            }
            cur.copy(
                connectedName = cur.connectedName ?: name,
                connectedAddress = cur.connectedAddress ?: address,
                batteryPercent = cur.batteryPercent ?: battery?.takeIf { it in 1..100 },
                heartRateBpm = cur.heartRateBpm ?: hr,
                restingHeartRateBpm = cur.restingHeartRateBpm ?: rhr,
                spo2Percent = cur.spo2Percent ?: spo2,
                steps = if (isSameDay) maxOf(cur.steps, steps) else cur.steps,
                distanceMeters = if (isSameDay) maxOf(cur.distanceMeters, distMeters) else cur.distanceMeters,
                calories = if (isSameDay) maxOf(cur.calories, calories) else cur.calories,
                sleepBlocks = if (cur.sleepBlocks.isEmpty() && sleepBlocks.isNotEmpty()) sleepBlocks else cur.sleepBlocks,
                storedHrTimed = hydratedTimed,
                storedHrHistory = hydratedHist,
                stepBlocks = if (cur.stepBlocks.isEmpty() && stepBlocks.isNotEmpty()) stepBlocks else cur.stepBlocks
            )
        }
    }

    fun pullAllData() {
        if (_liveData.value.connectionState != ConnectionState.CONNECTED) return
        if (!isGattActuallyConnected()) {
            val addr = lastTargetAddress ?: _liveData.value.connectedAddress
            addLog("SYS", "--", "Stale GATT link detected; reconnecting…")
            if (addr != null) connect(addr, lastTargetName, autoConnect = false)
            return
        }
        scope.launch {
            enqueue(JRingProtocol.timeSyncPacket(), "Sync ring clock")
            delay(250)
            enqueue(JRingProtocol.activityQueryPacket(), "Pull daily activity")
            delay(600)
            enqueue(JRingProtocol.sleepHistoryQueryPacket(0), "Pull today sleep & 15m steps (0x10 d0)")
            delay(1600)
            enqueue(JRingProtocol.sleepHistoryQueryPacket(1), "Pull yesterday pre-midnight sleep (0x10 d1)")
            delay(1400)
            enqueue(JRingProtocol.hrHistoryQueryPacket(), "Pull stored HR history (0x16)")
            delay(1000)
            enqueueBatteryRead()
        }
    }

    /**
     * Lightweight periodic heartbeat from BanditBleService: verifies the OS GATT link is still alive
     * and refreshes today's steps/battery without heavy history pulls; recovers zombie links automatically.
     */
    fun refreshActivityIfConnected() {
        val state = _liveData.value.connectionState
        if (state == ConnectionState.CONNECTED) {
            if (!isGattActuallyConnected()) {
                val addr = lastTargetAddress ?: _liveData.value.connectedAddress
                addLog("SYS", "--", "Heartbeat caught dead GATT link; re-attaching…")
                if (addr != null) connect(addr, lastTargetName, autoConnect = true)
            } else if (_gattReady.value) {
                enqueue(JRingProtocol.activityQueryPacket(), "Keep-alive activity poll")
                enqueueBatteryRead()
            }
        }
    }

    fun syncClock() {
        enqueue(JRingProtocol.timeSyncPacket(), "Sync phone clock")
    }

    fun startLiveHeartRate() {
        _liveData.update { it.copy(measuringHr = true) }
        enqueue(JRingProtocol.liveHrStartPacket(), "Start live Heart Rate")
        scope.launch {
            delay(32_000)
            if (_liveData.value.measuringHr) {
                stopLiveHeartRate()
            }
        }
    }

    fun stopLiveHeartRate() {
        _liveData.update { it.copy(measuringHr = false) }
        enqueue(JRingProtocol.liveHrStopPacket(), "Stop live Heart Rate")
    }

    fun startSpo2Measurement() {
        _liveData.update { it.copy(measuringSpo2 = true) }
        enqueue(JRingProtocol.spo2Packet(true), "Start SpO₂ scan")
        scope.launch {
            delay(42_000)
            if (_liveData.value.measuringSpo2) {
                stopSpo2Measurement()
            }
        }
    }

    fun stopSpo2Measurement() {
        _liveData.update { it.copy(measuringSpo2 = false) }
        enqueue(JRingProtocol.spo2Packet(false), "Stop SpO₂ scan")
    }

    fun startFindingRing(savedAddress: String? = null) {
        findJob?.cancel()
        finderTargetAddress = savedAddress ?: _liveData.value.connectedAddress
        _liveData.update { it.copy(findingRing = true) }

        if (_liveData.value.connectionState != ConnectionState.CONNECTED && finderTargetAddress != null) {
            startScan()
        }

        findJob = scope.launch {
            var tick = 0
            while (isActive && _liveData.value.findingRing) {
                if (_liveData.value.connectionState == ConnectionState.CONNECTED) {
                    runCatching { gatt?.readRemoteRssi() }
                    if (tick % 4 == 0) {
                        enqueue(JRingProtocol.findRingPacket(0x0a), "Find My Ring continuous blink")
                    }
                    tick++
                }
                delay(750)
            }
        }
    }

    fun stopFindingRing() {
        findJob?.cancel()
        findJob = null
        finderTargetAddress = null
        if (_liveData.value.connectionState == ConnectionState.SCANNING) {
            stopScan()
        }
        _liveData.update { it.copy(findingRing = false) }
    }

    fun setAutoHrInterval(intervalMinutes: Int) {
        val enabled = intervalMinutes > 0
        val effective = if (enabled) intervalMinutes else 30
        enqueue(
            JRingProtocol.autoHrSchedulePacket(enabled = enabled, intervalMinutes = effective),
            if (enabled) "Auto HR every ${intervalMinutes}m" else "Auto HR disabled"
        )
    }

    fun setSelfieGesture(enabled: Boolean) {
        enqueue(
            JRingProtocol.selfieModePacket(enabled),
            "Wave-to-shutter ${if (enabled) "ON" else "OFF"}"
        )
    }

    private fun enqueue(payload: ByteArray, note: String) {
        opQueue.add(GattOp.Write(payload, note))
        drainQueue()
    }

    private fun enqueueBatteryRead() {
        if (batteryChar == null) return
        opQueue.add(GattOp.ReadBattery)
        drainQueue()
    }

    private fun finishCurrentOp() {
        opWatchdogJob?.cancel()
        opWatchdogJob = null
        opInFlight = false
        drainQueue()
    }

    private fun drainQueue() {
        if (opInFlight) return
        val g = gatt ?: return
        val next = opQueue.poll() ?: return
        opInFlight = true

        val ok = when (next) {
            is GattOp.Write -> {
                val ch = writeChar
                if (ch == null) {
                    false
                } else {
                    addLog("TX", JRingProtocol.toHex(next.payload), next.note)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        g.writeCharacteristic(ch, next.payload, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                            android.bluetooth.BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        ch.value = next.payload
                        @Suppress("DEPRECATION")
                        ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                        @Suppress("DEPRECATION")
                        g.writeCharacteristic(ch)
                    }
                }
            }
            is GattOp.ReadBattery -> {
                val ch = batteryChar
                if (ch == null) false else runCatching { g.readCharacteristic(ch) }.getOrDefault(false)
            }
        }

        if (!ok) {
            opInFlight = false
            scope.launch {
                delay(120)
                drainQueue()
            }
            return
        }

        // Per-operation watchdog: never let a lost GATT callback wedge the queue forever
        opWatchdogJob?.cancel()
        opWatchdogJob = scope.launch {
            delay(4_000)
            if (opInFlight) {
                addLog("SYS", "--", "GATT op timed out; recovering queue")
                opInFlight = false
                if (!isGattActuallyConnected()) {
                    val addr = lastTargetAddress ?: _liveData.value.connectedAddress
                    if (!userDisconnected && addr != null) {
                        connect(addr, lastTargetName, autoConnect = true)
                    }
                } else {
                    drainQueue()
                }
            }
        }
    }

    private fun handleNotify(value: ByteArray) {
        val decoded = JRingProtocol.decode(value)
        val note = when (decoded) {
            is DecodedPacket.Battery -> {
                if (decoded.percent in 1..100) {
                    _liveData.update { it.copy(batteryPercent = decoded.percent) }
                    "Battery ${decoded.percent}%"
                } else {
                    "Battery invalid (${decoded.percent}%) ignored"
                }
            }
            is DecodedPacket.Activity -> {
                _liveData.update {
                    it.copy(
                        steps = decoded.steps,
                        distanceMeters = decoded.distanceMeters,
                        calories = decoded.calories
                    )
                }
                "Activity: ${decoded.steps} steps, ${decoded.distanceMeters}m, ${decoded.calories} kcal"
            }
            is DecodedPacket.LiveHeartRate -> {
                lastLiveHrMs = System.currentTimeMillis()
                val zone = java.time.ZoneId.systemDefault()
                val nowInst = java.time.Instant.now()
                val ringLocalNow = ((nowInst.epochSecond + zone.rules.getOffset(nowInst).totalSeconds) / 60L) * 60L
                _liveData.update { cur ->
                    val updated = (cur.hrHistory + decoded.bpm).takeLast(32)
                    val timedMap = cur.storedHrTimed.toMap().toMutableMap()
                    if (decoded.bpm in 35..220) {
                        timedMap[ringLocalNow] = decoded.bpm
                    }
                    val sortedTimed = timedMap.entries.sortedBy { it.key }.takeLast(288).map { it.key to it.value }
                    val histBpms = if (sortedTimed.isNotEmpty()) sortedTimed.map { it.second } else updated
                    cur.copy(
                        heartRateBpm = decoded.bpm,
                        hrHistory = updated,
                        storedHrTimed = sortedTimed,
                        storedHrHistory = histBpms,
                        restingHeartRateBpm = computeRestingHr(histBpms)
                    )
                }
                "Live HR: ${decoded.bpm} bpm"
            }
            is DecodedPacket.HrHistoryChunk -> {
                val bpm = decoded.bpmSamples.firstOrNull()
                if (bpm != null) {
                    _liveData.update { cur ->
                        val timedMap = cur.storedHrTimed.toMap().toMutableMap()
                        if (decoded.ringEpochSec > 0L) {
                            timedMap[decoded.ringEpochSec] = bpm
                        }
                        val sortedTimed = timedMap.entries.sortedBy { it.key }.takeLast(288).map { it.key to it.value }
                        val histBpms = if (sortedTimed.isNotEmpty()) sortedTimed.map { it.second } else (cur.storedHrHistory + bpm).takeLast(288)
                        val merged = (cur.hrHistory + bpm).takeLast(64)
                        val enrichedSleep = SleepRemEstimator.enrichWithEstimatedRem(cur.sleepBlocks, sortedTimed)
                        val latestStoredBpm = sortedTimed.lastOrNull()?.second ?: bpm
                        val recentLive = (System.currentTimeMillis() - lastLiveHrMs) < 90_000L
                        val refreshedHr = if (recentLive && cur.heartRateBpm != null) cur.heartRateBpm else latestStoredBpm
                        cur.copy(
                            heartRateBpm = refreshedHr,
                            hrHistory = merged,
                            storedHrHistory = histBpms,
                            storedHrTimed = sortedTimed,
                            restingHeartRateBpm = computeRestingHr(histBpms.ifEmpty { merged }),
                            sleepBlocks = enrichedSleep
                        )
                    }
                }
                "Stored HR: ${bpm ?: "—"} bpm"
            }
            is DecodedPacket.LiveHrComplete -> {
                _liveData.update { it.copy(measuringHr = false) }
                "Live HR complete"
            }
            is DecodedPacket.Spo2Progress -> "SpO₂ measuring…"
            is DecodedPacket.Spo2Result -> {
                _liveData.update { it.copy(spo2Percent = decoded.percent, measuringSpo2 = false) }
                "SpO₂ result: ${decoded.percent}%"
            }
            is DecodedPacket.Spo2Complete -> {
                _liveData.update { it.copy(measuringSpo2 = false) }
                "SpO₂ complete"
            }
            is DecodedPacket.SleepBlock -> {
                _liveData.update { cur ->
                    val existing = cur.sleepBlocks.associateBy { it.ringEpochSec }.toMutableMap()
                    existing[decoded.ringEpochSec] = decoded
                    val enrichedSleep = SleepRemEstimator.enrichWithEstimatedRem(
                        existing.values.sortedBy { it.ringEpochSec },
                        cur.storedHrTimed
                    )
                    cur.copy(sleepBlocks = enrichedSleep)
                }
                val deep = decoded.samples.count { it == SleepStageSample.DEEP }
                val light = decoded.samples.count { it == SleepStageSample.LIGHT }
                "Sleep 15m block (Deep ${deep}m, Light ${light}m)"
            }
            is DecodedPacket.StepBlock -> {
                _liveData.update { cur ->
                    val existing = cur.stepBlocks.associateBy { it.ringEpochSec }.toMutableMap()
                    existing[decoded.ringEpochSec] = decoded
                    cur.copy(stepBlocks = existing.values.sortedBy { it.ringEpochSec }.takeLast(288))
                }
                "Step 15m block (${decoded.steps} steps)"
            }
            is DecodedPacket.SelfieTrigger -> "Wave-to-shutter event"
            is DecodedPacket.Ack -> decoded.note
            is DecodedPacket.Unknown -> decoded.note
        }
        addLog("RX", JRingProtocol.toHex(value), note)
    }

    private fun computeRestingHr(samples: List<Int>): Int? {
        val valid = samples.filter { it in 40..120 }.sorted()
        if (valid.isEmpty()) return null
        // 15th percentile of quiet HR samples approximates resting baseline without single-outlier skew
        val idx = ((valid.size - 1) * 0.15).toInt().coerceIn(0, valid.lastIndex)
        return valid[idx]
    }

    private fun addLog(dir: String, hex: String, note: String) {
        val ts = LocalTime.now().format(timeFmt)
        _packetLog.update { cur ->
            (listOf(PacketLogEntry(dir, ts, hex, note)) + cur).take(100)
        }
    }
}

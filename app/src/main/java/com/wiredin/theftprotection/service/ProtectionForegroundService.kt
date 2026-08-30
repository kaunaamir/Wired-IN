package com.wiredin.theftprotection.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.wiredin.theftprotection.MainActivity
import com.wiredin.theftprotection.R
import com.wiredin.theftprotection.alarm.AntiTheftAlarmManager
import com.wiredin.theftprotection.bluetooth.BluetoothRepository
import com.wiredin.theftprotection.bluetooth.LinkState
import com.wiredin.theftprotection.bluetooth.SignalSourceSelector
import com.wiredin.theftprotection.calibration.CalibrationEngine
import com.wiredin.theftprotection.findmyearbud.FindMyEarbudEngine
import com.wiredin.theftprotection.persistence.AppPreferences
import com.wiredin.theftprotection.proximity.ProximityEngine
import com.wiredin.theftprotection.protection.ProtectionState
import com.wiredin.theftprotection.protection.ProtectionStateMachine
import com.wiredin.theftprotection.protection.toBondedStatus
import com.wiredin.theftprotection.signal.SignalMapper
import com.wiredin.theftprotection.signal.SignalProcessor
import com.wiredin.theftprotection.util.hasBluetoothConnectPermission
import com.wiredin.theftprotection.util.hasNotificationPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ProtectionForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var bluetoothRepository: BluetoothRepository
    private lateinit var preferences: AppPreferences
    private lateinit var alarmManager: AntiTheftAlarmManager
    private lateinit var findMyEarbudEngine: FindMyEarbudEngine

    private val signalProcessor = SignalProcessor()
    private val calibrationEngine = CalibrationEngine()
    private val proximityEngine = ProximityEngine()
    private val stateMachine = ProtectionStateMachine()

    private var signalSource: SignalSourceSelector? = null
    private var selectedDevice: BluetoothDevice? = null
    private var protectionEnabled = false
    private var calibrationData: com.wiredin.theftprotection.calibration.CalibrationData? = null
    private var disconnectTickerJob: Job? = null
    private var lastKnownLink: LinkState = LinkState.UNKNOWN

    // Real Classic/A2DP-audio connection state (independent of BLE/GATT) - this is what
    // "Connected"/"Disconnected" in the UI and disconnect-based theft evidence are based on,
    // since most TWS earbuds connect for audio over Classic Bluetooth, not BLE.
    private var classicLinkState: LinkState = LinkState.UNKNOWN
    private var calibrationStartedAtMillis: Long = 0L
    private var deviceScopeJob: Job? = null

    // Guarantees only ONE attachDevice() body ever runs at a time, no matter which of the
    // (potentially multiple, legitimately independent) trigger points calls it, or how
    // close together they fire - e.g. the one-time cold-start restore and a fresh device
    // selection command can genuinely overlap if a person picks a device right as the
    // service is starting. Rather than trying to enumerate and coordinate every possible
    // caller by hand, this makes the function itself safe against concurrent invocation:
    // a second call simply waits for the first to finish before it starts, so whichever
    // selection is genuinely the most recent always ends up as the final, correctly
    // published state instead of racing and potentially losing to a stale one.
    private val attachDeviceMutex = Mutex()

    override fun onCreate() {
        super.onCreate()
        bluetoothRepository = BluetoothRepository(applicationContext)
        preferences = AppPreferences(applicationContext)
        alarmManager = AntiTheftAlarmManager(applicationContext)
        findMyEarbudEngine = FindMyEarbudEngine(applicationContext)

        createNotificationChannels()
        try {
            startForeground(NOTIFICATION_ID, buildNotification(ProtectionState.IDLE))
        } catch (e: Exception) {
            // Starting a connectedDevice-type foreground service without the Bluetooth
            // permission already granted (or on OEMs with extra restrictions) throws here
            // on modern Android. Stop cleanly instead of letting this crash the whole app.
            stopSelf()
            return
        }
        ProtectionServiceBus.setServiceRunning(true)

        observeCommands()
        observeStateMachine()
        observeAlarmManager()
        observeFindMyEarbud()
        startDisconnectTicker()

        // Restore a previously-selected device ONCE, on cold service start (e.g. after a
        // reboot or process restart) - deliberately NOT an ongoing .collect{}. All FUTURE
        // device-selection changes are already handled explicitly by observeCommands()'s
        // SetSelectedDevice branch below. Having both a live collector on this same
        // preference AND an explicit call in the command handler meant every device
        // selection fired attachDevice() twice, concurrently, through two different code
        // paths - the second call's deviceScopeJob?.cancel() would race with and kill the
        // first call's still-in-flight connection check/listener setup, and whichever call
        // happened to finish last would silently overwrite the other's published result.
        // That race was the actual cause of "shows disconnected" being unreliable/wrong -
        // not the underlying Bluetooth profile APIs, which were already correct.
        serviceScope.launch {
            val savedAddress = preferences.selectedDeviceAddress.first()
            if (savedAddress != null) {
                attachDevice(savedAddress)
            }
        }
        serviceScope.launch {
            preferences.protectionEnabled.collect { enabled ->
                if (enabled && !protectionEnabled) beginProtection()
                if (!enabled && protectionEnabled) endProtection()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        ProtectionServiceBus.setServiceRunning(false)
        disconnectTickerJob?.cancel()
        signalSource?.stop()
        alarmManager.stop()
        findMyEarbudEngine.stop()
    }

    // ---------------------------------------------------------------------
    // Command handling
    // ---------------------------------------------------------------------

    private fun observeCommands() {
        ProtectionServiceBus.commands.onEach { command ->
            when (command) {
                is ServiceCommand.SetSelectedDevice -> {
                    preferences.setSelectedDevice(command.address)
                    attachDevice(command.address)
                }
                ServiceCommand.EnableProtection -> {
                    preferences.setProtectionEnabled(true)
                }
                ServiceCommand.DisableProtection -> {
                    preferences.setProtectionEnabled(false)
                }
                ServiceCommand.StartFindMyEarbud -> findMyEarbudEngine.start()
                ServiceCommand.StopFindMyEarbud -> findMyEarbudEngine.stop()
                ServiceCommand.DismissAlarm -> {
                    alarmManager.stop()
                    stateMachine.reset()
                    if (protectionEnabled) stateMachine.calibrationComplete()
                    proximityEngine.reset()
                }
                ServiceCommand.RefreshDevices -> publishState()
            }
        }.launchIn(serviceScope)
    }

    // ---------------------------------------------------------------------
    // Device attach / detach
    // ---------------------------------------------------------------------

    private suspend fun attachDevice(address: String) = attachDeviceMutex.withLock {
        attachDeviceLocked(address)
    }

    private suspend fun attachDeviceLocked(address: String) {
        android.util.Log.d("WiredIn.BT", "attachDeviceLocked: START address=$address")
        signalSource?.stop()
        deviceScopeJob?.cancel()
        val childJob = Job(serviceScope.coroutineContext[Job])
        deviceScopeJob = childJob
        val deviceScope = CoroutineScope(serviceScope.coroutineContext + childJob)

        val device = bluetoothRepository.deviceByAddress(address)
        selectedDevice = device
        if (device == null) {
            publishState()
            return
        }
        signalProcessor.reset()
        calibrationEngine.reset()
        proximityEngine.reset()
        calibrationData = null

        // Check the REAL connection state immediately - don't wait on a broadcast that may
        // have already fired before we started listening.
        val audioConnected = bluetoothRepository.isDeviceConnected(device)
        classicLinkState = if (audioConnected) LinkState.CONNECTED else LinkState.DISCONNECTED
        android.util.Log.d("WiredIn.BT", "attachDeviceLocked: address=$address audioConnected=$audioConnected classicLinkState=$classicLinkState")
        val now0 = System.currentTimeMillis()
        stateMachine.onLinkStateChanged(classicLinkState, now0)
        publishState()

        // Keep it updated in real time via ACL broadcasts.
        bluetoothRepository.observeConnectionState(address).onEach { link ->
            classicLinkState = link
            val now = System.currentTimeMillis()
            stateMachine.onLinkStateChanged(link, now)
            if (link == LinkState.CONNECTED) proximityEngine.applyReconnectionRecovery()
            publishState()
        }.launchIn(deviceScope)

        val source = SignalSourceSelector(applicationContext, device)
        signalSource = source

        source.rssiSamples().onEach { raw ->
            val filtered = signalProcessor.process(raw)
            onFilteredSignal(filtered)
        }.launchIn(deviceScope)

        // The signal source's own linkState (GATT/BLE) is informational only now - it does
        // NOT drive "Connected"/"Disconnected" in the UI, since that would be wrong for
        // Classic-only TWS devices with no BLE presence.
        source.linkState().onEach { lastKnownLink = it }.launchIn(deviceScope)

        source.activeType.onEach { publishState() }.launchIn(deviceScope)

        source.start()
        publishState()

        if (protectionEnabled) beginCalibrationIfNeeded()
    }

    private fun onFilteredSignal(filtered: com.wiredin.theftprotection.signal.FilteredSignal) {
        findMyEarbudEngine.onSignal(filtered)

        if (stateMachine.state.value == ProtectionState.CALIBRATING) {
            calibrationEngine.addSample(filtered.filteredRssi)
            publishState()
            if (calibrationEngine.isComplete) {
                val data = calibrationEngine.finalizeCalibration(System.currentTimeMillis())
                if (data != null) {
                    calibrationData = data
                    serviceScope.launch { preferences.saveCalibration(data) }
                    stateMachine.calibrationComplete()
                } else {
                    stateMachine.markError()
                }
            }
            return
        }

        val baseline = calibrationData ?: return
        val evaluation = proximityEngine.evaluate(filtered, baseline)
        stateMachine.onProximityEvaluation(evaluation, System.currentTimeMillis())
        publishState(filtered = filtered, evaluation = evaluation, baseline = baseline)
    }

    // ---------------------------------------------------------------------
    // Protection lifecycle
    // ---------------------------------------------------------------------

    private fun beginProtection() {
        protectionEnabled = true
        if (selectedDevice == null) {
            publishState()
            return
        }
        beginCalibrationIfNeeded()
    }

    private fun beginCalibrationIfNeeded() {
        serviceScope.launch {
            val existing = preferences.loadCalibration()
            if (existing != null) {
                calibrationData = existing
                stateMachine.calibrationComplete()
            } else {
                calibrationEngine.reset()
                calibrationStartedAtMillis = System.currentTimeMillis()
                stateMachine.beginCalibration()
            }
            publishState()
        }
    }

    private fun endProtection() {
        protectionEnabled = false
        stateMachine.reset()
        proximityEngine.reset()
        alarmManager.stop()
        publishState()
    }

    private fun startDisconnectTicker() {
        disconnectTickerJob = serviceScope.launch {
            var idleSinceMillis: Long? = null
            while (true) {
                kotlinx.coroutines.delay(1000)
                stateMachine.tickDisconnectionCheck(System.currentTimeMillis())

                // If calibration has been running for too long with zero samples collected,
                // the signal source genuinely can't provide live RSSI for this device (common
                // for Classic-only TWS with no BLE presence) - report that honestly instead
                // of leaving the UI stuck on "Learning normal signal range..." forever.
                if (stateMachine.state.value == ProtectionState.CALIBRATING &&
                    calibrationEngine.progress == 0f &&
                    calibrationStartedAtMillis > 0L &&
                    System.currentTimeMillis() - calibrationStartedAtMillis > CALIBRATION_TIMEOUT_MILLIS
                ) {
                    stateMachine.markUnsupported()
                    publishState()
                }

                // Self-stop the foreground service once nothing needs it anymore, so the
                // persistent notification only exists while protection or Find My Earbud
                // is genuinely active, per the foreground-service usage requirements.
                val nothingActive = !protectionEnabled &&
                    findMyEarbudEngine.state.value == com.wiredin.theftprotection.findmyearbud.FindEarbudState.IDLE &&
                    !alarmManager.isAlarming.value
                if (nothingActive) {
                    if (idleSinceMillis == null) idleSinceMillis = System.currentTimeMillis()
                    if (System.currentTimeMillis() - idleSinceMillis!! > 5000) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                } else {
                    idleSinceMillis = null
                }
            }
        }
    }

    // ---------------------------------------------------------------------
    // Reactive glue: state machine -> alarm, service -> notification/bus
    // ---------------------------------------------------------------------

    private fun observeStateMachine() {
        stateMachine.state.onEach { state ->
            if (state == ProtectionState.ALARM) {
                alarmManager.start()
            } else if (alarmManager.isAlarming.value) {
                alarmManager.stop()
            }
            updateNotification(state)
            publishState()
        }.launchIn(serviceScope)
    }

    private fun observeAlarmManager() {
        alarmManager.isAlarming.onEach { publishState() }.launchIn(serviceScope)
    }

    private fun observeFindMyEarbud() {
        findMyEarbudEngine.state.onEach { publishState() }.launchIn(serviceScope)
    }

    private fun publishState(
        filtered: com.wiredin.theftprotection.signal.FilteredSignal? = null,
        evaluation: com.wiredin.theftprotection.proximity.ProximityEvaluation? = null,
        baseline: com.wiredin.theftprotection.calibration.CalibrationData? = null
    ) {
        val device = selectedDevice
        val deviceInfo = device?.let {
            bluetoothRepository.toDeviceInfo(it, classicLinkState == LinkState.CONNECTED)
        }
        val filteredRssi = filtered?.filteredRssi
        val quality = filteredRssi?.let { SignalMapper.qualityFor(it) } ?: com.wiredin.theftprotection.bluetooth.SignalQuality.UNKNOWN
        val percentage = filteredRssi?.let { SignalMapper.percentageFor(it) }
        val measuredPower = baseline?.let { -59.0 } ?: -59.0
        val distance = filteredRssi?.let { SignalMapper.approximateDistanceMeters(it, measuredPower) }

        val currentState = stateMachine.state.value
        val monitoringState = MonitoringState(
            protectionState = currentState,
            protectionEnabled = protectionEnabled,
            device = deviceInfo,
            isConnected = classicLinkState == LinkState.CONNECTED,
            filteredRssi = filteredRssi,
            signalPercentage = percentage,
            signalQuality = quality,
            approximateDistanceMeters = distance,
            bondedStatus = currentState.toBondedStatus(),
            calibrationProgress = calibrationEngine.progress,
            activeSignalSourceDescription = signalSource?.description,
            findEarbudState = findMyEarbudEngine.state.value,
            bluetoothEnabled = bluetoothRepository.isBluetoothEnabled(),
            permissionsGranted = applicationContext.hasBluetoothConnectPermission(),
            errorMessage = if (currentState == ProtectionState.ERROR) "Calibration failed - try again" else null
        )
        ProtectionServiceBus.publish(monitoringState)
    }

    // ---------------------------------------------------------------------
    // Notifications
    // ---------------------------------------------------------------------

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val monitoring = NotificationChannel(
            CHANNEL_MONITORING, getString(R.string.notification_channel_protection),
            NotificationManager.IMPORTANCE_LOW
        )
        val alarm = NotificationChannel(
            CHANNEL_ALARM, getString(R.string.notification_channel_alarm),
            NotificationManager.IMPORTANCE_HIGH
        )
        manager.createNotificationChannel(monitoring)
        manager.createNotificationChannel(alarm)
    }

    private fun buildNotification(state: ProtectionState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val channel = if (state == ProtectionState.ALARM) CHANNEL_ALARM else CHANNEL_MONITORING
        val text = statusText(state)
        return NotificationCompat.Builder(this, channel)
            .setContentTitle("WIRED IN")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(if (state == ProtectionState.ALARM) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun statusText(state: ProtectionState): String = when (state) {
        ProtectionState.IDLE -> "Protection disabled"
        ProtectionState.CALIBRATING -> "Learning normal signal range…"
        ProtectionState.PROTECTED -> "Monitoring - status: Safe"
        ProtectionState.POSSIBLE_SEPARATION -> "Possible separation detected"
        ProtectionState.WARNING -> "Warning: signal deteriorating"
        ProtectionState.SUSPICIOUS -> "Suspicious separation detected"
        ProtectionState.ALARM -> "ALARM: possible theft detected"
        ProtectionState.DISCONNECTED -> "Device disconnected"
        ProtectionState.UNSUPPORTED -> "Device unsupported for live signal"
        ProtectionState.ERROR -> "Calibration error"
    }

    private fun updateNotification(state: ProtectionState) {
        if (!applicationContext.hasNotificationPermission()) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(state))
    }

    companion object {
        private const val NOTIFICATION_ID = 8801
        private const val CHANNEL_MONITORING = "wired_in_monitoring"
        private const val CHANNEL_ALARM = "wired_in_alarm"
        private const val CALIBRATION_TIMEOUT_MILLIS = 15000L
    }
}

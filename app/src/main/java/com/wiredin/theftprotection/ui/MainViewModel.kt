package com.wiredin.theftprotection.ui

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wiredin.theftprotection.bluetooth.BluetoothRepository
import com.wiredin.theftprotection.persistence.AppPreferences
import com.wiredin.theftprotection.service.MonitoringState
import com.wiredin.theftprotection.service.ProtectionForegroundService
import com.wiredin.theftprotection.service.ProtectionServiceBus
import com.wiredin.theftprotection.service.ServiceCommand
import com.wiredin.theftprotection.util.hasBluetoothConnectPermission
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class CandidateDevice(val address: String, val displayName: String, val connected: Boolean)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val bluetoothRepository = BluetoothRepository(application)
    private val preferences = AppPreferences(application)

    val monitoringState: StateFlow<MonitoringState> = ProtectionServiceBus.state

    private val _candidateDevices = MutableStateFlow<List<CandidateDevice>>(emptyList())
    val candidateDevices: StateFlow<List<CandidateDevice>> = _candidateDevices

    private val _showDeviceSelector = MutableStateFlow(false)
    val showDeviceSelector: StateFlow<Boolean> = _showDeviceSelector

    // MainActivity collects this and actually launches the system permission dialog -
    // a ViewModel has no Activity/launcher access, so this is the hand-off point.
    private val _permissionRequestEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val permissionRequestEvents: SharedFlow<Unit> = _permissionRequestEvents

    init {
        refreshCandidateDevices()
        viewModelScope.launch {
            preferences.protectionEnabled.collect { }
        }
        // Auto-select a connected A2DP device the first time, if nothing is chosen yet.
        viewModelScope.launch {
            val alreadySelected = preferences.selectedDeviceAddress
            combine(alreadySelected, bluetoothRepository.connectedA2dpDevices()) { selected, connected ->
                selected to connected
            }.collect { (selected, connected) ->
                if (selected == null && connected.isNotEmpty() && application.hasBluetoothConnectPermission()) {
                    ensureServiceStarted()
                    val address = connected.first().address
                    ProtectionServiceBus.send(ServiceCommand.SetSelectedDevice(address))
                }
            }
        }
    }

    fun requestPermissions() {
        _permissionRequestEvents.tryEmit(Unit)
    }

    /**
     * Called by MainActivity after the permission dialog result comes back (whether granted
     * or denied). This is the fix for the core bug: the service's connection check only ran
     * ONCE per device selection, gated on permission at that moment. If permission was not
     * yet granted then, nothing ever re-triggered that check afterward - the app would show
     * "Disconnected" forever even after the person granted permission, because an
     * already-connected device's ACL "connected" broadcast does not fire again (nothing new
     * happens on the Bluetooth link itself). This explicitly re-runs the check now that
     * permission may actually be in place.
     */
    fun onPermissionsResult() {
        refreshCandidateDevices()
        viewModelScope.launch {
            if (!getApplication<Application>().hasBluetoothConnectPermission()) return@launch
            val address = preferences.selectedDeviceAddress.first()
            if (address != null) {
                ensureServiceStarted()
                ProtectionServiceBus.send(ServiceCommand.SetSelectedDevice(address))
            }
        }
    }

    fun refreshCandidateDevices() {
        val app = getApplication<Application>()
        if (!app.hasBluetoothConnectPermission()) {
            _candidateDevices.value = emptyList()
            return
        }
        val bonded = bluetoothRepository.bondedAudioDevices()
        _candidateDevices.value = bonded.map { device ->
            CandidateDevice(
                address = device.address ?: "",
                displayName = try { device.name ?: "Unknown device" } catch (e: SecurityException) { "Unknown device" },
                connected = false
            )
        }.filter { it.address.isNotBlank() }
    }

    fun openDeviceSelector() {
        refreshCandidateDevices()
        _showDeviceSelector.value = true
    }

    fun closeDeviceSelector() {
        _showDeviceSelector.value = false
    }

    fun selectDevice(address: String) {
        ensureServiceStarted()
        ProtectionServiceBus.send(ServiceCommand.SetSelectedDevice(address))
        _showDeviceSelector.value = false
    }

    fun setProtectionEnabled(enabled: Boolean) {
        ensureServiceStarted()
        ProtectionServiceBus.send(
            if (enabled) ServiceCommand.EnableProtection else ServiceCommand.DisableProtection
        )
    }

    fun startFindMyEarbud() {
        ensureServiceStarted()
        ProtectionServiceBus.send(ServiceCommand.StartFindMyEarbud)
    }

    fun stopFindMyEarbud() {
        ProtectionServiceBus.send(ServiceCommand.StopFindMyEarbud)
    }

    fun dismissAlarm() {
        ProtectionServiceBus.send(ServiceCommand.DismissAlarm)
    }

    private fun ensureServiceStarted() {
        val app = getApplication<Application>()
        if (!app.hasBluetoothConnectPermission()) {
            // Starting a foregroundServiceType="connectedDevice" service without the
            // Bluetooth permission already granted throws on Android 14+ and kills the
            // app. Refuse to start it - the UI already reflects permissionsGranted=false
            // via MonitoringState, so the person sees why nothing happened instead of
            // the app silently crashing.
            return
        }
        val intent = Intent(app, ProtectionForegroundService::class.java)
        ContextCompat.startForegroundService(app, intent)
    }
}

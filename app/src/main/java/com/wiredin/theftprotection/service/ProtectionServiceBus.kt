package com.wiredin.theftprotection.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed class ServiceCommand {
    data class SetSelectedDevice(val address: String) : ServiceCommand()
    object EnableProtection : ServiceCommand()
    object DisableProtection : ServiceCommand()
    object StartFindMyEarbud : ServiceCommand()
    object StopFindMyEarbud : ServiceCommand()
    object DismissAlarm : ServiceCommand()
    object RefreshDevices : ServiceCommand()
}

/**
 * Lightweight process-scoped bus that decouples the UI (Activity/ViewModel/Compose) from
 * the ProtectionForegroundService lifecycle. The service is the sole owner/writer of
 * [state]; the UI only ever reads it and sends [commands]. This keeps the actual
 * monitoring loop entirely inside the service (never inside a LaunchedEffect/Handler in
 * the Activity), while still giving the UI a simple, reactive StateFlow to collect.
 */
object ProtectionServiceBus {
    private val _state = MutableStateFlow(MonitoringState())
    val state: StateFlow<MonitoringState> = _state

    val commands = MutableSharedFlow<ServiceCommand>(extraBufferCapacity = 8)

    fun publish(newState: MonitoringState) {
        _state.value = newState
    }

    fun send(command: ServiceCommand) {
        commands.tryEmit(command)
    }

    // Tracks whether the foreground service process is actually alive, so the UI never
    // shows "Enabled"/"Safe" purely from a stale persisted preference.
    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning
    fun setServiceRunning(running: Boolean) { _serviceRunning.value = running }
}

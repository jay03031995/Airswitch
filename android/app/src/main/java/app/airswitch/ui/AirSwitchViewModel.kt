package app.airswitch.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.airswitch.automation.AirSwitchController
import app.airswitch.automation.AppState
import app.airswitch.core.PermissionStatus
import app.airswitch.data.AirSwitchSettings
import app.airswitch.data.EventLog
import app.airswitch.data.LogEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AirSwitchViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val controller: AirSwitchController,
    private val eventLog: EventLog,
) : ViewModel() {

    val state: StateFlow<AppState> = controller.state

    val events: StateFlow<List<LogEntry>> =
        eventLog.recent(150).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _permissions = MutableStateFlow(PermissionStatus.read(context))
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    fun refresh() {
        _permissions.value = PermissionStatus.read(context)
        controller.refreshPermissions()
    }

    fun update(transform: (AirSwitchSettings) -> AirSwitchSettings) = controller.updateSettings(transform)

    fun clearLog() = viewModelScope.launch { eventLog.clear() }

    fun diagnosticsText(): String {
        val s = state.value
        val p = permissions.value
        return buildString {
            appendLine("AirSwitch diagnostics")
            appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
            appendLine("Permissions: nearby=${p.nearbyDevices} notifications=${p.notifications} notificationAccess=${p.notificationAccess} phoneState=${p.phoneState} batteryUnrestricted=${p.batteryUnrestricted}")
            appendLine("Bluetooth: ${s.bluetooth.bluetoothState.label}; earbuds=${s.bluetooth.earbuds?.name ?: "none"} (${s.bluetooth.earbudsState.label}, ${s.bluetooth.earbuds?.profilesLabel ?: "-"})")
            appendLine("Audio: mode=${s.audio.modeLabel}; outputs=${s.audio.outputs.joinToString { it.typeLabel }}; comm=${s.audio.communicationDevice ?: "-"}")
            appendLine("Media: access=${s.media.accessGranted}; sessions=${s.media.sessions.joinToString { "${it.appLabel}:${it.state.label}" }}")
            appendLine("Call: ${s.call.phase.label} via ${s.call.source.label}; precise=${s.call.preciseTelephony}")
            appendLine("Companion: ${s.companion.linkState.label}; iPhone call=${s.companion.iphone?.call?.label ?: "-"}; route=${s.companion.iphone?.route?.label ?: "-"}")
            appendLine("Status service running: ${s.serviceRunning}")
            appendLine("Resume memory: ${s.resume?.let { "${it.appLabel} (${it.reason.label})" } ?: "none"}")
        }
    }
}

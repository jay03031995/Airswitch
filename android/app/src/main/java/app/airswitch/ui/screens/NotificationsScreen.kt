package app.airswitch.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airswitch.notifications.Notifier
import app.airswitch.ui.AirSwitchViewModel
import app.airswitch.ui.SystemIntents
import app.airswitch.ui.components.AirCard
import app.airswitch.ui.components.NavRow
import app.airswitch.ui.components.Notice
import app.airswitch.ui.components.SectionTitle
import app.airswitch.ui.components.ToggleRow

@Composable
fun NotificationsScreen(vm: AirSwitchViewModel, onBack: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val s = st.settings
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }

    ScreenScaffold("Notifications", "Choose what AirSwitch tells you", onBack = onBack) {
        if (!perms.notifications) {
            item {
                Notice("Notifications are off for AirSwitch.", actionLabel = "Allow") {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        item { SectionTitle("Persistent") }
        item {
            AirCard {
                ToggleRow(
                    "Persistent status notification",
                    "AirPods connection and music status. Keeps the iPhone link alive with the screen off." +
                        if (st.serviceRunning) " Running." else "",
                    s.persistentNotification,
                    enabled = perms.nearbyDevices,
                ) { v -> vm.update { it.copy(persistentNotification = v) } }
                ToggleRow("Show music playback status", "App, track and play state in the status notification", s.mediaInPersistent, enabled = s.persistentNotification) { v ->
                    vm.update { it.copy(mediaInPersistent = v) }
                }
            }
        }
        item { SectionTitle("Smart notifications") }
        item {
            AirCard {
                ToggleRow("Smart notifications", "Master switch for the alerts below", s.smartNotifications) { v -> vm.update { it.copy(smartNotifications = v) } }
                ToggleRow("Detected call events", "A call started on this phone or on the iPhone", s.callNotifications, enabled = s.smartNotifications) { v ->
                    vm.update { it.copy(callNotifications = v) }
                }
                ToggleRow("Suggested audio switching", "Prompt to pick the AirPods on the iPhone", s.showSwitchNotification, enabled = s.smartNotifications) { v ->
                    vm.update { it.copy(showSwitchNotification = v) }
                }
                ToggleRow("Resume music after calls", "A Resume button when auto resume is off or not safe", s.resumeNotifications, enabled = s.smartNotifications) { v ->
                    vm.update { it.copy(resumeNotifications = v) }
                }
            }
        }
        item { SectionTitle("Android channel settings") }
        item {
            AirCard {
                Notifier.CHANNELS.forEach { (id, name) ->
                    NavRow(Icons.Rounded.Notifications, name, "Sound, vibration and importance") { SystemIntents.channelSettings(context, id) }
                }
                OutlinedButton(onClick = { vm.controller.sendTestNotification() }) { Text("Send a test notification") }
            }
        }
    }
}

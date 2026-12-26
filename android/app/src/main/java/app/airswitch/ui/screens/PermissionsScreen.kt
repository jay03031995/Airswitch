package app.airswitch.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airswitch.core.Permissions
import app.airswitch.ui.AirSwitchViewModel
import app.airswitch.ui.SystemIntents
import app.airswitch.ui.components.AirCard
import app.airswitch.ui.components.IconBadge
import app.airswitch.ui.components.InfoRow
import app.airswitch.ui.components.SectionTitle
import app.airswitch.ui.components.ToggleRow
import app.airswitch.ui.theme.AirColors

/**
 * Permission explanation screen (first launch) and Permissions & Diagnostics.
 * Each sensitive permission is asked for only when the user taps its button.
 */
@Composable
fun PermissionsScreen(vm: AirSwitchViewModel, welcome: Boolean, onBack: (() -> Unit)?) {
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val st by vm.state.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val nearbyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refresh() }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }
    val phoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.refresh()
        if (granted) vm.update { it.copy(usePreciseTelephony = true) }
    }

    ScreenScaffold(
        title = if (welcome) "Welcome to AirSwitch" else "Permissions & diagnostics",
        subtitle = if (welcome) "Here is exactly what AirSwitch needs and why" else "What AirSwitch can see, and what it is doing",
        onBack = onBack,
    ) {
        if (welcome) {
            item {
                AirCard {
                    Text("What AirSwitch does", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "It watches your AirPods connection, music and calls on this phone, pauses music when a call needs the AirPods, " +
                            "prompts you to move them to the iPhone, and resumes music when they come back.",
                        style = MaterialTheme.typography.bodyMedium, color = AirColors.TextSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "What it can't do: AirPods connect to one phone at a time with Android. No app can keep them active on both phones or switch them for you. You make the switch with one tap.",
                        style = MaterialTheme.typography.bodyMedium, color = AirColors.TextSecondary,
                    )
                }
            }
        }
        item { SectionTitle("Required") }
        item {
            PermissionCard(
                Icons.Rounded.Bluetooth, "Nearby devices",
                "See which Bluetooth headphones are paired and connected, and talk to the iPhone companion over Bluetooth LE. Never used for location.",
                perms.nearbyDevices,
            ) { nearbyLauncher.launch(Permissions.NEARBY) }
        }
        item {
            PermissionCard(
                Icons.Rounded.MusicNote, "Notification access",
                "Android only lets apps with this access see and control other apps' media sessions (Spotify, YouTube). AirSwitch never reads your notifications.",
                perms.notificationAccess,
                extra = "Installed the APK yourself? If the switch is greyed out, open App info → ⋮ → Allow restricted settings, then try again.",
                onExtra = { SystemIntents.appDetails(context) },
            ) { SystemIntents.notificationAccess(context) }
        }
        item { SectionTitle("Recommended") }
        item {
            PermissionCard(
                Icons.Rounded.Notifications, "Notifications",
                "Show call, switching and resume prompts and the status notification.",
                perms.notifications,
            ) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        item { SectionTitle("Optional") }
        item {
            PermissionCard(
                Icons.Rounded.Call, "Phone state",
                "Exact ringing / in-call state for cellular calls on this phone. Without it, calls are still detected from the audio mode. Phone numbers and call history are never read.",
                perms.phoneState,
            ) { phoneLauncher.launch(Manifest.permission.READ_PHONE_STATE) }
        }
        if (perms.phoneState) {
            item {
                AirCard {
                    ToggleRow("Use precise telephony state", "Turn off to rely on the audio mode only", st.settings.usePreciseTelephony) { v ->
                        vm.update { it.copy(usePreciseTelephony = v) }
                    }
                }
            }
        }
        item {
            PermissionCard(
                Icons.Rounded.BatteryFull, "Unrestricted battery",
                "Stops Nothing OS from pausing AirSwitch in the background. Find AirSwitch in the list and choose Don't optimise.",
                perms.batteryUnrestricted,
            ) { SystemIntents.batteryOptimization(context) }
        }
        item {
            AirCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Security, tint = AirColors.Cyan)
                    Spacer(Modifier.width(14.dp))
                    Text("Privacy", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Everything stays on your phones. No account, no cloud, no analytics. No call recording, no microphone access, " +
                        "no contacts, no call history. The iPhone link is local Bluetooth LE and encrypted after pairing.",
                    style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary,
                )
            }
        }
        if (welcome) {
            item {
                Button(
                    onClick = { vm.update { it.copy(onboarded = true) }; vm.refresh() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AirColors.ElectricBlue),
                ) { Text(if (perms.coreReady) "Continue" else "Continue with limited features") }
            }
        } else {
            item { SectionTitle("Diagnostics") }
            item {
                AirCard {
                    InfoRow("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
                    InfoRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    InfoRow("Bluetooth", st.bluetooth.bluetoothState.label)
                    InfoRow("Earbuds", "${st.bluetooth.earbuds?.name ?: "None"} · ${st.bluetooth.earbudsState.label}")
                    InfoRow("Media sessions", if (st.media.accessGranted) "${st.media.sessions.size} active" else "No access")
                    InfoRow("Call detection", "${st.call.source.label}${if (st.call.preciseTelephony) " + precise" else ""}")
                    InfoRow("Status service", if (st.serviceRunning) "Running" else "Off")
                    InfoRow("Companion link", st.companion.linkState.label)
                    Spacer(Modifier.height(8.dp))
                    Row {
                        OutlinedButton(onClick = { copy(context, vm.diagnosticsText()) }) { Text("Copy diagnostics") }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { vm.clearLog() }) { Text("Clear log", color = AirColors.TextSecondary) }
                    }
                }
            }
            item { SectionTitle("Recent events (stored on this phone only)") }
            if (events.isEmpty()) {
                item { Text("No events yet.", style = MaterialTheme.typography.bodySmall, color = AirColors.TextMuted) }
            }
            items(events, key = { it.id }) { e ->
                Row(Modifier.fillMaxWidth()) {
                    Text(formatTime(e.atMs), style = MaterialTheme.typography.bodySmall, color = AirColors.TextMuted, modifier = Modifier.width(88.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.message, style = MaterialTheme.typography.bodySmall, color = AirColors.TextPrimary)
                        Text(e.category.name.lowercase(), style = MaterialTheme.typography.labelSmall, color = AirColors.TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    why: String,
    granted: Boolean,
    extra: String? = null,
    onExtra: (() -> Unit)? = null,
    onGrant: () -> Unit,
) {
    AirCard(highlighted = !granted) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, tint = if (granted) AirColors.Cyan else AirColors.ElectricBlue)
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (granted) {
                Icon(Icons.Rounded.CheckCircle, "Granted", tint = AirColors.Cyan)
            } else {
                TextButton(onClick = onGrant) { Text("Allow", color = AirColors.ElectricBlue) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(why, style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
        if (!granted && extra != null && onExtra != null) {
            TextButton(onClick = onExtra) { Text(extra, style = MaterialTheme.typography.bodySmall, color = AirColors.Warning) }
        }
    }
}

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("AirSwitch diagnostics", text))
}

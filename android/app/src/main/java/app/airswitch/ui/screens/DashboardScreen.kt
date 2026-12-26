package app.airswitch.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airswitch.automation.AppState
import app.airswitch.core.ActiveAudio
import app.airswitch.core.LinkState
import app.airswitch.ui.AirSwitchViewModel
import app.airswitch.ui.SystemIntents
import app.airswitch.ui.components.ActionTile
import app.airswitch.ui.components.AirCard
import app.airswitch.ui.components.IconBadge
import app.airswitch.ui.components.InfoRow
import app.airswitch.ui.components.Notice
import app.airswitch.ui.components.SectionTitle
import app.airswitch.ui.components.StatePill
import app.airswitch.ui.navigation.Routes
import app.airswitch.ui.theme.AirColors

@Composable
fun DashboardScreen(vm: AirSwitchViewModel, navigate: (String) -> Unit, open: (String) -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current

    ScreenScaffold(title = "AirSwitch", subtitle = "One pair of AirPods, two phones") {
        if (!perms.coreReady) {
            item {
                Notice(
                    if (!perms.nearbyDevices) "Allow Nearby devices so AirSwitch can see your AirPods." else "Turn on Notification access so AirSwitch can control music.",
                    actionLabel = "Fix",
                    onAction = { open(Routes.PERMISSIONS) },
                )
            }
        }
        item { EarbudsHero(st) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AndroidPhoneCard(st, Modifier.weight(1f))
                IphoneCard(st, Modifier.weight(1f)) { navigate(Routes.DEVICES) }
            }
        }
        st.resume?.let { mem ->
            item {
                Notice(
                    "${mem.appLabel} is paused (${mem.reason.label}).",
                    color = AirColors.Cyan,
                    actionLabel = "Resume",
                    onAction = { vm.controller.resumeRemembered(userInitiated = true) },
                )
            }
        }
        item { MediaCard(st, vm) { navigate(Routes.AUDIO) } }
        item { SectionTitle("Quick actions") }
        item { QuickActions(st, vm, onOpen = open) { SystemIntents.bluetoothSettings(context) } }
        item {
            Text(
                "Android state updated ${formatAgo(st.updatedAtMs)} · iPhone last sync ${formatAgo(st.companion.lastSyncMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = AirColors.TextMuted,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }
    }
}

@Composable
private fun EarbudsHero(st: AppState) {
    val earbuds = st.bluetooth.earbuds
    val state = st.bluetooth.earbudsState
    AirCard(highlighted = state == LinkState.CONNECTED) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(
                    Brush.radialGradient(listOf(AirColors.ElectricBlue.copy(alpha = 0.35f), AirColors.Surface)),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Headphones, null, tint = AirColors.TextPrimary, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(earbuds?.name ?: "AirPods", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                StatePill(state, text = when (state) {
                    LinkState.CONNECTED -> "Connected to this phone"
                    LinkState.PAIRED -> "Paired, not connected here"
                    LinkState.DISCONNECTED -> "Disconnected from this phone"
                    LinkState.UNAVAILABLE -> if (!st.bluetooth.enabled && st.bluetooth.permissionGranted) "Bluetooth is off" else "Not paired with this phone"
                    LinkState.PERMISSION_REQUIRED -> "Permission required"
                })
            }
            earbuds?.batteryPercent?.let {
                Column(horizontalAlignment = Alignment.End) {
                    Text("$it%", style = MaterialTheme.typography.titleLarge, color = AirColors.Cyan)
                    Text("battery", style = MaterialTheme.typography.labelSmall, color = AirColors.TextMuted)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        val active = st.activeAudio
        InfoRow(
            "Active audio device",
            when (active) {
                is ActiveAudio.ThisPhone -> "This phone (${Build.MODEL})"
                is ActiveAudio.Iphone -> "iPhone · reported ${formatAgo(active.reportedAtMs)}"
                is ActiveAudio.Unknown -> "Unknown"
            },
            valueColor = if (active is ActiveAudio.Unknown) AirColors.TextSecondary else AirColors.Cyan,
        )
        if (active is ActiveAudio.Unknown) {
            Text(active.reason, style = MaterialTheme.typography.bodySmall, color = AirColors.TextMuted)
        }
        earbuds?.let { InfoRow("Profiles", it.profilesLabel) }
        if (earbuds != null && earbuds.batteryPercent == null) {
            InfoRow("Battery", "Not reported to Android", valueColor = AirColors.TextMuted)
        }
    }
}

@Composable
private fun AndroidPhoneCard(st: AppState, modifier: Modifier) {
    AirCard(modifier) {
        IconBadge(Icons.Rounded.PhoneAndroid)
        Spacer(Modifier.height(10.dp))
        Text(Build.MODEL, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("This phone · media", style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
        Spacer(Modifier.height(10.dp))
        StatePill(st.bluetooth.bluetoothState, text = when (st.bluetooth.bluetoothState) {
            LinkState.CONNECTED -> "Bluetooth on"
            LinkState.DISCONNECTED -> "Bluetooth off"
            else -> st.bluetooth.bluetoothState.label
        })
        Spacer(Modifier.height(6.dp))
        Text(
            if (st.call.phase.inCall) "Call: ${st.call.phase.label}" else "No call",
            style = MaterialTheme.typography.bodySmall,
            color = if (st.call.phase.inCall) AirColors.Warning else AirColors.TextMuted,
        )
    }
}

@Composable
private fun IphoneCard(st: AppState, modifier: Modifier, onClick: () -> Unit) {
    val c = st.companion
    val fresh = c.isFresh(System.currentTimeMillis())
    AirCard(modifier, onClick = onClick) {
        IconBadge(Icons.Rounded.PhoneIphone, tint = AirColors.Cyan)
        Spacer(Modifier.height(10.dp))
        Text(c.deviceName ?: "iPhone", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Companion · calls", style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
        Spacer(Modifier.height(10.dp))
        StatePill(c.linkState, text = if (!c.configured && c.linkState == LinkState.UNAVAILABLE) "Not set up" else c.linkState.label)
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                c.iphone == null -> "No status yet"
                !fresh -> "Last status ${formatAgo(c.lastSyncMs)}"
                c.iphone.call.inCall -> "Call: ${c.iphone.call.label}"
                else -> "Audio: ${c.iphone.routeName ?: c.iphone.route.label}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (fresh && c.iphone?.call?.inCall == true) AirColors.Warning else AirColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MediaCard(st: AppState, vm: AirSwitchViewModel, onOpen: () -> Unit) {
    val p = st.media.primary
    AirCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.MusicNote, tint = AirColors.Cyan)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                when {
                    !st.media.accessGranted -> {
                        Text("Media control off", style = MaterialTheme.typography.titleSmall)
                        Text("Needs Notification access", style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
                    }
                    p == null -> {
                        Text("Nothing playing", style = MaterialTheme.typography.titleSmall)
                        Text("No app has an active media session", style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
                    }
                    else -> {
                        Text(p.title ?: p.appLabel, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(p.artist, p.appLabel, p.state.label).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            AnimatedVisibility(p != null) {
                FilledIconButton(
                    onClick = { vm.controller.toggle(p?.id) },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = AirColors.ElectricBlue),
                ) {
                    Icon(if (p?.state?.isPlaying == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause")
                }
            }
        }
    }
}

@Composable
private fun QuickActions(st: AppState, vm: AirSwitchViewModel, onOpen: (String) -> Unit, openBluetooth: () -> Unit) {
    val s = st.settings
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            ActionTile(Icons.Rounded.SwapHoriz, "Hand off to iPhone", Modifier.weight(1f), accent = AirColors.Cyan) { vm.controller.handOffToIphone() }
            ActionTile(Icons.Rounded.Bluetooth, "Connect to Android", Modifier.weight(1f)) { openBluetooth() }
            ActionTile(Icons.Rounded.Pause, "Pause media", Modifier.weight(1f), enabled = st.media.accessGranted) { vm.controller.pauseMedia() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            ActionTile(Icons.Rounded.PlayArrow, "Resume media", Modifier.weight(1f), enabled = st.media.accessGranted) {
                vm.controller.resumeRemembered(userInitiated = true)
            }
            ActionTile(Icons.Rounded.PhoneIphone, "iPhone companion", Modifier.weight(1f), accent = AirColors.Cyan) { onOpen(Routes.DEVICES) }
            ActionTile(Icons.Rounded.NotificationsActive, "Notifications", Modifier.weight(1f)) { onOpen(Routes.NOTIFICATIONS) }
        }
        AirCard {
            app.airswitch.ui.components.ToggleRow("Smart notifications", "Call, switching and resume prompts", s.smartNotifications) { v ->
                vm.update { it.copy(smartNotifications = v) }
            }
            app.airswitch.ui.components.ToggleRow("Auto resume", "Play again after a call, only when headphones are on this phone", s.autoResume) { v ->
                vm.update { it.copy(autoResume = v) }
            }
            app.airswitch.ui.components.ToggleRow("Call priority on iPhone", "Pause music here when the iPhone needs the AirPods", s.keepIphoneForCalls) { v ->
                vm.update { it.copy(keepIphoneForCalls = v) }
            }
        }
        if (st.handoffPending) {
            Notice(
                "Hand-off started. On the iPhone, pick your AirPods in Control Center.",
                color = AirColors.Cyan,
                actionLabel = "Cancel",
                onAction = { vm.controller.cancelHandoff() },
            )
        }
    }
}

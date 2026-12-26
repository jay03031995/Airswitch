package app.airswitch.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneIphone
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airswitch.core.BtAudioDevice
import app.airswitch.core.LinkState
import app.airswitch.ui.AirSwitchViewModel
import app.airswitch.ui.SystemIntents
import app.airswitch.ui.components.AirCard
import app.airswitch.ui.components.IconBadge
import app.airswitch.ui.components.InfoRow
import app.airswitch.ui.components.Notice
import app.airswitch.ui.components.SectionTitle
import app.airswitch.ui.components.StatePill
import app.airswitch.ui.components.ToggleRow
import app.airswitch.ui.theme.AirColors

@Composable
fun DevicesScreen(vm: AirSwitchViewModel) {
    val st by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val bt = st.bluetooth

    ScreenScaffold("Connected devices", "What this phone's Bluetooth reports right now") {
        item { SectionTitle("This phone") }
        item {
            AirCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Bluetooth)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Bluetooth", style = MaterialTheme.typography.titleSmall)
                        Text(
                            when {
                                !bt.adapterAvailable -> "No Bluetooth hardware"
                                !bt.permissionGranted -> "Nearby devices permission needed"
                                bt.enabled -> "${bt.devices.size} paired audio device(s)"
                                else -> "Off. Turn it on in quick settings."
                            },
                            style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary,
                        )
                    }
                    StatePill(bt.bluetoothState, text = if (bt.bluetoothState == LinkState.CONNECTED) "On" else bt.bluetoothState.label)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { SystemIntents.bluetoothSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open Bluetooth settings (paired devices)")
                }
                Text(
                    "Android has no public API for apps to connect or disconnect headphones, so connecting happens with one tap in Bluetooth settings.",
                    style = MaterialTheme.typography.bodySmall, color = AirColors.TextMuted,
                )
            }
        }

        if (bt.permissionGranted && bt.enabled) {
            item { SectionTitle("Paired audio devices · tap to use as your earbuds") }
            if (bt.devices.isEmpty()) {
                item { Notice("No paired audio devices. Pair your AirPods in Bluetooth settings first: hold the case button until the light flashes white.") }
            }
            items(bt.devices, key = { it.address }) { d ->
                DeviceRow(d, selected = bt.earbuds?.address == d.address, userSelected = bt.earbudsUserSelected) {
                    vm.update { s -> s.copy(earbudsAddress = if (s.earbudsAddress == d.address) null else d.address) }
                }
            }
        }

        item { SectionTitle("iPhone companion") }
        item { CompanionCard(vm) }
    }
}

@Composable
private fun DeviceRow(d: BtAudioDevice, selected: Boolean, userSelected: Boolean, onSelect: () -> Unit) {
    AirCard(highlighted = selected, onClick = onSelect) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Headphones, tint = if (d.connected) AirColors.Cyan else AirColors.TextSecondary, size = 36)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(d.profilesLabel, d.batteryPercent?.let { "$it%" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary,
                )
                if (selected) {
                    Text(
                        if (userSelected) "Your earbuds (chosen by you)" else "Your earbuds (detected by name)",
                        style = MaterialTheme.typography.labelSmall, color = AirColors.ElectricBlue,
                    )
                }
            }
            if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = AirColors.ElectricBlue)
            Spacer(Modifier.width(8.dp))
            StatePill(if (d.connected) LinkState.CONNECTED else LinkState.PAIRED)
        }
    }
}

@Composable
private fun CompanionCard(vm: AirSwitchViewModel) {
    val st by vm.state.collectAsStateWithLifecycle()
    val c = st.companion
    AirCard(highlighted = c.linkState == LinkState.CONNECTED) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.PhoneIphone, tint = AirColors.Cyan)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(c.deviceName ?: "AirSwitch Companion", style = MaterialTheme.typography.titleSmall)
                Text("Optional app on the iPhone 14", style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
            }
            StatePill(c.linkState, text = if (!c.configured && c.linkState == LinkState.UNAVAILABLE) "Not set up" else c.linkState.label)
        }
        c.message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
        }
        c.iphone?.let { i ->
            Spacer(Modifier.height(8.dp))
            InfoRow("iPhone call", i.call.label, if (i.call.inCall) AirColors.Warning else AirColors.TextPrimary)
            InfoRow("iPhone audio route", i.routeName ?: i.route.label)
            InfoRow("Call priority requested", if (i.priorityRequested) "Yes" else "No")
            InfoRow("Companion app", if (i.foreground) "Open on screen" else "In background")
            InfoRow("Last sync", formatAgo(c.lastSyncMs))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (c.scanning) {
                OutlinedButton(onClick = { vm.controller.stopCompanionPairing() }, modifier = Modifier.weight(1f)) { Text("Stop searching") }
            } else {
                Button(
                    onClick = { vm.controller.startCompanionPairing() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = AirColors.ElectricBlue),
                ) { Text(if (c.configured) "Pair again" else "Find iPhone companion") }
            }
            if (c.configured) {
                TextButton(onClick = { vm.controller.forgetCompanion() }) { Text("Forget", color = AirColors.Danger) }
            }
        }
        if (c.configured) {
            ToggleRow("Use companion link", "Turn off to stop the Bluetooth LE link to the iPhone", st.settings.companionEnabled) { v ->
                vm.update { it.copy(companionEnabled = v) }
            }
        }
        Text(
            "The companion only shares iPhone call state and audio route over an encrypted Bluetooth LE link. " +
                "It cannot move the AirPods between phones, and iOS reports calls to it reliably only while the app is open.",
            style = MaterialTheme.typography.bodySmall, color = AirColors.TextMuted,
        )
    }
}

package app.airswitch.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airswitch.BuildConfig
import app.airswitch.ui.AirSwitchViewModel
import app.airswitch.ui.components.AirCard
import app.airswitch.ui.components.InfoRow
import app.airswitch.ui.components.NavRow
import app.airswitch.ui.components.SectionTitle
import app.airswitch.ui.navigation.Routes
import app.airswitch.ui.theme.AirColors

@Composable
fun SettingsScreen(vm: AirSwitchViewModel, open: (String) -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val s = st.settings

    ScreenScaffold("Settings") {
        item { SectionTitle("General") }
        item {
            AirCard {
                NavRow(Icons.Rounded.Notifications, "Notifications", "Status, call, switching and resume alerts") { open(Routes.NOTIFICATIONS) }
                NavRow(Icons.Rounded.Security, "Permissions & diagnostics", "What AirSwitch can see, event log") { open(Routes.PERMISSIONS) }
            }
        }
        item { SectionTitle("Devices") }
        item {
            AirCard {
                InfoRow("Earbuds", st.bluetooth.earbuds?.name ?: "None found")
                InfoRow("Chosen by", if (s.earbudsAddress != null) "You" else "Name contains \"AirPods\"")
                if (s.earbudsAddress != null) {
                    TextButton(onClick = { vm.update { it.copy(earbudsAddress = null) } }) { Text("Go back to auto-detect") }
                }
                NavRow(Icons.Rounded.Headphones, "Change earbuds", "Pick from paired audio devices") { open(Routes.DEVICES) }
                NavRow(Icons.Rounded.PhoneIphone, "iPhone companion", st.companion.deviceName ?: "Not set up") { open(Routes.DEVICES) }
            }
        }
        item { SectionTitle("About") }
        item {
            AirCard {
                NavRow(Icons.Rounded.Info, "AirSwitch ${BuildConfig.VERSION_NAME}", "Local-first. No cloud, no accounts.") {}
                Text(
                    "AirSwitch helps you share one pair of AirPods between this phone and an iPhone. It never claims a switch happened " +
                        "unless Android confirms the AirPods' connection, and it cannot switch them for you.",
                    style = MaterialTheme.typography.bodySmall, color = AirColors.TextMuted,
                )
                TextButton(onClick = { vm.update { it.copy(onboarded = false) } }) { Text("Show the permission guide again") }
            }
        }
    }
}

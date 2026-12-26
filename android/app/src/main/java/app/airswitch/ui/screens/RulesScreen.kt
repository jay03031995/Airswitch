package app.airswitch.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airswitch.ui.AirSwitchViewModel
import app.airswitch.ui.components.AirCard
import app.airswitch.ui.components.SectionTitle
import app.airswitch.ui.components.ToggleRow
import app.airswitch.ui.theme.AirColors

@Composable
fun RulesScreen(vm: AirSwitchViewModel) {
    val st by vm.state.collectAsStateWithLifecycle()
    val s = st.settings
    val companionLinked = st.companion.configured

    ScreenScaffold("Automation rules", "Each rule runs only on an event the OS actually reports") {
        item { SectionTitle("Calls on this phone") }
        item {
            AirCard {
                ToggleRow(
                    "Pause music when an Android call starts",
                    "Detected from the audio mode${if (s.usePreciseTelephony) " and telephony state" else ""}. Also covers VoIP apps.",
                    s.pauseOnAndroidCall,
                ) { v -> vm.update { it.copy(pauseOnAndroidCall = v) } }
            }
        }

        item { SectionTitle("iPhone") }
        item {
            AirCard {
                ToggleRow(
                    "Keep iPhone as preferred call device",
                    "When the iPhone needs the AirPods (companion call signal, or your hand-off), pause music here.",
                    s.keepIphoneForCalls,
                ) { v -> vm.update { it.copy(keepIphoneForCalls = v) } }
                ToggleRow(
                    "Notify when iPhone call priority is needed",
                    if (companionLinked) "Uses the companion's call signal." else "Needs the iPhone companion. Without it, use the hand-off tile.",
                    s.notifyIphoneCallPriority,
                ) { v -> vm.update { it.copy(notifyIphoneCallPriority = v) } }
                ToggleRow(
                    "Show switching notification",
                    "Step-by-step prompt to pick the AirPods on the iPhone. AirSwitch can't move them itself.",
                    s.showSwitchNotification,
                ) { v -> vm.update { it.copy(showSwitchNotification = v) } }
            }
        }

        item { SectionTitle("Media") }
        item {
            AirCard {
                ToggleRow(
                    "Keep Nothing as preferred media device",
                    "Remember what was playing when the AirPods leave for the iPhone, and offer it back when they return.",
                    s.keepNothingForMedia,
                ) { v -> vm.update { it.copy(keepNothingForMedia = v) } }
                ToggleRow(
                    "Resume music after a call",
                    "Plays again by itself only when no call is active and headphones are connected to this phone. Off: you get a Resume button instead.",
                    s.autoResume,
                ) { v -> vm.update { it.copy(autoResume = v) } }
                Text("Resume window", style = MaterialTheme.typography.titleSmall, color = AirColors.TextPrimary)
                Text("How long after the interruption AirSwitch still offers to resume", style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 15, 30, 60).forEach { m ->
                        FilterChip(
                            selected = s.resumeWindowMinutes == m,
                            onClick = { vm.update { it.copy(resumeWindowMinutes = m) } },
                            label = { Text("$m min") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AirColors.ElectricBlue.copy(alpha = 0.2f), selectedLabelColor = AirColors.TextPrimary),
                        )
                    }
                }
                Text("Resume delay", style = MaterialTheme.typography.titleSmall, color = AirColors.TextPrimary)
                Text("Wait for audio routing to settle before playing", style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1_000, 2_000, 4_000).forEach { ms ->
                        FilterChip(
                            selected = s.resumeDelayMs == ms,
                            onClick = { vm.update { it.copy(resumeDelayMs = ms) } },
                            label = { Text("${ms / 1000}s") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AirColors.ElectricBlue.copy(alpha = 0.2f), selectedLabelColor = AirColors.TextPrimary),
                        )
                    }
                }
            }
        }
        item {
            Text(
                "Ideal flow: music on Nothing → a call event → music pauses → switching prompt → you pick the AirPods on the iPhone → call → you reconnect the AirPods to Nothing → music resumes.",
                style = MaterialTheme.typography.bodySmall, color = AirColors.TextMuted,
            )
        }
    }
}

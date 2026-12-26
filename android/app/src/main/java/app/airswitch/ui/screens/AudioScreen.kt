package app.airswitch.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import app.airswitch.ui.AirSwitchViewModel
import app.airswitch.ui.SystemIntents
import app.airswitch.ui.components.AirCard
import app.airswitch.ui.components.IconBadge
import app.airswitch.ui.components.InfoRow
import app.airswitch.ui.components.Notice
import app.airswitch.ui.components.SectionTitle
import app.airswitch.ui.theme.AirColors

@Composable
fun AudioScreen(vm: AirSwitchViewModel) {
    val st by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val primary = st.media.primary

    ScreenScaffold("Audio controller", "Media sessions and audio routing on this phone") {
        if (!st.media.accessGranted) {
            item {
                Notice(
                    "Media control needs Notification access. AirSwitch uses it only to see media sessions; it never reads notifications.",
                    actionLabel = "Enable",
                    onAction = { SystemIntents.notificationAccess(context) },
                )
            }
        }
        item {
            AirCard(highlighted = primary?.state?.isPlaying == true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.MusicNote, tint = AirColors.Cyan, size = 52)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(primary?.title ?: if (primary == null) "Nothing playing" else primary.appLabel, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            primary?.let { listOfNotNull(it.artist, it.appLabel).joinToString(" · ") } ?: "Start music in Spotify, YouTube or any app with a media session",
                            style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary, maxLines = 2,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.controller.previous(primary?.id) }, enabled = primary?.canSkip == true) {
                        Icon(Icons.Rounded.SkipPrevious, "Previous", tint = AirColors.TextPrimary)
                    }
                    FilledIconButton(
                        onClick = { vm.controller.toggle(primary?.id) },
                        enabled = primary != null,
                        modifier = Modifier.size(64.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = AirColors.ElectricBlue),
                    ) {
                        Icon(if (primary?.state?.isPlaying == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", Modifier.size(32.dp))
                    }
                    IconButton(onClick = { vm.controller.next(primary?.id) }, enabled = primary?.canSkip == true) {
                        Icon(Icons.Rounded.SkipNext, "Next", tint = AirColors.TextPrimary)
                    }
                }
                primary?.let { InfoRow("State", it.state.label) }
            }
        }

        if (st.media.sessions.size > 1) {
            item { SectionTitle("All media sessions") }
            items(st.media.sessions, key = { it.id }) { s ->
                AirCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.appLabel, style = MaterialTheme.typography.titleSmall)
                            Text(listOfNotNull(s.title, s.state.label).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { vm.controller.toggle(s.id) }) {
                            Icon(if (s.state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", tint = AirColors.ElectricBlue)
                        }
                    }
                }
            }
        }

        st.resume?.let { mem ->
            item {
                AirCard {
                    Text("Remembered for resume", style = MaterialTheme.typography.titleSmall)
                    InfoRow("App", mem.appLabel)
                    InfoRow("Why it paused", mem.reason.label)
                    InfoRow("Since", formatTime(mem.atMs))
                    Row {
                        TextButton(onClick = { vm.controller.resumeRemembered(userInitiated = true) }) { Text("Resume now") }
                        TextButton(onClick = { vm.controller.dismissResume() }) { Text("Forget", color = AirColors.TextSecondary) }
                        TextButton(onClick = { SystemIntents.openApp(context, mem.packageName) }) { Text("Open app") }
                    }
                }
            }
        }

        item { SectionTitle("Routing on this phone") }
        item {
            AirCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.GraphicEq)
                    Spacer(Modifier.width(14.dp))
                    Text("Audio system", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                InfoRow("Audio mode", st.audio.modeLabel, if (st.audio.mode != 0) AirColors.Warning else AirColors.TextPrimary)
                InfoRow("Bluetooth media output", st.audio.bluetoothMediaOutput?.let { it.name.ifBlank { it.typeLabel } } ?: "None")
                InfoRow("Call audio device", st.audio.communicationDevice ?: "Default")
                InfoRow("Media audio playing", if (st.audio.mediaAudioActive) "Yes" else "No")
                InfoRow("Voice/VoIP audio playing", if (st.audio.voiceAudioActive) "Yes" else "No")
                InfoRow("Active players", st.audio.activePlayers.toString())
                Spacer(Modifier.height(6.dp))
                Text("Outputs", style = MaterialTheme.typography.labelMedium, color = AirColors.TextMuted)
                st.audio.outputs.forEach { o ->
                    Text("• ${o.typeLabel}${o.name.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = AirColors.TextSecondary)
                }
            }
        }
        item {
            Text(
                "Android doesn't let one app watch another app's audio focus. AirSwitch detects interruptions from the audio mode and from which kinds of audio are playing.",
                style = MaterialTheme.typography.bodySmall, color = AirColors.TextMuted,
            )
        }
    }
}

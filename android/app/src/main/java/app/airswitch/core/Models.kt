package app.airswitch.core

/** Connection states shown everywhere in the UI. Never inferred; each comes from an OS API. */
enum class LinkState(val label: String) {
    CONNECTED("Connected"),
    DISCONNECTED("Disconnected"),
    PAIRED("Paired"),
    UNAVAILABLE("Unavailable"),
    PERMISSION_REQUIRED("Permission required"),
}

enum class CallPhase(val label: String) {
    IDLE("No call"),
    RINGING("Ringing"),
    OUTGOING("Calling"),
    ACTIVE("In call"),
    ;

    val inCall: Boolean get() = this != IDLE
}

enum class PlayState(val label: String) {
    PLAYING("Playing"),
    PAUSED("Paused"),
    BUFFERING("Buffering"),
    STOPPED("Stopped"),
    NONE("Idle"),
    ;

    val isPlaying: Boolean get() = this == PLAYING || this == BUFFERING
}

/** A paired Bluetooth audio device as reported by the Android Bluetooth stack. */
data class BtAudioDevice(
    val address: String,
    val name: String,
    val a2dpConnected: Boolean,
    val headsetConnected: Boolean,
    val leAudioConnected: Boolean,
    /** Only set when the Bluetooth stack has reported a level for this device. */
    val batteryPercent: Int?,
    val looksLikeAirPods: Boolean,
) {
    val connected: Boolean get() = a2dpConnected || headsetConnected || leAudioConnected
    val profilesLabel: String
        get() = buildList {
            if (a2dpConnected) add("Media audio")
            if (headsetConnected) add("Call audio")
            if (leAudioConnected) add("LE Audio")
        }.joinToString(" + ").ifEmpty { "Not connected" }
}

data class BluetoothSnapshot(
    val adapterAvailable: Boolean = true,
    val enabled: Boolean = false,
    val permissionGranted: Boolean = false,
    val devices: List<BtAudioDevice> = emptyList(),
    val earbuds: BtAudioDevice? = null,
    val earbudsState: LinkState = LinkState.UNAVAILABLE,
    val earbudsUserSelected: Boolean = false,
) {
    val bluetoothState: LinkState
        get() = when {
            !adapterAvailable -> LinkState.UNAVAILABLE
            !permissionGranted -> LinkState.PERMISSION_REQUIRED
            enabled -> LinkState.CONNECTED
            else -> LinkState.DISCONNECTED
        }
}

data class OutputDevice(val type: Int, val typeLabel: String, val name: String, val address: String?)

data class AudioSnapshot(
    val mode: Int = 0,
    val modeLabel: String = "Normal",
    val outputs: List<OutputDevice> = emptyList(),
    /** Headphones (Bluetooth, wired or USB) are an available output on this phone. */
    val headphonesAvailable: Boolean = false,
    /** The Bluetooth media output Android would use (A2DP / LE Audio), if any. */
    val bluetoothMediaOutput: OutputDevice? = null,
    val communicationDevice: String? = null,
    /** From AudioPlaybackCallback: some app is playing media/game audio right now. */
    val mediaAudioActive: Boolean = false,
    /** Voice-call or VoIP audio is playing right now. */
    val voiceAudioActive: Boolean = false,
    val ringtoneActive: Boolean = false,
    val activePlayers: Int = 0,
)

data class SessionInfo(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val title: String?,
    val artist: String?,
    val state: PlayState,
    val canSkip: Boolean,
)

data class MediaSnapshot(
    val accessGranted: Boolean = false,
    val sessions: List<SessionInfo> = emptyList(),
) {
    /** The session Android ranks first, preferring one that is playing. */
    val primary: SessionInfo? get() = sessions.firstOrNull { it.state.isPlaying } ?: sessions.firstOrNull()
}

enum class CallSource(val label: String) {
    AUDIO_MODE("Android audio mode"),
    TELEPHONY("Android telephony"),
}

data class CallSnapshot(
    val phase: CallPhase = CallPhase.IDLE,
    val source: CallSource = CallSource.AUDIO_MODE,
    val preciseTelephony: Boolean = false,
    val voip: Boolean = false,
)

/** What the iPhone companion last told us over Bluetooth LE. */
data class IphoneStatus(
    val call: CallPhase,
    val route: IphoneRoute,
    val routeName: String?,
    val priorityRequested: Boolean,
    val foreground: Boolean,
    val sentAtEpochSec: Long,
)

enum class IphoneRoute(val code: String, val label: String) {
    AIRPODS("ap", "AirPods"),
    BLUETOOTH("bt", "Other Bluetooth"),
    SPEAKER("sp", "Speaker"),
    RECEIVER("rc", "Earpiece"),
    WIRED("wd", "Wired"),
    CARPLAY("ca", "CarPlay"),
    OTHER("ot", "Other"),
    UNKNOWN("un", "Unknown"),
    ;

    companion object {
        fun fromCode(code: String?): IphoneRoute = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

data class CompanionSnapshot(
    val configured: Boolean = false,
    val deviceName: String? = null,
    val linkState: LinkState = LinkState.UNAVAILABLE,
    val scanning: Boolean = false,
    val message: String? = null,
    val iphone: IphoneStatus? = null,
    /** Wall-clock time (ms) the last status from the iPhone arrived. */
    val lastSyncMs: Long? = null,
) {
    fun isFresh(nowMs: Long, maxAgeMs: Long = 3 * 60_000L): Boolean =
        linkState == LinkState.CONNECTED && lastSyncMs != null && nowMs - lastSyncMs <= maxAgeMs
}

enum class ResumeReason(val label: String) {
    ANDROID_CALL("Call on this phone"),
    IPHONE_CALL("iPhone call"),
    HANDOFF("AirPods handed to iPhone"),
}

/** Media that AirSwitch saw playing before an interruption, so it can offer to resume it. */
data class ResumeMemory(
    val packageName: String,
    val appLabel: String,
    val title: String?,
    val reason: ResumeReason,
    val atMs: Long,
)

/** Where AirSwitch can honestly say the earbuds' audio is going. */
sealed interface ActiveAudio {
    /** Confirmed by Android: the earbuds are connected and are a media output here. */
    data class ThisPhone(val name: String) : ActiveAudio
    /** Reported by the companion app on the iPhone at [reportedAtMs]. */
    data class Iphone(val name: String, val reportedAtMs: Long) : ActiveAudio
    /** Neither side can confirm. */
    data class Unknown(val reason: String) : ActiveAudio
}

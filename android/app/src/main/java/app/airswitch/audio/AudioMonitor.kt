package app.airswitch.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import app.airswitch.core.AudioSnapshot
import app.airswitch.core.OutputDevice
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Watches this phone's audio system with permission-free public APIs:
 * output devices, the audio mode (ringing / in call / VoIP), the
 * communication device, and which kinds of audio are playing.
 *
 * Android does not let an app observe other apps' audio focus, so playback
 * interruptions are detected from AudioPlaybackCallback and the audio mode instead.
 */
@Singleton
class AudioMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val am: AudioManager = requireNotNull(context.getSystemService(AudioManager::class.java))
    private val handler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(AudioSnapshot())
    val state: StateFlow<AudioSnapshot> = _state.asStateFlow()
    private var started = false
    private var lastConfigs: List<AudioPlaybackConfiguration> = emptyList()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
    }

    private val modeListener = AudioManager.OnModeChangedListener { refresh() }

    private val communicationListener = AudioManager.OnCommunicationDeviceChangedListener { refresh() }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            lastConfigs = configs.toList()
            refresh()
        }
    }

    fun start() {
        if (started) return
        started = true
        am.registerAudioDeviceCallback(deviceCallback, handler)
        am.addOnModeChangedListener(context.mainExecutor, modeListener)
        am.addOnCommunicationDeviceChangedListener(context.mainExecutor, communicationListener)
        am.registerAudioPlaybackCallback(playbackCallback, handler)
        lastConfigs = am.activePlaybackConfigurations
        refresh()
    }

    fun refresh() {
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.isSink }
            .map { OutputDevice(it.type, typeLabel(it.type), it.productName?.toString().orEmpty(), it.address.ifBlank { null }) }
            .distinctBy { it.type to it.address }
        val btMedia = outputs.firstOrNull { it.type in BT_MEDIA_TYPES }
        val usages = lastConfigs.map { it.audioAttributes.usage }
        val mode = am.mode
        _state.value = AudioSnapshot(
            mode = mode,
            modeLabel = modeLabel(mode),
            outputs = outputs,
            headphonesAvailable = outputs.any { it.type in HEADPHONE_TYPES },
            bluetoothMediaOutput = btMedia,
            communicationDevice = am.communicationDevice?.let { d ->
                "${typeLabel(d.type)}${d.productName?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}"
            },
            mediaAudioActive = usages.any { it == AudioAttributes.USAGE_MEDIA || it == AudioAttributes.USAGE_GAME },
            voiceAudioActive = usages.any { it == AudioAttributes.USAGE_VOICE_COMMUNICATION },
            ringtoneActive = usages.any { it == AudioAttributes.USAGE_NOTIFICATION_RINGTONE },
            activePlayers = lastConfigs.size,
        )
    }

    companion object {
        val BT_MEDIA_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID,
        )
        val HEADPHONE_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
        )

        fun typeLabel(type: Int): String = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Phone speaker"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth media"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth call"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "LE Audio headset"
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> "LE Audio speaker"
            AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing aid"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired headphones"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired headset"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB headset"
            AudioDeviceInfo.TYPE_USB_DEVICE -> "USB audio"
            AudioDeviceInfo.TYPE_HDMI -> "HDMI"
            AudioDeviceInfo.TYPE_TELEPHONY -> "Telephony"
            else -> "Audio device ($type)"
        }

        fun modeLabel(mode: Int): String = when (mode) {
            AudioManager.MODE_NORMAL -> "Normal"
            AudioManager.MODE_RINGTONE -> "Ringing"
            AudioManager.MODE_IN_CALL -> "In a phone call"
            AudioManager.MODE_IN_COMMUNICATION -> "In a VoIP call"
            AudioManager.MODE_CALL_SCREENING -> "Call screening"
            AudioManager.MODE_CALL_REDIRECT -> "Call redirected"
            AudioManager.MODE_COMMUNICATION_REDIRECT -> "VoIP redirected"
            else -> "Mode $mode"
        }
    }
}

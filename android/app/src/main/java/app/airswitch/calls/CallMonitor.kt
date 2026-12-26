package app.airswitch.calls

import android.content.Context
import android.media.AudioManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import app.airswitch.audio.AudioMonitor
import app.airswitch.core.ApplicationScope
import app.airswitch.core.CallPhase
import app.airswitch.core.CallSnapshot
import app.airswitch.core.CallSource
import app.airswitch.core.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Detects calls on THIS Android phone only.
 *
 * Default source: the audio mode (MODE_RINGTONE / MODE_IN_CALL / MODE_IN_COMMUNICATION),
 * which needs no permission and also covers VoIP apps.
 * Optional source: TelephonyCallback.CallStateListener, which needs READ_PHONE_STATE
 * and gives the exact cellular ringing/off-hook state. Phone numbers are never read.
 */
@Singleton
class CallMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    audio: AudioMonitor,
    @ApplicationScope scope: CoroutineScope,
) {
    private val tm: TelephonyManager? = context.getSystemService(TelephonyManager::class.java)
    private val telephonyState = MutableStateFlow<Int?>(null)
    private var callback: TelephonyCallback? = null

    val state: StateFlow<CallSnapshot> = combine(
        audio.state.map { it.mode }.distinctUntilChanged(),
        telephonyState,
    ) { mode, tel -> resolve(mode, tel) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, CallSnapshot())

    val preciseActive: Boolean get() = callback != null

    /** Turn the optional telephony listener on or off. Silently stays off without READ_PHONE_STATE. */
    fun setPreciseEnabled(enabled: Boolean) {
        if (enabled && callback == null && tm != null && Permissions.hasPhoneState(context)) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    telephonyState.value = state
                }
            }
            try {
                tm.registerTelephonyCallback(context.mainExecutor, cb)
                callback = cb
            } catch (_: SecurityException) {
                callback = null
            }
        } else if (!enabled && callback != null) {
            callback?.let { tm?.unregisterTelephonyCallback(it) }
            callback = null
            telephonyState.value = null
        }
    }

    private fun resolve(mode: Int, tel: Int?): CallSnapshot {
        val voip = mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_COMMUNICATION_REDIRECT
        val fromMode = when (mode) {
            AudioManager.MODE_RINGTONE -> CallPhase.RINGING
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_CALL_SCREENING,
            AudioManager.MODE_CALL_REDIRECT,
            AudioManager.MODE_COMMUNICATION_REDIRECT -> CallPhase.ACTIVE
            else -> CallPhase.IDLE
        }
        if (tel == null) return CallSnapshot(fromMode, CallSource.AUDIO_MODE, preciseTelephony = false, voip = voip)
        val fromTel = when (tel) {
            TelephonyManager.CALL_STATE_RINGING -> CallPhase.RINGING
            TelephonyManager.CALL_STATE_OFFHOOK -> CallPhase.ACTIVE
            else -> CallPhase.IDLE
        }
        // A VoIP call shows up only in the audio mode, so it wins when telephony is idle.
        return if (fromTel == CallPhase.IDLE && voip) {
            CallSnapshot(CallPhase.ACTIVE, CallSource.AUDIO_MODE, preciseTelephony = true, voip = true)
        } else {
            CallSnapshot(fromTel, CallSource.TELEPHONY, preciseTelephony = true, voip = false)
        }
    }
}

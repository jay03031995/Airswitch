package app.airswitch.companion

import app.airswitch.core.CallPhase
import app.airswitch.core.IphoneRoute
import app.airswitch.core.IphoneStatus
import app.airswitch.core.PlayState
import org.json.JSONObject
import java.util.UUID

/**
 * Tiny local protocol between AirSwitch (Android, BLE central) and the
 * AirSwitch Companion app (iPhone, BLE peripheral). Payloads are compact JSON
 * so they fit in one BLE notification. Both characteristics require an
 * encrypted (paired) link, so nothing is readable by other nearby devices.
 *
 * iPhone status (notify/read):  {"v":1,"c":"r","r":"ap","n":"AirPods Pro","q":0,"a":"f","t":1767000000}
 *   c = call: i idle, r ringing (incoming), o outgoing (dialing), a active/held
 *   r = route code (see IphoneRoute), n = route name, q = call-priority request,
 *   a = companion app state f foreground / b background, t = epoch seconds
 *
 * Android status (write):  {"v":1,"m":"p","app":"Spotify","e":1,"c":"i","h":0,"t":1767000000}
 *   m = media p playing / s paused / n none, app = media app label,
 *   e = earbuds connected to Android, c = Android call, h = hand-off pending
 */
object CompanionProtocol {
    val SERVICE_UUID: UUID = UUID.fromString("7a1f0001-4c1d-4b5e-9c2e-5a1b0c0d0e01")
    val STATUS_UUID: UUID = UUID.fromString("7a1f0002-4c1d-4b5e-9c2e-5a1b0c0d0e01")
    val COMMAND_UUID: UUID = UUID.fromString("7a1f0003-4c1d-4b5e-9c2e-5a1b0c0d0e01")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    const val VERSION = 1
    const val MAX_APP_LABEL = 20

    fun parseIphoneStatus(bytes: ByteArray?): IphoneStatus? {
        if (bytes == null || bytes.isEmpty()) return null
        return try {
            val o = JSONObject(String(bytes, Charsets.UTF_8))
            if (o.optInt("v", -1) != VERSION) return null
            IphoneStatus(
                call = when (o.optString("c")) {
                    "r" -> CallPhase.RINGING
                    "o" -> CallPhase.OUTGOING
                    "a" -> CallPhase.ACTIVE
                    else -> CallPhase.IDLE
                },
                route = IphoneRoute.fromCode(o.optString("r")),
                routeName = o.optString("n").takeIf { it.isNotBlank() },
                priorityRequested = o.optInt("q", 0) == 1,
                foreground = o.optString("a") == "f",
                sentAtEpochSec = o.optLong("t", 0L),
            )
        } catch (e: Exception) {
            null
        }
    }

    fun encodeAndroidStatus(
        media: PlayState?,
        appLabel: String?,
        earbudsConnected: Boolean,
        androidCall: CallPhase,
        handoffPending: Boolean,
        nowEpochSec: Long,
    ): ByteArray {
        val o = JSONObject()
        o.put("v", VERSION)
        o.put("m", when {
            media == null || media == PlayState.NONE -> "n"
            media.isPlaying -> "p"
            else -> "s"
        })
        appLabel?.take(MAX_APP_LABEL)?.let { o.put("app", it) }
        o.put("e", if (earbudsConnected) 1 else 0)
        o.put("c", when (androidCall) {
            CallPhase.RINGING -> "r"
            CallPhase.IDLE -> "i"
            else -> "a"
        })
        o.put("h", if (handoffPending) 1 else 0)
        o.put("t", nowEpochSec)
        return o.toString().toByteArray(Charsets.UTF_8)
    }
}

package app.airswitch

import app.airswitch.companion.CompanionProtocol
import app.airswitch.core.CallPhase
import app.airswitch.core.IphoneRoute
import app.airswitch.core.PlayState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionProtocolTest {

    @Test
    fun parsesRingingIphoneOnAirPods() {
        val json = """{"v":1,"c":"r","r":"ap","n":"AirPods Pro","q":0,"a":"f","t":1767000000}"""
        val s = CompanionProtocol.parseIphoneStatus(json.toByteArray())!!
        assertEquals(CallPhase.RINGING, s.call)
        assertEquals(IphoneRoute.AIRPODS, s.route)
        assertEquals("AirPods Pro", s.routeName)
        assertFalse(s.priorityRequested)
        assertTrue(s.foreground)
        assertEquals(1767000000L, s.sentAtEpochSec)
    }

    @Test
    fun mapsAllCallCodes() {
        fun call(c: String) = CompanionProtocol.parseIphoneStatus("""{"v":1,"c":"$c","r":"sp","q":1,"a":"b","t":1}""".toByteArray())!!.call
        assertEquals(CallPhase.IDLE, call("i"))
        assertEquals(CallPhase.OUTGOING, call("o"))
        assertEquals(CallPhase.ACTIVE, call("a"))
    }

    @Test
    fun rejectsGarbageAndOtherVersions() {
        assertNull(CompanionProtocol.parseIphoneStatus(null))
        assertNull(CompanionProtocol.parseIphoneStatus(ByteArray(0)))
        assertNull(CompanionProtocol.parseIphoneStatus("not json".toByteArray()))
        assertNull(CompanionProtocol.parseIphoneStatus("""{"v":2,"c":"r"}""".toByteArray()))
    }

    @Test
    fun unknownRouteFallsBack() {
        val s = CompanionProtocol.parseIphoneStatus("""{"v":1,"c":"i","r":"zz","q":0,"a":"b","t":1}""".toByteArray())!!
        assertEquals(IphoneRoute.UNKNOWN, s.route)
        assertNull(s.routeName)
    }

    @Test
    fun encodesAndroidStatusCompactly() {
        val bytes = CompanionProtocol.encodeAndroidStatus(
            media = PlayState.PLAYING,
            appLabel = "A very long media app name that should be cut",
            earbudsConnected = true,
            androidCall = CallPhase.IDLE,
            handoffPending = false,
            nowEpochSec = 42,
        )
        // Must fit one BLE notification at the default negotiated MTU (185 - 3).
        assertTrue(bytes.size <= 182)
        val o = JSONObject(String(bytes))
        assertEquals(1, o.getInt("v"))
        assertEquals("p", o.getString("m"))
        assertEquals(CompanionProtocol.MAX_APP_LABEL, o.getString("app").length)
        assertEquals(1, o.getInt("e"))
        assertEquals("i", o.getString("c"))
        assertEquals(0, o.getInt("h"))
        assertEquals(42L, o.getLong("t"))
    }

    @Test
    fun encodesNoMediaAndCalls() {
        val o = JSONObject(String(CompanionProtocol.encodeAndroidStatus(null, null, false, CallPhase.ACTIVE, true, 1)))
        assertEquals("n", o.getString("m"))
        assertFalse(o.has("app"))
        assertEquals("a", o.getString("c"))
        assertEquals(1, o.getInt("h"))
        val paused = JSONObject(String(CompanionProtocol.encodeAndroidStatus(PlayState.PAUSED, "Spotify", true, CallPhase.RINGING, false, 1)))
        assertEquals("s", paused.getString("m"))
        assertEquals("r", paused.getString("c"))
    }
}

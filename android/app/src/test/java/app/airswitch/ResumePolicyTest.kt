package app.airswitch

import app.airswitch.core.ActiveAudio
import app.airswitch.core.BtAudioDevice
import app.airswitch.core.CallPhase
import app.airswitch.core.IphoneRoute
import app.airswitch.core.IphoneStatus
import app.airswitch.core.OutputDevice
import app.airswitch.core.ResumeMemory
import app.airswitch.core.ResumePolicy
import app.airswitch.core.ResumePolicy.Decision
import app.airswitch.core.ResumeReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumePolicyTest {
    private val now = 1_000_000_000L
    private val mem = ResumeMemory("com.spotify.music", "Spotify", "Song", ResumeReason.ANDROID_CALL, now - 60_000)

    private fun inputs(
        memory: ResumeMemory? = mem,
        auto: Boolean = true,
        notify: Boolean = true,
        window: Int = 30,
        headphones: Boolean = true,
        androidCall: CallPhase = CallPhase.IDLE,
        iphoneCall: CallPhase? = null,
        playing: Boolean = false,
    ) = ResumePolicy.Inputs(memory, now, auto, notify, window, headphones, androidCall, iphoneCall, playing)

    @Test fun autoResumesWhenSafe() = assertEquals(Decision.AUTO_RESUME, ResumePolicy.decide(inputs()))
    @Test fun nothingWithoutMemory() = assertEquals(Decision.NOTHING, ResumePolicy.decide(inputs(memory = null)))
    @Test fun neverResumesDuringAndroidCall() = assertEquals(Decision.NOTHING, ResumePolicy.decide(inputs(androidCall = CallPhase.ACTIVE)))
    @Test fun neverResumesWhileIphoneRings() = assertEquals(Decision.NOTHING, ResumePolicy.decide(inputs(iphoneCall = CallPhase.RINGING)))
    @Test fun doesNotDoublePlay() = assertEquals(Decision.NOTHING, ResumePolicy.decide(inputs(playing = true)))

    @Test fun offersInsteadOfBlastingSpeaker() =
        assertEquals(Decision.OFFER_RESUME, ResumePolicy.decide(inputs(headphones = false)))

    @Test fun offersWhenAutoResumeOff() =
        assertEquals(Decision.OFFER_RESUME, ResumePolicy.decide(inputs(auto = false)))

    @Test fun silentWhenAutoAndNotificationsOff() =
        assertEquals(Decision.NOTHING, ResumePolicy.decide(inputs(auto = false, notify = false)))

    @Test fun expiresAfterWindow() =
        assertEquals(Decision.NOTHING, ResumePolicy.decide(inputs(memory = mem.copy(atMs = now - 31 * 60_000L))))

    @Test fun recentPlaybackWindow() {
        assertTrue(ResumePolicy.wasRecentlyPlaying(now - 2_000, now))
        assertFalse(ResumePolicy.wasRecentlyPlaying(now - 20_000, now))
        assertFalse(ResumePolicy.wasRecentlyPlaying(null, now))
    }

    private val airpods = BtAudioDevice("AA", "AirPods Pro", a2dpConnected = true, headsetConnected = true, leAudioConnected = false, batteryPercent = null, looksLikeAirPods = true)
    private val a2dpOut = OutputDevice(8, "Bluetooth media", "AirPods Pro", "AA")

    @Test fun activeAudioConfirmedOnlyByAndroid() {
        assertTrue(ResumePolicy.activeAudio(airpods, a2dpOut, null, false, null) is ActiveAudio.ThisPhone)
        // Connected but no Bluetooth media route: don't claim it.
        assertTrue(ResumePolicy.activeAudio(airpods, null, null, false, null) is ActiveAudio.Unknown)
    }

    @Test fun iphoneOnlyWhenFreshCompanionReport() {
        val away = airpods.copy(a2dpConnected = false, headsetConnected = false)
        val status = IphoneStatus(CallPhase.IDLE, IphoneRoute.AIRPODS, "AirPods Pro", false, true, 1)
        assertTrue(ResumePolicy.activeAudio(away, null, status, iphoneFresh = true, lastSyncMs = now) is ActiveAudio.Iphone)
        assertTrue(ResumePolicy.activeAudio(away, null, status, iphoneFresh = false, lastSyncMs = now) is ActiveAudio.Unknown)
        val speaker = status.copy(route = IphoneRoute.SPEAKER)
        assertTrue(ResumePolicy.activeAudio(away, null, speaker, iphoneFresh = true, lastSyncMs = now) is ActiveAudio.Unknown)
    }
}

package app.airswitch.automation

import android.content.Context
import app.airswitch.audio.AudioMonitor
import app.airswitch.bluetooth.BluetoothMonitor
import app.airswitch.calls.CallMonitor
import app.airswitch.companion.CompanionLink
import app.airswitch.companion.CompanionProtocol
import app.airswitch.core.ActiveAudio
import app.airswitch.core.ApplicationScope
import app.airswitch.core.AudioSnapshot
import app.airswitch.core.BluetoothSnapshot
import app.airswitch.core.CallPhase
import app.airswitch.core.CallSnapshot
import app.airswitch.core.CompanionSnapshot
import app.airswitch.core.LinkState
import app.airswitch.core.MediaSnapshot
import app.airswitch.core.Permissions
import app.airswitch.core.ResumeMemory
import app.airswitch.core.ResumePolicy
import app.airswitch.core.ResumeReason
import app.airswitch.core.SessionInfo
import app.airswitch.data.AirSwitchSettings
import app.airswitch.data.EventCategory
import app.airswitch.data.EventLog
import app.airswitch.data.SettingsStore
import app.airswitch.media.MediaMonitor
import app.airswitch.notifications.Notifier
import app.airswitch.notifications.StatusContent
import app.airswitch.service.MonitorService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Everything the UI and the status notification show, from real OS state only. */
data class AppState(
    val bluetooth: BluetoothSnapshot = BluetoothSnapshot(),
    val audio: AudioSnapshot = AudioSnapshot(),
    val media: MediaSnapshot = MediaSnapshot(),
    val call: CallSnapshot = CallSnapshot(),
    val companion: CompanionSnapshot = CompanionSnapshot(),
    val settings: AirSwitchSettings = AirSwitchSettings(),
    val resume: ResumeMemory? = null,
    val handoffPending: Boolean = false,
    val activeAudio: ActiveAudio = ActiveAudio.Unknown("Starting"),
    val serviceRunning: Boolean = false,
    val updatedAtMs: Long = 0L,
)

private data class Core(
    val bluetooth: BluetoothSnapshot,
    val audio: AudioSnapshot,
    val media: MediaSnapshot,
    val call: CallSnapshot,
    val companion: CompanionSnapshot,
)

private data class IphoneSignal(val call: CallPhase, val priority: Boolean) {
    val needsAudio: Boolean get() = call.inCall || priority
}

/**
 * Runs AirSwitch's automation rules on top of the monitors.
 *
 * Every rule reacts to an event the OS actually reported (audio mode, telephony
 * state, Bluetooth profile connection, media session state, or a status message
 * from the iPhone companion). Nothing here moves Bluetooth audio between phones.
 */
@Singleton
class AirSwitchController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bluetooth: BluetoothMonitor,
    private val audio: AudioMonitor,
    private val media: MediaMonitor,
    private val calls: CallMonitor,
    private val companion: CompanionLink,
    private val settingsStore: SettingsStore,
    private val notifier: Notifier,
    private val log: EventLog,
    @ApplicationScope private val scope: CoroutineScope,
) {
    val settings: StateFlow<AirSwitchSettings> =
        settingsStore.settings.stateIn(scope, SharingStarted.Eagerly, AirSwitchSettings())

    private val resume = MutableStateFlow<ResumeMemory?>(null)
    private val handoffPending = MutableStateFlow(false)
    private val serviceRunning = MutableStateFlow(false)

    private var lastPlaying: SessionInfo? = null
    private var lastPlayingAtMs: Long? = null
    private var resumeJob: Job? = null
    private var handoffTimeout: Job? = null
    private var started = false

    private val core = combine(bluetooth.state, audio.state, media.state, calls.state, companion.state) { b, a, m, c, comp ->
        Core(b, a, m, c, comp)
    }

    val state: StateFlow<AppState> = combine(core, settings, resume, handoffPending, serviceRunning) { c, s, r, h, svc ->
        val now = System.currentTimeMillis()
        AppState(
            bluetooth = c.bluetooth,
            audio = c.audio,
            media = c.media,
            call = c.call,
            companion = c.companion,
            settings = s,
            resume = r,
            handoffPending = h,
            activeAudio = ResumePolicy.activeAudio(
                earbuds = c.bluetooth.earbuds,
                bluetoothMediaOutput = c.audio.bluetoothMediaOutput,
                iphone = c.companion.iphone,
                iphoneFresh = c.companion.isFresh(now),
                lastSyncMs = c.companion.lastSyncMs,
            ),
            serviceRunning = svc,
            updatedAtMs = now,
        )
    }.stateIn(scope, SharingStarted.Eagerly, AppState())

    fun start() {
        if (started) return
        started = true
        bluetooth.start()
        audio.start()
        media.start()
        companion.start()

        scope.launch {
            settings.collect { s ->
                bluetooth.setPreferredAddress(s.earbudsAddress)
                calls.setPreciseEnabled(s.usePreciseTelephony)
            }
        }
        scope.launch {
            media.state.collect { m ->
                m.sessions.firstOrNull { it.state.isPlaying }?.let {
                    lastPlaying = it
                    lastPlayingAtMs = System.currentTimeMillis()
                }
            }
        }
        scope.launch {
            var previous = CallPhase.IDLE
            calls.state.map { it.phase }.distinctUntilChanged().collect { phase ->
                val was = previous
                previous = phase
                when {
                    !was.inCall && phase.inCall -> onAndroidCallStarted(phase)
                    was.inCall && !phase.inCall -> onAndroidCallEnded()
                }
            }
        }
        scope.launch {
            var previous: Boolean? = null
            bluetooth.state.map { it.earbuds?.connected == true }.distinctUntilChanged().collect { connected ->
                val was = previous
                previous = connected
                if (was == true && !connected) onEarbudsLeftThisPhone()
                if (was == false && connected) onEarbudsReturned()
            }
        }
        scope.launch {
            var previous: IphoneSignal? = null
            companion.state
                .map { c ->
                    val i = c.iphone
                    if (c.linkState == LinkState.CONNECTED && i != null) IphoneSignal(i.call, i.priorityRequested) else null
                }
                .distinctUntilChanged()
                .collect { signal ->
                    // Link down: draw no conclusions from silence, keep the last known signal.
                    if (signal == null) return@collect
                    val was = previous?.needsAudio == true
                    previous = signal
                    if (!was && signal.needsAudio) onIphoneNeedsAudio(signal)
                    if (was && !signal.needsAudio) onIphoneDone()
                }
        }
        // Keep the status notification and the companion in sync, lightly throttled.
        scope.launch {
            state
                .map { st -> if (st.serviceRunning) statusContent(st) else null }
                .distinctUntilChanged()
                .collect { content -> content?.let { notifier.updateStatus(it) } }
        }
        scope.launch {
            state
                .map { st ->
                    val p = st.media.primary
                    listOf(p?.state, p?.appLabel, st.bluetooth.earbuds?.connected == true, st.call.phase, st.handoffPending)
                }
                .distinctUntilChanged()
                .collect {
                    delay(300)
                    val st = state.value
                    val p = st.media.primary
                    companion.publishAndroidStatus(
                        CompanionProtocol.encodeAndroidStatus(
                            media = p?.state,
                            appLabel = p?.appLabel,
                            earbudsConnected = st.bluetooth.earbuds?.connected == true,
                            androidCall = st.call.phase,
                            handoffPending = st.handoffPending,
                            nowEpochSec = System.currentTimeMillis() / 1000,
                        ),
                    )
                }
        }
        scope.launch {
            settings.map { it.loaded to it.persistentNotification }.distinctUntilChanged().collect { ensureService() }
        }
        log.log(EventCategory.SYSTEM, "AirSwitch monitoring started")
    }

    /** Call when the app returns to the foreground or a permission may have changed. */
    fun refreshPermissions() {
        bluetooth.onPermissionsChanged()
        audio.refresh()
        media.refresh()
        calls.setPreciseEnabled(settings.value.usePreciseTelephony)
        companion.onPermissionsChanged()
        ensureService()
    }

    fun onServiceStateChanged(running: Boolean) {
        serviceRunning.value = running
        if (!running) notifier.cancelStatus()
    }

    private fun ensureService() {
        val s = settings.value
        if (!s.loaded) return
        val want = s.persistentNotification && Permissions.hasConnect(context)
        if (want && !serviceRunning.value) MonitorService.start(context)
        if (!want && serviceRunning.value) MonitorService.stop(context)
    }

    // --- Rules: calls on this phone -------------------------------------------

    private fun onAndroidCallStarted(phase: CallPhase) {
        val s = settings.value
        val src = calls.state.value.source.label
        log.log(EventCategory.CALL, "Call ${phase.label.lowercase()} on this phone ($src)")
        resumeJob?.cancel()
        notifier.cancelResume()
        var pausedLabel: String? = null
        if (s.pauseOnAndroidCall) {
            val candidate = playingOrRecent()
            if (media.state.value.sessions.any { it.state.isPlaying }) {
                media.pauseAllPlaying()
                log.log(EventCategory.AUTOMATION, "Paused ${candidate?.appLabel ?: "media"} for the call")
            }
            if (candidate != null) {
                remember(candidate, ResumeReason.ANDROID_CALL)
                pausedLabel = candidate.appLabel
            }
        }
        if (s.smartNotifications && s.callNotifications) notifier.androidCall(pausedLabel)
    }

    private fun onAndroidCallEnded() {
        log.log(EventCategory.CALL, "Call ended on this phone")
        notifier.cancelCall()
        val mem = resume.value ?: return
        if (mem.reason != ResumeReason.ANDROID_CALL) return
        scheduleResumeCheck(settings.value.resumeDelayMs.toLong())
    }

    // --- Rules: AirPods moving between phones ------------------------------------

    private fun onEarbudsLeftThisPhone() {
        val s = settings.value
        handoffTimeout?.cancel()
        handoffPending.value = false
        val candidate = playingOrRecent()
        if (candidate != null && resume.value == null && s.keepNothingForMedia) {
            remember(candidate, ResumeReason.HANDOFF)
        }
    }

    private fun onEarbudsReturned() {
        notifier.cancelSwitch()
        val s = settings.value
        val mem = resume.value ?: return
        if (mem.reason == ResumeReason.ANDROID_CALL || !s.keepNothingForMedia) return
        // Give A2DP a moment to become the media route before deciding.
        scheduleResumeCheck(maxOf(s.resumeDelayMs.toLong(), 2_500L))
    }

    // --- Rules: iPhone (only when the companion reports it) ------------------------

    private fun onIphoneNeedsAudio(signal: IphoneSignal) {
        val s = settings.value
        val what = if (signal.call.inCall) "iPhone ${signal.call.label.lowercase()}" else "iPhone asked for the AirPods"
        log.log(EventCategory.COMPANION, what)
        if (!s.keepIphoneForCalls) {
            log.log(EventCategory.AUTOMATION, "No action: \"Keep iPhone for calls\" is off")
            return
        }
        resumeJob?.cancel()
        val candidate = playingOrRecent()
        if (media.state.value.sessions.any { it.state.isPlaying }) {
            media.pauseAllPlaying()
            log.log(EventCategory.AUTOMATION, "Paused ${candidate?.appLabel ?: "media"} for the iPhone")
        }
        if (candidate != null) remember(candidate, ResumeReason.IPHONE_CALL)
        if (s.smartNotifications && s.notifyIphoneCallPriority && signal.call.inCall) {
            notifier.iphoneCall(ringing = signal.call == CallPhase.RINGING, paused = candidate?.appLabel)
        }
        val earbudsHere = bluetooth.state.value.earbuds?.connected == true
        if (s.smartNotifications && s.showSwitchNotification && earbudsHere) {
            notifier.switchToIphone(
                if (signal.priority) "You asked for the AirPods on the iPhone." else "The iPhone has a call and your AirPods are on this phone.",
            )
        }
    }

    private fun onIphoneDone() {
        log.log(EventCategory.COMPANION, "iPhone call finished")
        notifier.cancelCall()
        notifier.cancelSwitch()
        val s = settings.value
        val mem = resume.value ?: return
        if (mem.reason != ResumeReason.IPHONE_CALL && mem.reason != ResumeReason.HANDOFF) return
        if (!s.keepNothingForMedia) return
        if (bluetooth.state.value.earbuds?.connected == true) {
            scheduleResumeCheck(s.resumeDelayMs.toLong())
        } else if (s.smartNotifications && s.resumeNotifications) {
            notifier.offerResume(mem, needsReconnect = true)
        }
    }

    // --- Resume ---------------------------------------------------------------

    private fun scheduleResumeCheck(delayMs: Long) {
        resumeJob?.cancel()
        resumeJob = scope.launch {
            delay(delayMs)
            evaluateResume()
        }
    }

    private fun evaluateResume() {
        val s = settings.value
        val mem = resume.value ?: return
        val now = System.currentTimeMillis()
        val comp = companion.state.value
        val decision = ResumePolicy.decide(
            ResumePolicy.Inputs(
                memory = mem,
                nowMs = now,
                autoResumeEnabled = s.autoResume,
                resumeNotificationsEnabled = s.smartNotifications && s.resumeNotifications,
                resumeWindowMinutes = s.resumeWindowMinutes,
                headphonesOnThisPhone = audio.state.value.headphonesAvailable,
                androidCall = calls.state.value.phase,
                iphoneCall = if (comp.isFresh(now)) comp.iphone?.call else null,
                mediaAlreadyPlaying = media.state.value.sessions.any { it.state.isPlaying },
            ),
        )
        when (decision) {
            ResumePolicy.Decision.AUTO_RESUME -> doResume(mem, auto = true)
            ResumePolicy.Decision.OFFER_RESUME -> notifier.offerResume(mem, needsReconnect = !audio.state.value.headphonesAvailable)
            ResumePolicy.Decision.NOTHING -> {
                if (now - mem.atMs > s.resumeWindowMinutes * 60_000L) {
                    log.log(EventCategory.AUTOMATION, "Resume window passed for ${mem.appLabel}")
                    resume.value = null
                }
            }
        }
    }

    private fun doResume(mem: ResumeMemory, auto: Boolean) {
        val ok = media.playPackage(mem.packageName)
        log.log(
            EventCategory.AUTOMATION,
            when {
                ok && auto -> "Auto-resumed ${mem.appLabel}"
                ok -> "Resumed ${mem.appLabel}"
                else -> "Couldn't resume ${mem.appLabel}: its media session has ended"
            },
        )
        resume.value = null
        notifier.cancelResume()
        notifier.cancelSwitch()
    }

    private fun remember(session: SessionInfo, reason: ResumeReason) {
        resume.value = ResumeMemory(session.packageName, session.appLabel, session.title, reason, System.currentTimeMillis())
        log.log(EventCategory.AUTOMATION, "Will offer to resume ${session.appLabel} (${reason.label})")
    }

    private fun playingOrRecent(): SessionInfo? {
        val now = System.currentTimeMillis()
        return media.state.value.sessions.firstOrNull { it.state.isPlaying }
            ?: lastPlaying?.takeIf { ResumePolicy.wasRecentlyPlaying(lastPlayingAtMs, now) }
    }

    // --- User actions (UI, notification buttons, Quick Settings tile) ------------

    fun play(id: String? = null) { media.play(id) }
    fun pauseMedia(id: String? = null) { media.pause(id) }
    fun toggle(id: String? = null) = media.toggle(id)
    fun next(id: String? = null) = media.next(id)
    fun previous(id: String? = null) = media.previous(id)

    fun resumeRemembered(userInitiated: Boolean) {
        val mem = resume.value
        if (mem != null) {
            doResume(mem, auto = !userInitiated)
        } else if (userInitiated) {
            media.play()
        }
    }

    fun dismissResume() {
        resume.value = null
        notifier.cancelResume()
    }

    /** User-operated call priority: pause here and guide the user to pick the AirPods on the iPhone. */
    fun handOffToIphone() {
        val s = settings.value
        val candidate = playingOrRecent()
        if (media.state.value.sessions.any { it.state.isPlaying }) media.pauseAllPlaying()
        if (candidate != null) remember(candidate, ResumeReason.HANDOFF)
        handoffPending.value = true
        handoffTimeout?.cancel()
        handoffTimeout = scope.launch {
            delay(10 * 60_000L)
            handoffPending.value = false
        }
        log.log(EventCategory.AUTOMATION, "Hand-off to iPhone started by you")
        if (s.showSwitchNotification) notifier.switchToIphone("You started a hand-off from this phone.")
    }

    fun cancelHandoff() {
        handoffTimeout?.cancel()
        handoffPending.value = false
        notifier.cancelSwitch()
    }

    fun startCompanionPairing() = companion.startPairingScan()
    fun stopCompanionPairing() = companion.stopScan()
    fun forgetCompanion() = companion.forget()

    fun sendTestNotification() = notifier.test()

    fun updateSettings(transform: (AirSwitchSettings) -> AirSwitchSettings) {
        scope.launch { settingsStore.update(transform) }
    }

    fun statusContent(st: AppState): StatusContent {
        val p = st.media.primary
        val mediaLine = if (st.settings.mediaInPersistent && p != null) {
            listOfNotNull(p.appLabel, p.title).joinToString(": ") + " · " + p.state.label
        } else {
            null
        }
        return StatusContent(
            earbudsName = st.bluetooth.earbuds?.name,
            earbudsState = st.bluetooth.earbudsState,
            activeAudio = st.activeAudio,
            mediaLine = mediaLine,
            resume = st.resume,
        )
    }
}

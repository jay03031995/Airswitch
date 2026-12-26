package app.airswitch.media

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import app.airswitch.core.MediaSnapshot
import app.airswitch.core.Permissions
import app.airswitch.core.PlayState
import app.airswitch.core.SessionInfo
import app.airswitch.service.AirSwitchNotificationListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lists other apps' media sessions (Spotify, YouTube, YouTube Music, ...) and
 * sends them play/pause/skip through their own MediaSession. Android only allows
 * this for apps with Notification access, which is why AirSwitch asks for it.
 * Apps that don't publish a media session can't be controlled.
 */
@Singleton
class MediaMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val msm: MediaSessionManager? = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, AirSwitchNotificationListener::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val controllers = LinkedHashMap<String, MediaController>()
    private val callbacks = HashMap<String, MediaController.Callback>()
    private var listenerRegistered = false

    private val _state = MutableStateFlow(MediaSnapshot())
    val state: StateFlow<MediaSnapshot> = _state.asStateFlow()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        update(list.orEmpty())
    }

    fun start() = refresh()

    fun refresh() {
        val manager = msm
        if (manager == null || !Permissions.notificationListenerEnabled(context)) {
            clearAll()
            _state.value = MediaSnapshot(accessGranted = false)
            return
        }
        try {
            if (!listenerRegistered) {
                manager.addOnActiveSessionsChangedListener(sessionsListener, component, handler)
                listenerRegistered = true
            }
            update(manager.getActiveSessions(component))
        } catch (e: SecurityException) {
            listenerRegistered = false
            clearAll()
            _state.value = MediaSnapshot(accessGranted = false)
        }
    }

    private fun idOf(c: MediaController) = "${c.packageName}#${c.sessionToken.hashCode()}"

    private fun update(list: List<MediaController>) {
        // getActiveSessions returns fresh controller objects each time, so re-register on all of them.
        clearAll()
        list.forEach { c ->
            val id = idOf(c)
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                override fun onSessionDestroyed() = refresh()
            }
            c.registerCallback(cb, handler)
            controllers[id] = c
            callbacks[id] = cb
        }
        publish()
    }

    private fun clearAll() {
        callbacks.forEach { (id, cb) -> controllers[id]?.unregisterCallback(cb) }
        callbacks.clear()
        controllers.clear()
    }

    private fun publish() {
        _state.value = MediaSnapshot(accessGranted = true, sessions = controllers.map { (id, c) -> c.toInfo(id) })
    }

    private fun MediaController.toInfo(id: String): SessionInfo {
        val ps = playbackState
        val md = metadata
        val actions = ps?.actions ?: 0L
        return SessionInfo(
            id = id,
            packageName = packageName,
            appLabel = appLabel(packageName),
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            state = mapState(ps?.state),
            canSkip = actions and (PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L,
        )
    }

    private fun appLabel(pkg: String): String = runCatching {
        val pm = context.packageManager
        val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(info).toString()
    }.getOrDefault(pkg)

    // --- Controls ---------------------------------------------------------

    private fun controller(id: String?): MediaController? =
        id?.let { controllers[it] } ?: controllers.values.firstOrNull { mapState(it.playbackState?.state).isPlaying }
            ?: controllers.values.firstOrNull()

    fun controllerForPackage(pkg: String): MediaController? = controllers.values.firstOrNull { it.packageName == pkg }

    fun play(id: String? = null): Boolean = controller(id)?.let { it.transportControls.play(); true } ?: false
    fun pause(id: String? = null): Boolean = controller(id)?.let { it.transportControls.pause(); true } ?: false
    fun next(id: String? = null) { controller(id)?.transportControls?.skipToNext() }
    fun previous(id: String? = null) { controller(id)?.transportControls?.skipToPrevious() }

    fun toggle(id: String? = null) {
        val c = controller(id) ?: return
        if (mapState(c.playbackState?.state).isPlaying) c.transportControls.pause() else c.transportControls.play()
    }

    /** Resume a specific app if it still has a session. Returns false when it no longer does. */
    fun playPackage(pkg: String): Boolean = controllerForPackage(pkg)?.let { it.transportControls.play(); true } ?: false

    /** Pause every session that is currently playing. Returns the ones that were. */
    fun pauseAllPlaying(): List<SessionInfo> {
        val playing = _state.value.sessions.filter { it.state.isPlaying }
        playing.forEach { s -> controllers[s.id]?.transportControls?.pause() }
        return playing
    }

    companion object {
        fun mapState(state: Int?): PlayState = when (state) {
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING,
            PlaybackState.STATE_SKIPPING_TO_NEXT,
            PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> PlayState.PLAYING
            PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING -> PlayState.BUFFERING
            PlaybackState.STATE_PAUSED -> PlayState.PAUSED
            PlaybackState.STATE_STOPPED, PlaybackState.STATE_ERROR -> PlayState.STOPPED
            else -> PlayState.NONE
        }
    }
}

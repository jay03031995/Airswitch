package app.airswitch.notifications

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import app.airswitch.MainActivity
import app.airswitch.R
import app.airswitch.core.ActiveAudio
import app.airswitch.core.LinkState
import app.airswitch.core.ResumeMemory
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** What the persistent status notification shows. Built from real state only. */
data class StatusContent(
    val earbudsName: String?,
    val earbudsState: LinkState,
    val activeAudio: ActiveAudio,
    val mediaLine: String?,
    val resume: ResumeMemory?,
)

@Singleton
class Notifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val nm: NotificationManager = requireNotNull(context.getSystemService(NotificationManager::class.java))

    fun createChannels() {
        val channels = listOf(
            NotificationChannel(CH_STATUS, "AirPods & music status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Persistent status: where the AirPods are connected and what is playing"
                setShowBadge(false)
            },
            NotificationChannel(CH_CALLS, "Call events", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "A call started on this phone or on the iPhone (when the companion reports it)"
            },
            NotificationChannel(CH_SWITCH, "Switching suggestions", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Prompts to move the AirPods to the iPhone for a call"
            },
            NotificationChannel(CH_RESUME, "Resume music", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Offers to resume music after a call or hand-off"
            },
        )
        nm.createNotificationChannels(channels)
    }

    fun canPost(): Boolean = nm.areNotificationsEnabled()

    // --- Persistent status ----------------------------------------------------

    fun buildStatus(content: StatusContent): Notification {
        val title = when (val a = content.activeAudio) {
            is ActiveAudio.ThisPhone -> "${a.name} on this phone"
            is ActiveAudio.Iphone -> "${a.name} on iPhone"
            is ActiveAudio.Unknown -> "${content.earbudsName ?: "AirPods"}: ${content.earbudsState.label}"
        }
        val text = buildList {
            content.mediaLine?.let { add(it) }
            content.resume?.let { add("Paused: ${it.appLabel} (${it.reason.label})") }
        }.joinToString(" · ").ifEmpty { "Watching Bluetooth, media and calls" }

        val builder = Notification.Builder(context, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat_airswitch)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STATUS)
            .setContentIntent(openApp())
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(action("Hand off to iPhone", ActionReceiver.ACTION_HANDOFF, 1))
        if (content.resume != null) builder.addAction(action("Resume music", ActionReceiver.ACTION_RESUME, 2))
        builder.addAction(Notification.Action.Builder(null, "Bluetooth", openBluetoothSettings()).build())
        return builder.build()
    }

    fun updateStatus(content: StatusContent) = post(ID_STATUS, buildStatus(content))

    // --- Event notifications --------------------------------------------------

    fun androidCall(paused: String?) = post(
        ID_CALL,
        base(CH_CALLS, "Call on this phone", paused?.let { "Paused $it. It can resume when the call ends." } ?: "Media will stay paused during the call.")
            .setCategory(Notification.CATEGORY_CALL)
            .setTimeoutAfter(10 * 60_000L)
            .build(),
    )

    fun iphoneCall(ringing: Boolean, paused: String?) = post(
        ID_CALL,
        base(
            CH_CALLS,
            if (ringing) "iPhone is ringing" else "Call on iPhone",
            listOfNotNull(paused?.let { "Paused $it on this phone." }, "Reported by AirSwitch Companion.").joinToString(" "),
        ).setCategory(Notification.CATEGORY_CALL).setTimeoutAfter(10 * 60_000L).build(),
    )

    /** Guidance only. AirSwitch cannot move the AirPods; iOS does when the user picks them. */
    fun switchToIphone(reason: String) = post(
        ID_SWITCH,
        base(CH_SWITCH, "Move AirPods to the iPhone", reason)
            .setStyle(
                Notification.BigTextStyle().bigText(
                    "$reason\nOn the iPhone: open Control Center, tap the AirPlay icon on the music card and choose your AirPods " +
                        "(or pick them from the audio button on the call screen). They will leave this phone.",
                ),
            )
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .setTimeoutAfter(15 * 60_000L)
            .addAction(action("Resume here", ActionReceiver.ACTION_RESUME, 3))
            .build(),
    )

    fun offerResume(memory: ResumeMemory, needsReconnect: Boolean) {
        val text = if (needsReconnect) {
            "Reconnect the AirPods to this phone, then resume ${memory.appLabel}."
        } else {
            "Tap to resume ${memory.appLabel}."
        }
        val b = base(CH_RESUME, if (needsReconnect) "Call ended" else "Resume music?", text)
            .setTimeoutAfter(30 * 60_000L)
            .addAction(action("Resume music", ActionReceiver.ACTION_RESUME, 4))
            .addAction(action("Dismiss", ActionReceiver.ACTION_DISMISS_RESUME, 5))
        if (needsReconnect) b.addAction(Notification.Action.Builder(null, "Bluetooth", openBluetoothSettings()).build())
        post(ID_RESUME, b.build())
    }

    fun test() = post(ID_TEST, base(CH_STATUS, "AirSwitch notifications work", "This is a test from the Notifications screen.").setTimeoutAfter(60_000L).build())

    fun cancelCall() = nm.cancel(ID_CALL)
    fun cancelSwitch() = nm.cancel(ID_SWITCH)
    fun cancelResume() = nm.cancel(ID_RESUME)
    fun cancelStatus() = nm.cancel(ID_STATUS)

    // --- Helpers --------------------------------------------------------------

    private fun base(channel: String, title: String, text: String) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_airswitch)
        .setContentTitle(title)
        .setContentText(text)
        .setAutoCancel(true)
        .setContentIntent(openApp())

    @SuppressLint("MissingPermission")
    private fun post(id: Int, n: Notification) {
        if (!nm.areNotificationsEnabled()) return
        try {
            nm.notify(id, n)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS was revoked; nothing to do.
        }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Activity PendingIntent (not a broadcast trampoline, which Android 12+ blocks). */
    fun openBluetoothSettings(): PendingIntent = PendingIntent.getActivity(
        context, 10,
        Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(label: String, action: String, requestCode: Int): Notification.Action {
        val pi = PendingIntent.getBroadcast(
            context, requestCode,
            Intent(context, ActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Action.Builder(null, label, pi).build()
    }

    companion object {
        const val CH_STATUS = "status"
        const val CH_CALLS = "call_events"
        const val CH_SWITCH = "switching"
        const val CH_RESUME = "resume"
        val CHANNELS = listOf(
            CH_STATUS to "AirPods & music status",
            CH_CALLS to "Call events",
            CH_SWITCH to "Switching suggestions",
            CH_RESUME to "Resume music",
        )

        const val ID_STATUS = 1
        const val ID_CALL = 2
        const val ID_SWITCH = 3
        const val ID_RESUME = 4
        const val ID_TEST = 9
    }
}

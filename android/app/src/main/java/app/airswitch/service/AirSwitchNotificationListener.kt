package app.airswitch.service

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.airswitch.di.appEntryPoint

/**
 * Exists only because Android grants MediaSessionManager.getActiveSessions() to
 * apps with Notification access. AirSwitch never reads, stores or sends
 * notification contents: the callbacks below are intentionally empty.
 * While enabled, the system keeps this service bound, which also keeps
 * AirSwitch's monitors running in the background and after a reboot.
 */
class AirSwitchNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        connected = true
        val controller = appEntryPoint().controller()
        controller.start()
        controller.refreshPermissions()
    }

    override fun onListenerDisconnected() {
        connected = false
        requestRebind(ComponentName(this, AirSwitchNotificationListener::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit

    companion object {
        @Volatile
        var connected: Boolean = false
            private set
    }
}

package app.airswitch.core

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import app.airswitch.service.AirSwitchNotificationListener

object Permissions {
    val NEARBY = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)

    fun granted(context: Context, permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun hasConnect(context: Context) = granted(context, Manifest.permission.BLUETOOTH_CONNECT)
    fun hasScan(context: Context) = granted(context, Manifest.permission.BLUETOOTH_SCAN)
    fun hasPhoneState(context: Context) = granted(context, Manifest.permission.READ_PHONE_STATE)

    fun notificationsAllowed(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true

    /** True when the user has enabled AirSwitch under Notification access (needed for media sessions). */
    fun notificationListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val mine = ComponentName(context, AirSwitchNotificationListener::class.java)
        return flat.split(':').mapNotNull { ComponentName.unflattenFromString(it) }.any { it == mine }
    }

    fun batteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
}

data class PermissionStatus(
    val nearbyDevices: Boolean,
    val notifications: Boolean,
    val notificationAccess: Boolean,
    val phoneState: Boolean,
    val batteryUnrestricted: Boolean,
) {
    val coreReady: Boolean get() = nearbyDevices && notificationAccess

    companion object {
        fun read(context: Context) = PermissionStatus(
            nearbyDevices = Permissions.hasConnect(context) && Permissions.hasScan(context),
            notifications = Permissions.notificationsAllowed(context),
            notificationAccess = Permissions.notificationListenerEnabled(context),
            phoneState = Permissions.hasPhoneState(context),
            batteryUnrestricted = Permissions.batteryUnrestricted(context),
        )
    }
}

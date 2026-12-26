package app.airswitch.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import app.airswitch.service.AirSwitchNotificationListener

/** Only documented Settings screens. AirSwitch never toggles Bluetooth or routes audio itself. */
object SystemIntents {
    private fun Context.launch(intent: Intent): Boolean = try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }

    /** Lists paired devices; one tap on the AirPods connects them to this phone. */
    fun bluetoothSettings(context: Context) = context.launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

    fun notificationAccess(context: Context) {
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            ComponentName(context, AirSwitchNotificationListener::class.java).flattenToString(),
        )
        if (!context.launch(detail)) context.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun appNotificationSettings(context: Context) = context.launch(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )

    fun channelSettings(context: Context, channelId: String) = context.launch(
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, channelId),
    )

    /** App info: where "Allow restricted settings" lives for sideloaded apps on Android 13+. */
    fun appDetails(context: Context) = context.launch(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
    )

    fun batteryOptimization(context: Context) = context.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    fun openApp(context: Context, packageName: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(packageName)?.let { context.launch(it) } ?: false
}

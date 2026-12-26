package app.airswitch.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import app.airswitch.data.EventCategory
import app.airswitch.di.appEntryPoint

/**
 * Optional foreground service ("connected device" type) that shows the
 * persistent status notification and keeps the iPhone companion link alive
 * while the screen is off. AirSwitch still works without it whenever
 * Notification access is enabled, just with no persistent notification.
 */
class MonitorService : Service() {

    override fun onCreate() {
        super.onCreate()
        val ep = appEntryPoint()
        val controller = ep.controller()
        controller.start()
        try {
            startForeground(
                app.airswitch.notifications.Notifier.ID_STATUS,
                ep.notifier().buildStatus(controller.statusContent(controller.state.value)),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
            running = true
            controller.onServiceStateChanged(true)
        } catch (e: Exception) {
            // Missing Nearby-devices permission or a background-start restriction.
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        running = false
        appEntryPoint().controller().onServiceStateChanged(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        var running = false
            private set

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, MonitorService::class.java))
            } catch (e: Exception) {
                // ForegroundServiceStartNotAllowedException when started from the background.
                context.appEntryPointLog("Status notification couldn't start from the background; open AirSwitch once.")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MonitorService::class.java))
        }

        private fun Context.appEntryPointLog(msg: String) {
            runCatching { appEntryPoint().log().log(EventCategory.SYSTEM, msg) }
        }
    }
}

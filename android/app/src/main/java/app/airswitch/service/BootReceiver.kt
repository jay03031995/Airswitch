package app.airswitch.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.airswitch.core.Permissions
import app.airswitch.di.appEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Restarts the optional status notification after a reboot or app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val s = app.appEntryPoint().settings().settings.first()
                if (s.onboarded && s.persistentNotification && Permissions.hasConnect(app)) {
                    MonitorService.start(app)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

package app.airswitch.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.airswitch.di.appEntryPoint

/** Handles notification buttons. Every action here was pressed by the user. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val controller = context.appEntryPoint().controller()
        when (intent.action) {
            ACTION_RESUME -> controller.resumeRemembered(userInitiated = true)
            ACTION_PAUSE -> controller.pauseMedia()
            ACTION_HANDOFF -> controller.handOffToIphone()
            ACTION_DISMISS_RESUME -> controller.dismissResume()
        }
    }

    companion object {
        const val ACTION_RESUME = "app.airswitch.action.RESUME"
        const val ACTION_PAUSE = "app.airswitch.action.PAUSE"
        const val ACTION_HANDOFF = "app.airswitch.action.HANDOFF"
        const val ACTION_DISMISS_RESUME = "app.airswitch.action.DISMISS_RESUME"
    }
}

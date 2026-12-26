package app.airswitch

import android.app.Application
import app.airswitch.automation.AirSwitchController
import app.airswitch.notifications.Notifier
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class AirSwitchApp : Application() {
    @Inject lateinit var notifier: Notifier
    @Inject lateinit var controller: AirSwitchController

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        controller.start()
    }
}

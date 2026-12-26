package app.airswitch.di

import android.content.Context
import app.airswitch.automation.AirSwitchController
import app.airswitch.data.SettingsStore
import app.airswitch.notifications.Notifier
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** Lets system-bound components (services, receivers, tile) reach the singletons. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppEntryPoint {
    fun controller(): AirSwitchController
    fun notifier(): Notifier
    fun settings(): SettingsStore
    fun log(): app.airswitch.data.EventLog
}

fun Context.appEntryPoint(): AppEntryPoint =
    EntryPointAccessors.fromApplication(applicationContext, AppEntryPoint::class.java)

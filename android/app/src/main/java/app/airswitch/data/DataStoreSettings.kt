package app.airswitch.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "airswitch_settings")

@Singleton
class DataStoreSettings @Inject constructor(
    @ApplicationContext private val context: Context,
) : SettingsStore {

    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val earbuds = stringPreferencesKey("earbuds_address")
        val companionAddress = stringPreferencesKey("companion_address")
        val companionName = stringPreferencesKey("companion_name")
        val companionEnabled = booleanPreferencesKey("companion_enabled")
        val pauseOnAndroidCall = booleanPreferencesKey("pause_on_android_call")
        val notifyIphone = booleanPreferencesKey("notify_iphone_call_priority")
        val showSwitch = booleanPreferencesKey("show_switch_notification")
        val autoResume = booleanPreferencesKey("auto_resume")
        val keepIphone = booleanPreferencesKey("keep_iphone_for_calls")
        val keepNothing = booleanPreferencesKey("keep_nothing_for_media")
        val resumeWindow = intPreferencesKey("resume_window_minutes")
        val resumeDelay = intPreferencesKey("resume_delay_ms")
        val precise = booleanPreferencesKey("precise_telephony")
        val smart = booleanPreferencesKey("smart_notifications")
        val persistent = booleanPreferencesKey("persistent_notification")
        val mediaInPersistent = booleanPreferencesKey("media_in_persistent")
        val callNotif = booleanPreferencesKey("call_notifications")
        val resumeNotif = booleanPreferencesKey("resume_notifications")
    }

    override val settings: Flow<AirSwitchSettings> = context.dataStore.data.map { currentFrom(it) }

    override suspend fun update(transform: (AirSwitchSettings) -> AirSwitchSettings) {
        context.dataStore.edit { p ->
            val current = currentFrom(p)
            val n = transform(current)
            p[K.onboarded] = n.onboarded
            p.putOrRemove(K.earbuds, n.earbudsAddress)
            p.putOrRemove(K.companionAddress, n.companionAddress)
            p.putOrRemove(K.companionName, n.companionName)
            p[K.companionEnabled] = n.companionEnabled
            p[K.pauseOnAndroidCall] = n.pauseOnAndroidCall
            p[K.notifyIphone] = n.notifyIphoneCallPriority
            p[K.showSwitch] = n.showSwitchNotification
            p[K.autoResume] = n.autoResume
            p[K.keepIphone] = n.keepIphoneForCalls
            p[K.keepNothing] = n.keepNothingForMedia
            p[K.resumeWindow] = n.resumeWindowMinutes
            p[K.resumeDelay] = n.resumeDelayMs
            p[K.precise] = n.usePreciseTelephony
            p[K.smart] = n.smartNotifications
            p[K.persistent] = n.persistentNotification
            p[K.mediaInPersistent] = n.mediaInPersistent
            p[K.callNotif] = n.callNotifications
            p[K.resumeNotif] = n.resumeNotifications
        }
    }

    private fun currentFrom(p: Preferences): AirSwitchSettings {
        val d = AirSwitchSettings()
        return d.copy(
            loaded = true,
            onboarded = p[K.onboarded] ?: d.onboarded,
            earbudsAddress = p[K.earbuds],
            companionAddress = p[K.companionAddress],
            companionName = p[K.companionName],
            companionEnabled = p[K.companionEnabled] ?: d.companionEnabled,
            pauseOnAndroidCall = p[K.pauseOnAndroidCall] ?: d.pauseOnAndroidCall,
            notifyIphoneCallPriority = p[K.notifyIphone] ?: d.notifyIphoneCallPriority,
            showSwitchNotification = p[K.showSwitch] ?: d.showSwitchNotification,
            autoResume = p[K.autoResume] ?: d.autoResume,
            keepIphoneForCalls = p[K.keepIphone] ?: d.keepIphoneForCalls,
            keepNothingForMedia = p[K.keepNothing] ?: d.keepNothingForMedia,
            resumeWindowMinutes = p[K.resumeWindow] ?: d.resumeWindowMinutes,
            resumeDelayMs = p[K.resumeDelay] ?: d.resumeDelayMs,
            usePreciseTelephony = p[K.precise] ?: d.usePreciseTelephony,
            smartNotifications = p[K.smart] ?: d.smartNotifications,
            persistentNotification = p[K.persistent] ?: d.persistentNotification,
            mediaInPersistent = p[K.mediaInPersistent] ?: d.mediaInPersistent,
            callNotifications = p[K.callNotif] ?: d.callNotifications,
            resumeNotifications = p[K.resumeNotif] ?: d.resumeNotifications,
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.putOrRemove(
        key: Preferences.Key<String>, value: String?,
    ) {
        if (value == null) remove(key) else this[key] = value
    }
}

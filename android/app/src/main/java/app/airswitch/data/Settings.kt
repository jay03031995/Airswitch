package app.airswitch.data

import kotlinx.coroutines.flow.Flow

data class AirSwitchSettings(
    val loaded: Boolean = false,
    val onboarded: Boolean = false,
    /** Earbuds chosen by the user; null means auto-detect a paired device named "AirPods". */
    val earbudsAddress: String? = null,
    val companionAddress: String? = null,
    val companionName: String? = null,
    val companionEnabled: Boolean = true,

    // Automation rules
    val pauseOnAndroidCall: Boolean = true,
    val notifyIphoneCallPriority: Boolean = true,
    val showSwitchNotification: Boolean = true,
    /** Off by default: music only resumes by itself once the user turns this on. */
    val autoResume: Boolean = false,
    val keepIphoneForCalls: Boolean = true,
    val keepNothingForMedia: Boolean = true,
    val resumeWindowMinutes: Int = 30,
    val resumeDelayMs: Int = 2_000,
    val usePreciseTelephony: Boolean = false,

    // Notifications
    val smartNotifications: Boolean = true,
    val persistentNotification: Boolean = true,
    val mediaInPersistent: Boolean = true,
    val callNotifications: Boolean = true,
    val resumeNotifications: Boolean = true,
)

/** Local-only settings store (DataStore in the app). */
interface SettingsStore {
    val settings: Flow<AirSwitchSettings>
    suspend fun update(transform: (AirSwitchSettings) -> AirSwitchSettings)
}

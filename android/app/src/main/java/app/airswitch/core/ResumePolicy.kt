package app.airswitch.core

/**
 * Pure decision rules for pausing and resuming. Kept free of Android types so it
 * is unit-tested on the JVM.
 */
object ResumePolicy {

    /** How recently media must have been playing to count as "interrupted" (players often pause themselves first). */
    const val RECENT_PLAYBACK_MS = 8_000L

    fun wasRecentlyPlaying(lastPlayingAtMs: Long?, nowMs: Long): Boolean =
        lastPlayingAtMs != null && nowMs - lastPlayingAtMs <= RECENT_PLAYBACK_MS

    enum class Decision { AUTO_RESUME, OFFER_RESUME, NOTHING }

    data class Inputs(
        val memory: ResumeMemory?,
        val nowMs: Long,
        val autoResumeEnabled: Boolean,
        val resumeNotificationsEnabled: Boolean,
        val resumeWindowMinutes: Int,
        /** Headphones are an output on this phone, so resuming will not play out loud on the speaker. */
        val headphonesOnThisPhone: Boolean,
        val androidCall: CallPhase,
        /** iPhone call state if the companion has reported it recently, else null. */
        val iphoneCall: CallPhase?,
        val mediaAlreadyPlaying: Boolean,
    )

    fun decide(i: Inputs): Decision {
        val memory = i.memory ?: return Decision.NOTHING
        if (i.mediaAlreadyPlaying) return Decision.NOTHING
        val ageMs = i.nowMs - memory.atMs
        if (ageMs < 0 || ageMs > i.resumeWindowMinutes * 60_000L) return Decision.NOTHING
        val anyCall = i.androidCall.inCall || (i.iphoneCall?.inCall == true)
        if (anyCall) return Decision.NOTHING
        if (i.autoResumeEnabled && i.headphonesOnThisPhone) return Decision.AUTO_RESUME
        return if (i.resumeNotificationsEnabled) Decision.OFFER_RESUME else Decision.NOTHING
    }

    /** Which active-audio statement the UI may make, strictly from confirmed sources. */
    fun activeAudio(
        earbuds: BtAudioDevice?,
        bluetoothMediaOutput: OutputDevice?,
        iphone: IphoneStatus?,
        iphoneFresh: Boolean,
        lastSyncMs: Long?,
    ): ActiveAudio {
        if (earbuds != null && earbuds.connected && bluetoothMediaOutput != null) {
            return ActiveAudio.ThisPhone(earbuds.name)
        }
        if (iphone != null && iphoneFresh && lastSyncMs != null && iphone.route == IphoneRoute.AIRPODS) {
            return ActiveAudio.Iphone(iphone.routeName ?: "AirPods", lastSyncMs)
        }
        return when {
            earbuds == null -> ActiveAudio.Unknown("Earbuds are not paired with this phone")
            !earbuds.connected -> ActiveAudio.Unknown("Not connected to this phone. They may be on the iPhone or in the case.")
            else -> ActiveAudio.Unknown("Connected, but Android is not routing media to them")
        }
    }
}

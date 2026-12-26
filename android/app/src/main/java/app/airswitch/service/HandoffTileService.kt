package app.airswitch.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.airswitch.core.ResumeReason
import app.airswitch.di.appEntryPoint

/**
 * Quick Settings tile for the user-operated workflow:
 *  - tap once: pause music here and get the "pick AirPods on the iPhone" prompt
 *  - tap again (after a hand-off): resume the paused music on this phone
 */
class HandoffTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    override fun onClick() {
        super.onClick()
        val controller = appEntryPoint().controller()
        controller.start()
        val st = controller.state.value
        if (st.resume != null && (st.resume.reason == ResumeReason.HANDOFF || st.resume.reason == ResumeReason.IPHONE_CALL)) {
            controller.resumeRemembered(userInitiated = true)
        } else {
            controller.handOffToIphone()
        }
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val st = appEntryPoint().controller().state.value
        val canResume = st.resume != null && st.resume.reason != ResumeReason.ANDROID_CALL
        tile.label = if (canResume) "Resume music" else "AirPods to iPhone"
        tile.subtitle = if (canResume) st.resume?.appLabel else "Pause & hand off"
        tile.state = if (canResume) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}

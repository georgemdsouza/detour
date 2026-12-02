package com.georgedsouza.detour.blocking

import android.content.Context
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import com.georgedsouza.detour.system.logging.AppLog

/**
 * Pauses a blocked app's video or audio. Needs Notification access for Detour:
 * without it Android won't hand over other apps' media controls.
 */
object MediaPauser {

    private var warnedNoAccess = false

    /** Pauses [pkg] if it's playing. Returns true if something was paused. */
    fun pause(context: Context, pkg: String): Boolean {
        val sessions = context.getSystemService(MediaSessionManager::class.java)
        val controllers = try {
            sessions.getActiveSessions(MediaControlListener.component(context))
        } catch (_: SecurityException) {
            if (!warnedNoAccess) {
                warnedNoAccess = true
                AppLog.w("Media", "Notification access is off: can't pause blocked videos")
            }
            return false
        }
        warnedNoAccess = false

        val playing = controllers.filter {
            it.packageName == pkg && it.playbackState?.state == PlaybackState.STATE_PLAYING
        }
        playing.forEach { it.transportControls.pause() }
        if (playing.isNotEmpty()) AppLog.i("Media", "Paused playback in $pkg")
        return playing.isNotEmpty()
    }
}

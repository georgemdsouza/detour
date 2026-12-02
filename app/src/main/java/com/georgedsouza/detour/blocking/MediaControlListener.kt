package com.georgedsouza.detour.blocking

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService

/**
 * Exists only so Android grants Detour control of other apps' media players
 * (see [MediaPauser]). Notifications themselves are never read.
 */
class MediaControlListener : NotificationListenerService() {

    companion object {
        fun component(context: Context) = ComponentName(context, MediaControlListener::class.java)

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == component(context) }
        }
    }
}

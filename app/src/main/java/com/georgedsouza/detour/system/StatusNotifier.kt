package com.georgedsouza.detour.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.georgedsouza.detour.MainActivity
import com.georgedsouza.detour.R
import com.georgedsouza.detour.core.BlockStateEngine
import com.georgedsouza.detour.data.Snapshot
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The ongoing notification: "Blocking until 18:00", "Paused" with a countdown, or "Not blocking". */
object StatusNotifier {

    private const val CHANNEL_ID = "status"
    private const val NOTIFICATION_ID = 1

    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
    private val dayTimeFormat = DateTimeFormatter.ofPattern("EEE HH:mm")

    /** Safe to call repeatedly: Android ignores a channel that already exists. */
    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Block status", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows whether Detour is blocking right now"
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun show(context: Context, snap: Snapshot, now: LocalDateTime) {
        // Android 13+ asks the user first; without permission there's nothing to show.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val activeGroup = snap.activeGroup ?: return
        val state = snap.stateAt(now) ?: return
        val groups = state.enforcingGroups.joinToString(" · ") { it.name }

        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_status)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openApp)

        val pausedUntil = state.pausedUntil
        when {
            state.blocking -> builder
                .setContentTitle("Blocking until ${state.until?.format(timeFormat)}")
                .setContentText(groups)
            pausedUntil != null -> builder
                .setContentTitle("Paused · blocking resumes at ${pausedUntil.format(timeFormat)}")
                .setContentText(groups)
                // A live countdown, drawn by Android: no need to update the notification every minute.
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(pausedUntil.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
            else -> {
                val next = BlockStateEngine.nextChange(now, activeGroup, snap.focusAt(now), snap.pauses)
                builder
                    .setContentTitle("Not blocking")
                    .setContentText(
                        if (next != null) "${activeGroup.name} · next block ${next.format(dayTimeFormat)}" else "${activeGroup.name} · no blocks scheduled",
                    )
            }
        }
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }
}

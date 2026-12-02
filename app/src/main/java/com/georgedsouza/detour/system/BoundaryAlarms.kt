package com.georgedsouza.detour.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.system.logging.AppLog
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Wakes the app when a block starts or ends, or a pause ends, so the status notification
 * stays right. Only the notification depends on this: blocking itself is worked out from
 * the clock on every accessibility event, so a late or dropped alarm never stops a block.
 */
object BoundaryAlarms {

    /** Replaces any earlier alarm. [at] null cancels it. */
    fun schedule(context: Context, at: LocalDateTime?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, BoundaryReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (at == null) {
            alarms.cancel(intent)
            return
        }
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        } else {
            // Without the exact-alarm permission Android may run this a few minutes late.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        }
    }
}

/** Receives the boundary alarm. */
class BoundaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppLog.i("Alarm", "Boundary alarm fired")
        refreshStatus(context)
    }
}

/** Alarms are forgotten on reboot; set the next one again once the phone has started. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        AppLog.i("Alarm", "Phone booted")
        refreshStatus(context)
    }
}

/**
 * Updates the notification and the next alarm from the database. `goAsync` keeps the
 * receiver alive until the database read finishes (receivers are otherwise stopped as
 * soon as onReceive returns).
 */
private fun BroadcastReceiver.refreshStatus(context: Context) {
    val pending = goAsync()
    val app = DetourApp.from(context)
    app.appScope.launch {
        try {
            app.refreshStatus()
        } finally {
            pending.finish()
        }
    }
}

package com.georgedsouza.detour.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.security.advancedprotection.AdvancedProtectionManager
import androidx.core.content.ContextCompat
import com.georgedsouza.detour.blocking.BlockerAccessibilityService
import com.georgedsouza.detour.blocking.MediaControlListener

/** Where a setup step stands. */
enum class CheckState {
    OK,
    NEEDS_DOING,

    /** Android doesn't let apps check this one; the user ticks it once they've done it. */
    TICK_WHEN_DONE,
}

data class SetupCheck(
    val id: String,
    val title: String,
    /** What to do, in plain steps. Shown while it isn't done. */
    val howTo: String,
    val state: CheckState,
    val buttonLabel: String,
    val intent: Intent,
    /** True for checks the user confirms themselves. */
    val manual: Boolean = false,
)

/**
 * Everything Detour needs switched on to block reliably on a Samsung phone. Used by the
 * Settings checklist and the Share logs header.
 */
object SetupChecks {

    private const val PREFS = "setup"

    fun all(context: Context): List<SetupCheck> {
        val pkg = context.packageName
        val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        val serviceEnabled = BlockerAccessibilityService.isEnabled(context)
        val serviceRunning = serviceEnabled && BlockerAccessibilityService.isRunning

        return listOf(
            SetupCheck(
                id = "accessibility",
                title = when {
                    serviceRunning -> "Blocker is running"
                    serviceEnabled -> "Blocker is switched on but not running"
                    else -> "Turn on the blocker"
                },
                howTo = if (serviceEnabled) {
                    "Samsung sometimes leaves it stuck after an update. Open Accessibility → Installed apps → Detour, switch it off, then on again."
                } else {
                    "Open Accessibility → Installed apps → Detour and switch it on. Detour can't block anything without it."
                },
                state = if (serviceRunning) CheckState.OK else CheckState.NEEDS_DOING,
                buttonLabel = "Open Accessibility",
                intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            ),
            SetupCheck(
                id = "restricted",
                title = "Allow restricted settings",
                howTo = "Android asks for this before a sideloaded app can use Accessibility. On Detour's App info page, tap ⋮ (top right), then Allow restricted settings.",
                // Accessibility can't be switched on without it, so a working blocker means it's allowed.
                state = if (serviceEnabled) CheckState.OK else CheckState.NEEDS_DOING,
                buttonLabel = "Open App info",
                intent = appInfo,
            ),
            SetupCheck(
                id = "notificationAccess",
                title = "Let Detour pause videos",
                howTo = "Notification access lets Detour pause a blocked video. It never reads your notifications.",
                state = if (MediaControlListener.isEnabled(context)) CheckState.OK else CheckState.NEEDS_DOING,
                buttonLabel = "Open Notification access",
                intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            ),
            SetupCheck(
                id = "notifications",
                title = "Allow notifications",
                howTo = "Shows whether a block is on, and until when, in your notification shade.",
                state = if (notificationsAllowed(context)) CheckState.OK else CheckState.NEEDS_DOING,
                buttonLabel = "Open notification settings",
                intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
            ),
            SetupCheck(
                id = "battery",
                title = "Battery: Unrestricted",
                howTo = "Stops Android putting Detour to sleep to save battery. Choose Allow on the next screen.",
                state = if (batteryUnrestricted(context)) CheckState.OK else CheckState.NEEDS_DOING,
                buttonLabel = "Allow",
                intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")),
            ),
            manual(
                context,
                id = "neverSleeping",
                title = "Add Detour to Never sleeping apps",
                howTo = "Samsung has its own sleep list on top of Android's. Settings → Battery → Background usage limits → Never sleeping apps → + → Detour.",
                buttonLabel = "Open Settings",
                intent = Intent(Settings.ACTION_SETTINGS),
            ),
            advancedProtection(context),
            manual(
                context,
                id = "autoBlocker",
                title = "Turn off Auto Blocker",
                howTo = "Samsung's Auto Blocker stops sideloaded installs and USB debugging, which updates to Detour need. Settings → Security and privacy → Auto Blocker → off.",
                buttonLabel = "Open Security settings",
                intent = Intent(Settings.ACTION_SECURITY_SETTINGS),
            ),
        )
    }

    /** How many steps still need doing (ticked manual steps count as done). */
    fun remaining(context: Context): Int = all(context).count { it.state != CheckState.OK }

    fun setTicked(context: Context, id: String, ticked: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(id, ticked).apply()
    }

    private fun manual(context: Context, id: String, title: String, howTo: String, buttonLabel: String, intent: Intent): SetupCheck {
        val ticked = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(id, false)
        return SetupCheck(id, title, howTo, if (ticked) CheckState.OK else CheckState.TICK_WHEN_DONE, buttonLabel, intent, manual = true)
    }

    /** Advanced Protection can stop accessibility apps that aren't for accessibility. Checkable on Android 16+. */
    private fun advancedProtection(context: Context): SetupCheck {
        val title = "Advanced Protection is off"
        val howTo = "Android's Advanced Protection can switch off apps like Detour. Settings → Security and privacy → Advanced Protection → off."
        val intent = Intent(Settings.ACTION_SECURITY_SETTINGS)
        val enabled = if (Build.VERSION.SDK_INT >= 36) {
            runCatching { context.getSystemService(AdvancedProtectionManager::class.java)?.isAdvancedProtectionEnabled }.getOrNull()
        } else {
            null
        }
        return when (enabled) {
            null -> manual(context, "advancedProtection", title, howTo, "Open Security settings", intent)
            true -> SetupCheck("advancedProtection", "Turn off Advanced Protection", howTo, CheckState.NEEDS_DOING, "Open Security settings", intent)
            false -> SetupCheck("advancedProtection", title, howTo, CheckState.OK, "Open Security settings", intent)
        }
    }

    fun notificationsAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun batteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
}

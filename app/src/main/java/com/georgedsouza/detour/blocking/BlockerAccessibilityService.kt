package com.georgedsouza.detour.blocking

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.BlockStateEngine
import com.georgedsouza.detour.core.BlockedItem
import com.georgedsouza.detour.core.Matcher
import com.georgedsouza.detour.core.Target
import com.georgedsouza.detour.data.Snapshot
import com.georgedsouza.detour.system.logging.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * The single enforcement point. Android calls [onAccessibilityEvent] whenever a window
 * changes; we work out the block state from the clock and bounce blocked apps.
 */
class BlockerAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Latest settings, kept in memory so each event is checked without touching the database. */
    @Volatile
    private var snapshot: Snapshot? = null

    /** The app the user is actually in, ignoring keyboards and overlays. */
    private var foregroundPackage: String? = null

    /** Keyboards, system UI and our own screens: they sit on top of the real app. */
    private var ignoredPackages: Set<String> = emptySet()

    private var lastBounceAt = 0L

    override fun onServiceConnected() {
        AppLog.i(TAG, "Service connected")
        ignoredPackages = keyboardPackages() + setOf(packageName, "com.android.systemui")

        scope.launch {
            DetourApp.from(this@BlockerAccessibilityService).repository.snapshots.collect { snapshot = it }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg in ignoredPackages) return

        val switched = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != foregroundPackage
        if (switched) {
            foregroundPackage = pkg
            AppLog.d(TAG, "Foreground: $pkg")
        }
        // Content changes from the current app also count, so a block that starts
        // while you're already scrolling still kicks in.
        if (pkg == foregroundPackage) enforce(pkg, logAllowed = switched)
    }

    private fun enforce(pkg: String, logAllowed: Boolean) {
        val snap = snapshot ?: return
        val activeGroup = snap.activeGroup ?: return
        val now = LocalDateTime.now()

        val state = BlockStateEngine.evaluate(now, activeGroup, snap.focusAt(now), snap.pauses)
        if (!state.blocking) return

        val groupNames = state.enforcingGroups.joinToString { snap.nameOf(it) }
        val match = Matcher.match(Target.App(pkg), state.enforcingGroups)
        if (match == null) {
            if (logAllowed) AppLog.i(TAG, "allowed $pkg (enforcing: $groupNames)")
            return
        }

        // Several events arrive per app launch; act once.
        val elapsed = SystemClock.elapsedRealtime()
        if (elapsed - lastBounceAt < BOUNCE_COOLDOWN_MS) return
        lastBounceAt = elapsed

        val reason = "${snap.nameOf(match.group)} · ${describe(match.item)}"
        AppLog.i(TAG, "BLOCKED $pkg ($reason) until ${state.until}")
        performGlobalAction(GLOBAL_ACTION_HOME)
        startActivity(BlockActivity.intent(this, until = state.until, reason = reason))
    }

    private fun describe(item: BlockedItem): String = when (item) {
        is BlockedItem.PresetItem -> "preset ${item.preset.displayName}"
        is BlockedItem.App -> "app ${item.packageName}"
        is BlockedItem.Domain -> "domain ${item.domain}"
    }

    private fun keyboardPackages(): Set<String> {
        val imm = getSystemService(InputMethodManager::class.java)
        return imm.enabledInputMethodList.map { it.packageName }.toSet()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        AppLog.w(TAG, "Service destroyed")
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Blocker"
        private const val BOUNCE_COOLDOWN_MS = 1500L

        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, BlockerAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
        }
    }
}

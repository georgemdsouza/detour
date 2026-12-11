package com.georgedsouza.detour.blocking

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.provider.Browser
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.BlockState
import com.georgedsouza.detour.core.BlockStateEngine
import com.georgedsouza.detour.core.BlockedItem
import com.georgedsouza.detour.core.Match
import com.georgedsouza.detour.core.Matcher
import com.georgedsouza.detour.core.StatKind
import com.georgedsouza.detour.core.Target
import com.georgedsouza.detour.data.Snapshot
import com.georgedsouza.detour.system.logging.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime

/**
 * The single enforcement point. Android calls [onAccessibilityEvent] whenever a window
 * changes; we work out the block state from the clock and bounce blocked apps, sites
 * and Detour's own settings pages.
 */
class BlockerAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())

    /** Latest settings, kept in memory so each event is checked without touching the database. */
    @Volatile
    private var snapshot: Snapshot? = null

    /** The app the user is actually in, ignoring keyboards and overlays. */
    private var foregroundPackage: String? = null

    /**
     * Keyboards and system UI: they sit on top of the real app. Our own block screen is not
     * ignored, so while it covers a blocked app that app no longer counts as in front.
     */
    private var ignoredPackages: Set<String> = emptySet()

    /** Installed browsers we can't read: blocked outright during a block. */
    private var unsupportedBrowsers: Set<String> = emptySet()

    /** Last domain seen per browser, so each page visit is recorded once. */
    private val lastDomainByBrowser = mutableMapOf<String, String>()

    /** Browsers whose address bar went missing, so we warn once per session. */
    private val warnedMissingBar = mutableSetOf<String>()

    private var lastBounceAt = 0L
    private var lastPipHandledAt = 0L
    private var lastPipScanAt = 0L

    // Browsers and Settings fire many content events while a page loads; read the
    // screen once things settle instead of on every event.
    private val screenCheck = Runnable { checkScreen() }

    override fun onServiceConnected() {
        isRunning = true
        ignoredPackages = keyboardPackages() + "com.android.systemui"
        unsupportedBrowsers = installedBrowsers() - BrowserUrlReader.supportedBrowsers - packageName
        AppLog.i(TAG, "Service connected (unsupported browsers: ${unsupportedBrowsers.ifEmpty { "none" }})")

        scope.launch {
            DetourApp.from(this@BlockerAccessibilityService).repository.snapshots.collect {
                snapshot = it
                // Settings changed, e.g. Focus now just started: look for a floating video right away.
                checkPictureInPicture()
                scheduleBoundaryCheck()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // A floating video keeps sending events, so this also catches one that was already
        // floating when a block started. Throttled: listing windows isn't free.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            SystemClock.elapsedRealtime() - lastPipScanAt >= PIP_SCAN_INTERVAL_MS
        ) {
            lastPipScanAt = SystemClock.elapsedRealtime()
            checkPictureInPicture()
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in ignoredPackages) return

        val switched = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != foregroundPackage
        if (switched) {
            foregroundPackage = pkg
            AppLog.d(TAG, "Foreground: $pkg")
        }
        // Content changes from the current app also count, so a block that starts
        // while you're already scrolling still kicks in.
        if (pkg != foregroundPackage) return

        enforceApp(pkg, logAllowed = switched)
        if (pkg in BrowserUrlReader.supportedBrowsers || pkg in SettingsGuard.guardedPackages) {
            handler.removeCallbacks(screenCheck)
            handler.postDelayed(screenCheck, SCREEN_CHECK_DELAY_MS)
        }
    }

    private fun enforceApp(pkg: String, logAllowed: Boolean) {
        val (snap, state) = currentState() ?: return
        if (!state.blocking) return

        if (pkg in unsupportedBrowsers) {
            bounce("BLOCKED $pkg (unsupported browser)", state, statTarget = pkg, reason = "During a block, only Chrome, Samsung Internet, Firefox, Brave and Edge can be used.")
            return
        }

        val match = Matcher.match(Target.App(pkg), state.enforcingGroups)
        if (match == null) {
            if (logAllowed) AppLog.i(TAG, "allowed $pkg (enforcing: ${state.enforcingGroups.joinToString { snap.nameOf(it) }})")
            return
        }
        bounce("BLOCKED $pkg (${snap.nameOf(match.group)} · ${describe(match.item)})", state, blockScreenText(match, snap), pauseApp = pkg, statTarget = pkg)
    }

    /**
     * Video apps like YouTube shrink into a floating picture-in-picture window when covered
     * while playing. During a block we pause the app (when it reports playback) and close the
     * window with the "dismiss" accessibility action, the same one screen readers use.
     * While such a window exists we keep checking, so reopening it doesn't last.
     */
    private fun checkPictureInPicture() {
        val (_, state) = currentState() ?: return
        if (!state.blocking) return
        if (SystemClock.elapsedRealtime() - lastPipHandledAt < PIP_RETRY_MS) return

        for (window in windows) {
            if (!window.isInPictureInPictureMode) continue
            val root = window.root ?: continue
            val pkg = root.packageName?.toString() ?: continue
            if (Matcher.match(Target.App(pkg), state.enforcingGroups) == null) continue

            lastPipHandledAt = SystemClock.elapsedRealtime()
            handler.removeCallbacks(pipWatch)
        handler.removeCallbacks(boundaryCheck)
            handler.postDelayed(pipWatch, PIP_RETRY_MS + 100)

            MediaPauser.pause(this, pkg)
            val dismissed = root.performAction(AccessibilityNodeInfo.ACTION_DISMISS)
            AppLog.i(TAG, "BLOCKED $pkg (picture-in-picture): dismiss ${if (dismissed) "accepted" else "refused"}")
            if (!dismissed) {
                val actions = root.actionList.joinToString { it.label?.toString() ?: "id ${it.id}" }
                AppLog.d(TAG, "Picture-in-picture window actions: $actions")
            }
            return
        }
    }

    private val pipWatch = Runnable { checkPictureInPicture() }

    /**
     * When a block starts or a pause ends, an app that's already open (say, a video playing
     * with no screen changes) sends no events. So we look again at that moment ourselves.
     */
    private fun scheduleBoundaryCheck() {
        handler.removeCallbacks(boundaryCheck)
        val snap = snapshot ?: return
        val activeGroup = snap.activeGroup ?: return
        val now = LocalDateTime.now()
        val next = BlockStateEngine.nextChange(now, activeGroup, snap.focusAt(now), snap.pauses) ?: return
        // A second late, so the clock is safely past the boundary when we look.
        handler.postDelayed(boundaryCheck, Duration.between(now, next).toMillis() + 1_000)
    }

    private val boundaryCheck = Runnable {
        val (snap, state) = currentState() ?: return@Runnable
        AppLog.i(TAG, "Block state changed: ${if (state.blocking) "blocking, enforcing ${state.enforcingGroups.joinToString { snap.nameOf(it) }}" else "not blocking"} (in front: ${foregroundPackage ?: "unknown"})")
        recheck.run()
        checkPictureInPicture()
        scheduleBoundaryCheck()
    }

    /** Runs shortly after browser or Settings events settle. */
    private fun checkScreen() {
        val pkg = foregroundPackage ?: return
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return

        if (pkg in BrowserUrlReader.supportedBrowsers) {
            when (val reading = BrowserUrlReader.read(root, pkg)) {
                is AddressBarReading.Site -> onSite(pkg, reading.domain)
                AddressBarReading.NotASite -> Unit
                AddressBarReading.NotFound -> if (warnedMissingBar.add(pkg)) {
                    AppLog.w("Browser", "Address bar not found in $pkg v${versionOf(pkg)}")
                }
            }
        } else if (pkg in SettingsGuard.guardedPackages) {
            val (_, state) = currentState() ?: return
            // Locks hold during a pause too, or pausing would let you switch Detour off.
            if (state.enforcingGroups.isEmpty()) return
            if (SettingsGuard.isGuardedScreen(root, pkg, appLabel = applicationInfo.loadLabel(packageManager).toString())) {
                bounce("BLOCKED $pkg (Detour settings page)", state, reason = "Detour's settings stay locked until the block ends.")
            }
        }
    }

    private fun onSite(browser: String, domain: String) {
        // Record every new page's domain, inside and outside blocks, for the Visited sites screen.
        if (lastDomainByBrowser[browser] != domain) {
            lastDomainByBrowser[browser] = domain
            AppLog.d("Browser", "Visit $domain in $browser")
            val app = DetourApp.from(this)
            app.appScope.launch { app.repository.recordVisit(domain) }
        }

        val (snap, state) = currentState() ?: return
        if (!state.blocking) return
        val match = Matcher.match(Target.Site(domain), state.enforcingGroups) ?: return

        bounce("BLOCKED $domain in $browser (${snap.nameOf(match.group)} · ${describe(match.item)})", state, blockScreenText(match, snap), leaveSiteIn = browser, statTarget = domain.removePrefix("www."))
    }

    /**
     * Shows the block screen on top of the blocked app. We don't press Home first: leaving
     * an app via Home makes video apps like YouTube shrink into a floating window and keep
     * playing. With [leaveSiteIn], that browser is first sent to a neutral page, so reopening
     * it doesn't land on the blocked site again. (Pressing Back isn't enough: sites like
     * Facebook leave several redirects in the history.) With [pauseApp], that app's media is
     * paused first, so a video app doesn't shrink into a floating window when covered.
     */
    private fun bounce(
        logLine: String,
        state: BlockState,
        reason: String,
        leaveSiteIn: String? = null,
        pauseApp: String? = null,
        /** Counted on the stats card as a blocked attempt; null for Detour's own settings pages. */
        statTarget: String? = null,
    ) {
        // Several events arrive per launch or page load; act once, then look again when the
        // cooldown ends in case the user went straight back.
        val sinceLast = SystemClock.elapsedRealtime() - lastBounceAt
        if (sinceLast < BOUNCE_COOLDOWN_MS) {
            handler.removeCallbacks(recheck)
            handler.postDelayed(recheck, BOUNCE_COOLDOWN_MS - sinceLast + 50)
            return
        }
        lastBounceAt = SystemClock.elapsedRealtime()

        AppLog.i(TAG, "$logLine until ${state.until}")
        if (statTarget != null) {
            val app = DetourApp.from(this)
            app.appScope.launch { app.repository.recordStat(StatKind.BLOCKED, statTarget) }
        }
        val showBlockScreen = Runnable {
            startActivity(BlockActivity.intent(this, until = state.until, reason = reason))
        }
        when {
            leaveSiteIn != null && openNeutralPage(leaveSiteIn) -> handler.postDelayed(showBlockScreen, LEAVE_SITE_SETTLE_MS)
            pauseApp != null && MediaPauser.pause(this, pauseApp) -> handler.postDelayed(showBlockScreen, PAUSE_SETTLE_MS)
            else -> showBlockScreen.run()
        }
    }

    /** Re-runs the checks for whatever is in front now. */
    private val recheck = Runnable {
        foregroundPackage?.let { enforceApp(it, logAllowed = false) }
        checkScreen()
    }

    /** Opens a neutral page in [browser]. Chrome reuses one tab per calling app, so this doesn't pile up tabs. */
    private fun openNeutralPage(browser: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(NEUTRAL_PAGE))
            .setPackage(browser)
            .putExtra(Browser.EXTRA_APPLICATION_ID, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { startActivity(intent) }
            .onFailure { AppLog.w(TAG, "Couldn't open neutral page in $browser: ${it.message}") }
            .isSuccess
    }

    private fun currentState(): Pair<Snapshot, BlockState>? {
        val snap = snapshot ?: return null
        val state = snap.stateAt(LocalDateTime.now()) ?: return null
        return snap to state
    }

    /** What the block screen says, e.g. "YouTube is blocked by Work." */
    private fun blockScreenText(match: Match, snap: Snapshot): String {
        val what = when (val item = match.item) {
            is BlockedItem.PresetItem -> item.preset.displayName
            is BlockedItem.App -> runCatching { packageManager.getApplicationInfo(item.packageName, 0).loadLabel(packageManager).toString() }
                .getOrDefault(item.packageName)
            is BlockedItem.Domain -> item.domain
        }
        return "$what is blocked by ${snap.nameOf(match.group)}."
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

    /** Apps that can open web links. */
    private fun installedBrowsers(): Set<String> {
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return packageManager.queryIntentActivities(webIntent, 0).map { it.activityInfo.packageName }.toSet()
    }

    private fun versionOf(pkg: String): String =
        runCatching { packageManager.getPackageInfo(pkg, 0).versionName }.getOrNull() ?: "?"

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        isRunning = false
        AppLog.w(TAG, "Service destroyed")
        handler.removeCallbacks(screenCheck)
        handler.removeCallbacks(recheck)
        handler.removeCallbacks(pipWatch)
        handler.removeCallbacks(boundaryCheck)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Blocker"
        private const val BOUNCE_COOLDOWN_MS = 1500L
        private const val SCREEN_CHECK_DELAY_MS = 300L
        private const val LEAVE_SITE_SETTLE_MS = 600L
        private const val PIP_RETRY_MS = 2000L
        private const val PIP_SCAN_INTERVAL_MS = 1000L
        private const val PAUSE_SETTLE_MS = 250L
        private const val NEUTRAL_PAGE = "https://www.google.com"

        /**
         * True while Android has the service connected. One UI can leave it "enabled" in
         * Settings but never connect it; [isEnabled] alone can't tell.
         */
        @Volatile
        var isRunning = false
            private set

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

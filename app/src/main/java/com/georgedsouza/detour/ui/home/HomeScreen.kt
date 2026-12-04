package com.georgedsouza.detour.ui.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.blocking.BlockerAccessibilityService
import com.georgedsouza.detour.blocking.MediaControlListener
import com.georgedsouza.detour.core.BlockStateEngine
import com.georgedsouza.detour.system.logging.AppLog
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.NavRow
import com.georgedsouza.detour.ui.common.PrimaryButton
import com.georgedsouza.detour.ui.common.QuietButton
import com.georgedsouza.detour.ui.common.Section
import com.georgedsouza.detour.ui.common.SignPanel
import com.georgedsouza.detour.ui.common.dayTimeFormat
import com.georgedsouza.detour.ui.common.describeDuration
import com.georgedsouza.detour.ui.common.launchEdit
import com.georgedsouza.detour.ui.common.rememberNow
import com.georgedsouza.detour.ui.common.timeFormat
import com.georgedsouza.detour.ui.theme.Palette
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM")

@Composable
fun HomeScreen(onOpenFeed: () -> Unit, onOpenGroups: () -> Unit, onOpenHistory: () -> Unit, onPause: () -> Unit) {
    val context = LocalContext.current
    val app = remember { DetourApp.from(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val snapshot by app.repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    val now = rememberNow()
    var showFocusDialog by remember { mutableStateOf(false) }

    var serviceEnabled by remember { mutableStateOf(false) }
    var mediaControlEnabled by remember { mutableStateOf(false) }
    var notificationsAllowed by remember { mutableStateOf(true) }
    // Re-check whenever we come back from the Settings app.
    LifecycleResumeEffect(Unit) {
        serviceEnabled = BlockerAccessibilityService.isEnabled(context)
        mediaControlEnabled = MediaControlListener.isEnabled(context)
        notificationsAllowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose { }
    }
    // Asks Android for the notifications permission; the lambda runs with the user's answer.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted
        if (granted) app.appScope.launch { app.refreshStatus() }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            val snap = snapshot
            val activeGroup = snap?.activeGroup
            val state = snap?.stateAt(now)

            Text("Detour", style = MaterialTheme.typography.headlineLarge)
            Hint(now.format(dateFormat))
            Spacer(Modifier.height(24.dp))

            // The one thing this screen is for: are you blocked right now, and until when?
            val pausedUntil = state?.pausedUntil
            val groupNames = state?.enforcingGroups.orEmpty().joinToString(" and ") { it.name }
            when {
                snap == null || activeGroup == null || state == null -> Hint("Loading…")
                state.blocking -> SignPanel {
                    Text("Blocking until", style = MaterialTheme.typography.titleMedium)
                    Text(state.until?.format(timeFormat).orEmpty(), style = MaterialTheme.typography.displayLarge)
                    state.until?.let { Text("${describeDuration(now, it)} to go · $groupNames", style = MaterialTheme.typography.bodyMedium) }
                    Spacer(Modifier.height(6.dp))
                    QuietButton("Take a pause…", onClick = onPause, color = Palette.Asphalt)
                }
                pausedUntil != null -> {
                    Text("Paused", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Blocking comes back at ${pausedUntil.format(timeFormat)}, in ${describeDuration(now, pausedUntil)}.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                else -> {
                    Text("Nothing's blocked", style = MaterialTheme.typography.headlineMedium)
                    val next = BlockStateEngine.nextChange(now, activeGroup, snap.focusAt(now), snap.pauses)
                    Text(
                        if (next != null) "${activeGroup.name} starts again ${next.format(dayTimeFormat)}." else "${activeGroup.name} has no times set.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            val runningFocus = snap?.focusAt(now)
            if (runningFocus != null) {
                Hint("Focus now with ${runningFocus.group.name} runs until ${runningFocus.end.format(timeFormat)}.")
            } else {
                PrimaryButton("Focus now", onClick = { showFocusDialog = true }, enabled = snap != null)
            }

            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NavRow("Reading", detail = "Saved links and papers", onClick = onOpenFeed)
            NavRow("Groups", detail = activeGroup?.name, onClick = onOpenGroups)
            NavRow("Sites you've visited", onClick = onOpenHistory)

            // Only bring up setup when something needs doing.
            val problems = buildList {
                if (!serviceEnabled) add(Triple("Detour can't block anything until its accessibility service is on.", "Open Accessibility settings") {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                })
                if (!mediaControlEnabled) add(Triple("Blocked videos may keep playing without notification access.", "Open Notification access") {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                })
                if (!notificationsAllowed && Build.VERSION.SDK_INT >= 33) add(Triple("Allow notifications to see the block status in your notification shade.", "Allow notifications") {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                })
            }
            if (problems.isNotEmpty()) {
                Section("Needs your attention") {
                    for ((message, action, onClick) in problems) {
                        Text(message, style = MaterialTheme.typography.bodyLarge)
                        QuietButton(action, onClick = onClick)
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
            val detailedUntil = AppLog.detailedUntil?.takeIf { it.isAfter(now) }
            TextButton(onClick = {
                AppLog.detailedUntil = LocalDateTime.now().plusHours(1)
                AppLog.i("App", "Detailed logging on for 1 hour")
            }) {
                Text(
                    if (detailedUntil != null) "Detailed logging on until ${detailedUntil.format(timeFormat)}" else "Turn on detailed logging for an hour",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    val snap = snapshot
    val activeGroup = snap?.activeGroup
    if (showFocusDialog && snap != null && activeGroup != null) {
        FocusNowDialog(
            groups = snap.groups,
            activeGroupId = activeGroup.id,
            onStart = { groupId, minutes ->
                showFocusDialog = false
                launchEdit(scope, snackbar) { app.repository.startFocus(groupId, minutes) }
            },
            onDismiss = { showFocusDialog = false },
        )
    }
}

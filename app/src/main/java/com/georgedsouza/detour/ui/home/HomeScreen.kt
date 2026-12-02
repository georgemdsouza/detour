package com.georgedsouza.detour.ui.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.georgedsouza.detour.ui.common.DetourScaffold
import com.georgedsouza.detour.ui.common.Section
import com.georgedsouza.detour.ui.common.dayTimeFormat
import com.georgedsouza.detour.ui.common.describeDuration
import com.georgedsouza.detour.ui.common.launchEdit
import com.georgedsouza.detour.ui.common.rememberNow
import com.georgedsouza.detour.ui.common.timeFormat
import kotlinx.coroutines.launch
import java.time.LocalDateTime

@Composable
fun HomeScreen(onOpenGroups: () -> Unit, onOpenHistory: () -> Unit, onPause: () -> Unit) {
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

    DetourScaffold(title = "Detour", onBack = null, snackbar = snackbar) { innerPadding ->
        Column(
            modifier = Modifier.padding(innerPadding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val snap = snapshot
            val activeGroup = snap?.activeGroup
            val state = snap?.stateAt(now)

            Section("Right now") {
                val pausedUntil = state?.pausedUntil
                when {
                    snap == null || activeGroup == null || state == null -> Text("Loading…")
                    state.blocking -> {
                        val until = state.until
                        Text("🔒 Blocking until ${until?.format(timeFormat)}", style = MaterialTheme.typography.titleLarge)
                        if (until != null) Text("${describeDuration(now, until)} left")
                    }
                    pausedUntil != null -> {
                        Text("⏸ Paused until ${pausedUntil.format(timeFormat)}", style = MaterialTheme.typography.titleLarge)
                        Text("${describeDuration(now, pausedUntil)} left")
                    }
                    else -> {
                        Text("Not blocking", style = MaterialTheme.typography.titleLarge)
                        val next = BlockStateEngine.nextChange(now, activeGroup, snap.focusAt(now), snap.pauses)
                        Text(if (next != null) "Next block ${next.format(dayTimeFormat)}" else "No blocks scheduled")
                    }
                }
                if (state != null && state.enforcingGroups.isNotEmpty()) {
                    Text("Enforcing: ${state.enforcingGroups.joinToString { it.name }}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (state?.blocking == true) {
                    OutlinedButton(onClick = onPause, modifier = Modifier.fillMaxWidth()) { Text("Pause…") }
                }
                val runningFocus = snap?.focusAt(now)
                if (runningFocus != null) {
                    Text(
                        "Focus now (${runningFocus.group.name}) until ${runningFocus.end.format(timeFormat)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Button(onClick = { showFocusDialog = true }, enabled = snap != null, modifier = Modifier.fillMaxWidth()) {
                        Text("Focus now…")
                    }
                }
            }

            Section("Groups") {
                Text("Active group: ${activeGroup?.name ?: "…"}")
                OutlinedButton(onClick = onOpenGroups, modifier = Modifier.fillMaxWidth()) { Text("Groups, schedules and blocked lists") }
                OutlinedButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth()) { Text("Visited sites") }
            }

            Section("Setup") {
                Text(if (serviceEnabled) "✅ Blocker service enabled" else "❌ Blocker service disabled")
                if (!serviceEnabled) {
                    OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                        Text("Open Accessibility settings")
                    }
                }
                Text(if (mediaControlEnabled) "✅ Notification access (pauses blocked videos)" else "❌ Notification access off: blocked videos can keep playing")
                if (!mediaControlEnabled) {
                    OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                        Text("Open Notification access settings")
                    }
                }
                Text(if (notificationsAllowed) "✅ Status notification allowed" else "❌ Notifications off: no status notification")
                if (!notificationsAllowed && Build.VERSION.SDK_INT >= 33) {
                    OutlinedButton(onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                        Text("Allow notifications")
                    }
                }
                val detailedUntil = AppLog.detailedUntil?.takeIf { it.isAfter(now) }
                OutlinedButton(onClick = {
                    AppLog.detailedUntil = LocalDateTime.now().plusHours(1)
                    AppLog.i("App", "Detailed logging on for 1 hour")
                }) {
                    Text(if (detailedUntil != null) "Detailed logging on until ${detailedUntil.format(timeFormat)}" else "Detailed logging (1 h)")
                }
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

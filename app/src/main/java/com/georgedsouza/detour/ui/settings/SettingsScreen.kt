package com.georgedsouza.detour.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.georgedsouza.detour.system.CheckState
import com.georgedsouza.detour.system.SetupCheck
import com.georgedsouza.detour.system.SetupChecks
import com.georgedsouza.detour.system.logging.AppLog
import com.georgedsouza.detour.system.logging.LogExport
import com.georgedsouza.detour.ui.common.DetourScaffold
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.NavRow
import com.georgedsouza.detour.ui.common.QuietButton
import com.georgedsouza.detour.ui.common.Section
import com.georgedsouza.detour.ui.common.rememberNow
import com.georgedsouza.detour.ui.common.timeFormat
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** Setup checklist, detailed logging, and the log viewer and sharing. */
@Composable
fun SettingsScreen(onOpenLogs: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val now = rememberNow()
    // Bumped to re-read the checks, e.g. when coming back from the Settings app.
    var refreshKey by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refreshKey++
        onPauseOrDispose { }
    }
    val checks = remember(refreshKey) { SetupChecks.all(context) }
    var hideNames by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }

    DetourScaffold(title = "Settings", onBack = onBack) { innerPadding ->
        Column(Modifier.padding(innerPadding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            val left = checks.count { it.state != CheckState.OK }
            Section(if (left == 0) "Setup: all done" else "Setup: $left to do") {
                Hint("Samsung phones are quick to put apps to sleep. Each of these keeps blocking working.")
                for (check in checks.sortedBy { it.state == CheckState.OK }) {
                    CheckRow(check, context, onTicked = { refreshKey++ })
                }
            }

            Section("Logs") {
                val detailedUntil = AppLog.detailedUntil?.takeIf { it.isAfter(now) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Detailed logging", style = MaterialTheme.typography.bodyLarge)
                        Hint(
                            if (detailedUntil != null) "On until ${detailedUntil.format(timeFormat)}, then it turns itself off."
                            else "Records every screen change and address-bar read for an hour. Useful when something didn't block.",
                        )
                    }
                    Switch(checked = detailedUntil != null, onCheckedChange = { on ->
                        AppLog.detailedUntil = if (on) LocalDateTime.now().plusHours(1) else null
                        AppLog.i("App", if (on) "Detailed logging on for 1 hour" else "Detailed logging off")
                        refreshKey++
                    })
                }
                NavRow("View the last 24 hours", onClick = onOpenLogs)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Hide sites and apps", style = MaterialTheme.typography.bodyLarge)
                        Hint("Swaps their names for site#1, app#2 in the shared copy only.")
                    }
                    Switch(checked = hideNames, onCheckedChange = { hideNames = it })
                }
                QuietButton(
                    if (sharing) "Preparing…" else "Share logs",
                    enabled = !sharing,
                    onClick = {
                        sharing = true
                        scope.launch {
                            context.startActivity(LogExport.shareIntent(context, hideNames))
                            sharing = false
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun CheckRow(check: SetupCheck, context: Context, onTicked: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // The divider goes above each row: the Section already draws one below the last.
        HorizontalDivider(Modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StateMark(check.state)
            Text(check.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        }
        if (check.state != CheckState.OK || check.manual) {
            Hint(check.howTo)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (check.state != CheckState.OK) {
                    QuietButton(check.buttonLabel, onClick = {
                        runCatching { context.startActivity(check.intent) }
                            .onFailure { AppLog.w("Setup", "Couldn't open settings for ${check.id}: ${it.message}") }
                    })
                }
                if (check.manual) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = check.state == CheckState.OK, onCheckedChange = {
                            SetupChecks.setTicked(context, check.id, it)
                            onTicked()
                        })
                        Text("Done", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** ✓ done, ! needs doing (red), ? only you can check. */
@Composable
private fun StateMark(state: CheckState) {
    val (text, color) = when (state) {
        CheckState.OK -> "✓" to MaterialTheme.colorScheme.onSurface
        CheckState.NEEDS_DOING -> "!" to MaterialTheme.colorScheme.error
        CheckState.TICK_WHEN_DONE -> "?" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text, style = MaterialTheme.typography.titleMedium, color = color)
}

package com.georgedsouza.detour.ui.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.Edit
import com.georgedsouza.detour.core.LockDecision
import com.georgedsouza.detour.ui.blocklist.BlockedListSection
import com.georgedsouza.detour.ui.common.DetourScaffold
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.QuietButton
import com.georgedsouza.detour.ui.common.LockedBanner
import com.georgedsouza.detour.ui.common.Section
import com.georgedsouza.detour.ui.common.launchEdit
import com.georgedsouza.detour.ui.common.rememberNow
import com.georgedsouza.detour.ui.common.timeFormat
import com.georgedsouza.detour.ui.pause.PauseRulesSection
import com.georgedsouza.detour.ui.schedule.ScheduleSection
import kotlinx.coroutines.launch

/** One group: its schedule, blocked list and pause rules. */
@Composable
fun GroupDetailScreen(groupId: String, onAddApp: () -> Unit, onBack: () -> Unit) {
    val app = DetourApp.from(LocalContext.current)
    val repository = app.repository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val snapshot by repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    val now = rememberNow()
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val snap = snapshot
    val group = snap?.group(groupId)

    DetourScaffold(title = group?.name ?: "Group", onBack = onBack, snackbar = snackbar) { innerPadding ->
        if (snap == null || group == null) return@DetourScaffold
        val state = snap.stateAt(now)
        // While this group is blocking (or paused mid-block), only stricter edits are accepted.
        val locked = state?.enforcingGroups.orEmpty().any { it.id == group.id }
        val isActive = group.id == snap.activeGroup?.id

        Column(
            modifier = Modifier.padding(innerPadding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (locked) {
                LockedBanner("Blocking until ${state?.until?.format(timeFormat)}. Until then you can add to this group, but not take anything away or loosen it.")
            }

            Section(if (isActive) "Active group" else "Not active") {
                Hint(
                    if (isActive) "Its times decide when blocking starts." else "Its times are ignored until you make it active. Focus now can still use it.",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!isActive) {
                        QuietButton("Make active", onClick = { launchEdit(scope, snackbar) { repository.apply(Edit.SwitchActiveGroup(group)) } })
                    }
                    QuietButton("Rename", onClick = { renaming = true })
                }
            }

            ScheduleSection(group = group, locked = locked, scope = scope, snackbar = snackbar)
            BlockedListSection(group = group, locked = locked, onAddApp = onAddApp, scope = scope, snackbar = snackbar)
            PauseRulesSection(group = group, locked = locked, scope = scope, snackbar = snackbar)

            Spacer(Modifier.height(20.dp))
            if (isActive) {
                Hint("To delete this group, make another group active first.")
            } else {
                TextButton(onClick = { confirmDelete = true }, enabled = !locked) {
                    Text("Delete this group", color = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (renaming && group != null) {
        NameDialog(
            title = "Rename group",
            initial = group.name,
            onSave = { name ->
                renaming = false
                scope.launch { repository.renameGroup(group.id, name) }
            },
            onDismiss = { renaming = false },
        )
    }
    if (confirmDelete && group != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${group.name}?") },
            text = { Text("Its times, blocked apps and sites, and pause rules go with it.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        when (val decision = repository.apply(Edit.DeleteGroup(group))) {
                            LockDecision.Allowed -> onBack()
                            is LockDecision.Refused -> snackbar.showSnackbar(decision.reason)
                        }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

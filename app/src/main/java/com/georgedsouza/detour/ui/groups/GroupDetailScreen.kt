package com.georgedsouza.detour.ui.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
            modifier = Modifier.padding(innerPadding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (locked) {
                LockedBanner("🔒 Blocking until ${state?.until?.format(timeFormat)}. You can add to this group, but not remove or loosen anything until then.")
            }

            Section("Group") {
                Text(if (isActive) "This is the active group: its schedule is in use." else "Not active: its schedule is ignored, but Focus now can use it.")
                if (!isActive) {
                    Button(onClick = { launchEdit(scope, snackbar) { repository.apply(Edit.SwitchActiveGroup(group)) } }) {
                        Text("Make active")
                    }
                }
                OutlinedButton(onClick = { renaming = true }) { Text("Rename") }
            }

            ScheduleSection(group = group, locked = locked, scope = scope, snackbar = snackbar)
            BlockedListSection(group = group, locked = locked, onAddApp = onAddApp, scope = scope, snackbar = snackbar)
            PauseRulesSection(group = group, locked = locked, scope = scope, snackbar = snackbar)

            OutlinedButton(
                onClick = { confirmDelete = true },
                enabled = !locked && !isActive,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Delete group") }
            if (isActive) {
                Text("To delete this group, make another group active first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
            text = { Text("Its schedule, blocked list and pause rules are deleted too.") },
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

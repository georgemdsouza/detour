package com.georgedsouza.detour.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.Group
import com.georgedsouza.detour.core.Matcher
import com.georgedsouza.detour.core.Target
import com.georgedsouza.detour.data.DetourRepository
import com.georgedsouza.detour.ui.common.DetourScaffold
import kotlinx.coroutines.launch

/** Domains seen in supported browsers over the last 30 days, with a quick way to block them. */
@Composable
fun VisitedSitesScreen(onBack: () -> Unit) {
    val repository = DetourApp.from(LocalContext.current).repository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val snapshot by repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    val sites by remember { repository.visitedSites() }.collectAsStateWithLifecycle(initialValue = emptyList())
    // The domain whose group picker is open, or null.
    var picking by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    DetourScaffold(title = "Visited sites", onBack = onBack, snackbar = snackbar) { innerPadding ->
        val snap = snapshot ?: return@DetourScaffold
        LazyColumn(Modifier.padding(innerPadding), contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                Text(
                    "Domains only, from Chrome, Samsung Internet, Firefox, Brave and Edge. Kept for 30 days on this phone.",
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (sites.isEmpty()) {
                item { Text("Nothing recorded yet.", Modifier.padding(16.dp)) }
            }
            items(sites, key = { it.domain }) { site ->
                val blockedIn = groupsBlocking(site.domain, snap.groups)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(site.domain)
                        Text(
                            "${site.weekVisits} this week · ${site.totalVisits} in 30 days",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (blockedIn.isNotEmpty()) {
                            Text(
                                "Already blocked in: ${blockedIn.joinToString { it.name }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    TextButton(onClick = { picking = site.domain }) { Text("➕ Block") }
                }
                HorizontalDivider()
            }
            item {
                OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.padding(16.dp)) { Text("Clear history") }
            }
        }

        picking?.let { domain ->
            GroupPickerDialog(
                domain = domain,
                groups = snap.groups,
                alreadyBlocking = groupsBlocking(domain, snap.groups).map { it.id }.toSet(),
                activeGroupId = snap.activeGroup?.id,
                onConfirm = { groupIds ->
                    picking = null
                    val rule = DetourRepository.normaliseDomain(domain) ?: domain
                    scope.launch {
                        repository.addDomainToGroups(rule, groupIds)
                        snackbar.showSnackbar("Blocking $rule")
                    }
                },
                onDismiss = { picking = null },
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history?") },
            text = { Text("Deletes every visited site record. Your blocked lists aren't affected.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch { repository.clearVisits() }
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

private fun groupsBlocking(domain: String, groups: List<Group>): List<Group> =
    groups.filter { Matcher.match(Target.Site(domain), listOf(it)) != null }

/** Checkboxes for each group; the active group is ticked to start with. */
@Composable
private fun GroupPickerDialog(
    domain: String,
    groups: List<Group>,
    alreadyBlocking: Set<String>,
    activeGroupId: String?,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by remember { mutableStateOf(setOfNotNull(activeGroupId) - alreadyBlocking) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Block $domain in…") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (group in groups) {
                    val blocking = group.id in alreadyBlocking
                    Row(
                        Modifier.fillMaxWidth().toggleable(
                            value = blocking || group.id in chosen,
                            enabled = !blocking,
                            onValueChange = { on -> chosen = if (on) chosen + group.id else chosen - group.id },
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = blocking || group.id in chosen, onCheckedChange = null, enabled = !blocking)
                        Text(if (blocking) "${group.name} (already blocked)" else group.name)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(chosen) }, enabled = chosen.isNotEmpty()) { Text("Block") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

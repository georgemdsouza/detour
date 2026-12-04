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
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.QuietButton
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

    DetourScaffold(title = "Sites you've visited", onBack = onBack, snackbar = snackbar) { innerPadding ->
        val snap = snapshot ?: return@DetourScaffold
        LazyColumn(Modifier.padding(innerPadding), contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                Hint(
                    "Just the site names, never the pages. Collected from Chrome, Samsung Internet, Firefox, Brave and Edge, kept on this phone for 30 days.",
                    Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            if (sites.isEmpty()) {
                item { Hint("Nothing yet. Sites show up here as you browse.", Modifier.padding(20.dp)) }
            }
            items(sites, key = { it.domain }) { site ->
                val blockedIn = groupsBlocking(site.domain, snap.groups)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(site.domain, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            visitsText(site.weekVisits, site.totalVisits),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (blockedIn.isNotEmpty()) {
                            Text(
                                "Blocked in ${blockedIn.joinToString(" and ") { it.name }}",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    TextButton(onClick = { picking = site.domain }) { Text("Block…") }
                }
                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                if (sites.isNotEmpty()) {
                    QuietButton("Clear this history", onClick = { confirmClear = true }, modifier = Modifier.padding(20.dp))
                }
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
                        snackbar.showSnackbar("Added $rule")
                    }
                },
                onDismiss = { picking = null },
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear this history?") },
            text = { Text("The list of sites is deleted. What you've blocked stays as it is.") },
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
                        Text(if (blocking) "${group.name} (already blocks it)" else group.name)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(chosen) }, enabled = chosen.isNotEmpty()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "5 visits this week, 12 this month" */
private fun visitsText(week: Int, total: Int): String {
    val thisWeek = if (week == 1) "1 visit this week" else "$week visits this week"
    return if (total == week) thisWeek else "$thisWeek, $total in the last 30 days"
}

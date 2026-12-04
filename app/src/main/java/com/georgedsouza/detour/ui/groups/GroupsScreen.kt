package com.georgedsouza.detour.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.georgedsouza.detour.ui.common.BlockingTag
import com.georgedsouza.detour.ui.common.DetourScaffold
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.QuietButton
import com.georgedsouza.detour.ui.common.rememberNow
import kotlinx.coroutines.launch

@Composable
fun GroupsScreen(onOpenGroup: (String) -> Unit, onBack: () -> Unit) {
    val app = DetourApp.from(LocalContext.current)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val snapshot by app.repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    val now = rememberNow()
    var creating by remember { mutableStateOf(false) }

    DetourScaffold(title = "Groups", onBack = onBack, snackbar = snackbar) { innerPadding ->
        val snap = snapshot ?: return@DetourScaffold
        val enforcingIds = snap.stateAt(now)?.enforcingGroups.orEmpty().map { it.id }.toSet()

        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Hint("The active group's times decide when blocking starts. Any group can be used for Focus now.")
            }
            items(snap.groups, key = { it.id }) { group ->
                Column(Modifier.fillMaxWidth().clickable { onOpenGroup(group.id) }) {
                    Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(group.name, style = MaterialTheme.typography.titleLarge)
                                if (group.id in enforcingIds) BlockingTag()
                            }
                            Hint(summary(group, isActive = group.id == snap.activeGroup?.id))
                        }
                        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            item {
                QuietButton("New group", onClick = { creating = true }, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }

    if (creating) {
        NameDialog(
            title = "New group",
            initial = "",
            onSave = { name ->
                creating = false
                scope.launch { onOpenGroup(app.repository.createGroup(name)) }
            },
            onDismiss = { creating = false },
        )
    }
}

/** "Active · 2 times · 4 things blocked" */
private fun summary(group: Group, isActive: Boolean): String {
    val times = when (group.timeBlocks.size) {
        0 -> "no times set"
        1 -> "1 time"
        else -> "${group.timeBlocks.size} times"
    }
    val blocked = if (group.blockedItems.size == 1) "1 thing blocked" else "${group.blockedItems.size} things blocked"
    return listOfNotNull(if (isActive) "Active" else null, times, blocked).joinToString(" · ").replaceFirstChar { it.uppercase() }
}

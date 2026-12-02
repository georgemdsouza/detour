package com.georgedsouza.detour.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.ui.common.DetourScaffold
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(snap.groups, key = { it.id }) { group ->
                Card(Modifier.fillMaxWidth().clickable { onOpenGroup(group.id) }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(group.name, style = MaterialTheme.typography.titleMedium)
                        val badges = buildList {
                            if (group.id == snap.activeGroup?.id) add("Active")
                            if (group.id in enforcingIds) add("🔒 Blocking now")
                        }
                        if (badges.isNotEmpty()) Text(badges.joinToString(" · "), color = MaterialTheme.colorScheme.primary)
                        Text(
                            "${group.timeBlocks.size} time blocks · ${group.blockedItems.size} blocked",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) { Text("New group") }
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

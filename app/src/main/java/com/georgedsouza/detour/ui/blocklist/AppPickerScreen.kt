package com.georgedsouza.detour.ui.blocklist

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.BlockedItem
import com.georgedsouza.detour.core.Edit
import com.georgedsouza.detour.core.LockDecision
import com.georgedsouza.detour.ui.common.DetourScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class InstalledApp(val label: String, val packageName: String)

/** Every app with a launcher icon; tap one to block it in the group. */
@Composable
fun AppPickerScreen(groupId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = DetourApp.from(context).repository
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val snapshot by repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    var search by remember { mutableStateOf("") }

    // Loads the app list off the main thread (it takes a moment); starts as empty.
    val apps by produceState(initialValue = emptyList<InstalledApp>()) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcher, 0)
                .map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
                .filter { it.packageName != context.packageName }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }
    }

    DetourScaffold(title = "Add an app", onBack = onBack, snackbar = snackbar) { innerPadding ->
        val group = snapshot?.group(groupId) ?: return@DetourScaffold
        val blocked = group.blockedItems.filterIsInstance<BlockedItem.App>().map { it.packageName }.toSet()
        val shown = apps.filter { search.isBlank() || it.label.contains(search, ignoreCase = true) }

        Column(Modifier.padding(innerPadding)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search your apps") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            if (apps.isEmpty()) Text("Loading apps…", Modifier.padding(16.dp))
            LazyColumn {
                items(shown, key = { it.packageName }) { app ->
                    val alreadyBlocked = app.packageName in blocked
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !alreadyBlocked) {
                                scope.launch {
                                    when (val decision = repository.apply(Edit.AddBlockedItem(group, BlockedItem.App(app.packageName)))) {
                                        LockDecision.Allowed -> onBack()
                                        is LockDecision.Refused -> snackbar.showSnackbar(decision.reason)
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(app.label)
                        Text(
                            if (alreadyBlocked) "Already blocked in this group" else app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

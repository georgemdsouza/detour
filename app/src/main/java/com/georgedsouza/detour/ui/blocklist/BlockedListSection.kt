package com.georgedsouza.detour.ui.blocklist

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.BlockedItem
import com.georgedsouza.detour.core.Edit
import com.georgedsouza.detour.core.Group
import com.georgedsouza.detour.core.Preset
import com.georgedsouza.detour.data.DetourRepository
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.QuietButton
import com.georgedsouza.detour.ui.common.Section
import com.georgedsouza.detour.ui.common.launchEdit
import kotlinx.coroutines.CoroutineScope

/** Presets, single apps and custom domains for one group. */
@Composable
fun BlockedListSection(
    group: Group,
    locked: Boolean,
    onAddApp: () -> Unit,
    scope: CoroutineScope,
    snackbar: SnackbarHostState,
) {
    val context = LocalContext.current
    val repository = DetourApp.from(context).repository
    var addingDomain by remember { mutableStateOf(false) }

    fun add(item: BlockedItem) = launchEdit(scope, snackbar) { repository.apply(Edit.AddBlockedItem(group, item)) }
    fun remove(item: BlockedItem) = launchEdit(scope, snackbar) { repository.apply(Edit.RemoveBlockedItem(group, item)) }

    Section("What it blocks") {
        Hint("Each of these blocks the app and its website.")
        for (preset in Preset.entries) {
            val item = BlockedItem.PresetItem(preset)
            val checked = item in group.blockedItems
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { if (it) add(item) else remove(item) },
                    // During a block a ticked preset stays ticked.
                    enabled = !(locked && checked),
                )
                Text(preset.displayName)
            }
        }

        Text("Other apps", style = MaterialTheme.typography.titleSmall)
        val apps = group.blockedItems.filterIsInstance<BlockedItem.App>()
        if (apps.isEmpty()) Hint("None yet.")
        for (app in apps.sortedBy { appLabel(context, it.packageName).lowercase() }) {
            ItemRow(title = appLabel(context, app.packageName), subtitle = app.packageName, removable = !locked) { remove(app) }
        }
        QuietButton("Add an app", onClick = onAddApp)

        Text("Other websites", style = MaterialTheme.typography.titleSmall)
        val domains = group.blockedItems.filterIsInstance<BlockedItem.Domain>()
        if (domains.isEmpty()) Hint("None yet.")
        for (domain in domains.sortedBy { it.domain }) {
            ItemRow(title = domain.domain, subtitle = "Includes every page and subdomain", removable = !locked) { remove(domain) }
        }
        QuietButton("Add a website", onClick = { addingDomain = true })
    }

    if (addingDomain) {
        DomainDialog(
            onSave = { domain ->
                addingDomain = false
                add(BlockedItem.Domain(domain))
            },
            onDismiss = { addingDomain = false },
        )
    }
}

@Composable
private fun ItemRow(title: String, subtitle: String, removable: Boolean, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onRemove, enabled = removable) { Text("Remove") }
    }
}

@Composable
private fun DomainDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val domain = DetourRepository.normaliseDomain(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a website") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Address, e.g. news.ycombinator.com") },
                    singleLine = true,
                )
                when {
                    text.isBlank() -> Unit
                    domain == null -> Text("Type a website address, like reddit.com.", color = MaterialTheme.colorScheme.error)
                    else -> Text("Blocks all of $domain.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = { domain?.let(onSave) }, enabled = domain != null) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The app's name as shown in the launcher, or the package name if it's not installed. */
fun appLabel(context: Context, packageName: String): String =
    runCatching {
        val pm = context.packageManager
        pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString()
    }.getOrDefault(packageName)

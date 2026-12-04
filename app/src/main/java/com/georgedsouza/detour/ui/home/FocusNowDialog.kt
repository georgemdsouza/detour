package com.georgedsouza.detour.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.georgedsouza.detour.core.Group

private val presetMinutes = listOf(30L to "30 min", 60L to "1 hour", 120L to "2 hours")

/** Choose a length and a group, then start an uncancellable Focus now session. */
@Composable
fun FocusNowDialog(
    groups: List<Group>,
    activeGroupId: String,
    onStart: (groupId: String, minutes: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var minutes by remember { mutableStateOf<Long?>(60L) }
    var custom by remember { mutableStateOf("") }
    var groupId by remember { mutableStateOf(activeGroupId) }

    // null minutes means "Custom" is selected; then the text field decides.
    val chosenMinutes = minutes ?: custom.toLongOrNull()?.takeIf { it in 1..24 * 60 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Focus now") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("For how long?", style = MaterialTheme.typography.titleSmall)
                for ((value, label) in presetMinutes) {
                    RadioRow(label, selected = minutes == value) { minutes = value }
                }
                RadioRow("Custom", selected = minutes == null) { minutes = null }
                if (minutes == null) {
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it.filter(Char::isDigit).take(4) },
                        label = { Text("Minutes") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                }
                Text("Block what's in", style = MaterialTheme.typography.titleSmall)
                for (group in groups) {
                    RadioRow(group.name, selected = groupId == group.id) { groupId = group.id }
                }
                Text(
                    "Once it starts it runs to the end. Pauses still work.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { chosenMinutes?.let { onStart(groupId, it) } }, enabled = chosenMinutes != null) {
                Text(chosenMinutes?.let { "Start ${it} min" } ?: "Start")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A radio button with its label; tapping anywhere on the row selects it. */
@Composable
fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label)
    }
}

package com.georgedsouza.detour.ui.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.Edit
import com.georgedsouza.detour.core.Group
import com.georgedsouza.detour.core.TimeBlock
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.QuietButton
import com.georgedsouza.detour.ui.common.Section
import com.georgedsouza.detour.ui.theme.TimeFont
import com.georgedsouza.detour.ui.common.describeDays
import com.georgedsouza.detour.ui.common.launchEdit
import com.georgedsouza.detour.ui.common.shortName
import com.georgedsouza.detour.ui.common.timeFormat
import kotlinx.coroutines.CoroutineScope
import java.time.DayOfWeek
import java.time.LocalTime

/** The group's time blocks, with add, edit and remove. */
@Composable
fun ScheduleSection(group: Group, locked: Boolean, scope: CoroutineScope, snackbar: SnackbarHostState) {
    val repository = DetourApp.from(LocalContext.current).repository
    // The block being edited: null = dialog closed; a block with id 0 = adding a new one.
    var editing by remember { mutableStateOf<TimeBlock?>(null) }

    Section("When it blocks") {
        if (group.timeBlocks.isEmpty()) {
            Hint("No times set. This group only blocks when you start Focus now with it.")
        }
        for (block in group.timeBlocks.sortedBy { it.start }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${block.start.format(timeFormat)}–${block.end.format(timeFormat)}",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = TimeFont),
                    )
                    Hint(describeDays(block.days) + if (block.end <= block.start) ", ending the next morning" else "")
                }
                TextButton(onClick = { editing = block }) { Text("Edit") }
                TextButton(
                    onClick = { launchEdit(scope, snackbar) { repository.apply(Edit.RemoveTimeBlock(group, block)) } },
                    enabled = !locked,
                ) { Text("Remove") }
            }
        }
        QuietButton("Add a time", onClick = {
            editing = TimeBlock(DayOfWeek.entries.take(5).toSet(), LocalTime.of(9, 0), LocalTime.of(17, 0))
        })
        if (locked && group.timeBlocks.isNotEmpty()) {
            Hint("While it's blocking, times can be made longer but not shorter.")
        }
    }

    editing?.let { original ->
        TimeBlockDialog(
            initial = original,
            onSave = { updated ->
                editing = null
                val edit = if (original.id == 0L) Edit.AddTimeBlock(group, updated) else Edit.ChangeTimeBlock(group, original, updated)
                launchEdit(scope, snackbar) { repository.apply(edit) }
            },
            onDismiss = { editing = null },
        )
    }
}

/** Days, start time and end time for one block. */
@Composable
private fun TimeBlockDialog(initial: TimeBlock, onSave: (TimeBlock) -> Unit, onDismiss: () -> Unit) {
    var days by remember { mutableStateOf(initial.days) }
    var start by remember { mutableStateOf(initial.start) }
    var end by remember { mutableStateOf(initial.end) }
    // Which time is being picked: "start", "end" or null.
    var picking by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Add a time" else "Change this time") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (day in DayOfWeek.entries) {
                        val selected = day in days
                        FilterChip(
                            selected = selected,
                            onClick = { days = if (selected) days - day else days + day },
                            label = { Text(shortName(day)) },
                            // A tick makes chosen days obvious; the chip's own shading is faint.
                            leadingIcon = if (selected) {
                                { Text("✓") }
                            } else {
                                null
                            },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picking = "start" }) { Text("From ${start.format(timeFormat)}") }
                    OutlinedButton(onClick = { picking = "end" }) { Text("To ${end.format(timeFormat)}") }
                }
                // Always shown and always two lines tall, so the dialog doesn't jump when the times change.
                Text(
                    if (end <= start) "Ends the next morning. It counts as the day it starts." else "Starts and ends the same day.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = 2,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(TimeBlock(days, start, end, id = initial.id)) }, enabled = days.isNotEmpty()) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    picking?.let { which ->
        TimePickerDialog(
            initial = if (which == "start") start else end,
            onPicked = { time ->
                if (which == "start") start = time else end = time
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class) // The Material 3 time picker is still marked experimental.
@Composable
private fun TimePickerDialog(initial: LocalTime, onPicked: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPicked(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

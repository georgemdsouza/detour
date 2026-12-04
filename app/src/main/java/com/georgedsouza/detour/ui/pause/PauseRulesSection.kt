package com.georgedsouza.detour.ui.pause

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.Edit
import com.georgedsouza.detour.core.Group
import com.georgedsouza.detour.core.PauseRules
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.QuietButton
import com.georgedsouza.detour.ui.common.Section
import com.georgedsouza.detour.ui.theme.TimeFont
import com.georgedsouza.detour.ui.common.launchEdit
import kotlinx.coroutines.CoroutineScope

/** Pause lengths, countdown and daily limit. Edited locally, then saved in one go. */
@Composable
fun PauseRulesSection(group: Group, locked: Boolean, scope: CoroutineScope, snackbar: SnackbarHostState) {
    val repository = DetourApp.from(LocalContext.current).repository
    val saved = group.pauseRules
    // `remember(saved)` starts over from the saved rules whenever they change in the database.
    var durationsText by remember(saved) { mutableStateOf(saved.durationsMinutes.joinToString(", ")) }
    var countdown by remember(saved) { mutableStateOf(saved.countdownSeconds) }
    var dailyLimit by remember(saved) { mutableStateOf(saved.dailyLimit) }

    val durations = durationsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { it.toIntOrNull() }
    val validDurations = durations.isNotEmpty() && durations.all { it != null && it in 1..240 }
    val edited = PauseRules(
        durationsMinutes = if (validDurations) durations.filterNotNull().distinct().sorted() else saved.durationsMinutes,
        countdownSeconds = countdown,
        dailyLimit = dailyLimit,
    )

    Section("Pauses") {
        OutlinedTextField(
            value = durationsText,
            onValueChange = { durationsText = it },
            label = { Text("Pause lengths in minutes, e.g. 5, 15, 30") },
            isError = !validDurations,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
        )
        Stepper("Wait before a pause starts", "$countdown s", onMinus = { countdown = (countdown - 5).coerceAtLeast(0) }, onPlus = { countdown = (countdown + 5).coerceAtMost(600) })
        Stepper("Pauses per day", "$dailyLimit", onMinus = { dailyLimit = (dailyLimit - 1).coerceAtLeast(0) }, onPlus = { dailyLimit = (dailyLimit + 1).coerceAtMost(20) })
        if (locked) {
            Hint("While it's blocking you can only make pauses harder: fewer, shorter, or with a longer wait.")
        }
        QuietButton(
            "Save pause rules",
            onClick = { launchEdit(scope, snackbar) { repository.apply(Edit.ChangePauseRules(group, edited)) } },
            enabled = validDurations && edited != saved,
        )
    }
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onMinus) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = TimeFont))
        TextButton(onClick = onPlus) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}

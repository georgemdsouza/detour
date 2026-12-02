package com.georgedsouza.detour.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.georgedsouza.detour.core.LockDecision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
val dayTimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE HH:mm")

/**
 * The current time, updated every second, so screens showing "blocking until" or a
 * countdown redraw by themselves. (`remember` keeps a value across redraws; changing a
 * `mutableStateOf` value makes Compose redraw whatever read it.)
 */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = LocalDateTime.now()
        }
    }
    return now
}

/**
 * Runs an edit (which LockPolicy may refuse) and shows the refusal reason in a snackbar.
 * `suspend` functions must run inside a coroutine; [scope] supplies one tied to the screen.
 */
fun launchEdit(scope: CoroutineScope, snackbar: SnackbarHostState, edit: suspend () -> LockDecision) {
    scope.launch {
        val decision = edit()
        if (decision is LockDecision.Refused) snackbar.showSnackbar(decision.reason)
    }
}

/** A screen with a title, an optional Back button and a place for snackbars. */
@OptIn(ExperimentalMaterial3Api::class) // TopAppBar is still marked experimental in Material 3.
@Composable
fun DetourScaffold(
    title: String,
    onBack: (() -> Unit)?,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { if (onBack != null) TextButton(onClick = onBack) { Text("← Back") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        content = content,
    )
}

/** A titled card used to group the parts of a screen. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** The "you can only make this stricter" banner on an enforcing group. */
@Composable
fun LockedBanner(text: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Text(text, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer)
    }
}

/** "Mon–Fri", "Every day", "Sat, Sun", "Mon, Wed, Fri". */
fun describeDays(days: Set<DayOfWeek>): String {
    val weekdays = DayOfWeek.entries.take(5).toSet()
    return when {
        days.size == 7 -> "Every day"
        days == weekdays -> "Mon–Fri"
        else -> days.sorted().joinToString(", ") { shortName(it) }
    }
}

fun shortName(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, Locale.getDefault())

/** "2 h 14 min", "9 min", "under a minute". */
fun describeDuration(from: LocalDateTime, to: LocalDateTime): String {
    val minutes = Duration.between(from, to).toMinutes()
    return when {
        minutes < 1 -> "under a minute"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

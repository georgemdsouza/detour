package com.georgedsouza.detour.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.georgedsouza.detour.core.LockDecision
import com.georgedsouza.detour.ui.theme.Palette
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
                title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    if (onBack != null) {
                        TextButton(onClick = onBack) { Text("←", style = MaterialTheme.typography.headlineSmall) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        content = content,
    )
}

/**
 * One part of a screen: a heading, its content and a hairline underneath. No card around it;
 * the spacing and the line do the grouping.
 */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * A diversion-sign plate: yellow, dark text, a dark inner border. Only used while a block
 * is in force, so yellow on screen always means "blocking".
 */
@Composable
fun SignPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Text on yellow is always dark, also in dark mode.
    CompositionLocalProvider(LocalContentColor provides Palette.Asphalt) {
        Box(
            modifier
                .fillMaxWidth()
                .background(Palette.Diversion, MaterialTheme.shapes.medium)
                .padding(5.dp)
                .border(2.dp, Palette.Asphalt, MaterialTheme.shapes.small)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
        }
    }
}

/** The "you can only make this stricter" strip on a group that's blocking. */
@Composable
fun LockedBanner(text: String) {
    SignPanel { Text(text, style = MaterialTheme.typography.bodyMedium) }
}

/** The main action on a screen: a dark plate across the width. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier.fillMaxWidth(),
    ) { Text(text) }
}

/** A secondary action: outlined, same shape. Pass [color] to draw it on a sign panel. */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.5.dp, if (enabled) color else color.copy(alpha = 0.3f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        modifier = modifier,
    ) { Text(text) }
}

/** A tappable row leading to another screen: title, optional detail on the right, chevron. */
@Composable
fun NavRow(title: String, detail: String? = null, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("  ›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** A small yellow tag, e.g. "Blocking" next to a group's name. */
@Composable
fun BlockingTag(text: String = "Blocking") {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Palette.Asphalt,
        modifier = Modifier
            .background(Palette.Diversion, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Muted supporting text. */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** "2 h 14 min", "9 min", "less than a minute". */
fun describeDuration(from: LocalDateTime, to: LocalDateTime): String {
    val minutes = Duration.between(from, to).toMinutes()
    return when {
        minutes < 1 -> "less than a minute"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

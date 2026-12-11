package com.georgedsouza.detour.ui.logs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.georgedsouza.detour.system.logging.AppLog
import com.georgedsouza.detour.ui.common.DetourScaffold
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.theme.TimeFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val levels = listOf("All", "INFO", "WARN", "ERROR")

/** One log line split into its parts. Stack-trace lines have no time, level or component. */
private data class LogLine(val time: String?, val level: String, val component: String, val message: String)

// Matches "2026-12-11 09:57:47.363 INFO  App        Detailed logging off".
private val linePattern = Regex("""^\d{4}-\d{2}-\d{2} (\d{2}:\d{2}:\d{2})\.\d{3} (\S+)\s+(\S+)\s+(.*)$""")

private fun parseLine(raw: String): LogLine {
    val match = linePattern.find(raw) ?: return LogLine(null, "", "", raw)
    // destructured lets us name the regex groups in one go: (time, level, component, message).
    val (time, level, component, message) = match.destructured
    return LogLine(time, level, component, message)
}

/** The last 24 hours of the log, newest first. */
@Composable
fun LogViewerScreen(onBack: () -> Unit) {
    var level by remember { mutableStateOf("All") }
    val lines by produceState(initialValue = emptyList<String>()) {
        value = withContext(Dispatchers.IO) { AppLog.readLines().asReversed() }
    }
    val parsed = remember(lines) {
        // Lines are newest first, so a stack trace's lines come before its ERROR line. Walk
        // oldest first so each stack-trace line takes the level of the line it belongs to.
        var lastLevel = ""
        lines.asReversed().map { raw ->
            val line = parseLine(raw)
            if (line.time != null) lastLevel = line.level
            line.copy(level = lastLevel)
        }.asReversed()
    }
    val shown = if (level == "All") parsed else parsed.filter { it.level == level }

    DetourScaffold(title = "Log", onBack = onBack) { innerPadding ->
        Column(Modifier.padding(innerPadding)) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (option in levels) {
                    FilterChip(selected = level == option, onClick = { level = option }, label = { Text(option.lowercase().replaceFirstChar { it.uppercase() }) })
                }
            }
            if (shown.isEmpty()) Hint("Nothing here.", Modifier.padding(20.dp))
            LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                items(shown) { line ->
                    val warning = line.level == "WARN" || line.level == "ERROR"
                    Column(Modifier.padding(vertical = 6.dp)) {
                        if (line.time != null) {
                            Text(
                                "${line.time} · ${line.level.lowercase()} · ${line.component}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = TimeFont),
                                color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            line.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

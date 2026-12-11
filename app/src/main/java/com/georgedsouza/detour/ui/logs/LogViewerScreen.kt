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

/** The last 24 hours of the log, newest first. */
@Composable
fun LogViewerScreen(onBack: () -> Unit) {
    var level by remember { mutableStateOf("All") }
    val lines by produceState(initialValue = emptyList<String>()) {
        value = withContext(Dispatchers.IO) { AppLog.readLines().asReversed() }
    }
    // A line's level sits after the 23-character timestamp, e.g. "... 10:58:50.190 WARN  Browser ...".
    val shown = if (level == "All") lines else lines.filter { it.drop(24).startsWith(level) }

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
                    val color = when {
                        line.drop(24).startsWith("ERROR") || line.drop(24).startsWith("WARN") -> MaterialTheme.colorScheme.error
                        line.drop(24).startsWith("DEBUG") -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    // Drop the date: the viewer only shows the last 24 hours.
                    Text(line.drop(11), style = MaterialTheme.typography.bodySmall.copy(fontFamily = TimeFont), color = color, modifier = Modifier.padding(vertical = 3.dp))
                }
            }
        }
    }
}

package com.georgedsouza.detour.ui.home

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.georgedsouza.detour.core.StatsSummary
import com.georgedsouza.detour.data.StatsCard
import com.georgedsouza.detour.ui.blocklist.appLabel
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.Section
import com.georgedsouza.detour.ui.theme.TimeFont

/** Today and this week side by side: blocked attempts, pauses, things read. */
@Composable
fun StatsSection(card: StatsCard) {
    val context = LocalContext.current
    Section("How it's going") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) { Period("Today", card.today) }
            Column(Modifier.weight(1f)) { Period("This week", card.week) }
        }
        val top = card.week.mostBlocked.take(3)
        if (top.isNotEmpty()) {
            Hint("Most blocked this week: " + top.joinToString(", ") { (target, count) -> "${displayName(context, target)} ($count)" })
        }
    }
}

@Composable
private fun Period(label: String, summary: StatsSummary) {
    Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Figure(summary.blocked, if (summary.blocked == 1) "time blocked" else "times blocked")
    Figure(summary.pauses, (if (summary.pauses == 1) "pause" else "pauses") + if (summary.minutesPaused > 0) ", ${summary.minutesPaused} min" else "")
    Figure(summary.read, "read")
}

@Composable
private fun Figure(value: Int, label: String) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$value", style = MaterialTheme.typography.headlineSmall.copy(fontFamily = TimeFont))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
    }
}

/** "Instagram" for an app package, the domain as-is for a site. */
private fun displayName(context: Context, target: String): String =
    if (target.contains('.') && runCatching { context.packageManager.getApplicationInfo(target, 0) }.isSuccess) appLabel(context, target) else target

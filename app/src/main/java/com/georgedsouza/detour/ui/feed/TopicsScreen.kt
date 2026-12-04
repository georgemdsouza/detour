package com.georgedsouza.detour.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.ui.common.DetourScaffold
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.QuietButton
import kotlinx.coroutines.launch

/** Keywords searched on arXiv. */
@Composable
fun TopicsScreen(onBack: () -> Unit) {
    val feedRepo = DetourApp.from(LocalContext.current).feed
    val scope = rememberCoroutineScope()
    val topics by feedRepo.topics.collectAsStateWithLifecycle(initialValue = emptyList())
    var text by remember { mutableStateOf("") }

    DetourScaffold(title = "Topics", onBack = onBack) { innerPadding ->
        Column(
            Modifier.padding(innerPadding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Hint("Reading shows recent arXiv papers that mention any of these, newest first. Phrases are matched as written.")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("e.g. speculative decoding") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                QuietButton("Add", enabled = text.isNotBlank(), onClick = {
                    val keyword = text
                    text = ""
                    scope.launch { feedRepo.addTopic(keyword) }
                })
            }
            if (topics.isEmpty()) Hint("No topics yet.")
            Column {
                for (topic in topics) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(topic.keyword, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { feedRepo.removeTopic(topic.id) } }) { Text("Remove") }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

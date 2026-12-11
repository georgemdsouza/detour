package com.georgedsouza.detour.ui.feed

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.AddressBar
import com.georgedsouza.detour.core.ArxivQuery
import com.georgedsouza.detour.core.FeedPaper
import com.georgedsouza.detour.core.SavedLink
import com.georgedsouza.detour.data.RefreshResult
import com.georgedsouza.detour.ui.common.DetourScaffold
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.QuietButton
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

private val paperDate = DateTimeFormatter.ofPattern("d MMM yyyy")

/** What to open in the reader. */
data class ReadRequest(val url: String, val title: String, val arxivId: String?)

/** Saved links first, then new arXiv papers on your topics. Usable at any time, not just during blocks. */
@OptIn(ExperimentalMaterial3Api::class) // PullToRefreshBox is still marked experimental.
@Composable
fun FeedScreen(onRead: (ReadRequest) -> Unit, onOpenTopics: () -> Unit, onBack: () -> Unit) {
    val feedRepo = DetourApp.from(LocalContext.current).feed
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val feed by feedRepo.feed.collectAsStateWithLifecycle(initialValue = null)
    // null until the database has answered, so we don't fetch twice on open.
    val loadedTopics by feedRepo.topics.collectAsStateWithLifecycle(initialValue = null)
    val topics = loadedTopics.orEmpty()
    var refreshing by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<RefreshResult?>(null) }
    var addingLink by remember { mutableStateOf(false) }
    var showArchive by rememberSaveable { mutableStateOf(false) }
    // Which abstracts are expanded, by paper id. Saved across rotation.
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }

    fun refresh(force: Boolean) = scope.launch {
        refreshing = true
        lastResult = feedRepo.refresh(force)
        refreshing = false
    }

    // Fetch on open if the cache is over an hour old; again whenever topics change.
    LaunchedEffect(loadedTopics?.size) { if (loadedTopics != null) refresh(force = false) }

    DetourScaffold(title = "Reading", onBack = onBack, snackbar = snackbar) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { refresh(force = true) },
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
        ) {
            val current = feed ?: return@PullToRefreshBox
            LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                item {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuietButton("Add a link", onClick = { addingLink = true })
                        QuietButton(if (topics.isEmpty()) "Choose topics" else "Topics (${topics.size})", onClick = onOpenTopics)
                    }
                }

                if (current.links.isNotEmpty()) {
                    item { Heading("Saved for later") }
                    items(current.links, key = { "link-${it.id}" }) { link ->
                        LinkRow(
                            link = link,
                            onOpen = {
                                scope.launch { feedRepo.markLinkOpened(link.id, link.url) }
                                onRead(ReadRequest(link.url, link.title, link.arxivId))
                            },
                            onDone = { scope.launch { feedRepo.setDone(link.id, true) } },
                        )
                    }
                }

                item {
                    Heading("New on arXiv")
                    val message = when (val result = lastResult) {
                        RefreshResult.NoTopics -> "Choose a topic or two and new papers about them will show up here."
                        is RefreshResult.Failed -> result.message
                        else -> if (topics.isNotEmpty()) "On ${topics.joinToString(", ") { it.keyword }}. Pull down for the latest." else null
                    }
                    message?.let {
                        Hint(
                            it,
                            Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp),
                        )
                    }
                }
                items(current.papers, key = { "paper-${it.paper.id}" }) { item ->
                    DismissablePaper(
                        item = item,
                        isExpanded = item.paper.id in expanded,
                        onToggle = {
                            val id = item.paper.id
                            expanded = if (id in expanded) expanded - id else expanded + id
                        },
                        onRead = {
                            scope.launch { feedRepo.markPaperOpened(item.paper.id) }
                            onRead(ReadRequest(ArxivQuery.htmlUrl(item.paper.id), item.paper.title, item.paper.id))
                        },
                        onSave = {
                            scope.launch {
                                feedRepo.star(item.paper)
                                snackbar.showSnackbar("Saved for later")
                            }
                        },
                        onDismiss = { scope.launch { feedRepo.dismiss(item.paper.id) } },
                    )
                }

                if (current.archive.isNotEmpty()) {
                    item {
                        TextButton(onClick = { showArchive = !showArchive }, modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                            Text(if (showArchive) "Hide finished (${current.archive.size})" else "Finished (${current.archive.size})")
                        }
                    }
                    if (showArchive) {
                        items(current.archive, key = { "done-${it.id}" }) { link ->
                            ArchiveRow(
                                link = link,
                                onRestore = { scope.launch { feedRepo.setDone(link.id, false) } },
                                onDelete = { scope.launch { feedRepo.deleteLink(link.id) } },
                            )
                        }
                    }
                }
            }
        }
    }

    if (addingLink) {
        AddLinkDialog(
            onSave = { url, title ->
                addingLink = false
                scope.launch {
                    val saved = feedRepo.saveLink(url, title)
                    snackbar.showSnackbar(if (saved) "Saved for later" else "That link is already saved")
                }
            },
            onDismiss = { addingLink = false },
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp))
}

@Composable
private fun LinkRow(link: SavedLink, onOpen: () -> Unit, onDone: () -> Unit) {
    Column(Modifier.alpha(if (link.opened) 0.55f else 1f)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(link.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Hint(siteName(link.url))
            }
            TextButton(onClick = onDone) { Text("Done") }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Swipe either way to say "not interested"; it won't come back. */
@Composable
private fun DismissablePaper(
    item: FeedPaper,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onRead: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) onDismiss()
    }
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
            ) { Hint("Not interested") }
        },
    ) {
        PaperRow(item, isExpanded, onToggle, onRead, onSave)
    }
}

@Composable
private fun PaperRow(item: FeedPaper, isExpanded: Boolean, onToggle: () -> Unit, onRead: () -> Unit, onSave: () -> Unit) {
    val paper = item.paper
    Column(Modifier.background(MaterialTheme.colorScheme.background).alpha(if (item.opened) 0.55f else 1f)) {
        Column(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).animateContentSize().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(paper.title, style = MaterialTheme.typography.titleMedium)
            Text(
                "${authorsText(paper.authors)} · ${paper.published.format(paperDate)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Actions sit above the abstract, so a long one doesn't push them off screen.
            if (isExpanded) {
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuietButton("Read", onClick = onRead)
                    QuietButton("Save for later", onClick = onSave)
                }
            }
            Text(
                paper.abstract,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ArchiveRow(link: SavedLink, onRestore: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).alpha(0.6f)) {
            Text(link.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Hint(siteName(link.url))
        }
        TextButton(onClick = onRestore) { Text("Put back") }
        TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
    }
}

/** "Ada Lovelace, Alan Turing and 3 others" */
private fun authorsText(authors: List<String>): String = when {
    authors.isEmpty() -> "Unknown authors"
    authors.size <= 2 -> authors.joinToString(" and ")
    else -> "${authors[0]}, ${authors[1]} and ${authors.size - 2} ${if (authors.size == 3) "other" else "others"}"
}

@Composable
private fun AddLinkDialog(onSave: (url: String, title: String?) -> Unit, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    // Accept "example.com/post" as well as full links.
    val cleaned = url.trim().let { if (it.isNotEmpty() && !it.startsWith("http")) "https://$it" else it }
    val valid = AddressBar.domainOf(cleaned) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save a link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Paste a link") }, singleLine = true)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (optional)") }, singleLine = true)
                if (url.isNotBlank() && !valid) Text("That doesn't look like a link.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(cleaned, title.trim().ifEmpty { null }) }, enabled = valid) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "youtube.com" for a link, without "www.", for showing under titles. */
private fun siteName(url: String): String = AddressBar.domainOf(url)?.removePrefix("www.") ?: url

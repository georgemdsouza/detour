package com.georgedsouza.detour.ui.reader

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.AddressBar
import com.georgedsouza.detour.core.ArxivQuery
import com.georgedsouza.detour.core.Matcher
import com.georgedsouza.detour.core.Target
import com.georgedsouza.detour.data.Snapshot
import com.georgedsouza.detour.system.logging.AppLog
import com.georgedsouza.detour.ui.common.Hint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime

/**
 * Reads a saved link or paper inside Detour, with no address bar. arXiv papers try the HTML
 * version first and fall back to the PDF, drawn page by page.
 *
 * The blocker can't see inside this view, so it checks for itself: a site that's blocked
 * right now isn't loaded here either.
 */
@OptIn(ExperimentalMaterial3Api::class) // TopAppBar is still marked experimental.
@Composable
fun ReaderScreen(url: String, title: String, arxivId: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = DetourApp.from(context)
    val snapshot by app.repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    // Switches to the PDF when arXiv has no HTML version of this paper.
    var showPdf by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf(url) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { TextButton(onClick = onBack) { Text("←", style = MaterialTheme.typography.headlineSmall) } },
                actions = {
                    Box {
                        TextButton(onClick = { menuOpen = true }) { Text("⋮", style = MaterialTheme.typography.headlineSmall) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Open in browser") },
                                onClick = {
                                    menuOpen = false
                                    val target = if (showPdf && arxivId != null) ArxivQuery.pdfUrl(arxivId) else currentUrl
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding).fillMaxSize()) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            val snap = snapshot ?: return@Column
            val firstDomain = AddressBar.domainOf(url)
            when {
                firstDomain != null && isBlockedNow(snap, firstDomain) -> {
                    loading = false
                    // Logged once per opening; this block reruns as the clock ticks.
                    LaunchedEffect(firstDomain) { AppLog.i("Reader", "BLOCKED $firstDomain (blocked right now)") }
                    Blocked(firstDomain.removePrefix("www."))
                }
                showPdf && arxivId != null -> PdfPages(arxivId, onLoaded = { loading = false }, onFailed = {
                    loading = false
                    scope.launch { snackbar.showSnackbar("Couldn't download the PDF. Try Open in browser.") }
                })
                else -> WebPage(
                    url = url,
                    onLoading = { loading = it },
                    onPageUrl = { currentUrl = it },
                    // Links to other sites go through the same check.
                    allow = { domain -> !isBlockedNow(snap, domain) },
                    onBlockedLink = { domain -> scope.launch { snackbar.showSnackbar("$domain is blocked right now.") } },
                    onNotFound = { if (arxivId != null) showPdf = true },
                )
            }
        }
    }
}

private fun isBlockedNow(snap: Snapshot, domain: String): Boolean {
    val state = snap.stateAt(LocalDateTime.now()) ?: return false
    return state.blocking && Matcher.match(Target.Site(domain), state.enforcingGroups) != null
}

@Composable
private fun Blocked(domain: String) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        Text("$domain is blocked right now.", style = MaterialTheme.typography.headlineSmall)
        Hint("It'll open here once the block ends.")
    }
}

@SuppressLint("SetJavaScriptEnabled") // Papers need scripts for maths; this view only opens links you chose.
@Composable
private fun WebPage(
    url: String,
    onLoading: (Boolean) -> Unit,
    onPageUrl: (String) -> Unit,
    allow: (String) -> Boolean,
    onBlockedLink: (String) -> Unit,
    onNotFound: () -> Unit,
) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val domain = request.url.host?.lowercase() ?: return false
                        if (allow(domain)) return false
                        AppLog.i("Reader", "BLOCKED link to $domain")
                        onBlockedLink(domain.removePrefix("www."))
                        return true
                    }

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        onLoading(true)
                        onPageUrl(url)
                    }

                    override fun onPageFinished(view: WebView, url: String) = onLoading(false)

                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                        if (request.isForMainFrame && errorResponse.statusCode == 404) {
                            AppLog.i("Reader", "No HTML version (404), falling back to PDF")
                            onNotFound()
                        }
                    }
                }
                AppLog.i("Reader", "Opened ${AddressBar.domainOf(url) ?: "a page"}")
                loadUrl(url)
            }
        },
    )
}

/** Downloads the paper's PDF once (cached) and draws each page as an image, as you scroll. */
@Composable
private fun PdfPages(arxivId: String, onLoaded: () -> Unit, onFailed: () -> Unit) {
    val context = LocalContext.current
    val file by produceState<File?>(initialValue = null, arxivId) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "papers").apply { mkdirs() }
                val target = File(dir, arxivId.replace('/', '_') + ".pdf")
                if (!target.exists()) {
                    val connection = URL(ArxivQuery.pdfUrl(arxivId)).openConnection() as HttpURLConnection
                    connection.setRequestProperty("User-Agent", "Detour/0.1 (personal reading app)")
                    connection.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
                    connection.disconnect()
                }
                target
            }.onFailure { AppLog.w("Reader", "PDF download failed for $arxivId: ${it.message}") }.getOrNull()
        }
        if (value == null) onFailed() else onLoaded()
    }
    val pdf = file ?: return

    // PdfRenderer can only draw one page at a time, so pages take turns via the mutex.
    val renderer = remember(pdf) { PdfRenderer(ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY)) }
    val lock = remember { Mutex() }
    DisposableEffect(renderer) { onDispose { renderer.close() } }

    LazyColumn(Modifier.fillMaxSize().background(Color(0xFF8A9096))) {
        items(renderer.pageCount) { index ->
            val page by produceState<Bitmap?>(initialValue = null, index) {
                value = withContext(Dispatchers.IO) {
                    lock.withLock {
                        renderer.openPage(index).use { p ->
                            // Twice the page's point size keeps text sharp on a high-density screen.
                            val bitmap = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            p.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                val bitmap = page
                if (bitmap != null) {
                    Image(bitmap.asImageBitmap(), contentDescription = "Page ${index + 1}", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
                } else {
                    Box(Modifier.fillMaxWidth().height(480.dp).background(Color.White))
                }
            }
        }
    }
}

package com.georgedsouza.detour

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.georgedsouza.detour.system.SetupChecks
import com.georgedsouza.detour.ui.blocklist.AppPickerScreen
import com.georgedsouza.detour.ui.logs.LogViewerScreen
import com.georgedsouza.detour.ui.settings.SettingsScreen
import com.georgedsouza.detour.ui.feed.FeedScreen
import com.georgedsouza.detour.ui.feed.TopicsScreen
import com.georgedsouza.detour.ui.groups.GroupDetailScreen
import com.georgedsouza.detour.ui.groups.GroupsScreen
import com.georgedsouza.detour.ui.history.VisitedSitesScreen
import com.georgedsouza.detour.ui.home.HomeScreen
import com.georgedsouza.detour.ui.pause.PauseFlow
import com.georgedsouza.detour.ui.reader.ReaderScreen
import com.georgedsouza.detour.ui.theme.DetourTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openFeed = intent.getBooleanExtra(EXTRA_OPEN_FEED, false)
        setContent {
            DetourTheme {
                DetourNavigation(openFeed)
            }
        }
    }

    companion object {
        private const val EXTRA_OPEN_FEED = "openFeed"

        /** Opens Detour straight on the reading feed, e.g. from the block screen. */
        fun openFeedIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN_FEED, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

/**
 * The app's screens. Each `composable("route")` is a destination; `navigate("route")` opens
 * it on top, and `popBackStack()` goes back. "{id}" in a route is filled in when navigating.
 */
@Composable
private fun DetourNavigation(openFeed: Boolean) {
    val nav = rememberNavController()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        // Home stays underneath, so Back from these lands there.
        if (openFeed) {
            nav.navigate("feed")
        } else if (isFirstRun(context) && SetupChecks.remaining(context) > 0) {
            // First launch: show the setup checklist once.
            nav.navigate("settings")
        }
    }
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                onOpenFeed = { nav.navigate("feed") },
                onOpenGroups = { nav.navigate("groups") },
                onOpenSettings = { nav.navigate("settings") },
                onOpenHistory = { nav.navigate("history") },
                onPause = { nav.navigate("pause") },
            )
        }
        composable("groups") {
            GroupsScreen(onOpenGroup = { id -> nav.navigate("group/$id") }, onBack = { nav.popBackStack() })
        }
        composable("group/{id}") { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            GroupDetailScreen(groupId = id, onAddApp = { nav.navigate("group/$id/apps") }, onBack = { nav.popBackStack() })
        }
        composable("group/{id}/apps") { entry ->
            AppPickerScreen(groupId = entry.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable("history") {
            VisitedSitesScreen(onBack = { nav.popBackStack() })
        }
        composable("feed") {
            FeedScreen(
                onRead = { request ->
                    // Uri.encode keeps characters like "?" and "&" in the link from breaking the route.
                    nav.navigate(
                        "reader?url=${Uri.encode(request.url)}&title=${Uri.encode(request.title)}" +
                            (request.arxivId?.let { "&arxivId=${Uri.encode(it)}" } ?: ""),
                    )
                },
                onOpenTopics = { nav.navigate("topics") },
                onBack = { nav.popBackStack() },
            )
        }
        composable("settings") {
            SettingsScreen(onOpenLogs = { nav.navigate("logs") }, onBack = { nav.popBackStack() })
        }
        composable("logs") {
            LogViewerScreen(onBack = { nav.popBackStack() })
        }
        composable("topics") {
            TopicsScreen(onBack = { nav.popBackStack() })
        }
        composable(
            "reader?url={url}&title={title}&arxivId={arxivId}",
            arguments = listOf(
                navArgument("url") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
                navArgument("arxivId") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { entry ->
            val args = entry.arguments
            ReaderScreen(
                url = args?.getString("url").orEmpty(),
                title = args?.getString("title").orEmpty(),
                arxivId = args?.getString("arxivId"),
                onBack = { nav.popBackStack() },
            )
        }
        composable("pause") {
            Scaffold(Modifier.fillMaxSize()) { innerPadding ->
                PauseFlow(onPaused = { nav.popBackStack() }, onCancel = { nav.popBackStack() }, modifier = Modifier.padding(innerPadding))
            }
        }
    }
}

/** True only the first time it's asked, ever. */
private fun isFirstRun(context: Context): Boolean {
    val prefs = context.getSharedPreferences("setup", Context.MODE_PRIVATE)
    val first = !prefs.getBoolean("seenSetup", false)
    if (first) prefs.edit().putBoolean("seenSetup", true).apply()
    return first
}

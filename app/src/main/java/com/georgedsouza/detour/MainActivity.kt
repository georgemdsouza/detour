package com.georgedsouza.detour

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.georgedsouza.detour.ui.blocklist.AppPickerScreen
import com.georgedsouza.detour.ui.groups.GroupDetailScreen
import com.georgedsouza.detour.ui.groups.GroupsScreen
import com.georgedsouza.detour.ui.history.VisitedSitesScreen
import com.georgedsouza.detour.ui.home.HomeScreen
import com.georgedsouza.detour.ui.pause.PauseFlow
import com.georgedsouza.detour.ui.theme.DetourTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DetourTheme {
                DetourNavigation()
            }
        }
    }
}

/**
 * The app's screens. Each `composable("route")` is a destination; `navigate("route")` opens
 * it on top, and `popBackStack()` goes back. "{id}" in a route is filled in when navigating.
 */
@Composable
private fun DetourNavigation() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                onOpenGroups = { nav.navigate("groups") },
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
        composable("pause") {
            Scaffold(Modifier.fillMaxSize()) { innerPadding ->
                PauseFlow(onPaused = { nav.popBackStack() }, onCancel = { nav.popBackStack() }, modifier = Modifier.padding(innerPadding))
            }
        }
    }
}

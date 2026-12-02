package com.georgedsouza.detour

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.blocking.BlockerAccessibilityService
import com.georgedsouza.detour.blocking.MediaControlListener
import com.georgedsouza.detour.core.BlockStateEngine
import com.georgedsouza.detour.data.DetourRepository
import com.georgedsouza.detour.system.logging.AppLog
import com.georgedsouza.detour.ui.theme.DetourTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DetourTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    HomeScreen(Modifier.padding(innerPadding))
                }
            }
        }
    }
}

// Temporary home screen for step 2: service status, current block state and a test button.
@Composable
private fun HomeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = remember { DetourApp.from(context) }
    val snapshot by app.repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    var serviceEnabled by remember { mutableStateOf(false) }
    var mediaControlEnabled by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }

    // Re-check whenever we come back from the Settings app.
    LifecycleResumeEffect(Unit) {
        serviceEnabled = BlockerAccessibilityService.isEnabled(context)
        mediaControlEnabled = MediaControlListener.isEnabled(context)
        onPauseOrDispose { }
    }
    // Tick every second so the status updates when a block starts or ends.
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1_000)
        }
    }

    val snap = snapshot
    val activeGroup = snap?.activeGroup
    val state = activeGroup?.let { BlockStateEngine.evaluate(now, it, snap.focusAt(now), snap.pauses) }
    val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Detour", style = MaterialTheme.typography.headlineMedium)
        Text(if (serviceEnabled) "✅ Blocker service enabled" else "❌ Blocker service disabled")
        Text(if (mediaControlEnabled) "✅ Notification access (pauses blocked videos)" else "❌ Notification access off: blocked videos can keep playing")
        Text("Active group: ${activeGroup?.let { snap.nameOf(it) } ?: "…"}")
        Text(
            when {
                state == null -> "Loading…"
                state.blocking -> "🔒 Blocking until ${state.until?.format(timeFormat)}"
                state.pausedUntil != null -> "⏸ Paused until ${state.pausedUntil?.format(timeFormat)}"
                else -> "Not blocking"
            },
        )
        Button(onClick = {
            app.appScope.launch { app.repository.startFocus(DetourRepository.DEFAULT_GROUP_ID, minutes = 2) }
        }) {
            Text("Test block (2 min)")
        }
        val detailedUntil = AppLog.detailedUntil?.takeIf { it.isAfter(now) }
        OutlinedButton(onClick = {
            AppLog.detailedUntil = LocalDateTime.now().plusHours(1)
            AppLog.i("App", "Detailed logging on for 1 hour")
        }) {
            Text(if (detailedUntil != null) "Detailed logging on until ${detailedUntil.format(timeFormat)}" else "Detailed logging (1 h)")
        }
        OutlinedButton(onClick = {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }) {
            Text("Open Accessibility settings")
        }
        OutlinedButton(onClick = {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }) {
            Text("Open Notification access settings")
        }
    }
}

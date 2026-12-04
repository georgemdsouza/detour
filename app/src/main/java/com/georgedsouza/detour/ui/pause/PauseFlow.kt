package com.georgedsouza.detour.ui.pause

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.core.LockDecision
import com.georgedsouza.detour.system.logging.AppLog
import com.georgedsouza.detour.ui.common.Hint
import com.georgedsouza.detour.ui.common.PrimaryButton
import com.georgedsouza.detour.ui.common.QuietButton
import com.georgedsouza.detour.ui.common.rememberNow
import kotlinx.coroutines.delay

/** A duration the user picked, waiting out the countdown. */
private data class Countdown(val minutes: Int, val secondsLeft: Int)

/**
 * Pick a pause length, then sit through the countdown. Leaving the screen (Home, switching
 * apps, Back) cancels it, so the countdown is a real moment to reconsider.
 */
@Composable
fun PauseFlow(onPaused: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val app = DetourApp.from(LocalContext.current)
    val snapshot by app.repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    val now = rememberNow()
    var countdown by remember { mutableStateOf<Countdown?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // ON_STOP: this screen is no longer visible.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (countdown != null) AppLog.i("Pause", "Countdown cancelled (left the screen)")
        countdown = null
    }

    // Ticks the countdown down once a second; restarts whenever `countdown` changes.
    LaunchedEffect(countdown) {
        val current = countdown ?: return@LaunchedEffect
        if (current.secondsLeft > 0) {
            delay(1_000)
            countdown = current.copy(secondsLeft = current.secondsLeft - 1)
        } else {
            when (val decision = app.repository.startPause(current.minutes)) {
                LockDecision.Allowed -> {
                    countdown = null // So leaving the screen now isn't logged as a cancel.
                    onPaused()
                }
                is LockDecision.Refused -> {
                    error = decision.reason
                    countdown = null
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val options = snapshot?.pauseOptionsAt(now)
        val running = countdown
        when {
            snapshot == null -> Text("Loading…")
            running != null -> {
                Text("Your ${running.minutes}-minute pause starts in", style = MaterialTheme.typography.titleMedium)
                Text("${running.secondsLeft}", style = MaterialTheme.typography.displayLarge)
                Hint("Still want it? If you leave this screen, the pause is called off.")
                Spacer(Modifier.height(8.dp))
                QuietButton("Never mind", onClick = {
                    AppLog.i("Pause", "Countdown cancelled")
                    countdown = null
                    onCancel()
                })
            }
            options == null -> {
                Text("Nothing's blocked right now, so there's nothing to pause.", style = MaterialTheme.typography.titleMedium)
                QuietButton("Back", onClick = onCancel)
            }
            !options.canPause -> {
                Text("No pauses left today", style = MaterialTheme.typography.headlineSmall)
                Hint("You get more at midnight.")
                QuietButton("Back", onClick = onCancel)
            }
            else -> {
                Text("Pause for how long?", style = MaterialTheme.typography.headlineMedium)
                Hint(if (options.remainingToday == 1) "This is your last pause today." else "You have ${options.remainingToday} pauses left today.")
                Spacer(Modifier.height(8.dp))
                for (minutes in options.durationsMinutes) {
                    PrimaryButton("$minutes minutes", onClick = {
                        error = null
                        AppLog.i("Pause", "Countdown started for $minutes min (${options.countdownSeconds} s)")
                        countdown = Countdown(minutes, options.countdownSeconds)
                    })
                }
                QuietButton("Keep blocking", onClick = onCancel, modifier = Modifier.fillMaxWidth())
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

package com.georgedsouza.detour.blocking

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.ui.common.describeDuration
import com.georgedsouza.detour.ui.common.rememberNow
import com.georgedsouza.detour.ui.common.timeFormat
import com.georgedsouza.detour.ui.pause.PauseFlow
import com.georgedsouza.detour.ui.theme.DetourTheme
import java.time.LocalDateTime

/** Shown over a blocked app. "Read something useful" arrives with the feed (step 5). */
class BlockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val until = intent.getStringExtra(EXTRA_UNTIL)?.let(LocalDateTime::parse)
        val reason = intent.getStringExtra(EXTRA_REASON).orEmpty()

        // Back goes home too, never back into the blocked app.
        onBackPressedDispatcher.addCallback(this) { goHome() }

        setContent {
            DetourTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    var pausing by remember { mutableStateOf(false) }
                    // While choosing a pause, Back returns to the block screen instead of going home.
                    BackHandler(enabled = pausing) { pausing = false }

                    if (pausing) {
                        // Paused: close the block screen, which reveals the app underneath again.
                        PauseFlow(onPaused = ::finish, onCancel = { pausing = false }, modifier = Modifier.padding(innerPadding))
                    } else {
                        BlockScreen(
                            until = until,
                            reason = reason,
                            onPause = { pausing = true },
                            onClose = ::goHome,
                            modifier = Modifier.padding(innerPadding),
                        )
                    }
                }
            }
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        private const val EXTRA_UNTIL = "until"
        private const val EXTRA_REASON = "reason"

        fun intent(context: Context, until: LocalDateTime?, reason: String): Intent =
            Intent(context, BlockActivity::class.java)
                .putExtra(EXTRA_UNTIL, until?.toString())
                .putExtra(EXTRA_REASON, reason)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

@Composable
private fun BlockScreen(
    until: LocalDateTime?,
    reason: String,
    onPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = DetourApp.from(LocalContext.current)
    val snapshot by app.repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    val now = rememberNow()
    val pauseOptions = snapshot?.pauseOptionsAt(now)

    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Take a detour", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (until != null) "Blocked until ${until.format(timeFormat)}" else "Blocked",
            style = MaterialTheme.typography.titleMedium,
        )
        if (until != null) {
            Text(
                if (until > now) "${describeDuration(now, until)} left" else "Block over",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
        when {
            pauseOptions == null -> Unit
            pauseOptions.canPause -> OutlinedButton(onClick = onPause, modifier = Modifier.fillMaxWidth()) {
                Text("Pause (${pauseOptions.remainingToday} left today)")
            }
            else -> OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("No pauses left today")
            }
        }
    }
}

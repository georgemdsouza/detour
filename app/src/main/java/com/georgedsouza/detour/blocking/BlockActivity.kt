package com.georgedsouza.detour.blocking

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.georgedsouza.detour.ui.theme.DetourTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Shown over a blocked app. Pause and "Read something useful" arrive in later steps. */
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
                    BlockScreen(until, reason, onClose = ::goHome, modifier = Modifier.padding(innerPadding))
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
private fun BlockScreen(until: LocalDateTime?, reason: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Take a detour", style = MaterialTheme.typography.headlineMedium)
        val untilText = until?.format(DateTimeFormatter.ofPattern("HH:mm"))
        Text(if (untilText != null) "Blocked until $untilText" else "Blocked", style = MaterialTheme.typography.titleMedium)
        Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onClose) { Text("Close") }
    }
}

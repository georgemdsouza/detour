package com.georgedsouza.detour.blocking

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.MainActivity
import com.georgedsouza.detour.ui.common.describeDuration
import com.georgedsouza.detour.ui.common.rememberNow
import com.georgedsouza.detour.ui.common.timeFormat
import com.georgedsouza.detour.ui.pause.PauseFlow
import com.georgedsouza.detour.ui.theme.DetourTheme
import com.georgedsouza.detour.ui.theme.Palette
import java.time.LocalDateTime

/** Shown over a blocked app, styled as a diversion sign. */
class BlockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark status bar icons, since the screen is yellow even in dark mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )

        val until = intent.getStringExtra(EXTRA_UNTIL)?.let(LocalDateTime::parse)
        val reason = intent.getStringExtra(EXTRA_REASON).orEmpty()

        // Back goes home too, never back into the blocked app.
        onBackPressedDispatcher.addCallback(this) { goHome() }

        setContent {
            DetourTheme {
                var pausing by remember { mutableStateOf(false) }
                // While choosing a pause, Back returns to the block screen instead of going home.
                BackHandler(enabled = pausing) { pausing = false }

                if (pausing) {
                    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                        // Paused: close the block screen, which reveals the app underneath again.
                        PauseFlow(onPaused = ::finish, onCancel = { pausing = false }, modifier = Modifier.padding(innerPadding))
                    }
                } else {
                    Scaffold(modifier = Modifier.fillMaxSize(), containerColor = Palette.Diversion) { innerPadding ->
                        BlockScreen(
                            until = until,
                            reason = reason,
                            onPause = { pausing = true },
                            onRead = ::openFeed,
                            onClose = ::goHome,
                            modifier = Modifier.padding(innerPadding),
                        )
                    }
                }
            }
        }
    }

    private fun openFeed() {
        startActivity(MainActivity.openFeedIntent(this))
        finish()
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
    onRead: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = DetourApp.from(LocalContext.current)
    val snapshot by app.repository.snapshots.collectAsStateWithLifecycle(initialValue = null)
    val now = rememberNow()
    val pauseOptions = snapshot?.pauseOptionsAt(now)
    val ink = Palette.Asphalt

    Column(
        modifier = modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        // The sign itself: a dark border inset from the edge, like a road sign's.
        Column(
            Modifier
                .fillMaxWidth()
                .border(3.dp, ink, MaterialTheme.shapes.large)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DetourArrow(Modifier.size(84.dp))
            Spacer(Modifier.height(12.dp))
            Text("DETOUR", style = MaterialTheme.typography.headlineLarge, letterSpacing = 6.sp, color = ink)
            Spacer(Modifier.height(20.dp))
            HorizontalDivider(thickness = 2.dp, color = ink)
            Spacer(Modifier.height(20.dp))
            Text(reason, style = MaterialTheme.typography.bodyLarge, color = ink, textAlign = TextAlign.Center)
            if (until != null) {
                Spacer(Modifier.height(16.dp))
                Text("Open again at", style = MaterialTheme.typography.titleSmall, color = ink)
                Text(until.format(timeFormat), style = MaterialTheme.typography.displayLarge, color = ink)
                Text(
                    if (until > now) "${describeDuration(now, until)} from now" else "The block has ended.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        // The detour itself: the suggested road is the main button.
        Button(
            onClick = onRead,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = Palette.Diversion),
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) { Text("Read something useful") }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onClose,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(2.dp, ink),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ink),
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) { Text("Go to home screen") }
        if (pauseOptions != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = onPause,
                enabled = pauseOptions.canPause,
                colors = ButtonDefaults.textButtonColors(contentColor = ink, disabledContentColor = ink.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(
                    when {
                        !pauseOptions.canPause -> "No pauses left today"
                        pauseOptions.remainingToday == 1 -> "Take a pause (last one today)"
                        else -> "Take a pause (${pauseOptions.remainingToday} left today)"
                    },
                )
            }
        }
    }
}

/** The diversion arrow: up, then a turn to the right. Drawn rather than an icon, so it matches the sign. */
@Composable
private fun DetourArrow(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.13f
        val turnY = h * 0.42f
        val shaftX = w * 0.3f
        val tipX = w * 0.92f

        val shaft = Path().apply {
            moveTo(shaftX, h * 0.95f)
            lineTo(shaftX, turnY)
            lineTo(tipX - stroke * 1.2f, turnY)
        }
        drawPath(shaft, Palette.Asphalt, style = Stroke(width = stroke, cap = StrokeCap.Butt, join = StrokeJoin.Round))

        val head = Path().apply {
            moveTo(tipX, turnY)
            lineTo(tipX - w * 0.3f, turnY - h * 0.24f)
            lineTo(tipX - w * 0.3f, turnY + h * 0.24f)
            close()
        }
        drawPath(head, Palette.Asphalt)
        // A small dot where the old road went on, so it reads as "not this way".
        drawCircle(Palette.Asphalt, radius = stroke * 0.55f, center = Offset(shaftX, h * 0.12f))
    }
}

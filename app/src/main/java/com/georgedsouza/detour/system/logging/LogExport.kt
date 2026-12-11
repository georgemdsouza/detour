package com.georgedsouza.detour.system.logging

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.georgedsouza.detour.DetourApp
import com.georgedsouza.detour.blocking.BlockerAccessibilityService
import com.georgedsouza.detour.core.LogAnonymiser
import com.georgedsouza.detour.core.PausePolicy
import com.georgedsouza.detour.system.CheckState
import com.georgedsouza.detour.system.SetupChecks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Builds the one .txt file that "Share logs" sends: a header answering "is everything
 * switched on?", then crash reports, then the 24-hour log.
 */
object LogExport {

    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    /** Writes the file and returns a share-sheet intent for it. */
    suspend fun shareIntent(context: Context, hideNames: Boolean): Intent = withContext(Dispatchers.IO) {
        val text = build(context, hideNames)
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // Only ever keep the latest export.
        val file = File(dir, "detour-log-${LocalDateTime.now().format(stamp)}.txt").apply { writeText(text) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        AppLog.i("Logs", "Shared logs (${if (hideNames) "names hidden" else "names shown"})")
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Detour log")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        Intent.createChooser(send, "Share Detour log")
    }

    private suspend fun build(context: Context, hideNames: Boolean): String {
        val lines = AppLog.readLines()
        val crashes = File(context.filesDir, "crashes").listFiles()?.sortedByDescending { it.name }.orEmpty()
        val anonymiser = LogAnonymiser(keepPrefixes = listOf(context.packageName))
        fun clean(line: String) = if (hideNames) anonymiser.anonymise(line) else line

        return buildString {
            header(context, lines, hideNames).forEach { appendLine(clean(it)) }
            appendLine()
            appendLine("== Crash reports (last ${crashes.size}) ==")
            if (crashes.isEmpty()) appendLine("None")
            crashes.forEach { file ->
                appendLine("-- ${file.name}")
                file.readLines().forEach { appendLine(clean(it)) }
                appendLine()
            }
            appendLine()
            appendLine("== Log ==")
            lines.forEach { appendLine(clean(it)) }
        }
    }

    private suspend fun header(context: Context, lines: List<String>, hideNames: Boolean): List<String> {
        val app = DetourApp.from(context)
        val snap = app.repository.snapshots.first()
        val now = LocalDateTime.now()
        val state = snap.stateAt(now)
        val checks = SetupChecks.all(context).associateBy { it.id }
        fun status(id: String) = when (checks[id]?.state) {
            CheckState.OK -> "YES"
            CheckState.TICK_WHEN_DONE -> "NOT CONFIRMED"
            else -> "NO"
        }
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        val pausesLeft = state?.takeIf { it.enforcingGroups.isNotEmpty() }
            ?.let { PausePolicy.options(now, it.enforcingGroups, snap.pauses).remainingToday }
        val pausesToday = snap.pauses.count { it.start.toLocalDate() == now.toLocalDate() }
        val first = lines.firstOrNull()?.take(16) ?: "-"
        val last = lines.lastOrNull()?.take(16) ?: "-"

        return listOf(
            "Detour $version · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} · One UI ${oneUiVersion() ?: "?"}",
            "Accessibility: ${if (BlockerAccessibilityService.isRunning) "RUNNING" else if (BlockerAccessibilityService.isEnabled(context)) "ENABLED, NOT RUNNING" else "OFF"}" +
                " · Notification access: ${status("notificationAccess")} · Notifications: ${status("notifications")}",
            "Battery unrestricted: ${status("battery")} · Never sleeping: ${status("neverSleeping")}" +
                " · Advanced Protection off: ${status("advancedProtection")} · Auto Blocker off: ${status("autoBlocker")}",
            "Active group: ${snap.activeGroup?.name ?: "-"} · Enforcing now: ${state?.enforcingGroups.orEmpty().joinToString { it.name }.ifEmpty { "none" }}" +
                (if (state?.pausedUntil != null) " (paused until ${state.pausedUntil})" else ""),
            "Pauses used today: $pausesToday" + (pausesLeft?.let { ", $it left" } ?: ""),
            "Detailed logging: ${AppLog.detailedUntil?.takeIf { it.isAfter(now) }?.let { "ON until $it" } ?: "OFF"}" +
                " · Log covers: $first → $last · Names hidden: ${if (hideNames) "YES" else "NO"}",
        )
    }

    /** Samsung's One UI version from a system property, e.g. "90000" → "9.0". Null on other phones. */
    private fun oneUiVersion(): String? = runCatching {
        val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
        val raw = (get.invoke(null, "ro.build.version.oneui") as String).toInt()
        "${raw / 10000}.${raw % 10000 / 100}"
    }.getOrNull()
}

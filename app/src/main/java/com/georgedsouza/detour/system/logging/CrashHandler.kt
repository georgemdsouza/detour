package com.georgedsouza.detour.system.logging

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Writes a crash report to disk before the app dies, keeping the 3 most recent.
 * Crash reports are kept regardless of age, unlike the 24-hour log.
 */
object CrashHandler {

    private const val KEEP = 3
    private val fileNameFormat = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

    fun install(context: Context) {
        val dir = File(context.filesDir, "crashes").apply { mkdirs() }
        val previous = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Written on the crashing thread: the process may die before a background write runs.
            try {
                val now = LocalDateTime.now()
                File(dir, "crash-${now.format(fileNameFormat)}.txt").writeText(
                    "Crash at $now on thread ${thread.name}\n\n${error.stackTraceToString()}",
                )
                dir.listFiles()?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { it.delete() }
            } catch (_: Throwable) {
                // Never let crash reporting hide the original crash.
            }
            previous?.uncaughtException(thread, error)
        }
    }
}

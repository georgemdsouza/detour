package com.georgedsouza.detour.system.logging

import android.content.Context
import android.util.Log
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/**
 * The app's single logger. Lines go to a rolling 24-hour file (max 5 MB) that the
 * user can share, and are mirrored to Logcat under the tag "Detour" while developing.
 *
 * Privacy: log domains and package names only, never full URLs, page content or typed text.
 */
object AppLog {

    private const val LOGCAT_TAG = "Detour"
    private const val MAX_BYTES = 5L * 1024 * 1024
    private const val MAX_AGE_HOURS = 24L
    private const val PRUNE_EVERY_WRITES = 200

    private val timestampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    // One background thread, so writes never slow down blocking and stay in order.
    private val writer = Executors.newSingleThreadExecutor()

    private var logFile: File? = null
    private var writesSincePrune = 0

    /** When detailed (debug-level) logging switches itself off, or null when it's off. */
    @Volatile
    var detailedUntil: LocalDateTime? = null

    fun init(context: Context) {
        val dir = File(context.filesDir, "logs").apply { mkdirs() }
        logFile = File(dir, "app.log")
        writer.execute { prune() }
    }

    /** Detailed logging only: every accessibility event, every address-bar read. */
    fun d(component: String, message: String) {
        val until = detailedUntil ?: return
        if (LocalDateTime.now().isAfter(until)) {
            detailedUntil = null
            return
        }
        write("DEBUG", component, message)
    }

    /**
     * Every line in the 24-hour log, oldest first. Waits for pending writes, so call it off the
     * main thread.
     */
    fun readLines(): List<String> =
        writer.submit<List<String>> {
            // Prune first, so lines from days ago never show up in the viewer or a shared log.
            prune()
            logFile?.takeIf { it.exists() }?.readLines().orEmpty()
        }.get()

    fun i(component: String, message: String) = write("INFO", component, message)

    fun w(component: String, message: String) = write("WARN", component, message)

    fun e(component: String, message: String, error: Throwable? = null) {
        val full = if (error == null) message else "$message: ${error.stackTraceToString()}"
        write("ERROR", component, full)
    }

    private fun write(level: String, component: String, message: String) {
        val line = "${LocalDateTime.now().format(timestampFormat)} ${level.padEnd(5)} ${component.padEnd(10)} $message"
        Log.println(logcatPriority(level), LOGCAT_TAG, line)

        val file = logFile ?: return
        writer.execute {
            file.appendText(line + "\n")
            if (++writesSincePrune >= PRUNE_EVERY_WRITES) prune()
        }
    }

    /** Drops lines older than 24 hours, then the oldest lines until the file is under 5 MB. */
    private fun prune() {
        writesSincePrune = 0
        val file = logFile ?: return
        if (!file.exists()) return

        val cutoff = LocalDateTime.now().minusHours(MAX_AGE_HOURS)
        // Continuation lines (e.g. stack traces) have no timestamp of their own, so they follow
        // whatever was decided for the line above them.
        var keepingCurrent = true
        val lines = file.readLines().filter { line ->
            val time = runCatching { LocalDateTime.parse(line.take(23), timestampFormat) }.getOrNull()
            if (time != null) keepingCurrent = time.isAfter(cutoff)
            keepingCurrent
        }.toMutableList()

        var size = lines.sumOf { it.length + 1L }
        while (size > MAX_BYTES && lines.isNotEmpty()) {
            size -= lines.removeAt(0).length + 1L
        }
        file.writeText(lines.joinToString(separator = "") { it + "\n" })
    }

    private fun logcatPriority(level: String) = when (level) {
        "DEBUG" -> Log.DEBUG
        "WARN" -> Log.WARN
        "ERROR" -> Log.ERROR
        else -> Log.INFO
    }
}

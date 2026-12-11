package com.georgedsouza.detour

import android.app.Application
import android.content.Context
import com.georgedsouza.detour.data.DetourRepository
import com.georgedsouza.detour.data.FeedRepository
import com.georgedsouza.detour.data.papers.ArxivSource
import com.georgedsouza.detour.core.BlockStateEngine
import com.georgedsouza.detour.data.Snapshot
import com.georgedsouza.detour.data.db.DetourDatabase
import com.georgedsouza.detour.system.BoundaryAlarms
import com.georgedsouza.detour.system.StatusNotifier
import com.georgedsouza.detour.system.logging.AppLog
import com.georgedsouza.detour.system.logging.CrashHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * Created once when the app's process starts, before any activity or the service.
 * Holds the shared objects; screens and the service reach them via `DetourApp.from(context)`.
 */
class DetourApp : Application() {

    /** For work that should outlive a single screen, e.g. database writes. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var repository: DetourRepository
        private set

    lateinit var feed: FeedRepository
        private set

    override fun onCreate() {
        super.onCreate()
        CrashHandler.install(this)
        AppLog.init(this)
        AppLog.i("App", "Process started")

        val database = DetourDatabase.create(this)
        repository = DetourRepository(database.dao())
        feed = FeedRepository(database.feedDao(), ArxivSource(), getSharedPreferences("feed", MODE_PRIVATE), repository)
        StatusNotifier.createChannel(this)
        appScope.launch {
            repository.ensureSeeded()
            repository.pruneOldData()
        }
        // Any settings change (pause, Focus now, schedule edit) updates the notification and next alarm.
        appScope.launch {
            repository.snapshots.collect { refreshStatus(it) }
        }
    }

    /** Shows the current state in the notification and sets an alarm for the next change. */
    suspend fun refreshStatus(snap: Snapshot? = null) {
        val current = snap ?: repository.snapshots.first()
        val activeGroup = current.activeGroup ?: return
        val now = LocalDateTime.now()
        StatusNotifier.show(this, current, now)
        BoundaryAlarms.schedule(this, BlockStateEngine.nextChange(now, activeGroup, current.focusAt(now), current.pauses))
    }

    companion object {
        fun from(context: Context): DetourApp = context.applicationContext as DetourApp
    }
}

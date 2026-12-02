package com.georgedsouza.detour

import android.app.Application
import android.content.Context
import com.georgedsouza.detour.data.DetourRepository
import com.georgedsouza.detour.data.db.DetourDatabase
import com.georgedsouza.detour.system.logging.AppLog
import com.georgedsouza.detour.system.logging.CrashHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Created once when the app's process starts, before any activity or the service.
 * Holds the shared objects; screens and the service reach them via `DetourApp.from(context)`.
 */
class DetourApp : Application() {

    /** For work that should outlive a single screen, e.g. database writes. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var repository: DetourRepository
        private set

    override fun onCreate() {
        super.onCreate()
        CrashHandler.install(this)
        AppLog.init(this)
        AppLog.i("App", "Process started")

        repository = DetourRepository(DetourDatabase.create(this).dao())
        appScope.launch {
            repository.ensureSeeded()
            repository.pruneVisits()
        }
    }

    companion object {
        fun from(context: Context): DetourApp = context.applicationContext as DetourApp
    }
}

package com.example

import android.app.Application
import com.example.data.local.FocusDatabase
import com.example.data.preferences.FocusPreferencesRepository
import com.example.data.repository.FocusRepository
import com.example.service.FocusTimerController
import com.example.service.FocusTimerService
import com.example.service.LocalSyncBridgeServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FocusGuardApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var database: FocusDatabase
        private set
    lateinit var repository: FocusRepository
        private set
    lateinit var timerController: FocusTimerController
        private set
    lateinit var localSyncServer: LocalSyncBridgeServer
        private set

    override fun onCreate() {
        super.onCreate()
        FocusTimerService.ensureNotificationChannels(this)
        database = FocusDatabase.getInstance(this)
        val preferences = FocusPreferencesRepository(this)
        repository = FocusRepository(database, preferences)
        timerController = FocusTimerController(this, repository)
        localSyncServer = LocalSyncBridgeServer(repository, timerController)

        appScope.launch {
            repository.settings.collect { settings ->
                if (settings.localSyncEnabled) {
                    localSyncServer.startIfNeeded(settings.syncPort)
                } else {
                    localSyncServer.stop()
                }
            }
        }
    }
}

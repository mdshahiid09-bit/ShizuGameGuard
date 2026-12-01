package dev.shizugameguard.app

import android.app.Application
import dev.shizugameguard.app.data.local.GameGuardDatabase
import dev.shizugameguard.app.data.local.GuardPreferences
import dev.shizugameguard.app.data.repository.GameGuardRepository
import dev.shizugameguard.app.data.repository.GuardSessionState
import dev.shizugameguard.app.shizuku.ShizukuManager
import dev.shizugameguard.app.shizuku.ShizukuState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: GameGuardDatabase by lazy { GameGuardDatabase.create(application) }
    val preferences: GuardPreferences by lazy { GuardPreferences(application) }
    val shizukuManager: ShizukuManager by lazy { ShizukuManager(application) }
    val repository: GameGuardRepository by lazy {
        GameGuardRepository(
            context = application,
            dao = database.dao(),
            prefs = preferences,
            shizukuManager = shizukuManager
        )
    }
}

class ShizuGameGuardApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.shizukuManager.startListening()

        // Reliable startup recovery: if app was killed or game crashed while snapshots were active,
        // automatically restore leftover restricted apps once Shizuku is Ready.
        appScope.launch {
            container.shizukuManager.state.collect { state ->
                if (state is ShizukuState.Ready &&
                    container.repository.sessionState.value is GuardSessionState.Idle &&
                    container.repository.hasPendingSnapshots()
                ) {
                    container.repository.restoreAllFromSnapshots()
                }
            }
        }
    }
}

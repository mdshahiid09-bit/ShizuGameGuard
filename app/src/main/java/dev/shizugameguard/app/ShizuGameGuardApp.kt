package dev.shizugameguard.app

import android.app.Application
import dev.shizugameguard.app.data.local.GameGuardDatabase
import dev.shizugameguard.app.data.local.GuardPreferences
import dev.shizugameguard.app.data.repository.GameGuardRepository
import dev.shizugameguard.app.shizuku.ShizukuManager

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

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.shizukuManager.startListening()
    }
}

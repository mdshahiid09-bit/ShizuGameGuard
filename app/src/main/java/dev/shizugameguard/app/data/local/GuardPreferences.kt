package dev.shizugameguard.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "guard_prefs")

data class GuardSettings(
    val autoGuardEnabled: Boolean = false,
    val exitDebounceSeconds: Int = 4,
    val showSystemApps: Boolean = false
)

class GuardPreferences(private val context: Context) {

    private object Keys {
        val AUTO_GUARD = booleanPreferencesKey("auto_guard_enabled")
        val EXIT_DEBOUNCE = intPreferencesKey("exit_debounce_seconds")
        val SHOW_SYSTEM = booleanPreferencesKey("show_system_apps")
    }

    val settings: Flow<GuardSettings> = context.dataStore.data.map { prefs ->
        GuardSettings(
            autoGuardEnabled = prefs[Keys.AUTO_GUARD] ?: false,
            exitDebounceSeconds = (prefs[Keys.EXIT_DEBOUNCE] ?: 4).coerceIn(2, 15),
            showSystemApps = prefs[Keys.SHOW_SYSTEM] ?: false
        )
    }

    suspend fun setAutoGuardEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_GUARD] = enabled }
    }

    suspend fun setExitDebounceSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.EXIT_DEBOUNCE] = seconds.coerceIn(2, 15) }
    }

    suspend fun setShowSystemApps(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_SYSTEM] = show }
    }
}

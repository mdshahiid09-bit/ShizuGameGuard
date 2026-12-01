package dev.shizugameguard.app.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import dev.shizugameguard.app.data.local.ActiveSnapshotEntity
import dev.shizugameguard.app.data.local.GameGuardDao
import dev.shizugameguard.app.data.local.GuardPreferences
import dev.shizugameguard.app.data.local.GuardSettings
import dev.shizugameguard.app.data.local.RestrictedAppEntity
import dev.shizugameguard.app.data.local.SelectedGameEntity
import dev.shizugameguard.app.data.local.SessionLogEntity
import dev.shizugameguard.app.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isSystem: Boolean,
    val isLikelyGame: Boolean,
    val icon: Drawable?
)

sealed interface GuardSessionState {
    data object Idle : GuardSessionState
    data class Active(
        val gamePackage: String,
        val gameLabel: String,
        val restrictedCount: Int,
        val startedAt: Long,
        val sessionLogId: Long
    ) : GuardSessionState
}

class GameGuardRepository(
    private val context: Context,
    private val dao: GameGuardDao,
    private val prefs: GuardPreferences,
    private val shizukuManager: ShizukuManager
) {
    private val _sessionState = MutableStateFlow<GuardSessionState>(GuardSessionState.Idle)
    val sessionState: StateFlow<GuardSessionState> = _sessionState.asStateFlow()

    val selectedGames: Flow<List<SelectedGameEntity>> = dao.observeSelectedGames()
    val restrictedApps: Flow<List<RestrictedAppEntity>> = dao.observeRestrictedApps()
    val activeSnapshots: Flow<List<ActiveSnapshotEntity>> = dao.observeActiveSnapshots()
    val sessionLogs: Flow<List<SessionLogEntity>> = dao.observeSessionLogs()
    val settings: Flow<GuardSettings> = prefs.settings

    suspend fun getInstalledApps(includeSystem: Boolean): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val selfPkg = context.packageName
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            apps.asSequence()
                .filter { app ->
                    app.packageName != selfPkg &&
                        app.packageName != ShizukuManager.SHIZUKU_PACKAGE &&
                        (includeSystem || (app.flags and ApplicationInfo.FLAG_SYSTEM) == 0)
                }
                .map { app ->
                    val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val isGameCategory = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        app.category == ApplicationInfo.CATEGORY_GAME
                    } else {
                        false
                    }
                    val isKnownGamePkg = app.packageName.contains("freefire", ignoreCase = true) ||
                        app.packageName.contains("pubg", ignoreCase = true) ||
                        app.packageName.contains("bgmi", ignoreCase = true) ||
                        app.packageName.contains("codm", ignoreCase = true) ||
                        app.packageName.contains("game", ignoreCase = true)
                    InstalledAppInfo(
                        packageName = app.packageName,
                        label = app.loadLabel(pm).toString(),
                        uid = app.uid,
                        isSystem = isSystem,
                        isLikelyGame = isGameCategory || isKnownGamePkg,
                        icon = runCatching { app.loadIcon(pm) }.getOrNull()
                    )
                }
                .sortedWith(compareByDescending<InstalledAppInfo> { it.isLikelyGame }.thenBy { it.label.lowercase() })
                .toList()
        }

    suspend fun toggleGame(app: InstalledAppInfo, selected: Boolean) {
        if (selected) {
            dao.insertGame(SelectedGameEntity(packageName = app.packageName, appLabel = app.label))
        } else {
            dao.deleteGame(app.packageName)
        }
    }

    suspend fun toggleRestrictedApp(app: InstalledAppInfo, selected: Boolean) {
        if (selected) {
            dao.insertRestrictedApp(
                RestrictedAppEntity(
                    packageName = app.packageName,
                    appLabel = app.label,
                    uid = app.uid
                )
            )
        } else {
            dao.deleteRestrictedApp(app.packageName)
        }
    }

    suspend fun updateRestrictedAppConfig(app: RestrictedAppEntity) {
        dao.insertRestrictedApp(app)
    }

    suspend fun addAllAppsToBlocklist(apps: List<InstalledAppInfo>, excludeGames: Set<String>) {
        val entities = apps
            .filter { !it.isSystem && it.packageName !in excludeGames }
            .map {
                RestrictedAppEntity(
                    packageName = it.packageName,
                    appLabel = it.label,
                    uid = it.uid
                )
            }
        dao.insertRestrictedApps(entities)
    }

    suspend fun getSelectedGamesSnapshot(): List<SelectedGameEntity> = dao.getSelectedGames()

    suspend fun hasPendingSnapshots(): Boolean = dao.getActiveSnapshots().isNotEmpty()

    suspend fun setAutoGuardEnabled(enabled: Boolean) = prefs.setAutoGuardEnabled(enabled)
    suspend fun setExitDebounceSeconds(seconds: Int) = prefs.setExitDebounceSeconds(seconds)
    suspend fun setShowSystemApps(show: Boolean) = prefs.setShowSystemApps(show)

    /**
     * Captures pre-game AppOps & NetPolicy states for all restricted apps, applies restrictions
     * via Shizuku UserService, and records a session log.
     */
    suspend fun activateGameMode(game: SelectedGameEntity): Int = withContext(Dispatchers.IO) {
        val svc = shizukuManager.getService() ?: return@withContext 0
        val targets = dao.getRestrictedApps().filter { it.packageName != game.packageName }
        if (targets.isEmpty()) return@withContext 0

        val snapshots = mutableListOf<ActiveSnapshotEntity>()
        var appliedCount = 0

        for (target in targets) {
            val prevRunBg = runCatching { svc.getAppOpMode(target.packageName, "RUN_IN_BACKGROUND") }
                .getOrDefault("default")
            val prevRunAnyBg = runCatching { svc.getAppOpMode(target.packageName, "RUN_ANY_IN_BACKGROUND") }
                .getOrDefault("default")
            val prevWake = runCatching { svc.getAppOpMode(target.packageName, "WAKE_LOCK") }
                .getOrDefault("default")
            val prevNet = runCatching { svc.isBackgroundNetRestricted(target.uid) }
                .getOrDefault(false)

            snapshots += ActiveSnapshotEntity(
                packageName = target.packageName,
                appLabel = target.appLabel,
                uid = target.uid,
                prevRunInBackground = prevRunBg,
                prevRunAnyInBackground = prevRunAnyBg,
                prevWakeLock = prevWake,
                prevNetRestricted = prevNet
            )

            var touched = false
            if (target.blockBackgroundExec) {
                runCatching {
                    svc.setAppOpMode(target.packageName, "RUN_IN_BACKGROUND", "ignore")
                    svc.setAppOpMode(target.packageName, "RUN_ANY_IN_BACKGROUND", "ignore")
                    svc.setAppOpMode(target.packageName, "WAKE_LOCK", "ignore")
                }
                touched = true
            }
            if (target.blockBackgroundNet) {
                runCatching { svc.setBackgroundNetRestricted(target.uid, true) }
                touched = true
            }
            if (target.forceStopOnLaunch) {
                runCatching { svc.forceStopPackage(target.packageName) }
                touched = true
            }
            if (touched) appliedCount++
        }

        dao.insertSnapshots(snapshots)
        val startedAt = System.currentTimeMillis()
        val logId = dao.insertSessionLog(
            SessionLogEntity(
                gamePackage = game.packageName,
                gameLabel = game.appLabel,
                restrictedCount = appliedCount,
                restoredCount = 0,
                startedAt = startedAt
            )
        )
        _sessionState.value = GuardSessionState.Active(
            gamePackage = game.packageName,
            gameLabel = game.appLabel,
            restrictedCount = appliedCount,
            startedAt = startedAt,
            sessionLogId = logId
        )
        appliedCount
    }

    /**
     * Restores all apps in `active_snapshots` back to their exact pre-game AppOps & NetPolicy state.
     */
    suspend fun restoreAllFromSnapshots(): Int = withContext(Dispatchers.IO) {
        val svc = shizukuManager.getService() ?: return@withContext 0
        val snapshots = dao.getActiveSnapshots()
        var restored = 0

        for (snap in snapshots) {
            runCatching {
                svc.setAppOpMode(snap.packageName, "RUN_IN_BACKGROUND", snap.prevRunInBackground)
                svc.setAppOpMode(snap.packageName, "RUN_ANY_IN_BACKGROUND", snap.prevRunAnyInBackground)
                svc.setAppOpMode(snap.packageName, "WAKE_LOCK", snap.prevWakeLock)
                svc.setBackgroundNetRestricted(snap.uid, snap.prevNetRestricted)
            }
            restored++
        }

        dao.clearSnapshots()
        val current = _sessionState.value
        if (current is GuardSessionState.Active) {
            dao.completeSessionLog(
                id = current.sessionLogId,
                endedAt = System.currentTimeMillis(),
                restoredCount = restored
            )
        }
        _sessionState.value = GuardSessionState.Idle
        restored
    }
}

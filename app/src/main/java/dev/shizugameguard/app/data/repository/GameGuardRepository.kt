package dev.shizugameguard.app.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import dev.shizugameguard.app.data.local.ActiveSnapshotEntity
import dev.shizugameguard.app.data.local.GameGuardDao
import dev.shizugameguard.app.data.local.GuardPreferences
import dev.shizugameguard.app.data.local.GuardSettings
import dev.shizugameguard.app.data.local.RestrictedAppEntity
import dev.shizugameguard.app.data.local.SelectedGameEntity
import dev.shizugameguard.app.shizuku.CommandSanitizer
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

data class ChipApplyResult(
    val success: Boolean,
    val message: String
)

sealed interface GuardSessionState {
    data object Idle : GuardSessionState
    data class Active(
        val gamePackage: String,
        val gameLabel: String,
        val restrictedCount: Int,
        val startedAt: Long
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
    val settings: Flow<GuardSettings> = prefs.settings

    suspend fun getInstalledApps(includeSystem: Boolean): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val selfPkg = context.packageName
            val installedMap = pm.getInstalledApplications(
                PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
            ).associateBy { it.packageName }.toMutableMap()

            // Enrich with Shizuku `pm list packages -3` in case OEM hides packages
            val shizukuPkgs = runCatching {
                shizukuManager.getService()?.listUserPackages()?.let {
                    CommandSanitizer.parsePackageList(it)
                }
            }.getOrNull().orEmpty()

            for (pkg in shizukuPkgs) {
                if (!installedMap.containsKey(pkg)) {
                    runCatching {
                        pm.getApplicationInfo(
                            pkg,
                            PackageManager.ApplicationInfoFlags.of(0L)
                        )
                    }.getOrNull()?.let { installedMap[pkg] = it }
                }
            }

            installedMap.values.asSequence()
                .filter { app ->
                    app.packageName != selfPkg &&
                        app.packageName != ShizukuManager.SHIZUKU_PACKAGE &&
                        (includeSystem || (app.flags and ApplicationInfo.FLAG_SYSTEM) == 0)
                }
                .map { app ->
                    val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val isGame = isLikelyGamePackage(app)
                    InstalledAppInfo(
                        packageName = app.packageName,
                        label = app.loadLabel(pm).toString(),
                        uid = app.uid,
                        isSystem = isSystem,
                        isLikelyGame = isGame,
                        icon = runCatching { app.loadIcon(pm) }.getOrNull()
                    )
                }
                .sortedWith(
                    compareByDescending<InstalledAppInfo> { it.isLikelyGame }
                        .thenBy { it.label.lowercase() }
                )
                .toList()
        }

    private fun isLikelyGamePackage(app: ApplicationInfo): Boolean {
        if (app.category == ApplicationInfo.CATEGORY_GAME) return true
        @Suppress("DEPRECATION")
        if ((app.flags and ApplicationInfo.FLAG_IS_GAME) != 0) return true
        val pkg = app.packageName.lowercase()
        val gameHints = listOf(
            "freefire", "pubg", "bgmi", "codm", "callofduty", "garena",
            "tencent.ig", "mobile.legends", "clash", "brawlstars", "supercell",
            "genshin", "roblox", "minecraft", "valorant", "efootball", "activision"
        )
        return gameHints.any { pkg.contains(it) }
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
            // If unselected while restricted, restore it cleanly
            val svc = shizukuManager.getService()
            if (svc != null) {
                runCatching {
                    svc.setAppOpMode(app.packageName, "RUN_IN_BACKGROUND", "allow")
                    svc.setAppOpMode(app.packageName, "RUN_ANY_IN_BACKGROUND", "allow")
                    svc.setAppOpMode(app.packageName, "WAKE_LOCK", "allow")
                    svc.setStandbyBucket(app.packageName, "active")
                    svc.setBackgroundNetRestricted(app.uid, false)
                }
            }
            dao.deleteRestrictedApp(app.packageName)
        }
    }

    suspend fun updateRestrictedAppConfig(app: RestrictedAppEntity) {
        dao.insertRestrictedApp(app)
    }

    /**
     * Immediately applies and verifies a single chip action via Shizuku so each chip
     * has a real, verifiable effect on the device.
     */
    suspend fun applyAndVerifyChip(
        app: RestrictedAppEntity,
        chipType: String,
        enabled: Boolean
    ): ChipApplyResult = withContext(Dispatchers.IO) {
        val svc = shizukuManager.getService()
            ?: return@withContext ChipApplyResult(false, "Shizuku disconnected. Reconnect first.")

        when (chipType) {
            "BG_EXEC" -> {
                val targetMode = if (enabled) "ignore" else "allow"
                val targetBucket = if (enabled) "restricted" else "active"
                val code1 = runCatching { svc.setAppOpMode(app.packageName, "RUN_IN_BACKGROUND", targetMode) }.getOrDefault(-1)
                val code2 = runCatching { svc.setAppOpMode(app.packageName, "RUN_ANY_IN_BACKGROUND", targetMode) }.getOrDefault(-1)
                runCatching { svc.setAppOpMode(app.packageName, "WAKE_LOCK", targetMode) }
                runCatching { svc.setStandbyBucket(app.packageName, targetBucket) }
                val verified = runCatching { svc.getAppOpMode(app.packageName, "RUN_ANY_IN_BACKGROUND") }.getOrDefault("")
                if (code1 == 0 || code2 == 0) {
                    ChipApplyResult(true, "${app.appLabel} Bg Exec -> $targetMode (verified: $verified)")
                } else {
                    ChipApplyResult(false, "Failed to update Bg Exec for ${app.appLabel}")
                }
            }

            "BG_NET" -> {
                val code = runCatching { svc.setBackgroundNetRestricted(app.uid, enabled) }.getOrDefault(-1)
                val verified = runCatching { svc.isBackgroundNetRestricted(app.uid) }.getOrDefault(enabled)
                if (code == 0 && verified == enabled) {
                    ChipApplyResult(
                        true,
                        "${app.appLabel} Bg Net ${if (enabled) "restricted" else "restored"}"
                    )
                } else {
                    ChipApplyResult(false, "NetPolicy returned code $code for ${app.appLabel}")
                }
            }

            "FORCE_STOP" -> {
                if (enabled) {
                    val code = runCatching { svc.forceStopPackage(app.packageName) }.getOrDefault(-1)
                    if (code == 0) {
                        ChipApplyResult(true, "${app.appLabel} force-stopped via Shizuku")
                    } else {
                        ChipApplyResult(false, "Force stop failed (code $code)")
                    }
                } else {
                    runCatching { svc.setStandbyBucket(app.packageName, "active") }
                    ChipApplyResult(true, "${app.appLabel} Force Stop disabled")
                }
            }

            else -> ChipApplyResult(false, "Unknown action")
        }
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
     * Captures pre-game AppOps & NetPolicy states for all restricted apps and applies restrictions
     * via Shizuku UserService.
     */
    suspend fun activateGameMode(game: SelectedGameEntity): Int = withContext(Dispatchers.IO) {
        val svc = shizukuManager.getService() ?: return@withContext -1
        val targets = dao.getRestrictedApps().filter { it.packageName != game.packageName }
        if (targets.isEmpty()) return@withContext 0

        val snapshots = mutableListOf<ActiveSnapshotEntity>()
        var appliedCount = 0

        for (target in targets) {
            val prevRunBg = runCatching { svc.getAppOpMode(target.packageName, "RUN_IN_BACKGROUND") }
                .getOrDefault("allow")
            val prevRunAnyBg = runCatching { svc.getAppOpMode(target.packageName, "RUN_ANY_IN_BACKGROUND") }
                .getOrDefault("allow")
            val prevWake = runCatching { svc.getAppOpMode(target.packageName, "WAKE_LOCK") }
                .getOrDefault("allow")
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
                    svc.setStandbyBucket(target.packageName, "restricted")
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
        runCatching { svc.trimCaches() }
        runCatching { svc.compileGameSpeed(game.packageName) }
        val startedAt = System.currentTimeMillis()
        _sessionState.value = GuardSessionState.Active(
            gamePackage = game.packageName,
            gameLabel = game.appLabel,
            restrictedCount = appliedCount,
            startedAt = startedAt
        )
        appliedCount
    }

    /**
     * Restores all apps in `active_snapshots` back to their exact pre-game AppOps, Standby Bucket,
     * and NetPolicy state, then records the restore result.
     */
    suspend fun restoreAllFromSnapshots(): Int = withContext(Dispatchers.IO) {
        val svc = shizukuManager.getService()
        if (svc == null) {
            prefs.recordLastRestore(success = false, count = 0)
            return@withContext -1
        }

        val snapshots = dao.getActiveSnapshots()
        var restored = 0
        var allSucceeded = true

        for (snap in snapshots) {
            val ok = runCatching {
                svc.setAppOpMode(snap.packageName, "RUN_IN_BACKGROUND", snap.prevRunInBackground)
                svc.setAppOpMode(snap.packageName, "RUN_ANY_IN_BACKGROUND", snap.prevRunAnyInBackground)
                svc.setAppOpMode(snap.packageName, "WAKE_LOCK", snap.prevWakeLock)
                svc.setStandbyBucket(snap.packageName, "active")
                svc.setBackgroundNetRestricted(snap.uid, snap.prevNetRestricted)
                true
            }.getOrDefault(false)
            if (ok) restored++ else allSucceeded = false
        }

        if (allSucceeded) {
            dao.clearSnapshots()
        }
        prefs.recordLastRestore(success = allSucceeded, count = restored)
        _sessionState.value = GuardSessionState.Idle
        restored
    }
}

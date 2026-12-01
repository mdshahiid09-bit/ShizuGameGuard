package dev.shizugameguard.app.ui

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Process
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.shizugameguard.app.ShizuGameGuardApp
import dev.shizugameguard.app.data.local.GuardSettings
import dev.shizugameguard.app.data.local.RestrictedAppEntity
import dev.shizugameguard.app.data.local.SelectedGameEntity
import dev.shizugameguard.app.data.repository.GuardSessionState
import dev.shizugameguard.app.data.repository.InstalledAppInfo
import dev.shizugameguard.app.service.GameGuardService
import dev.shizugameguard.app.shizuku.ShizukuManager
import dev.shizugameguard.app.shizuku.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DeviceTelemetry(
    val freeRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val batteryTempC: Float = 0f,
    val batteryPercent: Int = 0
)

data class MainUiState(
    val shizukuState: ShizukuState = ShizukuState.NotRunning,
    val sessionState: GuardSessionState = GuardSessionState.Idle,
    val settings: GuardSettings = GuardSettings(),
    val selectedGames: List<SelectedGameEntity> = emptyList(),
    val restrictedApps: List<RestrictedAppEntity> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = true,
    val hasUsageStatsPermission: Boolean = false,
    val hasPendingSnapshots: Boolean = false,
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val isBoosting: Boolean = false,
    val statusMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as ShizuGameGuardApp).container
    private val repo = container.repository
    private val shizuku = container.shizukuManager

    private val installedAppsFlow = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val isLoadingAppsFlow = MutableStateFlow(true)
    private val usageStatsFlow = MutableStateFlow(checkUsageStatsPermission())
    private val pendingSnapshotsFlow = MutableStateFlow(false)
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val telemetryFlow = MutableStateFlow(readDeviceTelemetry())
    private val isBoostingFlow = MutableStateFlow(false)

    private val baseDataFlow = combine(
        shizuku.state,
        repo.sessionState,
        repo.settings,
        repo.selectedGames,
        repo.restrictedApps
    ) { shizukuState, sessionState, settings, games, restricted ->
        BaseSnapshot(shizukuState, sessionState, settings, games, restricted)
    }

    private val extraDataFlow = combine(
        installedAppsFlow,
        isLoadingAppsFlow,
        usageStatsFlow,
        pendingSnapshotsFlow,
        statusMessageFlow
    ) { installed, loading, usageOk, pending, message ->
        ExtraSnapshot(installed, loading, usageOk, pending, message)
    }

    val uiState: StateFlow<MainUiState> = combine(
        baseDataFlow,
        extraDataFlow,
        telemetryFlow,
        isBoostingFlow
    ) { base, extra, telemetry, boosting ->
        MainUiState(
            shizukuState = base.shizukuState,
            sessionState = base.sessionState,
            settings = base.settings,
            selectedGames = base.games,
            restrictedApps = base.restricted,
            installedApps = extra.installed,
            isLoadingApps = extra.loading,
            hasUsageStatsPermission = extra.usageOk,
            hasPendingSnapshots = extra.pending,
            telemetry = telemetry,
            isBoosting = boosting,
            statusMessage = extra.message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    init {
        refreshInstalledApps(includeSystem = false)
        refreshPermissionsAndSnapshots()
    }

    fun refreshPermissionsAndSnapshots() {
        shizuku.refreshState()
        usageStatsFlow.value = checkUsageStatsPermission()
        telemetryFlow.value = readDeviceTelemetry()
        viewModelScope.launch {
            pendingSnapshotsFlow.value = repo.hasPendingSnapshots()
        }
    }

    fun boostAndLaunchGame(game: SelectedGameEntity) {
        viewModelScope.launch {
            isBoostingFlow.value = true
            try {
                val ctx = getApplication<Application>()
                val launchIntent = ctx.packageManager.getLaunchIntentForPackage(game.packageName)
                if (launchIntent == null) {
                    statusMessageFlow.value = "Cannot launch ${game.appLabel}."
                    return@launch
                }

                if (shizuku.state.value is ShizukuState.Ready) {
                    repo.setAutoGuardEnabled(true)
                    GameGuardService.start(ctx)
                    repo.activateGameMode(game)
                    pendingSnapshotsFlow.value = repo.hasPendingSnapshots()
                } else {
                    statusMessageFlow.value = "Launching ${game.appLabel} (Shizuku offline — no background lock)"
                }

                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(launchIntent)
                telemetryFlow.value = readDeviceTelemetry()
            } finally {
                isBoostingFlow.value = false
            }
        }
    }

    private fun readDeviceTelemetry(): DeviceTelemetry {
        val ctx = getApplication<Application>()
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val freeMb = memInfo.availMem / (1024L * 1024L)
        val totalMb = memInfo.totalMem / (1024L * 1024L)

        val batteryIntent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        return DeviceTelemetry(
            freeRamMb = freeMb,
            totalRamMb = totalMb,
            batteryTempC = tempTenths / 10f,
            batteryPercent = pct
        )
    }

    fun reconnectShizuku() {
        shizuku.reconnect()
        viewModelScope.launch {
            refreshInstalledApps(includeSystem = uiState.value.settings.showSystemApps)
        }
    }

    fun refreshInstalledApps(includeSystem: Boolean) {
        viewModelScope.launch {
            isLoadingAppsFlow.value = true
            installedAppsFlow.value = repo.getInstalledApps(includeSystem)
            isLoadingAppsFlow.value = false
        }
    }

    fun requestShizukuPermission() {
        shizuku.requestPermission()
    }

    fun openShizukuApp() {
        val ctx = getApplication<Application>()
        val launchIntent = ctx.packageManager.getLaunchIntentForPackage(ShizukuManager.SHIZUKU_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(launchIntent)
        } else {
            statusMessageFlow.value = "Shizuku is not installed. Please install Shizuku first."
        }
    }

    fun grantUsageStatsViaShizuku() {
        viewModelScope.launch(Dispatchers.IO) {
            val svc = shizuku.getService()
            if (svc != null) {
                val code = runCatching {
                    svc.grantUsageStatsPermission(getApplication<Application>().packageName)
                }.getOrDefault(-1)
                val granted = checkUsageStatsPermission()
                usageStatsFlow.value = granted
                statusMessageFlow.value = if (code == 0 && granted) {
                    "Usage Access granted via Shizuku!"
                } else {
                    "Opening Usage Access settings..."
                }
                if (!granted) openUsageAccessSettings()
            } else {
                openUsageAccessSettings()
            }
        }
    }

    private fun openUsageAccessSettings() {
        val ctx = getApplication<Application>()
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }

    fun toggleAutoGuard(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                if (shizuku.state.value !is ShizukuState.Ready) {
                    statusMessageFlow.value = "Connect and authorize Shizuku first."
                    return@launch
                }
                if (!checkUsageStatsPermission()) {
                    statusMessageFlow.value = "Grant Usage Access first so games are detected."
                    return@launch
                }
                if (uiState.value.selectedGames.isEmpty()) {
                    statusMessageFlow.value = "Select at least 1 game in the Games tab."
                    return@launch
                }
                if (uiState.value.restrictedApps.isEmpty()) {
                    statusMessageFlow.value = "Select at least 1 app in the Blocklist tab."
                    return@launch
                }
                repo.setAutoGuardEnabled(true)
                GameGuardService.start(getApplication())
                statusMessageFlow.value = "Auto-Guard is now watching for games."
            } else {
                repo.setAutoGuardEnabled(false)
                GameGuardService.stop(getApplication())
                statusMessageFlow.value = "Auto-Guard stopped & apps restored."
            }
            pendingSnapshotsFlow.value = repo.hasPendingSnapshots()
        }
    }

    fun forceRestoreAll() {
        viewModelScope.launch {
            val restored = repo.restoreAllFromSnapshots()
            pendingSnapshotsFlow.value = repo.hasPendingSnapshots()
            statusMessageFlow.value = if (restored >= 0) {
                "Restored $restored apps to normal."
            } else {
                "Shizuku disconnected — reconnect to restore apps."
            }
        }
    }

    fun toggleGame(app: InstalledAppInfo, selected: Boolean) {
        viewModelScope.launch { repo.toggleGame(app, selected) }
    }

    fun toggleRestrictedApp(app: InstalledAppInfo, selected: Boolean) {
        viewModelScope.launch { repo.toggleRestrictedApp(app, selected) }
    }

    fun toggleAppChip(entity: RestrictedAppEntity, chipType: String) {
        viewModelScope.launch {
            val updated = when (chipType) {
                "BG_EXEC" -> entity.copy(blockBackgroundExec = !entity.blockBackgroundExec)
                "BG_NET" -> entity.copy(blockBackgroundNet = !entity.blockBackgroundNet)
                "FORCE_STOP" -> entity.copy(forceStopOnLaunch = !entity.forceStopOnLaunch)
                else -> entity
            }
            val newEnabled = when (chipType) {
                "BG_EXEC" -> updated.blockBackgroundExec
                "BG_NET" -> updated.blockBackgroundNet
                "FORCE_STOP" -> updated.forceStopOnLaunch
                else -> false
            }
            repo.updateRestrictedAppConfig(updated)
            val result = repo.applyAndVerifyChip(updated, chipType, newEnabled)
            statusMessageFlow.value = result.message
        }
    }

    fun addAllUserAppsToBlocklist() {
        viewModelScope.launch {
            val gamePkgs = uiState.value.selectedGames.map { it.packageName }.toSet()
            repo.addAllAppsToBlocklist(installedAppsFlow.value, gamePkgs)
            statusMessageFlow.value = "Added all non-game user apps to Blocklist."
        }
    }

    fun setShowSystemApps(show: Boolean) {
        viewModelScope.launch {
            repo.setShowSystemApps(show)
            refreshInstalledApps(includeSystem = show)
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    private fun checkUsageStatsPermission(): Boolean {
        val ctx = getApplication<Application>()
        val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            ctx.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private data class BaseSnapshot(
        val shizukuState: ShizukuState,
        val sessionState: GuardSessionState,
        val settings: GuardSettings,
        val games: List<SelectedGameEntity>,
        val restricted: List<RestrictedAppEntity>
    )

    private data class ExtraSnapshot(
        val installed: List<InstalledAppInfo>,
        val loading: Boolean,
        val usageOk: Boolean,
        val pending: Boolean,
        val message: String?
    )

    class Factory(private val app: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(app) as T
        }
    }
}

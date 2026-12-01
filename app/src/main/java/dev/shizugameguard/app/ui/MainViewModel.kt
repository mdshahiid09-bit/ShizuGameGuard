package dev.shizugameguard.app.ui

import android.app.AppOpsManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.shizugameguard.app.ShizuGameGuardApp
import dev.shizugameguard.app.data.local.GuardSettings
import dev.shizugameguard.app.data.local.RestrictedAppEntity
import dev.shizugameguard.app.data.local.SelectedGameEntity
import dev.shizugameguard.app.data.local.SessionLogEntity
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

data class MainUiState(
    val shizukuState: ShizukuState = ShizukuState.NotRunning,
    val sessionState: GuardSessionState = GuardSessionState.Idle,
    val settings: GuardSettings = GuardSettings(),
    val selectedGames: List<SelectedGameEntity> = emptyList(),
    val restrictedApps: List<RestrictedAppEntity> = emptyList(),
    val sessionLogs: List<SessionLogEntity> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = true,
    val hasUsageStatsPermission: Boolean = false,
    val hasPendingSnapshots: Boolean = false,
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
        repo.sessionLogs,
        installedAppsFlow,
        isLoadingAppsFlow,
        usageStatsFlow,
        pendingSnapshotsFlow
    ) { logs, installed, loading, usageOk, pending ->
        ExtraSnapshot(logs, installed, loading, usageOk, pending)
    }

    val uiState: StateFlow<MainUiState> = combine(
        baseDataFlow,
        extraDataFlow,
        statusMessageFlow
    ) { base, extra, message ->
        MainUiState(
            shizukuState = base.shizukuState,
            sessionState = base.sessionState,
            settings = base.settings,
            selectedGames = base.games,
            restrictedApps = base.restricted,
            sessionLogs = extra.logs,
            installedApps = extra.installed,
            isLoadingApps = extra.loading,
            hasUsageStatsPermission = extra.usageOk,
            hasPendingSnapshots = extra.pending,
            statusMessage = message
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
        viewModelScope.launch {
            pendingSnapshotsFlow.value = repo.hasPendingSnapshots()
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
                    statusMessageFlow.value = "Start and authorize Shizuku first."
                    return@launch
                }
                if (!checkUsageStatsPermission()) {
                    statusMessageFlow.value = "Grant Usage Access first so we can detect games."
                    return@launch
                }
                if (uiState.value.selectedGames.isEmpty()) {
                    statusMessageFlow.value = "Add at least 1 game in the Games tab."
                    return@launch
                }
                if (uiState.value.restrictedApps.isEmpty()) {
                    statusMessageFlow.value = "Add at least 1 app in the Blocklist tab."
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
            statusMessageFlow.value = "Restored $restored apps to normal."
        }
    }

    fun toggleGame(app: InstalledAppInfo, selected: Boolean) {
        viewModelScope.launch { repo.toggleGame(app, selected) }
    }

    fun toggleRestrictedApp(app: InstalledAppInfo, selected: Boolean) {
        viewModelScope.launch { repo.toggleRestrictedApp(app, selected) }
    }

    fun updateRestrictedAppConfig(entity: RestrictedAppEntity) {
        viewModelScope.launch { repo.updateRestrictedAppConfig(entity) }
    }

    fun addAllUserAppsToBlocklist() {
        viewModelScope.launch {
            val gamePkgs = uiState.value.selectedGames.map { it.packageName }.toSet()
            repo.addAllAppsToBlocklist(installedAppsFlow.value, gamePkgs)
            statusMessageFlow.value = "Added all non-game user apps to Blocklist."
        }
    }

    fun setExitDebounceSeconds(seconds: Int) {
        viewModelScope.launch { repo.setExitDebounceSeconds(seconds) }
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
        val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                ctx.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                ctx.packageName
            )
        }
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
        val logs: List<SessionLogEntity>,
        val installed: List<InstalledAppInfo>,
        val loading: Boolean,
        val usageOk: Boolean,
        val pending: Boolean
    )

    class Factory(private val app: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(app) as T
        }
    }
}

package dev.shizugameguard.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.shizugameguard.app.ui.MainViewModel
import dev.shizugameguard.app.ui.screens.BlockedAppsScreen
import dev.shizugameguard.app.ui.screens.DashboardScreen
import dev.shizugameguard.app.ui.screens.GamesScreen
import dev.shizugameguard.app.ui.screens.LogsScreen
import dev.shizugameguard.app.ui.theme.ShizuGameGuardTheme

private enum class NavTab(val label: String, val icon: ImageVector) {
    Dashboard("Guard", Icons.Rounded.Shield),
    Games("Games", Icons.Rounded.SportsEsports),
    Blocklist("Blocklist", Icons.Rounded.Block),
    Logs("Logs", Icons.Rounded.History)
}

class MainActivity : ComponentActivity() {

    private var viewModelRef: MainViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShizuGameGuardTheme {
                val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(application))
                viewModelRef = vm
                ShizuGameGuardRoot(vm = vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModelRef?.refreshPermissionsAndSnapshots()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShizuGameGuardRoot(vm: MainViewModel) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(NavTab.Dashboard) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                vm.getApplication(),
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearStatusMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ShizuGameGuard") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = currentTab,
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
            },
            modifier = Modifier.padding(innerPadding),
            label = "tabTransition"
        ) { tab ->
            when (tab) {
                NavTab.Dashboard -> DashboardScreen(
                    state = state,
                    onRequestShizuku = vm::requestShizukuPermission,
                    onOpenShizuku = vm::openShizukuApp,
                    onGrantUsageStats = vm::grantUsageStatsViaShizuku,
                    onToggleAutoGuard = vm::toggleAutoGuard,
                    onForceRestoreAll = vm::forceRestoreAll,
                    onNavigateToGames = { currentTab = NavTab.Games },
                    onNavigateToBlocklist = { currentTab = NavTab.Blocklist }
                )

                NavTab.Games -> GamesScreen(
                    state = state,
                    onToggleGame = vm::toggleGame
                )

                NavTab.Blocklist -> BlockedAppsScreen(
                    state = state,
                    onToggleApp = vm::toggleRestrictedApp,
                    onUpdateConfig = vm::updateRestrictedAppConfig,
                    onToggleShowSystem = vm::setShowSystemApps,
                    onAddAllUserApps = vm::addAllUserAppsToBlocklist
                )

                NavTab.Logs -> LogsScreen(
                    state = state,
                    onDebounceChange = vm::setExitDebounceSeconds
                )
            }
        }
    }
}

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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.Alignment
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.shizugameguard.app.ui.components.PulseShieldIndicator
import dev.shizugameguard.app.ui.components.ShieldVisualMode
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.shizugameguard.app.ui.MainViewModel
import dev.shizugameguard.app.ui.screens.BlockedAppsScreen
import dev.shizugameguard.app.ui.screens.DashboardScreen
import dev.shizugameguard.app.ui.screens.GamesScreen
import dev.shizugameguard.app.ui.theme.NeonCyan
import dev.shizugameguard.app.ui.theme.NeonMagenta
import dev.shizugameguard.app.ui.theme.ShizuGameGuardTheme

private enum class NavTab(val label: String, val icon: ImageVector) {
    Guard("Guard", Icons.Rounded.Shield),
    Games("Games", Icons.Rounded.SportsEsports),
    Blocklist("Blocklist", Icons.Rounded.Block)
}

class MainActivity : ComponentActivity() {

    private var viewModelRef: MainViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShizuGameGuardTheme {
                val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(application))
                viewModelRef = vm
                var showIntroSplash by rememberSaveable { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    delay(850L)
                    showIntroSplash = false
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    ShizuGameGuardRoot(vm = vm)
                    AnimatedVisibility(
                        visible = showIntroSplash,
                        enter = fadeIn(),
                        exit = fadeOut(animationSpec = tween(350))
                    ) {
                        GamingSplashOverlay()
                    }
                }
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
    var currentTab by rememberSaveable { mutableStateOf(NavTab.Guard) }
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
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "SHIZU GAME GUARD",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = NeonCyan
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(NeonCyan.copy(alpha = 0.5f), NeonMagenta.copy(alpha = 0.5f))
                            )
                        )
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    NavTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1, softWrap = false) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = NeonCyan,
                                selectedTextColor = NeonCyan,
                                indicatorColor = NeonCyan.copy(alpha = 0.18f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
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
                NavTab.Guard -> DashboardScreen(
                    state = state,
                    onRequestShizuku = vm::requestShizukuPermission,
                    onReconnectShizuku = vm::reconnectShizuku,
                    onOpenShizuku = vm::openShizukuApp,
                    onGrantUsageStats = vm::grantUsageStatsViaShizuku,
                    onToggleAutoGuard = vm::toggleAutoGuard,
                    onBoostAndLaunch = vm::boostAndLaunchGame,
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
                    onToggleChip = vm::toggleAppChip,
                    onToggleShowSystem = vm::setShowSystemApps,
                    onAddAllUserApps = vm::addAllUserAppsToBlocklist
                )
            }
        }
    }
}

@Composable
private fun GamingSplashOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            PulseShieldIndicator(mode = ShieldVisualMode.WATCHING, size = 136.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "SHIZU GAME GUARD",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = NeonCyan
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "ROOTLESS SHIZUKU GAME BOOSTER",
                style = MaterialTheme.typography.labelMedium,
                color = NeonMagenta
            )
        }
    }
}

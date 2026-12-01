package dev.shizugameguard.app.ui.screens

import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.shizugameguard.app.data.local.SelectedGameEntity
import dev.shizugameguard.app.data.repository.GuardSessionState
import dev.shizugameguard.app.shizuku.ShizukuState
import dev.shizugameguard.app.ui.MainUiState
import dev.shizugameguard.app.ui.components.AppIconImage
import dev.shizugameguard.app.ui.components.PulseShieldIndicator
import dev.shizugameguard.app.ui.components.ShieldVisualMode
import dev.shizugameguard.app.ui.theme.NavyDeepBg
import dev.shizugameguard.app.ui.theme.NavySurface
import dev.shizugameguard.app.ui.theme.NeonCyan
import dev.shizugameguard.app.ui.theme.NeonGreen
import dev.shizugameguard.app.ui.theme.NeonMagenta
import dev.shizugameguard.app.ui.theme.NeonRed
import dev.shizugameguard.app.ui.theme.ShizuGameGuardTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(
    state: MainUiState,
    onRequestShizuku: () -> Unit,
    onReconnectShizuku: () -> Unit,
    onOpenShizuku: () -> Unit,
    onGrantUsageStats: () -> Unit,
    onToggleAutoGuard: (Boolean) -> Unit,
    onBoostAndLaunch: (SelectedGameEntity) -> Unit,
    onForceRestoreAll: () -> Unit,
    onNavigateToGames: () -> Unit,
    onNavigateToBlocklist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shizukuReady = state.shizukuState is ShizukuState.Ready
    val shieldMode = when {
        state.sessionState is GuardSessionState.Active -> ShieldVisualMode.GAME_ACTIVE
        state.settings.autoGuardEnabled -> ShieldVisualMode.WATCHING
        shizukuReady -> ShieldVisualMode.CONNECTED
        else -> ShieldVisualMode.IDLE
    }

    // Live ticking timer while a game session is active
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.sessionState) {
        if (state.sessionState is GuardSessionState.Active) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    val detectedGamesCount = remember(state.installedApps) {
        state.installedApps.count { it.isLikelyGame }
    }

    val sessionTimerText = when (val session = state.sessionState) {
        is GuardSessionState.Active -> {
            val elapsedSec = ((nowMs - session.startedAt).coerceAtLeast(0L)) / 1000L
            val mins = elapsedSec / 60L
            val secs = elapsedSec % 60L
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
        GuardSessionState.Idle -> "00:00"
    }

    val blockedCountText = when (val session = state.sessionState) {
        is GuardSessionState.Active -> session.restrictedCount.toString()
        GuardSessionState.Idle -> state.restrictedApps.size.toString()
    }

    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val lastRestoreTitle = when (state.settings.lastRestoreSuccess) {
        true -> "Success"
        false -> "Failed"
        null -> "None"
    }
    val lastRestoreSub = if (state.settings.lastRestoreTimeMs > 0L) {
        "Last Restore • ${timeFormatter.format(Date(state.settings.lastRestoreTimeMs))}"
    } else {
        "Last Restore"
    }

    val heroBorderBrush = Brush.linearGradient(
        colors = when (shieldMode) {
            ShieldVisualMode.GAME_ACTIVE -> listOf(NeonMagenta, NeonCyan)
            ShieldVisualMode.WATCHING -> listOf(NeonCyan, NeonMagenta.copy(alpha = 0.6f))
            ShieldVisualMode.CONNECTED -> listOf(NeonGreen.copy(alpha = 0.8f), NeonCyan.copy(alpha = 0.5f))
            ShieldVisualMode.IDLE -> listOf(
                MaterialTheme.colorScheme.outline,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            )
        }
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Shizuku Disconnect / Offline Warning Banner
        item {
            AnimatedVisibility(
                visible = !shizukuReady,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                ShizukuWarningBanner(
                    shizukuState = state.shizukuState,
                    onReconnect = onReconnectShizuku,
                    onRequestPermission = onRequestShizuku,
                    onOpenShizuku = onOpenShizuku
                )
            }
        }

        // Connected Status Pill when Shizuku is Ready
        item {
            AnimatedVisibility(
                visible = shizukuReady,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val ready = state.shizukuState as? ShizukuState.Ready
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = NeonGreen.copy(alpha = 0.10f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, NeonGreen.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = NeonGreen
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Shizuku Connected",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(NeonGreen.copy(alpha = 0.18f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "UID ${ready?.uid ?: 2000}",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonGreen,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Hero Pulse Shield & Auto-Guard Toggle Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.2.dp, heroBorderBrush, RoundedCornerShape(24.dp))
                    .animateContentSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PulseShieldIndicator(mode = shieldMode)
                    Spacer(modifier = Modifier.height(10.dp))

                    AnimatedContent(targetState = state.sessionState, label = "sessionTitle") { session ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            when (session) {
                                is GuardSessionState.Active -> {
                                    Text(
                                        text = "GAME MODE ACTIVE",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = NeonMagenta,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${session.gameLabel} • ${session.restrictedCount} apps restricted",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                GuardSessionState.Idle -> {
                                    Text(
                                        text = if (state.settings.autoGuardEnabled) {
                                            "AUTO-GUARD WATCHING"
                                        } else {
                                            "AUTO-GUARD PAUSED"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (state.settings.autoGuardEnabled) NeonCyan else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (state.settings.autoGuardEnabled) {
                                            "Selected apps will lock automatically on game launch"
                                        } else {
                                            "Enable Auto-Guard to block background lag while gaming"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Fixed layout: weight(1f) prevents subtitle from ever overlapping Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = "Auto-Guard",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Restrict on game launch & restore on exit",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = state.settings.autoGuardEnabled,
                            onCheckedChange = onToggleAutoGuard,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = NeonCyan
                            )
                        )
                    }

                    AnimatedVisibility(
                        visible = state.hasPendingSnapshots || state.sessionState is GuardSessionState.Active,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        OutlinedButton(
                            onClick = onForceRestoreAll,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonGreen)
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Restore All Apps Now", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Usage Access Banner
        item {
            AnimatedVisibility(
                visible = !state.hasUsageStatsPermission,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = NeonMagenta.copy(alpha = 0.12f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, NeonMagenta.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = "Usage Access Needed",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Needed as fallback for game launch/exit detection.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = onGrantUsageStats) {
                            Text("Grant", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Live RAM & Thermal Telemetry Strip
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.45f), NeonMagenta.copy(alpha = 0.45f))),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryPill(
                        icon = Icons.Rounded.Memory,
                        label = "Free RAM",
                        value = "${state.telemetry.freeRamMb} MB",
                        accent = NeonCyan
                    )
                    TelemetryPill(
                        icon = Icons.Rounded.Thermostat,
                        label = "Temp",
                        value = String.format(Locale.US, "%.1f°C", state.telemetry.batteryTempC),
                        accent = if (state.telemetry.batteryTempC >= 42f) NeonRed else NeonGreen
                    )
                    TelemetryPill(
                        icon = Icons.Rounded.BatteryChargingFull,
                        label = "Battery",
                        value = "${state.telemetry.batteryPercent}%",
                        accent = NeonMagenta
                    )
                }
            }
        }

        // Boost & Launch Game Deck
        item {
            val iconMap = remember(state.installedApps) {
                state.installedApps.associate { it.packageName to it.icon }
            }
            GameLauncherBoosterCard(
                games = state.selectedGames,
                restrictedAppsCount = state.restrictedApps.size,
                isBoosting = state.isBoosting,
                iconLookup = { pkg -> iconMap[pkg] },
                onBoostAndLaunch = onBoostAndLaunch,
                onAddGameClick = onNavigateToGames
            )
        }

        // Exactly 4 Stats Cards in a 2x2 Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GamingStatCard(
                        title = "Games",
                        value = detectedGamesCount.toString(),
                        subtitle = "${state.selectedGames.size} selected",
                        icon = Icons.Rounded.SportsEsports,
                        accent = NeonCyan,
                        onClick = onNavigateToGames,
                        modifier = Modifier.weight(1f)
                    )
                    GamingStatCard(
                        title = "Blocked Apps",
                        value = blockedCountText,
                        subtitle = if (state.sessionState is GuardSessionState.Active) "Active now" else "In blocklist",
                        icon = Icons.Rounded.Block,
                        accent = NeonMagenta,
                        onClick = onNavigateToBlocklist,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GamingStatCard(
                        title = "Session Timer",
                        value = sessionTimerText,
                        subtitle = if (state.sessionState is GuardSessionState.Active) "Running" else "Idle",
                        icon = Icons.Rounded.Timer,
                        accent = NeonCyan,
                        onClick = {},
                        modifier = Modifier.weight(1f)
                    )
                    GamingStatCard(
                        title = lastRestoreSub,
                        value = lastRestoreTitle,
                        subtitle = if (state.settings.lastRestoreTimeMs > 0L) {
                            "${state.settings.lastRestoreCount} apps"
                        } else {
                            "No restores yet"
                        },
                        icon = Icons.Rounded.Restore,
                        accent = if (state.settings.lastRestoreSuccess == false) NeonRed else NeonGreen,
                        onClick = {},
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ShizukuWarningBanner(
    shizukuState: ShizukuState,
    onReconnect: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenShizuku: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = NeonRed.copy(alpha = 0.14f)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, NeonRed.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = NeonRed
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            ) {
                Text(
                    text = when (shizukuState) {
                        ShizukuState.NotInstalled -> "Shizuku Not Installed"
                        ShizukuState.Disconnected -> "Shizuku Disconnected"
                        ShizukuState.NotRunning -> "Shizuku Not Running"
                        ShizukuState.PermissionRequired -> "Permission Required"
                        ShizukuState.BindingService -> "Connecting to Shizuku..."
                        is ShizukuState.Error -> "Shizuku Connection Error"
                        is ShizukuState.Ready -> "Connected"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = NeonRed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when (shizukuState) {
                        ShizukuState.NotInstalled -> "Install Shizuku to enable background app control."
                        ShizukuState.Disconnected -> "Shizuku service disconnected. Tap Reconnect."
                        ShizukuState.NotRunning -> "Start Shizuku via Wireless Debugging, then Reconnect."
                        ShizukuState.PermissionRequired -> "Grant ShizuGameGuard access in Shizuku."
                        ShizukuState.BindingService -> "Binding privileged UserService..."
                        is ShizukuState.Error -> shizukuState.message
                        is ShizukuState.Ready -> ""
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            when (shizukuState) {
                ShizukuState.PermissionRequired -> {
                    Button(onClick = onRequestPermission) {
                        Text("Allow", maxLines = 1, softWrap = false)
                    }
                }
                ShizukuState.NotRunning -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(onClick = onReconnect) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reconnect", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(onClick = onOpenShizuku) {
                            Text("Open", maxLines = 1, softWrap = false)
                        }
                    }
                }
                else -> {
                    FilledTonalButton(onClick = onReconnect) {
                        Text("Reconnect", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun GamingStatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.border(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(accent.copy(alpha = 0.55f), MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            ),
            shape = RoundedCornerShape(18.dp)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TelemetryPill(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = icon, contentDescription = null, tint = accent)
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun GameLauncherBoosterCard(
    games: List<SelectedGameEntity>,
    restrictedAppsCount: Int,
    isBoosting: Boolean,
    iconLookup: (String) -> Drawable?,
    onBoostAndLaunch: (SelectedGameEntity) -> Unit,
    onAddGameClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderBrush = Brush.linearGradient(
        colors = listOf(NeonMagenta.copy(alpha = 0.72f), NeonCyan.copy(alpha = 0.72f))
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        modifier = modifier
            .fillMaxWidth()
            .border(1.2.dp, borderBrush, RoundedCornerShape(22.dp))
            .animateContentSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header row: magenta rocket + title (weight 1f) + non-wrapping cyan pill badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.RocketLaunch,
                    contentDescription = null,
                    tint = NeonMagenta,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Game Booster",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                )
                if (games.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(NeonCyan.copy(alpha = 0.16f))
                            .border(1.dp, NeonCyan.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${games.size} ready",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NeonCyan,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (games.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(NavyDeepBg.copy(alpha = 0.85f))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Add Free Fire or any game to boost & launch directly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    )
                    FilledTonalButton(onClick = onAddGameClick) {
                        Text("Add Game", maxLines = 1, softWrap = false)
                    }
                }
            } else {
                games.forEach { game ->
                    val subtitleText = if (restrictedAppsCount == 0) {
                        "No apps in blocklist"
                    } else {
                        "Restricts $restrictedAppsCount apps"
                    }

                    // 2. Game row inside slightly darker inner surface
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(NavyDeepBg.copy(alpha = 0.9f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIconImage(
                            drawable = iconLookup(game.packageName),
                            contentDescription = game.appLabel,
                            size = 52.dp
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = game.appLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // 3. Pill-shaped cyan Play button with minWidth 104dp
                        Button(
                            onClick = { onBoostAndLaunch(game) },
                            enabled = !isBoosting,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier.defaultMinSize(minWidth = 104.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Play",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Game Booster - 360dp", widthDp = 360, showBackground = true, backgroundColor = 0xFF070B14)
@Composable
private fun GameLauncherBoosterCardPreview360() {
    ShizuGameGuardTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            GameLauncherBoosterCard(
                games = listOf(
                    SelectedGameEntity("com.dts.freefireth", "Free Fire MAX Battlegrounds")
                ),
                restrictedAppsCount = 0,
                isBoosting = false,
                iconLookup = { null },
                onBoostAndLaunch = {},
                onAddGameClick = {}
            )
        }
    }
}

@Preview(name = "Game Booster - 412dp", widthDp = 412, showBackground = true, backgroundColor = 0xFF070B14)
@Composable
private fun GameLauncherBoosterCardPreview412() {
    ShizuGameGuardTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            GameLauncherBoosterCard(
                games = listOf(
                    SelectedGameEntity("com.dts.freefireth", "Free Fire"),
                    SelectedGameEntity("com.pubg.imobile", "Battlegrounds Mobile India")
                ),
                restrictedAppsCount = 12,
                isBoosting = false,
                iconLookup = { null },
                onBoostAndLaunch = {},
                onAddGameClick = {}
            )
        }
    }
}

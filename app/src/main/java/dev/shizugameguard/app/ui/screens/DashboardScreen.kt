package dev.shizugameguard.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.shizugameguard.app.data.repository.GuardSessionState
import dev.shizugameguard.app.shizuku.ShizukuState
import dev.shizugameguard.app.ui.MainUiState
import dev.shizugameguard.app.ui.components.PulseShieldIndicator
import dev.shizugameguard.app.ui.components.ShieldVisualMode

@Composable
fun DashboardScreen(
    state: MainUiState,
    onRequestShizuku: () -> Unit,
    onOpenShizuku: () -> Unit,
    onGrantUsageStats: () -> Unit,
    onToggleAutoGuard: (Boolean) -> Unit,
    onForceRestoreAll: () -> Unit,
    onNavigateToGames: () -> Unit,
    onNavigateToBlocklist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shieldMode = when {
        state.sessionState is GuardSessionState.Active -> ShieldVisualMode.GAME_ACTIVE
        state.settings.autoGuardEnabled -> ShieldVisualMode.WATCHING
        else -> ShieldVisualMode.IDLE
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PulseShieldIndicator(mode = shieldMode)
                    Spacer(modifier = Modifier.height(12.dp))

                    AnimatedContent(targetState = state.sessionState, label = "sessionTitle") { session ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            when (session) {
                                is GuardSessionState.Active -> {
                                    Text(
                                        text = "Game Mode Active",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                    Text(
                                        text = "${session.gameLabel} • ${session.restrictedCount} apps restricted",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                GuardSessionState.Idle -> {
                                    Text(
                                        text = if (state.settings.autoGuardEnabled) {
                                            "Auto-Guard Watching"
                                        } else {
                                            "Auto-Guard Paused"
                                        },
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Text(
                                        text = if (state.settings.autoGuardEnabled) {
                                            "Background apps will be blocked when you launch a game"
                                        } else {
                                            "Turn on Auto-Guard to protect your ping & RAM while gaming"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Enable Auto-Guard",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Auto-restrict on launch • Auto-restore on exit",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.settings.autoGuardEnabled,
                            onCheckedChange = onToggleAutoGuard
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
                                .padding(top = 12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Restore All Apps to Normal Now")
                        }
                    }
                }
            }
        }

        item {
            ShizukuStatusCard(
                shizukuState = state.shizukuState,
                onRequestPermission = onRequestShizuku,
                onOpenShizuku = onOpenShizuku
            )
        }

        item {
            AnimatedVisibility(
                visible = !state.hasUsageStatsPermission,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Usage Access Needed",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Required to detect when your game opens & closes.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(onClick = onGrantUsageStats) {
                            Text("Grant")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTile(
                    title = "Games",
                    value = state.selectedGames.size.toString(),
                    icon = Icons.Rounded.SportsEsports,
                    onClick = onNavigateToGames,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    title = "Blocklist",
                    value = state.restrictedApps.size.toString(),
                    icon = Icons.Rounded.Block,
                    onClick = onNavigateToBlocklist,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    title = "Debounce",
                    value = "${state.settings.exitDebounceSeconds}s",
                    icon = Icons.Rounded.Timer,
                    onClick = {},
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ShizukuStatusCard(
    shizukuState: ShizukuState,
    onRequestPermission: () -> Unit,
    onOpenShizuku: () -> Unit
) {
    val isReady = shizukuState is ShizukuState.Ready
    val containerColor = if (isReady) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
    } else {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = if (isReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = when (shizukuState) {
                            is ShizukuState.Ready -> "Shizuku Connected (UID ${shizukuState.uid})"
                            ShizukuState.NotInstalled -> "Shizuku Not Installed"
                            ShizukuState.NotRunning -> "Shizuku Not Running"
                            ShizukuState.PermissionRequired -> "Shizuku Permission Needed"
                            ShizukuState.BindingService -> "Connecting to Shizuku..."
                            is ShizukuState.Error -> "Shizuku Error"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = when (shizukuState) {
                            is ShizukuState.Ready -> "Privileged AppOps & NetPolicy ready"
                            ShizukuState.NotInstalled -> "Install Shizuku app to enable rootless control"
                            ShizukuState.NotRunning -> "Open Shizuku & start via Wireless Debugging"
                            ShizukuState.PermissionRequired -> "Allow ShizuGameGuard to use Shizuku"
                            ShizukuState.BindingService -> "Binding UserService..."
                            is ShizukuState.Error -> shizukuState.message
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isReady) {
                Spacer(modifier = Modifier.width(10.dp))
                when (shizukuState) {
                    ShizukuState.PermissionRequired -> {
                        Button(onClick = onRequestPermission) { Text("Allow") }
                    }
                    ShizukuState.NotRunning -> {
                        FilledTonalButton(onClick = onOpenShizuku) { Text("Open") }
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

package dev.shizugameguard.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.shizugameguard.app.data.local.RestrictedAppEntity
import dev.shizugameguard.app.data.repository.InstalledAppInfo
import dev.shizugameguard.app.ui.MainUiState
import dev.shizugameguard.app.ui.components.AppIconImage
import dev.shizugameguard.app.ui.theme.NeonCyan
import dev.shizugameguard.app.ui.theme.NeonMagenta

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlockedAppsScreen(
    state: MainUiState,
    onToggleApp: (InstalledAppInfo, Boolean) -> Unit,
    onToggleChip: (RestrictedAppEntity, String) -> Unit,
    onToggleShowSystem: (Boolean) -> Unit,
    onAddAllUserApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    val selectedGames = remember(state.selectedGames) {
        state.selectedGames.map { it.packageName }.toSet()
    }
    val restrictedMap = remember(state.restrictedApps) {
        state.restrictedApps.associateBy { it.packageName }
    }

    val filtered = remember(state.installedApps, query, selectedGames, restrictedMap) {
        state.installedApps
            .filter { it.packageName !in selectedGames }
            .filter {
                query.isBlank() ||
                    it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.packageName in restrictedMap }
                    .thenBy { it.label.lowercase() }
            )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Blocklist (${state.restrictedApps.size} selected)",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "Only selected apps are restricted while gaming and restored on exit.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps (Instagram, YouTube...)") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        // FlowRow prevents "Add All User Apps" from cramping into 3 lines on 360dp-412dp phones
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = state.settings.showSystemApps,
                onClick = { onToggleShowSystem(!state.settings.showSystemApps) },
                label = { Text("Show System Apps", maxLines = 1, softWrap = false) }
            )
            FilledTonalButton(onClick = onAddAllUserApps) {
                Icon(Icons.Rounded.SelectAll, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add All User Apps", maxLines = 1, softWrap = false)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (state.isLoadingApps) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NeonCyan)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val config = restrictedMap[app.packageName]
                    val isBlocked = config != null
                    val cardColor by animateColorAsState(
                        targetValue = if (isBlocked) {
                            NeonMagenta.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                        },
                        label = "blockCardColor"
                    )

                    val cardModifier = if (isBlocked) {
                        Modifier
                            .fillMaxWidth()
                            .border(
                                1.2.dp,
                                Brush.linearGradient(listOf(NeonMagenta, NeonCyan)),
                                RoundedCornerShape(18.dp)
                            )
                            .animateContentSize()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                    }

                    Card(
                        onClick = { onToggleApp(app, !isBlocked) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = cardColor),
                        modifier = cardModifier
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIconImage(drawable = app.icon, contentDescription = app.label)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = if (isBlocked) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = null,
                                    tint = if (isBlocked) NeonMagenta else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AnimatedVisibility(
                                visible = config != null,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                if (config != null) {
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = config.blockBackgroundExec,
                                            onClick = { onToggleChip(config, "BG_EXEC") },
                                            label = { Text("Bg Exec", maxLines = 1, softWrap = false) },
                                            leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                                selectedLabelColor = NeonCyan,
                                                selectedLeadingIconColor = NeonCyan
                                            )
                                        )
                                        FilterChip(
                                            selected = config.blockBackgroundNet,
                                            onClick = { onToggleChip(config, "BG_NET") },
                                            label = { Text("Bg Net", maxLines = 1, softWrap = false) },
                                            leadingIcon = { Icon(Icons.Rounded.WifiOff, contentDescription = null) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                                selectedLabelColor = NeonCyan,
                                                selectedLeadingIconColor = NeonCyan
                                            )
                                        )
                                        FilterChip(
                                            selected = config.forceStopOnLaunch,
                                            onClick = { onToggleChip(config, "FORCE_STOP") },
                                            label = { Text("Force Stop", maxLines = 1, softWrap = false) },
                                            leadingIcon = { Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = NeonMagenta.copy(alpha = 0.24f),
                                                selectedLabelColor = NeonMagenta,
                                                selectedLeadingIconColor = NeonMagenta
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.notiglass.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notiglass.app.R
import com.notiglass.app.data.AppFilterMode
import com.notiglass.app.data.AppPolicy
import com.notiglass.app.data.DailySummaryStats
import com.notiglass.app.data.ListenerHealthState
import com.notiglass.app.data.SystemHealthSnapshot
import com.notiglass.app.service.SummaryNotificationManager.formatDigits
import com.notiglass.app.ui.components.AppIconBadge
import com.notiglass.app.ui.components.FrostedCard
import com.notiglass.app.ui.components.StatusPillBadge
import com.notiglass.app.ui.theme.LocalSemanticColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DASHBOARD_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun DashboardScreen(
    stats: DailySummaryStats,
    health: SystemHealthSnapshot,
    isFilterEnabled: Boolean,
    appPolicies: Map<String, AppPolicy>,
    isPersianUi: Boolean,
    onToggleFilter: (Boolean) -> Unit,
    onEnableAccessClick: () -> Unit,
    onReconnectService: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onJumpToFeed: (showCleaned: Boolean) -> Unit,
    onJumpToRules: () -> Unit,
    onJumpToDiagnostics: () -> Unit,
    onSetAppPolicy: (packageName: String, appName: String, mode: AppFilterMode) -> Unit
) {
    val semantic = LocalSemanticColors.current
    var showRestrictedTip by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Truthful 5-State System Health Card
        item {
            val (accentColor, icon, titleText, subtitleText) = when (health.state) {
                ListenerHealthState.ACTIVE -> HealthCardContent(
                    accent = semantic.active,
                    icon = Icons.Rounded.VerifiedUser,
                    title = stringResource(R.string.health_active_title),
                    subtitle = if (stats.cleanedTodayCount > 0 || stats.keptTodayCount > 0) {
                        stringResource(
                            R.string.health_active_subtitle,
                            formatDigits(stats.cleanedTodayCount, isPersianUi),
                            formatDigits(stats.keptTodayCount, isPersianUi)
                        )
                    } else {
                        stringResource(R.string.health_active_idle_subtitle)
                    }
                )
                ListenerHealthState.PAUSED_BY_USER -> HealthCardContent(
                    accent = semantic.warning,
                    icon = Icons.Rounded.PauseCircle,
                    title = stringResource(R.string.health_paused_title),
                    subtitle = stringResource(R.string.health_paused_subtitle)
                )
                ListenerHealthState.PERMISSION_MISSING -> HealthCardContent(
                    accent = semantic.critical,
                    icon = Icons.Rounded.NotificationsOff,
                    title = stringResource(R.string.health_perm_missing_title),
                    subtitle = if (!health.hasConsent) {
                        stringResource(R.string.health_perm_consent_subtitle)
                    } else {
                        stringResource(R.string.health_perm_missing_subtitle)
                    }
                )
                ListenerHealthState.DISCONNECTED -> HealthCardContent(
                    accent = semantic.warning,
                    icon = Icons.Rounded.SyncProblem,
                    title = stringResource(R.string.health_disconnected_title),
                    subtitle = stringResource(R.string.health_disconnected_subtitle)
                )
                ListenerHealthState.BATTERY_RESTRICTED -> HealthCardContent(
                    accent = semantic.warning,
                    icon = Icons.Rounded.BatteryAlert,
                    title = stringResource(R.string.health_battery_title),
                    subtitle = stringResource(R.string.health_battery_subtitle)
                )
            }

            FrostedCard(
                accentColor = accentColor,
                cornerRadius = 22.dp,
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = stringResource(R.string.cd_health_icon),
                            tint = accentColor,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }

                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    when (health.state) {
                        ListenerHealthState.PERMISSION_MISSING -> {
                            Button(
                                onClick = onEnableAccessClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(text = stringResource(R.string.action_enable_access))
                            }
                            TextButton(
                                onClick = { showRestrictedTip = !showRestrictedTip },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(text = stringResource(R.string.action_restricted_settings_help))
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = if (showRestrictedTip) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(visible = showRestrictedTip) {
                                Text(
                                    text = stringResource(R.string.restricted_settings_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ListenerHealthState.DISCONNECTED -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onReconnectService,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = stringResource(R.string.action_reconnect_now))
                                }
                                OutlinedButton(
                                    onClick = onEnableAccessClick,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(text = stringResource(R.string.action_enable_access))
                                }
                            }
                        }

                        ListenerHealthState.PAUSED_BY_USER -> {
                            FilledTonalButton(
                                onClick = { onToggleFilter(true) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(text = stringResource(R.string.action_resume_filter))
                            }
                        }

                        ListenerHealthState.BATTERY_RESTRICTED -> {
                            Button(
                                onClick = onOpenBatterySettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(text = stringResource(R.string.action_open_battery_settings))
                            }
                        }

                        ListenerHealthState.ACTIVE -> {
                            FilledTonalButton(
                                onClick = { onJumpToFeed(true) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(text = stringResource(R.string.action_view_activity))
                            }
                        }
                    }
                }
            }
        }

        // Master Shield Toggle Card
        item {
            FrostedCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.master_filter_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (isFilterEnabled) {
                                stringResource(R.string.master_filter_on)
                            } else {
                                stringResource(R.string.master_filter_off)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isFilterEnabled,
                        onCheckedChange = onToggleFilter
                    )
                }
            }
        }

        // Today's 2x2 Metrics Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = stringResource(R.string.metric_cleaned_today),
                        value = formatDigits(stats.cleanedTodayCount, isPersianUi),
                        accent = semantic.critical,
                        onClick = { onJumpToFeed(true) },
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = stringResource(R.string.metric_kept_today),
                        value = formatDigits(stats.keptTodayCount, isPersianUi),
                        accent = semantic.active,
                        onClick = { onJumpToFeed(false) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = stringResource(R.string.metric_apps_filtered),
                        value = formatDigits(stats.cleanedTodayAppCount, isPersianUi),
                        accent = semantic.warning,
                        onClick = onJumpToRules,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = stringResource(R.string.metric_learned_patterns),
                        value = formatDigits(stats.learnedFeatureCount, isPersianUi),
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = onJumpToDiagnostics,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Top Apps Breakdown with 1-tap policy menu
        item {
            FrostedCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.top_apps_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPillBadge(
                            text = stringResource(R.string.top_apps_badge),
                            color = MaterialTheme.colorScheme.secondary,
                            showDot = false
                        )
                    }

                    if (stats.topCleanedApps.isEmpty()) {
                        Text(
                            text = stringResource(R.string.top_apps_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        stats.topCleanedApps.forEach { appStat ->
                            val currentPolicy = appPolicies[appStat.packageName]?.mode ?: AppFilterMode.SMART_AI
                            var menuExpanded by remember(appStat.packageName) { mutableStateOf(false) }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    AppIconBadge(
                                        packageName = appStat.packageName,
                                        appName = appStat.appName,
                                        size = 38.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = appStat.appName,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.app_counts_summary,
                                                formatDigits(appStat.cleanedCount, isPersianUi),
                                                formatDigits(appStat.keptCount, isPersianUi)
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Box {
                                    val policyLabel = when (currentPolicy) {
                                        AppFilterMode.SMART_AI -> stringResource(R.string.policy_smart_ai)
                                        AppFilterMode.ALWAYS_KEEP -> stringResource(R.string.policy_always_keep)
                                        AppFilterMode.ALWAYS_CLEAN -> stringResource(R.string.policy_always_clean)
                                    }
                                    OutlinedButton(
                                        onClick = { menuExpanded = true },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = policyLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false }
                                    ) {
                                        AppFilterMode.entries.forEach { mode ->
                                            val label = when (mode) {
                                                AppFilterMode.SMART_AI -> stringResource(R.string.policy_smart_ai)
                                                AppFilterMode.ALWAYS_KEEP -> stringResource(R.string.policy_always_keep)
                                                AppFilterMode.ALWAYS_CLEAN -> stringResource(R.string.policy_always_clean)
                                            }
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onSetAppPolicy(appStat.packageName, appStat.appName, mode)
                                                }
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

        // Quick Health & Privacy Telemetry Card
        item {
            val connStr = if (health.lastConnectedAt > 0L) {
                try {
                    Instant.ofEpochMilli(health.lastConnectedAt)
                        .atZone(ZoneId.systemDefault())
                        .format(DASHBOARD_TIME_FORMATTER)
                } catch (_: Exception) {
                    stringResource(R.string.time_never)
                }
            } else {
                stringResource(R.string.time_never)
            }

            FrostedCard(
                cornerRadius = 20.dp,
                contentPadding = 16.dp,
                onClick = onJumpToDiagnostics
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.quick_diagnostics_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(
                                R.string.quick_diagnostics_body,
                                connStr,
                                formatDigits(health.consecutiveFailedRebinds, isPersianUi),
                                health.lastExitReasonSummary
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_open_diagnostics),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private data class HealthCardContent(
    val accent: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String
)

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FrostedCard(
        modifier = modifier,
        accentColor = accent,
        cornerRadius = 18.dp,
        contentPadding = 14.dp,
        onClick = onClick
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

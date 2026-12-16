package com.notiglass.app.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notiglass.app.R
import com.notiglass.app.data.AiClassificationResult
import com.notiglass.app.data.AppLanguage
import com.notiglass.app.data.DailySummaryStats
import com.notiglass.app.data.DiagnosticEvent
import com.notiglass.app.data.SystemHealthSnapshot
import com.notiglass.app.data.ThemeMode
import com.notiglass.app.service.SummaryNotificationManager.formatDigits
import com.notiglass.app.ui.components.AccessibleOptionChip
import com.notiglass.app.ui.components.FrostedCard
import com.notiglass.app.ui.components.StatusPillBadge
import com.notiglass.app.ui.theme.LocalSemanticColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DIAG_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiBrainScreen(
    stats: DailySummaryStats,
    health: SystemHealthSnapshot,
    diagnostics: List<DiagnosticEvent>,
    sensitivity: Float,
    showCompactLog: Boolean,
    themeMode: ThemeMode,
    useDynamicColor: Boolean,
    appLanguage: AppLanguage,
    isPersianUi: Boolean,
    onSensitivityChange: (Float) -> Unit,
    onToggleCompactLog: (Boolean) -> Unit,
    onRequestPostNotifications: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onTestSample: (packageName: String, title: String, text: String, onResult: (AiClassificationResult) -> Unit) -> Unit,
    onReconnectService: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onClearHistory: () -> Unit,
    onResetAiMemory: () -> Unit
) {
    val semantic = LocalSemanticColors.current

    val defaultApp = stringResource(R.string.ai_lab_default_app)
    val defaultTitle = stringResource(R.string.ai_lab_default_title)
    val defaultText = stringResource(R.string.ai_lab_default_text)
    val importantTitle = stringResource(R.string.ai_lab_important_title)
    val importantText = stringResource(R.string.ai_lab_important_text)

    var sampleApp by rememberSaveable { mutableStateOf(defaultApp) }
    var sampleTitle by rememberSaveable { mutableStateOf(defaultTitle) }
    var sampleText by rememberSaveable { mutableStateOf(defaultText) }
    var testResult by remember { mutableStateOf<AiClassificationResult?>(null) }

    var showDiagnosticsLog by rememberSaveable { mutableStateOf(false) }
    var showConfirmClear by remember { mutableStateOf(false) }
    var showConfirmResetAi by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }

    val thresholdPct = formatDigits((sensitivity * 100).toInt(), isPersianUi)
    val thresholdDisplay = if (isPersianUi) "$thresholdPct٪" else "$thresholdPct%"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.ai_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.ai_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Sensitivity Card
        item {
            FrostedCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.ai_sensitivity_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        StatusPillBadge(
                            text = stringResource(R.string.ai_threshold_badge, thresholdDisplay),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = sensitivity <= 0.48f,
                            onClick = { onSensitivityChange(0.45f) },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(stringResource(R.string.ai_preset_strict), maxLines = 1)
                        }
                        SegmentedButton(
                            selected = sensitivity > 0.48f && sensitivity < 0.68f,
                            onClick = { onSensitivityChange(0.58f) },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(stringResource(R.string.ai_preset_balanced), maxLines = 1)
                        }
                        SegmentedButton(
                            selected = sensitivity >= 0.68f,
                            onClick = { onSensitivityChange(0.72f) },
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(stringResource(R.string.ai_preset_cautious), maxLines = 1)
                        }
                    }

                    Slider(
                        value = sensitivity,
                        onValueChange = onSensitivityChange,
                        valueRange = 0.35f..0.80f,
                        modifier = Modifier.semantics {
                            stateDescription = thresholdDisplay
                        }
                    )
                }
            }
        }

        // Live Test Lab Card
        item {
            FrostedCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.ai_lab_title),
                        style = MaterialTheme.typography.titleMedium
                    )

                    OutlinedTextField(
                        value = sampleApp,
                        onValueChange = { sampleApp = it },
                        label = { Text(stringResource(R.string.ai_lab_app_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = sampleTitle,
                        onValueChange = { sampleTitle = it },
                        label = { Text(stringResource(R.string.ai_lab_title_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = sampleText,
                        onValueChange = { sampleText = it },
                        label = { Text(stringResource(R.string.ai_lab_text_label)) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccessibleOptionChip(
                            text = stringResource(R.string.ai_lab_sample_promo),
                            isSelected = false,
                            dotColor = semantic.critical,
                            onClick = {
                                sampleTitle = defaultTitle
                                sampleText = defaultText
                                onTestSample(sampleApp, sampleTitle, sampleText) { testResult = it }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        AccessibleOptionChip(
                            text = stringResource(R.string.ai_lab_sample_important),
                            isSelected = false,
                            dotColor = semantic.active,
                            onClick = {
                                sampleTitle = importantTitle
                                sampleText = importantText
                                onTestSample(sampleApp, sampleTitle, sampleText) { testResult = it }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Button(
                        onClick = {
                            onTestSample(sampleApp, sampleTitle, sampleText) { testResult = it }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.ai_lab_run_test))
                    }

                    testResult?.let { res ->
                        val badgeColor = if (res.isJunk) semantic.critical else semantic.active
                        val verdict = if (res.isJunk) {
                            stringResource(R.string.ai_lab_verdict_clean)
                        } else {
                            stringResource(R.string.ai_lab_verdict_keep)
                        }
                        val scorePct = formatDigits((res.junkProbability * 100).toInt(), isPersianUi)
                        val scoreStr = if (isPersianUi) "$scorePct٪" else "$scorePct%"
                        FrostedCard(
                            accentColor = badgeColor,
                            cornerRadius = 16.dp,
                            contentPadding = 12.dp
                        ) {
                            Text(
                                text = verdict,
                                style = MaterialTheme.typography.titleMedium,
                                color = badgeColor
                            )
                            Text(
                                text = stringResource(R.string.ai_lab_score_line, scoreStr, res.reason),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Appearance, Language & Compact Notification Preferences
        item {
            FrostedCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.settings_appearance_title),
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        text = stringResource(R.string.settings_theme_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val themes = listOf(
                            ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                            ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
                            ThemeMode.LIGHT to stringResource(R.string.settings_theme_light)
                        )
                        themes.forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = themes.size),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_dynamic_color),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = stringResource(R.string.settings_dynamic_color_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = useDynamicColor,
                                onCheckedChange = onDynamicColorChange
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.settings_language_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val langs = listOf(
                            AppLanguage.SYSTEM to stringResource(R.string.settings_lang_system),
                            AppLanguage.EN to stringResource(R.string.settings_lang_en),
                            AppLanguage.FA to stringResource(R.string.settings_lang_fa)
                        )
                        langs.forEachIndexed { idx, (lang, label) ->
                            SegmentedButton(
                                selected = appLanguage == lang,
                                onClick = { onLanguageChange(lang) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = langs.size),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_compact_summary),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = stringResource(R.string.settings_compact_summary_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = showCompactLog,
                            onCheckedChange = { enabled ->
                                if (enabled && !health.isPostNotificationsGranted) {
                                    onRequestPostNotifications()
                                }
                                onToggleCompactLog(enabled)
                            }
                        )
                    }

                    if (showCompactLog && !health.isPostNotificationsGranted) {
                        OutlinedButton(
                            onClick = onRequestPostNotifications,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(R.string.settings_grant_post_notif))
                        }
                    }
                }
            }
        }

        // Service Health & Privacy-Safe Diagnostics Card
        item {
            FrostedCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.diagnostics_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.diagnostics_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_perm_row),
                        value = if (health.hasNotificationAccess) {
                            stringResource(R.string.status_granted)
                        } else {
                            stringResource(R.string.status_missing)
                        }
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_binding_row),
                        value = if (health.isServiceConnected) {
                            stringResource(R.string.status_connected)
                        } else {
                            stringResource(R.string.status_disconnected)
                        }
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_battery_row),
                        value = when {
                            health.isBackgroundRestricted -> stringResource(R.string.status_restricted)
                            health.isIgnoringBatteryOptimizations -> stringResource(R.string.status_unrestricted)
                            else -> stringResource(R.string.status_optimized)
                        }
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_exit_row),
                        value = health.lastExitReasonSummary
                    )
                    DiagnosticRow(
                        label = stringResource(R.string.diagnostics_last_conn_row),
                        value = if (health.lastConnectedAt > 0L) {
                            formatDiagnosticTime(health.lastConnectedAt)
                        } else {
                            stringResource(R.string.time_never)
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onReconnectService,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.action_reconnect_now), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenBatterySettings,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_open_battery_settings),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    TextButton(
                        onClick = { showDiagnosticsLog = !showDiagnosticsLog },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.diagnostics_events_toggle,
                                formatDigits(diagnostics.size, isPersianUi)
                            )
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (showDiagnosticsLog) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(visible = showDiagnosticsLog) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (diagnostics.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.diagnostics_no_events),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                diagnostics.take(15).forEach { ev ->
                                    Text(
                                        text = "${formatDiagnosticTime(ev.timestamp)} • ${ev.eventType} (${ev.detailCode})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Data, Privacy & Reset Card
        item {
            FrostedCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.data_privacy_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(
                            R.string.data_learned_count,
                            formatDigits(stats.learnedFeatureCount, isPersianUi)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showConfirmClear = true },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.btn_clear_history),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { showConfirmResetAi = true },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.btn_reset_ai),
                                color = semantic.critical,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { showPrivacyDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(stringResource(R.string.btn_privacy_policy))
                        }
                        TextButton(
                            onClick = { showLicenseDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(stringResource(R.string.btn_open_source_license))
                        }
                    }
                }
            }
        }
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            title = { Text(stringResource(R.string.confirm_clear_title)) },
            text = { Text(stringResource(R.string.confirm_clear_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmClear = false
                        onClearHistory()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.btn_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmClear = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.rules_cancel))
                }
            }
        )
    }

    if (showConfirmResetAi) {
        AlertDialog(
            onDismissRequest = { showConfirmResetAi = false },
            title = { Text(stringResource(R.string.confirm_reset_ai_title)) },
            text = { Text(stringResource(R.string.confirm_reset_ai_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmResetAi = false
                        onResetAiMemory()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.btn_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmResetAi = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.rules_cancel))
                }
            }
        )
    }

    if (showPrivacyDialog) {
        PrivacyPolicyModalDialog(onDismiss = { showPrivacyDialog = false })
    }

    if (showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            title = { Text(stringResource(R.string.btn_open_source_license)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.license_in_app_text),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLicenseDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.btn_close))
                }
            }
        )
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun formatDiagnosticTime(timestamp: Long): String {
    return try {
        Instant.ofEpochMilli(timestamp)
            .atZone(ZoneId.systemDefault())
            .format(DIAG_TIME_FORMATTER)
    } catch (_: Exception) {
        ""
    }
}

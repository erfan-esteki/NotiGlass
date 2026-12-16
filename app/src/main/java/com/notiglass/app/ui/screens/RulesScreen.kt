package com.notiglass.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notiglass.app.R
import com.notiglass.app.data.AppFilterMode
import com.notiglass.app.data.AppPolicy
import com.notiglass.app.data.FilterRule
import com.notiglass.app.data.InstalledAppInfo
import com.notiglass.app.data.RuleAction
import com.notiglass.app.service.SummaryNotificationManager.formatDigits
import com.notiglass.app.ui.components.AppIconBadge
import com.notiglass.app.ui.components.FrostedCard
import com.notiglass.app.ui.components.StatusPillBadge
import com.notiglass.app.ui.theme.LocalSemanticColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(
    rules: List<FilterRule>,
    appPolicies: Map<String, AppPolicy>,
    availableApps: List<InstalledAppInfo>,
    isPersianUi: Boolean,
    pendingRuleDraft: FilterRule?,
    onClearPendingRuleDraft: () -> Unit,
    onSaveRule: (FilterRule) -> Unit,
    onToggleRule: (ruleId: Long, enabled: Boolean) -> Unit,
    onDeleteRule: (ruleId: Long) -> Unit,
    onSetAppPolicy: (packageName: String, appName: String, mode: AppFilterMode) -> Unit
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var editingRule by remember { mutableStateOf<FilterRule?>(null) }
    var appSearchQuery by rememberSaveable { mutableStateOf("") }

    if (pendingRuleDraft != null && editingRule == null) {
        editingRule = pendingRuleDraft
        onClearPendingRuleDraft()
    }

    val filteredApps = remember(availableApps, appSearchQuery) {
        val q = appSearchQuery.trim().lowercase()
        if (q.isEmpty()) availableApps
        else availableApps.filter {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.rules_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(R.string.rules_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = {
                        editingRule = FilterRule(name = "", action = RuleAction.KEEP)
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.rules_add_fab))
                }
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedSubTab == 0,
                    onClick = { selectedSubTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.rules_tab_custom,
                            formatDigits(rules.size, isPersianUi)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SegmentedButton(
                    selected = selectedSubTab == 1,
                    onClick = { selectedSubTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.rules_tab_apps,
                            formatDigits(appPolicies.size, isPersianUi)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (selectedSubTab == 0) {
            if (rules.isEmpty()) {
                item {
                    FrostedCard(cornerRadius = 20.dp, contentPadding = 20.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.rules_empty_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.rules_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    editingRule = FilterRule(name = "", action = RuleAction.KEEP)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(text = stringResource(R.string.rules_add_fab))
                            }
                        }
                    }
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    RuleCard(
                        rule = rule,
                        onToggle = { enabled -> onToggleRule(rule.id, enabled) },
                        onEdit = { editingRule = rule },
                        onDelete = { onDeleteRule(rule.id) }
                    )
                }
            }
        } else {
            item {
                OutlinedTextField(
                    value = appSearchQuery,
                    onValueChange = { appSearchQuery = it },
                    placeholder = { Text(stringResource(R.string.app_policies_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (appSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { appSearchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = stringResource(R.string.cd_search_clear)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filteredApps.isEmpty()) {
                item {
                    FrostedCard(cornerRadius = 20.dp, contentPadding = 18.dp) {
                        Text(
                            text = stringResource(R.string.app_policies_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filteredApps, key = { it.packageName }) { app ->
                    val mode = appPolicies[app.packageName]?.mode ?: AppFilterMode.SMART_AI
                    AppPolicyRowCard(
                        app = app,
                        mode = mode,
                        onSelectMode = { newMode ->
                            onSetAppPolicy(app.packageName, app.appName, newMode)
                        }
                    )
                }
            }
        }
    }

    val draft = editingRule
    if (draft != null) {
        RuleEditorDialog(
            initialRule = draft,
            availableApps = availableApps,
            onDismiss = { editingRule = null },
            onSave = { saved ->
                onSaveRule(saved)
                editingRule = null
            }
        )
    }
}

@Composable
private fun RuleCard(
    rule: FilterRule,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = LocalSemanticColors.current
    val accent = if (rule.action == RuleAction.KEEP) semantic.active else semantic.critical
    val actionLabel = if (rule.action == RuleAction.KEEP) {
        stringResource(R.string.rules_action_keep)
    } else {
        stringResource(R.string.rules_action_clean)
    }
    val scopeLabel = if (rule.packageName.isBlank()) {
        stringResource(R.string.rules_scope_all_apps)
    } else {
        rule.appName.ifBlank { rule.packageName }
    }
    val keywordLabel = if (rule.keyword.isBlank()) {
        stringResource(R.string.rules_any_text)
    } else {
        stringResource(R.string.rules_keyword_label, rule.keyword)
    }
    val displayName = rule.name.ifBlank {
        if (rule.keyword.isNotBlank()) rule.keyword else scopeLabel
    }

    FrostedCard(
        accentColor = if (rule.enabled) accent else null,
        cornerRadius = 20.dp,
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusPillBadge(text = actionLabel, color = accent)
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onToggle
                )
            }

            Text(
                text = "$scopeLabel • $keywordLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.cd_edit_rule, displayName),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.rules_dialog_edit_title).substringBefore(" "))
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.cd_delete_rule, displayName),
                        tint = semantic.critical,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.rules_delete),
                        color = semantic.critical
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPolicyRowCard(
    app: InstalledAppInfo,
    mode: AppFilterMode,
    onSelectMode: (AppFilterMode) -> Unit
) {
    val semantic = LocalSemanticColors.current
    val accent = when (mode) {
        AppFilterMode.SMART_AI -> null
        AppFilterMode.ALWAYS_KEEP -> semantic.active
        AppFilterMode.ALWAYS_CLEAN -> semantic.critical
    }

    FrostedCard(
        accentColor = accent,
        cornerRadius = 18.dp,
        contentPadding = 12.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconBadge(
                    packageName = app.packageName,
                    appName = app.appName,
                    size = 38.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = listOf(
                    AppFilterMode.SMART_AI to stringResource(R.string.policy_smart_ai),
                    AppFilterMode.ALWAYS_KEEP to stringResource(R.string.policy_always_keep),
                    AppFilterMode.ALWAYS_CLEAN to stringResource(R.string.policy_always_clean)
                )
                modes.forEachIndexed { index, (itemMode, label) ->
                    SegmentedButton(
                        selected = mode == itemMode,
                        onClick = { onSelectMode(itemMode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleEditorDialog(
    initialRule: FilterRule,
    availableApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onSave: (FilterRule) -> Unit
) {
    var name by remember { mutableStateOf(initialRule.name) }
    var keyword by remember { mutableStateOf(initialRule.keyword) }
    var packageName by remember { mutableStateOf(initialRule.packageName) }
    var appName by remember { mutableStateOf(initialRule.appName) }
    var action by remember { mutableStateOf(initialRule.action) }
    var showValidationError by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }

    val isEditing = initialRule.id > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) {
                    stringResource(R.string.rules_dialog_edit_title)
                } else {
                    stringResource(R.string.rules_dialog_create_title)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.rules_action_label),
                    style = MaterialTheme.typography.labelLarge
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = action == RuleAction.KEEP,
                        onClick = { action = RuleAction.KEEP },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(R.string.rules_action_keep), maxLines = 1)
                    }
                    SegmentedButton(
                        selected = action == RuleAction.CLEAN,
                        onClick = { action = RuleAction.CLEAN },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(R.string.rules_action_clean), maxLines = 1)
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.rules_field_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = keyword,
                    onValueChange = {
                        keyword = it
                        showValidationError = false
                    },
                    label = { Text(stringResource(R.string.rules_field_keyword)) },
                    placeholder = { Text(stringResource(R.string.rules_field_keyword_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.rules_field_app_scope),
                    style = MaterialTheme.typography.labelLarge
                )
                OutlinedButton(
                    onClick = { showAppPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (packageName.isBlank()) {
                            stringResource(R.string.rules_scope_all_apps)
                        } else {
                            appName.ifBlank { packageName }
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (showValidationError) {
                    Text(
                        text = stringResource(R.string.rules_validation_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (keyword.isBlank() && packageName.isBlank()) {
                        showValidationError = true
                        return@Button
                    }
                    onSave(
                        initialRule.copy(
                            name = name.trim(),
                            keyword = keyword.trim(),
                            packageName = packageName.trim(),
                            appName = appName.trim(),
                            action = action
                        )
                    )
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.rules_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.rules_cancel))
            }
        }
    )

    if (showAppPicker) {
        AppPickerDialog(
            availableApps = availableApps,
            onSelectAllApps = {
                packageName = ""
                appName = ""
                showValidationError = false
                showAppPicker = false
            },
            onSelectApp = { selected ->
                packageName = selected.packageName
                appName = selected.appName
                showValidationError = false
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false }
        )
    }
}

@Composable
private fun AppPickerDialog(
    availableApps: List<InstalledAppInfo>,
    onSelectAllApps: () -> Unit,
    onSelectApp: (InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(availableApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) availableApps
        else availableApps.filter {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_picker_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.app_picker_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                FilledTonalButton(
                    onClick = onSelectAllApps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.rules_scope_all_apps))
                }
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        FrostedCard(
                            cornerRadius = 14.dp,
                            contentPadding = 10.dp,
                            onClick = { onSelectApp(app) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppIconBadge(
                                    packageName = app.packageName,
                                    appName = app.appName,
                                    size = 32.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.btn_close))
            }
        }
    )
}

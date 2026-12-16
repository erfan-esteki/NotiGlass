package com.notiglass.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notiglass.app.R
import com.notiglass.app.data.NotificationDecision
import com.notiglass.app.data.NotificationRecord
import com.notiglass.app.data.UserFeedback
import com.notiglass.app.service.SummaryNotificationManager.formatDigits
import com.notiglass.app.ui.components.AppIconBadge
import com.notiglass.app.ui.components.FrostedCard
import com.notiglass.app.ui.theme.LocalSemanticColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val FEED_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationFeedScreen(
    showCleanedBucket: Boolean,
    onSelectBucket: (Boolean) -> Unit,
    cleanedRecords: List<NotificationRecord>,
    keptRecords: List<NotificationRecord>,
    hasNotificationAccess: Boolean,
    isPersianUi: Boolean,
    onMarkImportant: (NotificationRecord) -> Unit,
    onMarkJunk: (NotificationRecord) -> Unit,
    onCreateRuleFromRecord: (NotificationRecord) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedPkgFilter by rememberSaveable { mutableStateOf("") }

    val activeSource = if (showCleanedBucket) cleanedRecords else keptRecords
    val distinctApps = remember(activeSource) {
        activeSource
            .distinctBy { it.packageName }
            .map { it.packageName to it.appName }
            .sortedBy { it.second.lowercase() }
    }

    val filteredRecords = remember(activeSource, searchQuery, selectedPkgFilter) {
        val q = searchQuery.trim().lowercase()
        activeSource.filter { rec ->
            val pkgOk = selectedPkgFilter.isEmpty() || rec.packageName == selectedPkgFilter
            val textOk = q.isEmpty() ||
                rec.title.lowercase().contains(q) ||
                rec.text.lowercase().contains(q) ||
                rec.appName.lowercase().contains(q) ||
                rec.reason.lowercase().contains(q)
            pkgOk && textOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.feed_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.feed_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = showCleanedBucket,
                    onClick = {
                        selectedPkgFilter = ""
                        onSelectBucket(true)
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.feed_tab_cleaned,
                            formatDigits(cleanedRecords.size, isPersianUi)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SegmentedButton(
                    selected = !showCleanedBucket,
                    onClick = {
                        selectedPkgFilter = ""
                        onSelectBucket(false)
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.feed_tab_kept,
                            formatDigits(keptRecords.size, isPersianUi)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.feed_search_hint)) },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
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

        if (distinctApps.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedPkgFilter.isEmpty(),
                            onClick = { selectedPkgFilter = "" },
                            label = { Text(stringResource(R.string.feed_chip_all)) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                    items(distinctApps, key = { it.first }) { (pkg, appName) ->
                        FilterChip(
                            selected = selectedPkgFilter == pkg,
                            onClick = {
                                selectedPkgFilter = if (selectedPkgFilter == pkg) "" else pkg
                            },
                            label = { Text(appName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }
            }
        }

        if (filteredRecords.isEmpty()) {
            item {
                val (emptyTitle, emptyBody) = when {
                    !hasNotificationAccess && activeSource.isEmpty() -> {
                        stringResource(R.string.feed_empty_no_access_title) to
                            stringResource(R.string.feed_empty_no_access_body)
                    }
                    activeSource.isNotEmpty() -> {
                        stringResource(R.string.feed_empty_search_title) to
                            stringResource(R.string.feed_empty_search_body)
                    }
                    showCleanedBucket -> {
                        stringResource(R.string.feed_empty_cleaned_title) to
                            stringResource(R.string.feed_empty_cleaned_body)
                    }
                    else -> {
                        stringResource(R.string.feed_empty_kept_title) to
                            stringResource(R.string.feed_empty_kept_body)
                    }
                }

                FrostedCard(cornerRadius = 20.dp, contentPadding = 20.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = emptyTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = emptyBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredRecords, key = { it.id }) { record ->
                NotificationFeedCard(
                    record = record,
                    isPersianUi = isPersianUi,
                    onMarkImportant = { onMarkImportant(record) },
                    onMarkJunk = { onMarkJunk(record) },
                    onCreateRule = { onCreateRuleFromRecord(record) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationFeedCard(
    record: NotificationRecord,
    isPersianUi: Boolean,
    onMarkImportant: () -> Unit,
    onMarkJunk: () -> Unit,
    onCreateRule: () -> Unit
) {
    val semantic = LocalSemanticColors.current
    val isCleaned = record.decision == NotificationDecision.CLEANED
    val cardAccent = if (isCleaned) semantic.critical else semantic.active
    val confidenceNum = formatDigits((record.junkScore * 100).toInt().coerceIn(0, 100), isPersianUi)
    val confidenceText = if (isPersianUi) "$confidenceNum٪" else "$confidenceNum%"

    FrostedCard(
        accentColor = cardAccent,
        cornerRadius = 20.dp,
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    AppIconBadge(
                        packageName = record.packageName,
                        appName = record.appName,
                        size = 40.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = record.appName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = record.reason,
                            style = MaterialTheme.typography.labelMedium,
                            color = cardAccent,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatFeedTime(record.timestamp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.feed_confidence_label, confidenceText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = record.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = record.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isCleaned) {
                    FilledTonalButton(
                        onClick = onMarkImportant,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.feed_btn_mark_important))
                    }
                } else {
                    val alreadyConfirmed = record.userFeedback == UserFeedback.MARKED_IMPORTANT
                    FilledTonalButton(
                        onClick = onMarkImportant,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.feed_btn_confirm_ok),
                            fontWeight = if (alreadyConfirmed) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                    OutlinedButton(
                        onClick = onMarkJunk,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.feed_btn_mark_spam))
                    }
                }

                OutlinedButton(
                    onClick = onCreateRule,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.feed_btn_add_rule))
                }
            }
        }
    }
}

private fun formatFeedTime(timestamp: Long): String {
    return try {
        Instant.ofEpochMilli(timestamp)
            .atZone(ZoneId.systemDefault())
            .format(FEED_TIME_FORMATTER)
    } catch (_: Exception) {
        ""
    }
}

package com.notiglass.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notiglass.app.data.NotificationDecision
import com.notiglass.app.data.NotificationRecord
import com.notiglass.app.data.UserFeedback
import com.notiglass.app.service.SummaryNotificationManager.toPersianDigits
import com.notiglass.app.ui.components.GlassBadge
import com.notiglass.app.ui.components.GlassCard
import com.notiglass.app.ui.components.NeonActionPill
import com.notiglass.app.ui.theme.NotiGlassColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * صفحه نمایش لیست نوتیفیکیشن‌های پاک‌شده یا نگه‌داشته‌شده با دکمه‌های آموزش فوری به AI.
 */
@Composable
fun NotificationFeedScreen(
    isCleanedTab: Boolean,
    records: List<NotificationRecord>,
    onMarkImportant: (NotificationRecord) -> Unit,
    onMarkJunk: (NotificationRecord) -> Unit
) {
    val accent = if (isCleanedTab) NotiGlassColors.NeonCoral else NotiGlassColors.NeonMint
    val headerTitle = if (isCleanedTab) "نوتیفیکیشن‌های پاک‌شده" else "نوتیفیکیشن‌های نگه‌داشته‌شده"
    val headerSubtitle = if (isCleanedTab) {
        "مواردی که AI به عنوان تبلیغ یا اضافی پاک کرد. اگر موردی مهم بود بزن تا یاد بگیره!"
    } else {
        "مواردی که بالا سر گوشی موندن. می‌تونی تاییدشون کنی یا بگی آشغاله تا دیگه نشون نده."
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = headerTitle,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = NotiGlassColors.TextPrimary
                    )
                    GlassBadge(
                        text = "${toPersianDigits(records.size)} مورد",
                        color = accent
                    )
                }
                Text(
                    text = headerSubtitle,
                    fontSize = 12.5.sp,
                    color = NotiGlassColors.TextSecondary
                )
            }
        }

        if (records.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isCleanedTab) "هیچ نوتیفیکیشن پاک‌شده‌ای نیست" else "هنوز نوتیفیکیشنی ثبت نشده",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NotiGlassColors.TextPrimary
                        )
                        Text(
                            text = "به محض ورود نوتیفیکیشن جدید، هوش مصنوعی داخلی آن را تحلیل و اینجا ثبت می‌کند.",
                            fontSize = 12.sp,
                            color = NotiGlassColors.TextMuted
                        )
                    }
                }
            }
        } else {
            items(records, key = { it.id }) { record ->
                NotificationGlassItem(
                    record = record,
                    onMarkImportant = { onMarkImportant(record) },
                    onMarkJunk = { onMarkJunk(record) }
                )
            }
        }
    }
}

@Composable
private fun NotificationGlassItem(
    record: NotificationRecord,
    onMarkImportant: () -> Unit,
    onMarkJunk: () -> Unit
) {
    val isCleaned = record.decision == NotificationDecision.CLEANED
    val cardAccent = if (isCleaned) NotiGlassColors.NeonCoral else NotiGlassColors.NeonMint
    val confidencePercent = toPersianDigits((record.junkScore * 100).toInt())

    GlassCard(
        accentColor = cardAccent.copy(alpha = 0.65f),
        cornerRadius = 22.dp,
        contentPadding = 15.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassBadge(text = record.appName, color = NotiGlassColors.NeonCyan)
                Text(
                    text = formatTime(record.timestamp),
                    fontSize = 11.5.sp,
                    color = NotiGlassColors.TextMuted
                )
            }

            Text(
                text = record.title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = NotiGlassColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = record.text,
                fontSize = 13.sp,
                color = NotiGlassColors.TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = record.reason,
                    fontSize = 11.5.sp,
                    color = cardAccent,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "احتمال تبلیغ: $confidencePercent٪",
                    fontSize = 11.sp,
                    color = NotiGlassColors.TextMuted
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            if (isCleaned) {
                NeonActionPill(
                    text = "اشتباه بود — این مهمه (دیگه پاکش نکن)",
                    icon = Icons.Rounded.Restore,
                    accentColor = NotiGlassColors.NeonMint,
                    isSelected = record.userFeedback == UserFeedback.MARKED_IMPORTANT,
                    onClick = onMarkImportant,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeonActionPill(
                        text = "اوکی بود (مهمه)",
                        icon = Icons.Rounded.CheckCircle,
                        accentColor = NotiGlassColors.NeonMint,
                        isSelected = record.userFeedback == UserFeedback.MARKED_IMPORTANT,
                        onClick = onMarkImportant,
                        modifier = Modifier.weight(1f)
                    )
                    NeonActionPill(
                        text = "آشغاله (پاک کن)",
                        icon = Icons.Rounded.Block,
                        accentColor = NotiGlassColors.NeonCoral,
                        isSelected = record.userFeedback == UserFeedback.MARKED_JUNK,
                        onClick = onMarkJunk,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun formatTime(timestamp: Long): String {
    return try {
        Instant.ofEpochMilli(timestamp)
            .atZone(ZoneId.systemDefault())
            .format(TIME_FORMATTER)
    } catch (_: Exception) {
        ""
    }
}

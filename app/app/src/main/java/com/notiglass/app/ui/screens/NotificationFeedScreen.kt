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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.notiglass.app.ui.components.AppIconBadge
import com.notiglass.app.ui.components.GlassBadge
import com.notiglass.app.ui.components.GlassCard
import com.notiglass.app.ui.components.SileoDotPill
import com.notiglass.app.ui.theme.NotiGlassColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * لیست نوتیفیکیشن‌های پاک‌شده یا نگه‌داشته‌شده به سبک Sileo Liquid Glass همراه با لوگوی واقعی هر برنامه.
 */
@Composable
fun NotificationFeedScreen(
    isCleanedTab: Boolean,
    records: List<NotificationRecord>,
    onMarkImportant: (NotificationRecord) -> Unit,
    onMarkJunk: (NotificationRecord) -> Unit
) {
    val accent = if (isCleanedTab) NotiGlassColors.NeonRed else NotiGlassColors.NeonGreen
    val headerTitle = if (isCleanedTab) "نوتیفیکیشن‌های پاک‌شده" else "نوتیفیکیشن‌های مهم"
    val headerSubtitle = if (isCleanedTab) {
        "مواردی که AI پاک کرده است. اگر موردی مهم بود، بزن تا یاد بگیرد دیگر پاک نکند."
    } else {
        "مواردی که بالا سر گوشی مانده‌اند. می‌توانی تاییدشان کنی یا به عنوان آشغال علامت بزنی."
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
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
                        fontWeight = FontWeight.ExtraBold,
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
                            text = "به محض ورود نوتیفیکیشن جدید، با لوگوی همان اپلیکیشن اینجا ثبت می‌شود.",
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
    val cardAccent = if (isCleaned) NotiGlassColors.NeonRed else NotiGlassColors.NeonGreen
    val confidencePercent = toPersianDigits((record.junkScore * 100).toInt())

    GlassCard(
        accentColor = cardAccent.copy(alpha = 0.55f),
        cornerRadius = 22.dp,
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // هدر کارت: لوگوی واقعی اپلیکیشن + نام اپ + زمان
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
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = NotiGlassColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = record.reason,
                            fontSize = 11.sp,
                            color = cardAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatTime(record.timestamp),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = NotiGlassColors.TextSecondary
                    )
                    Text(
                        text = "تبلیغ: $confidencePercent٪",
                        fontSize = 10.5.sp,
                        color = NotiGlassColors.TextMuted
                    )
                }
            }

            // متن نوتیفیکیشن
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = record.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NotiGlassColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = record.text,
                    fontSize = 12.5.sp,
                    color = NotiGlassColors.TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(1.dp))

            // دکمه‌های نقطه‌دار سبک Sileo برای آموزش فوری AI
            if (isCleaned) {
                SileoDotPill(
                    text = "اشتباه بود — مهمه (دیگه پاک نکن)",
                    dotColor = NotiGlassColors.NeonGreen,
                    isSelected = record.userFeedback == UserFeedback.MARKED_IMPORTANT,
                    onClick = onMarkImportant,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SileoDotPill(
                        text = "اوکی بود (مهمه)",
                        dotColor = NotiGlassColors.NeonGreen,
                        isSelected = record.userFeedback == UserFeedback.MARKED_IMPORTANT,
                        onClick = onMarkImportant,
                        modifier = Modifier.weight(1f)
                    )
                    SileoDotPill(
                        text = "آشغاله (پاک کن)",
                        dotColor = NotiGlassColors.NeonRed,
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

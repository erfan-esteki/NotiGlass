package com.notiglass.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notiglass.app.data.DailySummaryStats
import com.notiglass.app.service.SummaryNotificationManager.toPersianDigits
import com.notiglass.app.ui.components.GlassBadge
import com.notiglass.app.ui.components.GlassCard
import com.notiglass.app.ui.components.NeonActionPill
import com.notiglass.app.ui.theme.NotiGlassColors

@Composable
fun DashboardScreen(
    stats: DailySummaryStats,
    isFilterEnabled: Boolean,
    hasNotificationAccess: Boolean,
    isBatteryOptimized: Boolean,
    onToggleFilter: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onJumpToCleaned: () -> Unit,
    onJumpToKept: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "NotiGlass",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = NotiGlassColors.TextPrimary
                    )
                    Text(
                        text = "فیلتر هوشمند نوتیفیکیشن با AI داخلی",
                        fontSize = 12.5.sp,
                        color = NotiGlassColors.TextSecondary
                    )
                }
                GlassBadge(
                    text = if (hasNotificationAccess && isFilterEnabled) "فعال در پس‌زمینه" else "نیاز به فعال‌سازی",
                    color = if (hasNotificationAccess && isFilterEnabled) NotiGlassColors.NeonMint else NotiGlassColors.NeonCoral
                )
            }
        }

        // کارت هشدار مجوز دسترسی نوتیفیکیشن (فقط در صورت نبود دسترسی)
        if (!hasNotificationAccess) {
            item {
                GlassCard(accentColor = NotiGlassColors.NeonCoral) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = NotiGlassColors.NeonCoral,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "اجازه دسترسی به نوتیفیکیشن‌ها لازم است",
                                fontWeight = FontWeight.Bold,
                                color = NotiGlassColors.TextPrimary,
                                fontSize = 14.5.sp
                            )
                        }
                        Text(
                            text = "برای اینکه NotiGlass بتونه تو پس‌زمینه نوتیفیکیشن‌های تبلیغاتی رو تشخیص بده و پاک کنه، تیک NotiGlass رو در تنظیمات فعال کن.",
                            fontSize = 12.5.sp,
                            color = NotiGlassColors.TextSecondary
                        )
                        NeonActionPill(
                            text = "باز کردن تنظیمات دسترسی نوتیفیکیشن",
                            icon = Icons.Rounded.Security,
                            accentColor = NotiGlassColors.NeonCoral,
                            isSelected = true,
                            onClick = onOpenNotificationAccess,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // کارت پایداری پس‌زمینه (معافیت بهینه‌سازی باتری)
        if (hasNotificationAccess && isBatteryOptimized) {
            item {
                GlassCard(accentColor = NotiGlassColors.NeonAmber) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "پایداری ۲۴ ساعته در پس‌زمینه",
                                fontWeight = FontWeight.SemiBold,
                                color = NotiGlassColors.TextPrimary,
                                fontSize = 13.5.sp
                            )
                            Text(
                                text = "برای اینکه سیستم‌عامل برنامه رو نبنده، محدودیت باتری رو بردار.",
                                fontSize = 12.sp,
                                color = NotiGlassColors.TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        NeonActionPill(
                            text = "فعال‌سازی",
                            icon = Icons.Rounded.BatteryChargingFull,
                            accentColor = NotiGlassColors.NeonAmber,
                            onClick = onRequestBatteryExemption
                        )
                    }
                }
            }
        }

        // کارت اصلی کنترل سرویس و گزارش کامپکت امروز
        item {
            GlassCard(
                accentColor = if (isFilterEnabled) NotiGlassColors.NeonCyan else NotiGlassColors.TextMuted,
                cornerRadius = 28.dp,
                contentPadding = 20.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "سپر هوشمند پس‌زمینه",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = NotiGlassColors.TextPrimary
                            )
                            Text(
                                text = if (isFilterEnabled) "در حال تفکیک خودکار نوتیفیکیشن‌های مهم و تبلیغاتی" else "فیلتر موقتاً متوقف شده است",
                                fontSize = 12.sp,
                                color = NotiGlassColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = isFilterEnabled,
                            onCheckedChange = onToggleFilter,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NotiGlassColors.ObsidianBg,
                                checkedTrackColor = NotiGlassColors.NeonCyan,
                                uncheckedThumbColor = NotiGlassColors.TextSecondary,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
                            )
                        )
                    }

                    // دو باکس آمار کامپکت امروز
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatMiniCard(
                            modifier = Modifier.weight(1f),
                            value = toPersianDigits(stats.cleanedTodayCount),
                            label = "پاک‌شده امروز",
                            sublabel = "از ${toPersianDigits(stats.cleanedTodayAppCount)} اپلیکیشن",
                            accent = NotiGlassColors.NeonCoral,
                            onClick = onJumpToCleaned
                        )
                        StatMiniCard(
                            modifier = Modifier.weight(1f),
                            value = toPersianDigits(stats.keptTodayCount),
                            label = "نگه‌داشته‌شده امروز",
                            sublabel = "مهم تشخیص داده شد",
                            accent = NotiGlassColors.NeonMint,
                            onClick = onJumpToKept
                        )
                    }
                }
            }
        }

        // گزارش کامپکت اپلیکیشن‌ها (تفکیک مهم و آشغال در همان اپ)
        item {
            GlassCard(accentColor = NotiGlassColors.NeonViolet) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            tint = NotiGlassColors.NeonViolet,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "تفکیک هوشمند به تفکیک اپلیکیشن",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = NotiGlassColors.TextPrimary
                        )
                    }

                    if (stats.topCleanedApps.isEmpty()) {
                        Text(
                            text = "هنوز نوتیفیکیشن تبلیغاتی پاک نشده است. به محض دریافت نوتیفیکیشن، گزارش تفکیک هر اپ اینجا نمایش داده می‌شود.",
                            fontSize = 12.5.sp,
                            color = NotiGlassColors.TextSecondary
                        )
                    } else {
                        stats.topCleanedApps.forEach { appStat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = appStat.appName,
                                    color = NotiGlassColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassBadge(
                                        text = "${toPersianDigits(appStat.cleanedCount)} پاک‌شده",
                                        color = NotiGlassColors.NeonCoral
                                    )
                                    GlassBadge(
                                        text = "${toPersianDigits(appStat.keptCount)} مهم",
                                        color = NotiGlassColors.NeonMint
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // کارت خلاصه وضعیت یادگیری هوش مصنوعی داخلی
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(NotiGlassColors.NeonCyan.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = NotiGlassColors.NeonCyan,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "حافظه هوش مصنوعی داخلی",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = NotiGlassColors.TextPrimary
                            )
                            Text(
                                text = "${toPersianDigits(stats.learnedFeatureCount)} الگوی شخصی‌سازی‌شده از ${toPersianDigits(stats.feedbackCount)} بازخورد شما",
                                fontSize = 12.sp,
                                color = NotiGlassColors.TextSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = NotiGlassColors.NeonMint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMiniCard(
    modifier: Modifier = Modifier,
    value: String,
    label: String,
    sublabel: String,
    accent: Color,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        accentColor = accent,
        contentPadding = 14.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp)),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = NotiGlassColors.TextPrimary
            )
            Text(
                text = sublabel,
                fontSize = 11.sp,
                color = NotiGlassColors.TextMuted
            )
            Spacer(modifier = Modifier.height(4.dp))
            NeonActionPill(
                text = "مشاهده لیست",
                icon = Icons.Rounded.AutoAwesome,
                accentColor = accent,
                onClick = onClick,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

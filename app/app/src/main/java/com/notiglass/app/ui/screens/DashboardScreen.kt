package com.notiglass.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notiglass.app.data.DailySummaryStats
import com.notiglass.app.service.SummaryNotificationManager.toPersianDigits
import com.notiglass.app.ui.components.AppIconBadge
import com.notiglass.app.ui.components.GlassBadge
import com.notiglass.app.ui.components.GlassCard
import com.notiglass.app.ui.components.SileoAuroraButton
import com.notiglass.app.ui.components.SileoDotPill
import com.notiglass.app.ui.components.SileoMorphBanner
import com.notiglass.app.ui.components.SileoPillChip
import com.notiglass.app.ui.theme.NotiGlassColors

@Composable
fun DashboardScreen(
    stats: DailySummaryStats,
    isFilterEnabled: Boolean,
    sensitivity: Float,
    showCompactLog: Boolean,
    hasNotificationAccess: Boolean,
    isBatteryOptimized: Boolean,
    onToggleFilter: (Boolean) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onToggleCompactLog: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onJumpToCleaned: () -> Unit,
    onJumpToKept: () -> Unit,
    onClearHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ۱. بنر Liquid Glass متحرک بالای صفحه (دقیقاً سبک Sileo با انیمیشن فنری)
        item {
            if (!hasNotificationAccess) {
                SileoMorphBanner(
                    title = "دسترسی نوتیفیکیشن فعال نیست",
                    subtitle = "برای آنالیز لحظه‌ای و پاک‌سازی نوتیفیکیشن‌های تبلیغاتی در پس‌زمینه، دسترسی NotiGlass را در تنظیمات روشن کن.",
                    actionText = "باز کردن تنظیمات",
                    accentColor = NotiGlassColors.NeonRed,
                    isActive = false,
                    onActionClick = onOpenNotificationAccess
                )
            } else {
                val summaryText = if (stats.cleanedTodayCount > 0) {
                    "امروز ${toPersianDigits(stats.cleanedTodayCount)} نوتیفیکیشن تبلیغاتی از ${toPersianDigits(stats.cleanedTodayAppCount)} اپلیکیشن پاک شد و ${toPersianDigits(stats.keptTodayCount)} نوتیفیکیشن مهم حفظ شد."
                } else {
                    "هوش مصنوعی داخلی در پس‌زمینه فعال است و نوتیفیکیشن‌های مهم را از تبلیغاتی تفکیک می‌کند."
                }
                SileoMorphBanner(
                    title = if (isFilterEnabled) "سپر هوشمند فعال است" else "فیلتر موقتاً متوقف است",
                    subtitle = summaryText,
                    actionText = "مشاهده گزارش",
                    accentColor = if (isFilterEnabled) NotiGlassColors.NeonGreen else NotiGlassColors.NeonAmber,
                    isActive = isFilterEnabled,
                    onActionClick = onJumpToCleaned
                )
            }
        }

        // ۲. عنوان مرکزی Sileo-style روی هاله آبی-بنفش
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "NotiGlass.",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = NotiGlassColors.TextPrimary,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "فیلتر هوشمند نوتیفیکیشن با Liquid Glass + AI داخلی آفلاین",
                    fontSize = 12.5.sp,
                    color = NotiGlassColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        // ۳. پنل اول Sileo: پیل‌های کنترلی سفید/ذغالی + اسلایدر حساسیت
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // ردیف وضعیت فیلتر پس‌زمینه
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SileoPillChip(
                            text = "سپر هوشمند: فعال",
                            selected = isFilterEnabled,
                            onClick = { onToggleFilter(true) },
                            modifier = Modifier.weight(1f)
                        )
                        SileoPillChip(
                            text = "توقف موقت",
                            selected = !isFilterEnabled,
                            onClick = { onToggleFilter(false) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // ردیف لاگ کامپکت بالا سر گوشی + پایداری باتری
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SileoPillChip(
                            text = if (showCompactLog) "لاگ بالای گوشی: روشن" else "لاگ بالای گوشی: خاموش",
                            selected = showCompactLog,
                            onClick = { onToggleCompactLog(!showCompactLog) },
                            modifier = Modifier.weight(1f)
                        )
                        if (isBatteryOptimized) {
                            SileoPillChip(
                                text = "پایداری ۲۴ ساعته",
                                selected = false,
                                onClick = onRequestBatteryExemption,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // اسلایدر حساسیت AI (دقیقاً مشابه اسلایدر Roundness در ویدیو Sileo)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "حساسیت AI (${toPersianDigits((sensitivity * 100).toInt())}٪)",
                            color = NotiGlassColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Slider(
                            value = sensitivity,
                            onValueChange = onSensitivityChange,
                            valueRange = 0.35f..0.80f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = NotiGlassColors.ActivePillBg,
                                activeTrackColor = NotiGlassColors.AuroraBlue,
                                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                            )
                        )
                    }
                }
            }
        }

        // ۴. پنل دوم Sileo: دکمه‌های نقطه‌دار نئونی آمار زنده + دکمه رنگین‌کمانی پایین
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SileoDotPill(
                            text = "پاک‌شده امروز (${toPersianDigits(stats.cleanedTodayCount)})",
                            dotColor = NotiGlassColors.NeonRed,
                            onClick = onJumpToCleaned,
                            modifier = Modifier.weight(1f)
                        )
                        SileoDotPill(
                            text = "مهم امروز (${toPersianDigits(stats.keptTodayCount)})",
                            dotColor = NotiGlassColors.NeonGreen,
                            onClick = onJumpToKept,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SileoDotPill(
                            text = "اپ‌های پاک‌شده (${toPersianDigits(stats.cleanedTodayAppCount)})",
                            dotColor = NotiGlassColors.NeonAmber,
                            onClick = onJumpToCleaned,
                            modifier = Modifier.weight(1f)
                        )
                        SileoDotPill(
                            text = "الگوی AI (${toPersianDigits(stats.learnedFeatureCount)})",
                            dotColor = NotiGlassColors.NeonCyan,
                            onClick = onJumpToKept,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // دکمه رنگین‌کمانی تمام‌عرض سبک Sileo
                    SileoAuroraButton(
                        text = "پاک‌سازی تاریخچه گزارش‌ها",
                        onClick = onClearHistory
                    )
                }
            }
        }

        // ۵. تفکیک هوشمند اپلیکیشن‌ها همراه با لوگوی واقعی هر برنامه
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "گزارش تفکیک اپلیکیشن‌ها",
                            color = NotiGlassColors.TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        GlassBadge(
                            text = "بدون مسدودی کامل اپ",
                            color = NotiGlassColors.NeonViolet
                        )
                    }

                    if (stats.topCleanedApps.isEmpty()) {
                        Text(
                            text = "به محض دریافت نوتیفیکیشن، لوگوی هر اپلیکیشن همراه با تعداد موارد پاک‌شده و مهم اینجا نمایش داده می‌شود.",
                            fontSize = 12.sp,
                            color = NotiGlassColors.TextMuted
                        )
                    } else {
                        stats.topCleanedApps.forEach { appStat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    AppIconBadge(
                                        packageName = appStat.packageName,
                                        appName = appStat.appName,
                                        size = 34.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = appStat.appName,
                                        color = NotiGlassColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GlassBadge(
                                        text = "${toPersianDigits(appStat.cleanedCount)} پاک",
                                        color = NotiGlassColors.NeonRed
                                    )
                                    GlassBadge(
                                        text = "${toPersianDigits(appStat.keptCount)} مهم",
                                        color = NotiGlassColors.NeonGreen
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

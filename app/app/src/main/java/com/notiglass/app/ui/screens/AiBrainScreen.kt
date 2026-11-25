package com.notiglass.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notiglass.app.data.AiClassificationResult
import com.notiglass.app.data.DailySummaryStats
import com.notiglass.app.service.SummaryNotificationManager.toPersianDigits
import com.notiglass.app.ui.components.GlassBadge
import com.notiglass.app.ui.components.GlassCard
import com.notiglass.app.ui.components.SileoAuroraButton
import com.notiglass.app.ui.components.SileoDotPill
import com.notiglass.app.ui.components.SileoPillChip
import com.notiglass.app.ui.theme.NotiGlassColors

@Composable
fun AiBrainScreen(
    stats: DailySummaryStats,
    sensitivity: Float,
    showCompactLog: Boolean,
    onSensitivityChange: (Float) -> Unit,
    onToggleCompactLog: (Boolean) -> Unit,
    onTestSample: (packageName: String, title: String, text: String) -> AiClassificationResult,
    onClearHistory: () -> Unit,
    onResetAiMemory: () -> Unit
) {
    var sampleApp by remember { mutableStateOf("com.digikala.app") }
    var sampleTitle by remember { mutableStateOf("تخفیف ۵۰٪ شگفت‌انگیز امروز 🔥") }
    var sampleText by remember { mutableStateOf("فقط امروز کد تخفیف ویژه ارسال رایگان رو از دست نده!") }
    var testResult by remember { mutableStateOf<AiClassificationResult?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "مغز هوش مصنوعی داخلی",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = NotiGlassColors.TextPrimary
                )
                Text(
                    text = "تنظیم حالت فیلتر، تست زنده و مدیریت حافظه یادگیری آفلاین",
                    fontSize = 12.5.sp,
                    color = NotiGlassColors.TextSecondary
                )
            }
        }

        // پیل‌های انتخاب حالت حساسیت سبک Sileo
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "حالت تشخیص تبلیغات",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = NotiGlassColors.TextPrimary
                        )
                        GlassBadge(
                            text = "آستانه ${toPersianDigits((sensitivity * 100).toInt())}٪",
                            color = NotiGlassColors.NeonCyan
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SileoPillChip(
                            text = "سخت‌گیر",
                            selected = sensitivity <= 0.48f,
                            onClick = { onSensitivityChange(0.45f) },
                            modifier = Modifier.weight(1f)
                        )
                        SileoPillChip(
                            text = "متعادل",
                            selected = sensitivity > 0.48f && sensitivity < 0.68f,
                            onClick = { onSensitivityChange(0.58f) },
                            modifier = Modifier.weight(1f)
                        )
                        SileoPillChip(
                            text = "محتاط",
                            selected = sensitivity >= 0.68f,
                            onClick = { onSensitivityChange(0.72f) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Slider(
                        value = sensitivity,
                        onValueChange = onSensitivityChange,
                        valueRange = 0.35f..0.80f,
                        colors = SliderDefaults.colors(
                            thumbColor = NotiGlassColors.ActivePillBg,
                            activeTrackColor = NotiGlassColors.AuroraBlue,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SileoPillChip(
                            text = "لاگ بالای گوشی: روشن",
                            selected = showCompactLog,
                            onClick = { onToggleCompactLog(true) },
                            modifier = Modifier.weight(1f)
                        )
                        SileoPillChip(
                            text = "لاگ بالای گوشی: خاموش",
                            selected = !showCompactLog,
                            onClick = { onToggleCompactLog(false) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // آزمایشگاه زنده تست AI
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "آزمایشگاه زنده AI (تست تفکیک در یک اپ)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = NotiGlassColors.TextPrimary
                    )

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NotiGlassColors.AuroraBlue,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                        focusedTextColor = NotiGlassColors.TextPrimary,
                        unfocusedTextColor = NotiGlassColors.TextPrimary
                    )

                    OutlinedTextField(
                        value = sampleTitle,
                        onValueChange = { sampleTitle = it },
                        label = { Text("عنوان نوتیفیکیشن", color = NotiGlassColors.TextMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = sampleText,
                        onValueChange = { sampleText = it },
                        label = { Text("متن نوتیفیکیشن", color = NotiGlassColors.TextMuted) },
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SileoDotPill(
                            text = "نمونه تبلیغ",
                            dotColor = NotiGlassColors.NeonRed,
                            onClick = {
                                sampleTitle = "جشنواره فروش ویژه ۵۰٪ تخفیف 🔥"
                                sampleText = "فقط امروز کد تخفیف ویژه و ارسال رایگان برای خرید اول"
                                testResult = onTestSample(sampleApp, sampleTitle, sampleText)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SileoDotPill(
                            text = "نمونه مهم (همان اپ)",
                            dotColor = NotiGlassColors.NeonGreen,
                            onClick = {
                                sampleTitle = "سفارش شما تحویل پیک شد"
                                sampleText = "کد تایید تحویل مرسوله: 482910 — راننده تا ۱۰ دقیقه دیگر می‌رسد"
                                testResult = onTestSample(sampleApp, sampleTitle, sampleText)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    SileoPillChip(
                        text = "تحلیل کن با هوش مصنوعی داخلی",
                        selected = true,
                        onClick = { testResult = onTestSample(sampleApp, sampleTitle, sampleText) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    testResult?.let { res ->
                        Spacer(modifier = Modifier.height(2.dp))
                        val badgeColor = if (res.isJunk) NotiGlassColors.NeonRed else NotiGlassColors.NeonGreen
                        val verdict = if (res.isJunk) "تصمیم AI: پاک می‌شود (تبلیغ/آشغال)" else "تصمیم AI: حفظ می‌شود (مهم)"
                        GlassCard(
                            accentColor = badgeColor,
                            cornerRadius = 16.dp,
                            contentPadding = 12.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = verdict,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor,
                                    fontSize = 13.5.sp
                                )
                                Text(
                                    text = "امتیاز تبلیغاتی: ${toPersianDigits((res.junkProbability * 100).toInt())}٪ • ${res.reason}",
                                    fontSize = 12.sp,
                                    color = NotiGlassColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // مدیریت حافظه AI و تاریخچه
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "حافظه یادگیری محلی (${toPersianDigits(stats.learnedFeatureCount)} الگو)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = NotiGlassColors.TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SileoDotPill(
                            text = "پاک کردن گزارش‌ها",
                            dotColor = NotiGlassColors.NeonAmber,
                            onClick = onClearHistory,
                            modifier = Modifier.weight(1f)
                        )
                        SileoDotPill(
                            text = "ریست حافظه AI",
                            dotColor = NotiGlassColors.NeonRed,
                            onClick = onResetAiMemory,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    SileoAuroraButton(
                        text = "بازنشانی کامل حافظه هوش مصنوعی",
                        onClick = onResetAiMemory
                    )
                }
            }
        }
    }
}

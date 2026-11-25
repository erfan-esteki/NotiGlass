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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.notiglass.app.ui.components.NeonActionPill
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
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "مغز هوش مصنوعی داخلی",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = NotiGlassColors.TextPrimary
                )
                Text(
                    text = "کاملاً آفلاین، فوق‌سبک و بدون مسدود کردن کل اپلیکیشن‌ها",
                    fontSize = 12.5.sp,
                    color = NotiGlassColors.TextSecondary
                )
            }
        }

        // تنظیم حساسیت هوش مصنوعی
        item {
            GlassCard(accentColor = NotiGlassColors.NeonCyan) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "حساسیت تشخیص تبلیغات",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = NotiGlassColors.TextPrimary
                        )
                        val modeLabel = when {
                            sensitivity <= 0.48f -> "سخت‌گیر"
                            sensitivity >= 0.68f -> "محتاط"
                            else -> "متعادل"
                        }
                        GlassBadge(text = modeLabel, color = NotiGlassColors.NeonCyan)
                    }
                    Text(
                        text = "آستانه فعلی: ${toPersianDigits((sensitivity * 100).toInt())}٪ — هرچه پایین‌تر باشد، فیلتر سخت‌گیرتر عمل می‌کند.",
                        fontSize = 12.sp,
                        color = NotiGlassColors.TextSecondary
                    )
                    Slider(
                        value = sensitivity,
                        onValueChange = onSensitivityChange,
                        valueRange = 0.35f..0.80f,
                        colors = SliderDefaults.colors(
                            thumbColor = NotiGlassColors.NeonCyan,
                            activeTrackColor = NotiGlassColors.NeonCyan,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )
                }
            }
        }

        // تنظیم نوتیفیکیشن لاگ کامپکت بالا سر گوشی
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "نوتیفیکیشن گزارش کامپکت بالا سر گوشی",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = NotiGlassColors.TextPrimary
                        )
                        Text(
                            text = "نمایش یک لاگ ثابت که می‌گوید چند نوتیف از چند اپ پاک شده است.",
                            fontSize = 12.sp,
                            color = NotiGlassColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = showCompactLog,
                        onCheckedChange = onToggleCompactLog,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = NotiGlassColors.ObsidianBg,
                            checkedTrackColor = NotiGlassColors.NeonMint
                        )
                    )
                }
            }
        }

        // آزمایشگاه زنده تست AI روی متن دلخواه
        item {
            GlassCard(accentColor = NotiGlassColors.NeonViolet) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "آزمایشگاه زنده AI (تست تفکیک در یک اپ)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = NotiGlassColors.TextPrimary
                    )
                    Text(
                        text = "یک نوتیفیکیشن فرضی بنویس تا ببینی هوش مصنوعی داخلی چه تصمیمی می‌گیره:",
                        fontSize = 12.sp,
                        color = NotiGlassColors.TextSecondary
                    )

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NotiGlassColors.NeonCyan,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.20f),
                        focusedTextColor = NotiGlassColors.TextPrimary,
                        unfocusedTextColor = NotiGlassColors.TextPrimary
                    )

                    OutlinedTextField(
                        value = sampleTitle,
                        onValueChange = { sampleTitle = it },
                        label = { Text("عنوان نوتیفیکیشن", color = NotiGlassColors.TextMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = sampleText,
                        onValueChange = { sampleText = it },
                        label = { Text("متن نوتیفیکیشن", color = NotiGlassColors.TextMuted) },
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeonActionPill(
                            text = "نمونه تبلیغ",
                            icon = Icons.Rounded.AutoAwesome,
                            accentColor = NotiGlassColors.NeonCoral,
                            onClick = {
                                sampleTitle = "جشنواره فروش ویژه ۵۰٪ تخفیف 🔥"
                                sampleText = "فقط امروز کد تخفیف ویژه و ارسال رایگان برای خرید اول"
                                testResult = onTestSample(sampleApp, sampleTitle, sampleText)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        NeonActionPill(
                            text = "نمونه مهم از همان اپ",
                            icon = Icons.Rounded.Psychology,
                            accentColor = NotiGlassColors.NeonMint,
                            onClick = {
                                sampleTitle = "سفارش شما تحویل پیک شد"
                                sampleText = "کد تایید تحویل مرسوله: 482910 — راننده تا ۱۰ دقیقه دیگر می‌رسد"
                                testResult = onTestSample(sampleApp, sampleTitle, sampleText)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    NeonActionPill(
                        text = "تحلیل کن با هوش مصنوعی داخلی",
                        icon = Icons.Rounded.AutoAwesome,
                        accentColor = NotiGlassColors.NeonViolet,
                        isSelected = true,
                        onClick = {
                            testResult = onTestSample(sampleApp, sampleTitle, sampleText)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    testResult?.let { res ->
                        Spacer(modifier = Modifier.height(2.dp))
                        val badgeColor = if (res.isJunk) NotiGlassColors.NeonCoral else NotiGlassColors.NeonMint
                        val verdict = if (res.isJunk) "تصمیم AI: پاک می‌شود (آشغال/تبلیغ)" else "تصمیم AI: حفظ می‌شود (مهم)"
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

        // مدیریت حافظه و تاریخچه
        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "مدیریت داده‌های محلی (${toPersianDigits(stats.learnedFeatureCount)} الگوی یادگرفته‌شده)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = NotiGlassColors.TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NeonActionPill(
                            text = "پاک کردن گزارش‌ها",
                            icon = Icons.Rounded.DeleteSweep,
                            accentColor = NotiGlassColors.NeonAmber,
                            onClick = onClearHistory,
                            modifier = Modifier.weight(1f)
                        )
                        NeonActionPill(
                            text = "ریست حافظه AI",
                            icon = Icons.Rounded.RestartAlt,
                            accentColor = NotiGlassColors.NeonCoral,
                            onClick = onResetAiMemory,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

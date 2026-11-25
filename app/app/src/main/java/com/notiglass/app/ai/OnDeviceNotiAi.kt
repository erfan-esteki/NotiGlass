package com.notiglass.app.ai

import com.notiglass.app.data.AiClassificationResult
import com.notiglass.app.data.NotiGlassDatabase
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp

/**
 * موتور هوش مصنوعی کاملاً آفلاین و فوق‌سبک (On-Device Logistic / Naive-Bayes Hybrid).
 *
 * بهبودهای نسخه بازبینی‌شده:
 * 1. کش حافظه (In-Memory ConcurrentHashMap) برای وزن‌های یادگرفته‌شده جهت تحلیل زیر ۱ میلی‌ثانیه بدون فشار روی دیسک.
 * 2. اصلاح پیشوند عبارات دوکلمه‌ای (b: به جای w:) و کلیدهای نرمال‌شده فارسی (حذف آ به نفع ا).
 */
class OnDeviceNotiAi(
    private val database: NotiGlassDatabase
) {

    private val learnedCache = ConcurrentHashMap<String, Float>()
    @Volatile
    private var cacheLoaded = false

    private val priorWeights: Map<String, Float> = mapOf(
        // --- سیگنال‌های تبلیغاتی / آشغال فارسی (کاملاً نرمال‌شده) ---
        "w:تخفیف" to 2.1f,
        "w:جشنواره" to 2.0f,
        "w:حراج" to 2.2f,
        "w:شگفت" to 1.6f,
        "w:انگیز" to 1.2f,
        "w:پیشنهاد" to 1.4f,
        "w:ویژه" to 1.2f,
        "w:کد" to 0.3f,
        "b:کد_تخفیف" to 3.0f,
        "b:پیشنهاد_ویژه" to 2.6f,
        "b:ارسال_رایگان" to 2.4f,
        "b:فرصت_محدود" to 2.5f,
        "b:فروش_ویژه" to 2.6f,
        "b:شگفت_انگیز" to 2.4f,
        "b:جایزه_بزرگ" to 2.5f,
        "b:سفارش_دهید" to 1.8f,
        "b:فقط_امروز" to 2.4f,
        "b:از_دست" to 1.8f,
        "w:کشبک" to 2.1f,
        "w:امتیاز" to 1.3f,
        "w:گردونه" to 2.5f,
        "w:شانس" to 2.0f,
        "w:قرعه" to 2.2f,
        "w:کشی" to 1.5f,
        "w:رایگان" to 1.6f,
        "w:هدیه" to 1.7f,
        "w:جایزه" to 1.9f,
        "w:تبلیغ" to 2.4f,
        "w:تبلیغاتی" to 2.6f,
        "w:پروموشن" to 2.5f,
        "w:افر" to 2.3f,
        "w:کلیک" to 1.5f,
        "w:بخرید" to 1.8f,
        "w:محدود" to 1.3f,
        "w:ندهید" to 1.6f,
        "w:بلک" to 1.7f,
        "w:فرایدی" to 1.9f,
        "w:کوپن" to 2.3f,
        "w:بن" to 1.3f,
        "w:باشگاه" to 1.1f,
        "w:مشتریان" to 1.2f,
        "w:عضویت" to 1.1f,
        "w:اشتراک" to 1.2f,
        "w:کمپین" to 2.2f,

        // --- سیگنال‌های تبلیغاتی / آشغال انگلیسی ---
        "w:sale" to 2.2f,
        "w:discount" to 2.3f,
        "w:promo" to 2.5f,
        "w:promotion" to 2.5f,
        "w:offer" to 1.9f,
        "w:deal" to 2.0f,
        "w:deals" to 2.1f,
        "w:coupon" to 2.4f,
        "w:voucher" to 2.3f,
        "w:cashback" to 2.2f,
        "w:reward" to 1.6f,
        "w:rewards" to 1.7f,
        "w:flash" to 1.5f,
        "b:flash_sale" to 2.8f,
        "b:limited_time" to 2.5f,
        "b:free_shipping" to 2.3f,
        "b:special_offer" to 2.5f,
        "b:promo_code" to 2.7f,
        "w:unsubscribe" to 2.0f,
        "w:newsletter" to 2.1f,
        "w:trending" to 1.7f,
        "w:recommended" to 1.5f,
        "w:shop" to 1.3f,
        "w:win" to 1.5f,
        "w:bonus" to 1.8f,
        "w:save" to 1.2f,
        "w:off" to 1.2f,
        "w:hurry" to 1.9f,
        "w:exclusive" to 1.7f,

        // --- سیگنال‌های مهم و حیاتی فارسی (کاملاً نرمال‌شده) ---
        "b:کد_تایید" to -3.8f,
        "b:رمز_پویا" to -4.0f,
        "b:رمز_دوم" to -3.8f,
        "b:رمز_عبور" to -3.2f,
        "b:ورود_به" to -2.5f,
        "b:تایید_هویت" to -3.5f,
        "b:ارسال_شد" to -2.6f,
        "w:تایید" to -1.8f,
        "w:رمز" to -2.6f,
        "w:واریز" to -3.2f,
        "w:برداشت" to -3.2f,
        "w:تراکنش" to -3.0f,
        "w:موجودی" to -2.4f,
        "w:پرداخت" to -1.9f,
        "w:انتقال" to -2.2f,
        "w:حساب" to -1.4f,
        "w:بانک" to -1.4f,
        "w:امنیتی" to -3.0f,
        "w:هشدار" to -2.4f,
        "w:تحویل" to -2.5f,
        "w:پیک" to -2.4f,
        "w:راننده" to -2.8f,
        "w:رسید" to -2.2f,
        "w:سفر" to -1.8f,
        "w:پیام" to -1.9f,
        "w:تماس" to -2.8f,
        "w:جلسه" to -2.5f,
        "w:یاداور" to -2.4f,
        "w:نوبت" to -2.3f,
        "w:فاکتور" to -2.2f,
        "w:قبض" to -2.0f,
        "w:بسته" to -1.5f,
        "w:مرسوله" to -2.5f,

        // --- سیگنال‌های مهم و حیاتی انگلیسی ---
        "w:otp" to -4.0f,
        "w:verification" to -3.4f,
        "b:verification_code" to -4.0f,
        "b:security_code" to -3.8f,
        "w:passcode" to -3.6f,
        "w:password" to -2.8f,
        "w:login" to -2.4f,
        "w:signin" to -2.4f,
        "w:security" to -2.8f,
        "w:alert" to -2.2f,
        "w:transaction" to -3.0f,
        "w:payment" to -2.4f,
        "w:credited" to -2.8f,
        "w:debited" to -2.8f,
        "w:transfer" to -2.2f,
        "w:delivered" to -2.6f,
        "w:delivery" to -2.2f,
        "w:arrived" to -2.6f,
        "w:driver" to -2.6f,
        "w:order" to -1.4f,
        "w:shipped" to -2.5f,
        "w:invoice" to -2.3f,
        "w:receipt" to -2.2f,
        "w:meeting" to -2.5f,
        "w:reminder" to -2.4f,
        "w:missed" to -2.5f,
        "w:call" to -2.2f,
        "w:message" to -1.8f,
        "w:replied" to -2.2f,
        "w:mentioned" to -2.0f,

        // --- ویژگی‌های ساختاری ---
        "s:percent_offer" to 2.1f,
        "s:promo_emoji_1" to 0.9f,
        "s:promo_emoji_multi" to 1.8f,
        "s:otp_digits" to -2.0f,
        "cat:promo" to 2.6f,
        "cat:recommendation" to 1.9f,
        "cat:msg" to -2.2f,
        "cat:email" to -0.8f,
        "cat:event" to -2.0f,
        "cat:reminder" to -2.2f,
        "cat:alarm" to -3.5f,
        "cat:call" to -4.0f
    )

    private val readableLabels: Map<String, String> = mapOf(
        "s:percent_offer" to "درصد تخفیف",
        "s:promo_emoji_1" to "ایموجی تبلیغاتی",
        "s:promo_emoji_multi" to "ایموجی‌های تبلیغاتی",
        "s:otp_digits" to "کد عددی احراز هویت",
        "cat:promo" to "دسته‌بندی تبلیغاتی اندروید",
        "cat:recommendation" to "پیشنهاد خودکار سیستم",
        "cat:msg" to "پیام شخصی",
        "cat:event" to "رویداد تقویم",
        "cat:reminder" to "یادآور"
    )

    fun preloadCache() {
        if (!cacheLoaded) {
            synchronized(this) {
                if (!cacheLoaded) {
                    learnedCache.clear()
                    learnedCache.putAll(database.getAllFeatureWeights())
                    cacheLoaded = true
                }
            }
        }
    }

    fun clearCache() {
        learnedCache.clear()
        cacheLoaded = true
    }

    fun extractFeatures(
        packageName: String,
        channelId: String,
        category: String,
        title: String,
        text: String
    ): List<String> {
        val rawCombined = "$title $text"
        val normalized = TextNormalizer.normalize(rawCombined)
        val tokens = TextNormalizer.tokenize(normalized)
        val bigrams = TextNormalizer.bigrams(tokens)

        val features = LinkedHashSet<String>()

        for (t in tokens) {
            features.add("w:$t")
            features.add("p:$packageName:$t")
        }
        for (b in bigrams) {
            features.add("b:$b")
        }

        if (channelId.isNotBlank()) {
            val normChannel = TextNormalizer.normalize(channelId)
            features.add("ch:$packageName:$normChannel")
            if (normChannel.contains("promo") || normChannel.contains("marketing") ||
                normChannel.contains("offer") || normChannel.contains("campaign") ||
                normChannel.contains("ads") || normChannel.contains("news")
            ) {
                features.add("cat:promo")
            }
        }

        if (category.isNotBlank()) {
            features.add("cat:${category.lowercase()}")
        }

        if (TextNormalizer.hasPercentageOffer(normalized)) {
            features.add("s:percent_offer")
        }
        val emojiCount = TextNormalizer.countPromoEmojis(rawCombined)
        if (emojiCount >= 2) {
            features.add("s:promo_emoji_multi")
        } else if (emojiCount == 1) {
            features.add("s:promo_emoji_1")
        }
        if (TextNormalizer.hasOtpPattern(normalized)) {
            features.add("s:otp_digits")
        }

        return features.toList()
    }

    fun classify(
        packageName: String,
        channelId: String,
        category: String,
        title: String,
        text: String,
        sensitivityThreshold: Float = 0.58f
    ): AiClassificationResult {
        preloadCache()
        val features = extractFeatures(packageName, channelId, category, title, text)

        var logOdds = -0.35f
        val positiveContributors = mutableListOf<Pair<String, Float>>()
        val negativeContributors = mutableListOf<Pair<String, Float>>()
        var learnedInfluence = 0f

        for (feature in features) {
            val prior = priorWeights[feature] ?: 0f
            val learned = learnedCache[feature] ?: 0f
            val combined = prior + learned
            if (combined == 0f) continue

            logOdds += combined
            learnedInfluence += abs(learned)

            if (combined > 0.35f) {
                positiveContributors.add(feature to combined)
            } else if (combined < -0.35f) {
                negativeContributors.add(feature to combined)
            }
        }

        val probability = (1.0 / (1.0 + exp(-logOdds.toDouble()))).toFloat()
        val isJunk = probability >= sensitivityThreshold

        val topSignals = if (isJunk) {
            positiveContributors.sortedByDescending { it.second }.take(3).map { formatFeatureLabel(it.first) }
        } else {
            negativeContributors.sortedBy { it.second }.take(3).map { formatFeatureLabel(it.first) }
        }.distinct()

        val reason = buildReason(isJunk, topSignals, learnedInfluence > 0.8f)

        return AiClassificationResult(
            isJunk = isJunk,
            junkProbability = probability,
            reason = reason,
            matchedSignals = topSignals
        )
    }

    fun learnFromFeedback(
        packageName: String,
        channelId: String,
        category: String,
        title: String,
        text: String,
        shouldBeJunk: Boolean
    ) {
        preloadCache()
        val features = extractFeatures(packageName, channelId, category, title, text)
        if (features.isEmpty()) return

        val updates = HashMap<String, Float>(features.size)
        val direction = if (shouldBeJunk) 1.0f else -1.0f

        for (feature in features) {
            val current = learnedCache[feature] ?: 0f
            val lr = when {
                feature.startsWith("ch:") -> 1.15f
                feature.startsWith("p:") -> 0.85f
                feature.startsWith("b:") -> 0.70f
                feature.startsWith("w:") -> 0.35f
                feature.startsWith("s:") -> 0.30f
                else -> 0.25f
            }
            val updated = (current + (direction * lr)).coerceIn(-6.0f, 6.0f)
            updates[feature] = updated
            learnedCache[feature] = updated
        }

        database.upsertFeatureWeights(updates)
    }

    private fun formatFeatureLabel(feature: String): String {
        readableLabels[feature]?.let { return it }
        return when {
            feature.startsWith("b:") -> feature.removePrefix("b:").replace("_", " ")
            feature.startsWith("w:") -> feature.removePrefix("w:")
            feature.startsWith("p:") -> feature.substringAfterLast(":")
            feature.startsWith("ch:") -> "کانال «${feature.substringAfterLast(":")}»"
            else -> feature.substringAfter(":")
        }
    }

    private fun buildReason(isJunk: Boolean, signals: List<String>, fromUserLearning: Boolean): String {
        val signalText = signals.take(2).joinToString("، ")
        return when {
            isJunk && fromUserLearning && signalText.isNotBlank() ->
                "یادگیری از بازخورد شما ($signalText)"
            isJunk && signalText.isNotBlank() ->
                "الگوی تبلیغاتی شناسایی شد: $signalText"
            isJunk ->
                "الگوی کم‌اهمیت تشخیص داده شد"
            !isJunk && fromUserLearning && signalText.isNotBlank() ->
                "حفظ شد طبق یادگیری شما ($signalText)"
            !isJunk && signalText.isNotBlank() ->
                "مهم تشخیص داده شد: $signalText"
            else ->
                "نوتیفیکیشن عادی (نگه‌داشته شد)"
        }
    }
}

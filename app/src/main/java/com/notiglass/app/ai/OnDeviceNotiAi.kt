package com.notiglass.app.ai

import com.notiglass.app.data.AiClassificationResult
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Abstraction over persistent AI feature weights so OnDeviceNotiAi can be tested
 * cleanly on the JVM without requiring Android SQLite instrumentation.
 */
interface FeatureWeightStore {
    fun getAllFeatureWeights(): Map<String, Float>
    fun upsertFeatureWeights(updates: Map<String, Float>)
    fun deleteFeatureWeights(keys: Collection<String>)
    fun pruneFeatureWeights(maxFeatures: Int): Boolean
}

/**
 * Fully offline, sub-millisecond On-Device Logistic / Naive-Bayes Hybrid classifier.
 * - RAM-cached learned weights to avoid blocking binder/main threads.
 * - Smooth `tanh` saturation cap to prevent long promotional texts from overflowing log-odds.
 * - Error-driven online learning with mild decay and generic-channel poisoning protection.
 */
class OnDeviceNotiAi(
    private val weightStore: FeatureWeightStore
) {

    private val learnedCache = ConcurrentHashMap<String, Float>()
    private val learnLock = Any()

    @Volatile
    private var cacheLoaded = false

    private val genericChannelTokens = setOf(
        "default", "general", "misc", "miscellaneous", "main", "notification",
        "notifications", "fcm", "push", "channel", "other", "all", "normal"
    )

    private val priorWeights: Map<String, Float> = mapOf(
        // --- Persian promotional / spam signals (normalized) ---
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

        // --- English promotional / spam signals ---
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

        // --- Persian important / critical signals (normalized) ---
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

        // --- English important / critical signals ---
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

        // --- Structural features ---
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

    private val readableLabelsFa: Map<String, String> = mapOf(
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

    private val readableLabelsEn: Map<String, String> = mapOf(
        "s:percent_offer" to "Discount %",
        "s:promo_emoji_1" to "Promo emoji",
        "s:promo_emoji_multi" to "Multiple promo emojis",
        "s:otp_digits" to "OTP / auth digits",
        "cat:promo" to "Android promo category",
        "cat:recommendation" to "System recommendation",
        "cat:msg" to "Direct message",
        "cat:event" to "Calendar event",
        "cat:reminder" to "Reminder"
    )

    fun isCacheReady(): Boolean = cacheLoaded

    fun preloadCache() {
        if (cacheLoaded) return
        synchronized(learnLock) {
            if (!cacheLoaded) {
                learnedCache.clear()
                learnedCache.putAll(weightStore.getAllFeatureWeights())
                cacheLoaded = true
            }
        }
    }

    private fun reloadCacheLocked() {
        val fresh = weightStore.getAllFeatureWeights()
        learnedCache.clear()
        learnedCache.putAll(fresh)
        cacheLoaded = true
    }

    fun clearCache() {
        synchronized(learnLock) {
            learnedCache.clear()
            cacheLoaded = true
        }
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

    private fun squash(x: Float, cap: Float): Float = cap * tanh(x / cap)

    private class Scored(
        val probability: Float,
        val positives: List<Pair<String, Float>>,
        val negatives: List<Pair<String, Float>>,
        val learnedInfluence: Float
    )

    private fun score(features: List<String>): Scored {
        var priorSum = 0f
        var learnedSum = 0f
        var learnedAbs = 0f
        val positives = ArrayList<Pair<String, Float>>()
        val negatives = ArrayList<Pair<String, Float>>()

        for (feature in features) {
            val prior = priorWeights[feature] ?: 0f
            val learned = learnedCache[feature] ?: 0f
            if (prior == 0f && learned == 0f) continue

            priorSum += prior
            learnedSum += learned
            learnedAbs += abs(learned)

            val combined = prior + learned
            if (combined > 0.35f) {
                positives.add(feature to combined)
            } else if (combined < -0.35f) {
                negatives.add(feature to combined)
            }
        }

        val logOdds = BIAS + squash(priorSum, PRIOR_CAP) + squash(learnedSum, LEARNED_CAP)
        val probability = (1.0 / (1.0 + exp(-logOdds.toDouble()))).toFloat()
        return Scored(probability, positives, negatives, learnedAbs)
    }

    fun classify(
        packageName: String,
        channelId: String,
        category: String,
        title: String,
        text: String,
        sensitivityThreshold: Float = 0.58f,
        usePersianLabels: Boolean = false
    ): AiClassificationResult {
        if (!cacheLoaded) {
            preloadCache()
        }
        val features = extractFeatures(packageName, channelId, category, title, text)
        val scored = score(features)
        val isJunk = scored.probability >= sensitivityThreshold

        val topSignals = if (isJunk) {
            scored.positives.sortedByDescending { it.second }.take(3)
                .map { formatFeatureLabel(it.first, usePersianLabels) }
        } else {
            scored.negatives.sortedBy { it.second }.take(3)
                .map { formatFeatureLabel(it.first, usePersianLabels) }
        }.distinct()

        val reason = buildReason(
            isJunk = isJunk,
            signals = topSignals,
            fromUserLearning = scored.learnedInfluence > 0.8f,
            usePersianLabels = usePersianLabels
        )

        return AiClassificationResult(
            isJunk = isJunk,
            junkProbability = scored.probability,
            reason = reason,
            matchedSignals = topSignals
        )
    }

    /**
     * Error-driven learning: adjusts weights just past sensitivityThreshold +/- LEARN_MARGIN,
     * scaled by sqrt(featureCount), while limiting generic notification channel keys.
     */
    fun learnFromFeedback(
        packageName: String,
        channelId: String,
        category: String,
        title: String,
        text: String,
        shouldBeJunk: Boolean,
        sensitivityThreshold: Float = 0.58f
    ) {
        preloadCache()
        val features = extractFeatures(packageName, channelId, category, title, text)
        if (features.isEmpty()) return

        val changed = HashSet<String>(features.size)
        synchronized(learnLock) {
            val direction = if (shouldBeJunk) 1.0f else -1.0f
            val target = if (shouldBeJunk) {
                (sensitivityThreshold + LEARN_MARGIN).coerceAtMost(0.95f)
            } else {
                (sensitivityThreshold - LEARN_MARGIN).coerceAtLeast(0.05f)
            }

            for (feature in features) {
                val current = learnedCache[feature] ?: continue
                learnedCache[feature] = current * LEARN_DECAY
                changed.add(feature)
            }

            val stepScale = LEARN_STEP / sqrt(features.size.toFloat())
            for (iteration in 0 until MAX_LEARN_ITERATIONS) {
                val p = score(features).probability
                val reached = if (shouldBeJunk) p >= target else p <= target
                if (reached) break

                for (feature in features) {
                    val lr = when {
                        feature.startsWith("ch:") -> {
                            val chName = feature.substringAfterLast(":")
                            if (isGenericChannel(chName)) 0.15f else 1.00f
                        }
                        feature.startsWith("p:") -> 0.85f
                        feature.startsWith("b:") -> 0.70f
                        feature.startsWith("w:") -> 0.30f
                        feature.startsWith("s:") -> 0.25f
                        else -> 0.20f
                    }
                    val updated = ((learnedCache[feature] ?: 0f) + direction * lr * stepScale)
                        .coerceIn(-MAX_LEARNED_WEIGHT, MAX_LEARNED_WEIGHT)
                    learnedCache[feature] = updated
                    changed.add(feature)
                }
            }

            val updates = HashMap<String, Float>(changed.size)
            val toDelete = ArrayList<String>()
            for (feature in changed) {
                val w = learnedCache[feature] ?: continue
                if (abs(w) < MIN_KEPT_WEIGHT) {
                    learnedCache.remove(feature)
                    toDelete.add(feature)
                } else {
                    updates[feature] = w
                }
            }

            weightStore.upsertFeatureWeights(updates)
            weightStore.deleteFeatureWeights(toDelete)
            if (weightStore.pruneFeatureWeights(MAX_LEARNED_FEATURES)) {
                reloadCacheLocked()
            }
        }
    }

    private fun isGenericChannel(normChannel: String): Boolean {
        if (normChannel.length <= 2) return true
        return normChannel
            .split(CHANNEL_SPLIT_REGEX)
            .any { token -> token.isNotEmpty() && token in genericChannelTokens }
    }

    private fun formatFeatureLabel(feature: String, usePersian: Boolean): String {
        val table = if (usePersian) readableLabelsFa else readableLabelsEn
        table[feature]?.let { return it }
        return when {
            feature.startsWith("b:") -> feature.removePrefix("b:").replace("_", " ")
            feature.startsWith("w:") -> feature.removePrefix("w:")
            feature.startsWith("p:") -> feature.substringAfterLast(":")
            feature.startsWith("ch:") -> {
                val ch = feature.substringAfterLast(":")
                if (usePersian) "کانال «$ch»" else "Channel \"$ch\""
            }
            else -> feature.substringAfter(":")
        }
    }

    private fun buildReason(
        isJunk: Boolean,
        signals: List<String>,
        fromUserLearning: Boolean,
        usePersianLabels: Boolean
    ): String {
        val sep = if (usePersianLabels) "، " else ", "
        val signalText = signals.take(2).joinToString(sep)
        return if (usePersianLabels) {
            when {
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
        } else {
            when {
                isJunk && fromUserLearning && signalText.isNotBlank() ->
                    "Learned from your feedback ($signalText)"
                isJunk && signalText.isNotBlank() ->
                    "Promo pattern detected: $signalText"
                isJunk ->
                    "Low-priority pattern detected"
                !isJunk && fromUserLearning && signalText.isNotBlank() ->
                    "Kept via your feedback ($signalText)"
                !isJunk && signalText.isNotBlank() ->
                    "Important signal detected: $signalText"
                else ->
                    "Standard notification (kept)"
            }
        }
    }

    companion object {
        private const val BIAS = -0.35f
        private const val PRIOR_CAP = 7.0f
        private const val LEARNED_CAP = 7.0f
        private const val MAX_LEARNED_WEIGHT = 3.0f
        private const val MIN_KEPT_WEIGHT = 0.05f
        private const val LEARN_DECAY = 0.98f
        private const val LEARN_STEP = 0.8f
        private const val LEARN_MARGIN = 0.12f
        private const val MAX_LEARN_ITERATIONS = 12
        const val MAX_LEARNED_FEATURES = 2500
        private val CHANNEL_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")
    }
}

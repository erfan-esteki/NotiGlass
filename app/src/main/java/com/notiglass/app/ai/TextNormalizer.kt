package com.notiglass.app.ai

/**
 * نرمال‌ساز سبک دوزبانه (فارسی و انگلیسی) برای استخراج ویژگی‌های دقیق از متن نوتیفیکیشن.
 */
object TextNormalizer {

    private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private val ARABIC_DIGITS = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    private val STOP_WORDS = setOf(
        "و", "در", "به", "از", "که", "می", "این", "است", "را", "با", "های", "برای", "آن", "یک",
        "شود", "شده", "خود", "ها", "تا", "بر", "شد", "هم", "یا", "شما", "ما", "من", "تو",
        "the", "and", "for", "you", "your", "with", "this", "that", "from", "are", "was",
        "have", "has", "not", "but", "can", "all", "new", "now", "just", "get"
    )

    private val PROMO_EMOJIS = listOf(
        "🔥", "🎁", "🎉", "💥", "🛍", "💸", "⚡", "🏷", "🎊", "🤑", "✨", "🚀", "💎", "🛒", "📣"
    )

    private val OTP_REGEX = Regex("\\b\\d{4,8}\\b")
    private val PERCENT_REGEX = Regex("(\\d{1,2}\\s*%|%\\s*\\d{1,2}|\\d{1,2}\\s*درصد)")
    private val TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")

    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == 'ي' || ch == 'ى' -> sb.append('ی')
                ch == 'ك' -> sb.append('ک')
                ch == 'ة' -> sb.append('ه')
                ch == 'أ' || ch == 'إ' || ch == 'آ' -> sb.append('ا')
                ch == '\u200c' -> sb.append(' ') // نیم‌فاصله -> فاصله برای توکن‌سازی یکنواخت
                ch in '\u064B'..'\u065F' -> Unit // حذف اعراب
                ch in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                ch in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().trim()
    }

    fun tokenize(normalized: String): List<String> {
        if (normalized.isBlank()) return emptyList()
        return TOKEN_SPLIT_REGEX.split(normalized)
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_WORDS && !it.all { c -> c.isDigit() } }
            .take(32)
            .toList()
    }

    fun bigrams(tokens: List<String>): List<String> {
        if (tokens.size < 2) return emptyList()
        val result = ArrayList<String>(tokens.size - 1)
        for (i in 0 until tokens.size - 1) {
            result.add("${tokens[i]}_${tokens[i + 1]}")
        }
        return result
    }

    fun countPromoEmojis(raw: String): Int {
        var count = 0
        for (emoji in PROMO_EMOJIS) {
            if (raw.contains(emoji)) count++
        }
        return count
    }

    fun hasPercentageOffer(normalized: String): Boolean = PERCENT_REGEX.containsMatchIn(normalized)

    fun hasOtpPattern(normalized: String): Boolean = OTP_REGEX.containsMatchIn(normalized)
}

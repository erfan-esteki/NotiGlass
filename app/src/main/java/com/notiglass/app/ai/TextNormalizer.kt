package com.notiglass.app.ai

/**
 * نرمال‌ساز سبک دوزبانه (فارسی و انگلیسی) با اثرانگشت ۶۴بیتی محتوا برای حذف تکراری‌ها.
 */
object TextNormalizer {

    private val STOP_WORDS = setOf(
        "و", "در", "به", "از", "که", "می", "این", "است", "را", "با", "های", "برای", "ان", "یک",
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
    private const val MAX_INPUT_CHARS = 600

    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val clipped = if (raw.length > MAX_INPUT_CHARS) raw.substring(0, MAX_INPUT_CHARS) else raw
        val sb = StringBuilder(clipped.length)
        for (ch in clipped) {
            when {
                ch == 'ي' || ch == 'ى' -> sb.append('ی')
                ch == 'ك' -> sb.append('ک')
                ch == 'ة' -> sb.append('ه')
                ch == 'أ' || ch == 'إ' || ch == 'آ' -> sb.append('ا')
                ch == '\u200c' -> sb.append(' ')
                ch in '\u064B'..'\u065F' -> Unit
                ch in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                ch in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().trim()
    }

    fun contentFingerprint(packageName: String, title: String, text: String): String {
        val normTitle = normalize(title)
        val normText = normalize(text)
        val input = "$packageName|$normTitle|$normText"
        var hash = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis
        for (i in input.indices) {
            hash = hash xor input[i].code.toLong()
            hash *= 0x100000001b3L
        }
        return java.lang.Long.toUnsignedString(hash, 16)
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


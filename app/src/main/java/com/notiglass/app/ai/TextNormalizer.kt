package com.notiglass.app.ai

/**
 * Bilingual (English + Persian/Arabic) text normalizer and 64-bit FNV-1a content fingerprinter.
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

    private val AUTH_CONTEXT_TOKENS = setOf(
        "کد", "رمز", "تایید", "ورود", "احراز",
        "otp", "code", "pin", "verify", "verification", "passcode", "login", "signin", "security", "2fa"
    )

    private val DIGIT_SEQ_REGEX = Regex("\\b\\d{4,8}\\b")
    private val ROUND_THOUSANDS_REGEX = Regex("^[1-9]\\d*000$")
    private val PERCENT_REGEX = Regex(
        "(?:^|\\s|\\b)(?:100|[1-9]\\d?)\\s*(?:%|درصد)|%\\s*(?:100|[1-9]\\d?)(?:\\b|\\s|$)"
    )
    private val TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")
    private const val MAX_INPUT_CHARS = 600

    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val clipped = if (raw.length > MAX_INPUT_CHARS) raw.substring(0, MAX_INPUT_CHARS) else raw
        val sb = StringBuilder(clipped.length)
        var lastWasSpace = true
        for (ch in clipped) {
            when {
                ch == 'ي' || ch == 'ى' -> {
                    sb.append('ی')
                    lastWasSpace = false
                }
                ch == 'ك' -> {
                    sb.append('ک')
                    lastWasSpace = false
                }
                ch == 'ة' -> {
                    sb.append('ه')
                    lastWasSpace = false
                }
                ch == 'أ' || ch == 'إ' || ch == 'آ' -> {
                    sb.append('ا')
                    lastWasSpace = false
                }
                ch == '\u066A' || ch == '\uFE6A' || ch == '\uFF05' -> {
                    sb.append('%')
                    lastWasSpace = false
                }
                ch in '\u064B'..'\u065F' -> Unit
                ch in '۰'..'۹' -> {
                    sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                    lastWasSpace = false
                }
                ch in '٠'..'٩' -> {
                    sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                    lastWasSpace = false
                }
                ch == '\u200c' || ch.isWhitespace() -> {
                    if (!lastWasSpace) {
                        sb.append(' ')
                        lastWasSpace = true
                    }
                }
                else -> {
                    sb.append(ch.lowercaseChar())
                    lastWasSpace = false
                }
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

    fun hasOtpPattern(normalized: String): Boolean {
        val matches = DIGIT_SEQ_REGEX.findAll(normalized).toList()
        if (matches.isEmpty()) return false

        val hasAuthContext = TOKEN_SPLIT_REGEX.split(normalized)
            .any { it.isNotEmpty() && it in AUTH_CONTEXT_TOKENS }

        for (match in matches) {
            val digits = match.value
            if (ROUND_THOUSANDS_REGEX.matches(digits)) {
                continue
            }
            if (digits.length == 4) {
                val num = digits.toIntOrNull() ?: continue
                val looksLikeYear = num in 1395..1415 || num in 2020..2035
                if (looksLikeYear && !hasAuthContext) {
                    continue
                }
            }
            return true
        }
        return false
    }
}

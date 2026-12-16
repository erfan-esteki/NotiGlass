package com.notiglass.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun normalizeHandlesArabicPersianDigitsPercentAndWhitespace() {
        val raw = "  كُد  تَخفِيف\u200c ۵۰٪   يَعنی  ١٠٠％  "
        val normalized = TextNormalizer.normalize(raw)
        assertEquals("کد تخفیف 50% یعنی 100%", normalized)
    }

    @Test
    fun hasPercentageOfferDetectsPersianPercentAnd100Percent() {
        val fiftyPersian = TextNormalizer.normalize("تخفیف ۵۰٪ ویژه")
        val hundredEn = TextNormalizer.normalize("100% cashback today")
        val normalText = TextNormalizer.normalize("Your order shipped today")

        assertTrue(TextNormalizer.hasPercentageOffer(fiftyPersian))
        assertTrue(TextNormalizer.hasPercentageOffer(hundredEn))
        assertFalse(TextNormalizer.hasPercentageOffer(normalText))
    }

    @Test
    fun hasOtpPatternAvoidsPriceAndYearFalsePositivesWithoutAuthContext() {
        assertFalse(TextNormalizer.hasOtpPattern(TextNormalizer.normalize("خرید ۵۰۰۰۰ تومان اعتبار هدیه")))
        assertFalse(TextNormalizer.hasOtpPattern(TextNormalizer.normalize("تخفیف ۵۰۰۰۰۰ ریال")))
        assertFalse(TextNormalizer.hasOtpPattern(TextNormalizer.normalize("جشنواره نوروز ۱۴۰۵")))
        assertFalse(TextNormalizer.hasOtpPattern(TextNormalizer.normalize("Annual report 2026 summary")))

        assertTrue(TextNormalizer.hasOtpPattern(TextNormalizer.normalize("کد تایید تحویل: 482910")))
        assertTrue(TextNormalizer.hasOtpPattern(TextNormalizer.normalize("Verification code 7391")))
        assertTrue(TextNormalizer.hasOtpPattern(TextNormalizer.normalize("کد ورود ۱۴۰۵")))
        assertTrue(TextNormalizer.hasOtpPattern(TextNormalizer.normalize("PIN 2026 for login")))
    }

    @Test
    fun contentFingerprintIsCanonicalAcrossArabicPersianVariants() {
        val fp1 = TextNormalizer.contentFingerprint("com.shop", "كُد تخفيف ۵۰٪", "ارسال رايگان")
        val fp2 = TextNormalizer.contentFingerprint("com.shop", "کد تخفیف 50%", "ارسال رایگان")
        val fp3 = TextNormalizer.contentFingerprint("com.other", "کد تخفیف 50%", "ارسال رایگان")

        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fp3)
    }
}

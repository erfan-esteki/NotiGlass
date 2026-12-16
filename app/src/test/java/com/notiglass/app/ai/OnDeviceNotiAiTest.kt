package com.notiglass.app.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryWeightStore : FeatureWeightStore {
    val weights = LinkedHashMap<String, Float>()

    override fun getAllFeatureWeights(): Map<String, Float> = HashMap(weights)

    override fun upsertFeatureWeights(updates: Map<String, Float>) {
        weights.putAll(updates)
    }

    override fun deleteFeatureWeights(keys: Collection<String>) {
        keys.forEach { weights.remove(it) }
    }

    override fun pruneFeatureWeights(maxFeatures: Int): Boolean {
        if (weights.size <= maxFeatures) return false
        val iterator = weights.keys.iterator()
        while (weights.size > maxFeatures && iterator.hasNext()) {
            iterator.next()
            iterator.remove()
        }
        return true
    }
}

class OnDeviceNotiAiTest {

    @Test
    fun separatesPromoFromImportantDeliveryWithinSameApp() {
        val ai = OnDeviceNotiAi(InMemoryWeightStore())
        ai.preloadCache()

        val promo = ai.classify(
            packageName = "com.digikala.app",
            channelId = "promo_campaign",
            category = "promo",
            title = "جشنواره فروش ویژه ۵۰٪ تخفیف 🔥",
            text = "فقط امروز کد تخفیف ویژه و ارسال رایگان برای خرید اول",
            sensitivityThreshold = 0.58f
        )
        val delivery = ai.classify(
            packageName = "com.digikala.app",
            channelId = "order_status",
            category = "msg",
            title = "سفارش شما تحویل پیک شد",
            text = "کد تایید تحویل مرسوله: 482910 — راننده تا ۱۰ دقیقه دیگر می‌رسد",
            sensitivityThreshold = 0.58f
        )

        assertTrue("Expected promo to be flagged as junk, score=${promo.junkProbability}", promo.isJunk)
        assertFalse("Expected delivery OTP to be kept, score=${delivery.junkProbability}", delivery.isJunk)
    }

    @Test
    fun errorDrivenLearningAdaptsUnseenPatternAndPersistsWeights() {
        val store = InMemoryWeightStore()
        val ai = OnDeviceNotiAi(store)
        ai.preloadCache()

        val pkg = "com.custom.courier"
        val title = "Weekend bundle alert"
        val text = "Curated bundle digest for Saturday morning"

        ai.learnFromFeedback(
            packageName = pkg,
            channelId = "digest_feed",
            category = "",
            title = title,
            text = text,
            shouldBeJunk = true,
            sensitivityThreshold = 0.58f
        )

        val afterJunkLearn = ai.classify(
            packageName = pkg,
            channelId = "digest_feed",
            category = "",
            title = title,
            text = text,
            sensitivityThreshold = 0.58f
        )
        assertTrue(afterJunkLearn.isJunk)
        assertTrue(store.weights.isNotEmpty())

        ai.learnFromFeedback(
            packageName = pkg,
            channelId = "digest_feed",
            category = "",
            title = title,
            text = text,
            shouldBeJunk = false,
            sensitivityThreshold = 0.58f
        )

        val afterKeepLearn = ai.classify(
            packageName = pkg,
            channelId = "digest_feed",
            category = "",
            title = title,
            text = text,
            sensitivityThreshold = 0.58f
        )
        assertFalse(afterKeepLearn.isJunk)
    }

    @Test
    fun genericChannelLearningIsDampenedToAvoidPoisoning() {
        val storeUnderscore = InMemoryWeightStore()
        val aiUnderscore = OnDeviceNotiAi(storeUnderscore)
        aiUnderscore.preloadCache()
        aiUnderscore.learnFromFeedback(
            packageName = "com.bank.app",
            channelId = "fcm_default",
            category = "",
            title = "Weekly flyer",
            text = "Catalog brochure",
            shouldBeJunk = true
        )
        val genericUnderscoreWeight = storeUnderscore.weights["ch:com.bank.app:fcm_default"] ?: 0f

        val storeHyphen = InMemoryWeightStore()
        val aiHyphen = OnDeviceNotiAi(storeHyphen)
        aiHyphen.preloadCache()
        aiHyphen.learnFromFeedback(
            packageName = "com.bank.app",
            channelId = "fcm-default",
            category = "",
            title = "Weekly flyer",
            text = "Catalog brochure",
            shouldBeJunk = true
        )
        val genericHyphenWeight = storeHyphen.weights["ch:com.bank.app:fcm-default"] ?: 0f

        val storeSpecific = InMemoryWeightStore()
        val aiSpecific = OnDeviceNotiAi(storeSpecific)
        aiSpecific.preloadCache()
        aiSpecific.learnFromFeedback(
            packageName = "com.bank.app",
            channelId = "loyalty_digest",
            category = "",
            title = "Weekly flyer",
            text = "Catalog brochure",
            shouldBeJunk = true
        )
        val specificWeight = storeSpecific.weights["ch:com.bank.app:loyalty_digest"] ?: 0f

        assertTrue(
            "Expected specific channel weight ($specificWeight) > generic underscore weight ($genericUnderscoreWeight)",
            specificWeight > genericUnderscoreWeight
        )
        assertTrue(
            "Expected specific channel weight ($specificWeight) > generic hyphen weight ($genericHyphenWeight)",
            specificWeight > genericHyphenWeight
        )
    }
}

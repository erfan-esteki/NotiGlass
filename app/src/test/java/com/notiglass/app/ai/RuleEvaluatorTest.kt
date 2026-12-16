package com.notiglass.app.ai

import com.notiglass.app.data.AppFilterMode
import com.notiglass.app.data.AppPolicy
import com.notiglass.app.data.FilterRule
import com.notiglass.app.data.NotificationDecision
import com.notiglass.app.data.RuleAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RuleEvaluatorTest {

    @Test
    fun appAlwaysKeepOverridesCleanRules() {
        val policies = mapOf(
            "com.bank.app" to AppPolicy("com.bank.app", "Bank", AppFilterMode.ALWAYS_KEEP)
        )
        val rules = listOf(
            FilterRule(id = 1, name = "Clean promo", keyword = "discount", action = RuleAction.CLEAN)
        )

        val result = RuleEvaluator.evaluate(
            packageName = "com.bank.app",
            title = "Special discount",
            text = "Get 20% off",
            appPolicies = policies,
            rules = rules
        )

        assertNotNull(result)
        assertEquals(NotificationDecision.KEPT, result!!.decision)
        assertEquals(RuleEvaluator.REASON_APP_ALWAYS_KEEP, result.reasonCode)
    }

    @Test
    fun keepRuleBeatsCleanRuleAndAlwaysCleanAppPolicy() {
        val policies = mapOf(
            "com.shop.app" to AppPolicy("com.shop.app", "Shop", AppFilterMode.ALWAYS_CLEAN)
        )
        val rules = listOf(
            FilterRule(id = 1, name = "Clean shop promo", packageName = "com.shop.app", keyword = "کد", action = RuleAction.CLEAN),
            FilterRule(id = 2, name = "Keep delivery OTP", packageName = "com.shop.app", keyword = "کد تایید", action = RuleAction.KEEP)
        )

        val result = RuleEvaluator.evaluate(
            packageName = "com.shop.app",
            title = "تحویل بسته",
            text = "كُد تایید: ۴۸۲۹۱۰",
            appPolicies = policies,
            rules = rules
        )

        assertNotNull(result)
        assertEquals(NotificationDecision.KEPT, result!!.decision)
        assertEquals(RuleEvaluator.REASON_RULE_KEEP, result.reasonCode)
    }

    @Test
    fun disabledAndBlankRulesAreIgnoredSafely() {
        val rules = listOf(
            FilterRule(id = 1, name = "Blank invalid", packageName = "", keyword = "", action = RuleAction.CLEAN, enabled = true),
            FilterRule(id = 2, name = "Disabled rule", packageName = "", keyword = "sale", action = RuleAction.CLEAN, enabled = false)
        )

        val result = RuleEvaluator.evaluate(
            packageName = "com.shop.app",
            title = "Flash Sale",
            text = "50% off",
            appPolicies = emptyMap(),
            rules = rules
        )

        assertNull(result)
    }

    @Test
    fun cleanRuleAndAppAlwaysCleanApplyWhenNoKeepRuleMatches() {
        val policies = mapOf(
            "com.ads.app" to AppPolicy("com.ads.app", "AdsApp", AppFilterMode.ALWAYS_CLEAN)
        )
        val rules = listOf(
            FilterRule(id = 1, name = "Drop newsletters", keyword = "newsletter", action = RuleAction.CLEAN)
        )

        val ruleMatch = RuleEvaluator.evaluate(
            packageName = "com.news.app",
            title = "Weekly Newsletter",
            text = "Trending stories",
            appPolicies = policies,
            rules = rules
        )
        assertEquals(NotificationDecision.CLEANED, ruleMatch?.decision)
        assertEquals(RuleEvaluator.REASON_RULE_CLEAN, ruleMatch?.reasonCode)

        val policyMatch = RuleEvaluator.evaluate(
            packageName = "com.ads.app",
            title = "Regular update",
            text = "Check this out",
            appPolicies = policies,
            rules = rules
        )
        assertEquals(NotificationDecision.CLEANED, policyMatch?.decision)
        assertEquals(RuleEvaluator.REASON_APP_ALWAYS_CLEAN, policyMatch?.reasonCode)
    }
}

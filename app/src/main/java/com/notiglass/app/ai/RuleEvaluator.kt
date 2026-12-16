package com.notiglass.app.ai

import com.notiglass.app.data.AppFilterMode
import com.notiglass.app.data.AppPolicy
import com.notiglass.app.data.FilterRule
import com.notiglass.app.data.NotificationDecision
import com.notiglass.app.data.RuleAction
import com.notiglass.app.data.RuleMatchResult

/**
 * Deterministic rule & per-app policy evaluator executed before the AI classifier.
 *
 * Precedence order (safety-first so important notifications are never lost):
 * 1. Per-app ALWAYS_KEEP policy
 * 2. Enabled KEEP keyword/app rules
 * 3. Enabled CLEAN keyword/app rules
 * 4. Per-app ALWAYS_CLEAN policy
 * 5. null -> fall through to OnDeviceNotiAi
 */
object RuleEvaluator {

    const val REASON_APP_ALWAYS_KEEP = "rule_app_always_keep"
    const val REASON_RULE_KEEP = "rule_keyword_keep"
    const val REASON_RULE_CLEAN = "rule_keyword_clean"
    const val REASON_APP_ALWAYS_CLEAN = "rule_app_always_clean"

    fun evaluate(
        packageName: String,
        title: String,
        text: String,
        appPolicies: Map<String, AppPolicy>,
        rules: List<FilterRule>
    ): RuleMatchResult? {
        val policy = appPolicies[packageName]
        if (policy != null && policy.mode == AppFilterMode.ALWAYS_KEEP) {
            return RuleMatchResult(
                decision = NotificationDecision.KEPT,
                reasonCode = REASON_APP_ALWAYS_KEEP,
                ruleLabel = policy.appName.ifBlank { packageName }
            )
        }

        val normalizedBody = TextNormalizer.normalize("$title $text")

        val keepMatch = findMatchingRule(
            rules = rules,
            targetAction = RuleAction.KEEP,
            packageName = packageName,
            normalizedBody = normalizedBody
        )
        if (keepMatch != null) {
            return RuleMatchResult(
                decision = NotificationDecision.KEPT,
                reasonCode = REASON_RULE_KEEP,
                ruleLabel = keepMatch.name.ifBlank {
                    keepMatch.keyword.ifBlank { keepMatch.appName.ifBlank { packageName } }
                }
            )
        }

        val cleanMatch = findMatchingRule(
            rules = rules,
            targetAction = RuleAction.CLEAN,
            packageName = packageName,
            normalizedBody = normalizedBody
        )
        if (cleanMatch != null) {
            return RuleMatchResult(
                decision = NotificationDecision.CLEANED,
                reasonCode = REASON_RULE_CLEAN,
                ruleLabel = cleanMatch.name.ifBlank {
                    cleanMatch.keyword.ifBlank { cleanMatch.appName.ifBlank { packageName } }
                }
            )
        }

        if (policy != null && policy.mode == AppFilterMode.ALWAYS_CLEAN) {
            return RuleMatchResult(
                decision = NotificationDecision.CLEANED,
                reasonCode = REASON_APP_ALWAYS_CLEAN,
                ruleLabel = policy.appName.ifBlank { packageName }
            )
        }

        return null
    }

    private fun findMatchingRule(
        rules: List<FilterRule>,
        targetAction: RuleAction,
        packageName: String,
        normalizedBody: String
    ): FilterRule? {
        for (rule in rules) {
            if (!rule.enabled || rule.action != targetAction) continue

            val targetPkg = rule.packageName.trim()
            val normKeyword = TextNormalizer.normalize(rule.keyword)

            // Guard against blank catch-all rules
            if (targetPkg.isEmpty() && normKeyword.isEmpty()) continue

            val packageMatches = targetPkg.isEmpty() || targetPkg == packageName
            if (!packageMatches) continue

            val keywordMatches = normKeyword.isEmpty() || normalizedBody.contains(normKeyword)
            if (keywordMatches) {
                return rule
            }
        }
        return null
    }
}

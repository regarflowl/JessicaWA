package com.wmods.wppenhacer.jessicawa.automation

import com.wmods.wppenhacer.jessicawa.profiles.PrivacyProfileScheduler
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Isolated rule-based Auto-Reply engine supporting EXACT, CONTAINS, REGEX matching,
 * contact/group scoping, active hours, and strict per-contact anti-spam cooldowns.
 */
object AutoReplyEngine {

    const val PREF_AUTOREPLY_ENABLED = "jessicawa_autoreply_enabled"
    const val PREF_AUTOREPLY_RULES_JSON = "jessicawa_autoreply_rules_json"
    const val MIN_COOLDOWN_SECONDS = 30

    enum class MatchType {
        EXACT,
        CONTAINS,
        REGEX
    }

    enum class TargetScope {
        ALL,
        CONTACTS_ONLY,
        GROUPS_ONLY
    }

    data class AutoReplyRule(
        val id: String,
        val enabled: Boolean = true,
        val pattern: String,
        val matchType: MatchType = MatchType.CONTAINS,
        val replyText: String,
        val scope: TargetScope = TargetScope.CONTACTS_ONLY,
        val activeStartHour: Int = 0,
        val activeEndHour: Int = 0,
        val cooldownSeconds: Int = 120
    )

    fun evaluate(
        rules: List<AutoReplyRule>,
        incomingText: String,
        senderKey: String,
        isGroup: Boolean,
        nowMillis: Long,
        nowHour: Int,
        nowMinute: Int,
        lastRepliedBySender: MutableMap<String, Long>
    ): AutoReplyRule? {
        val text = incomingText.trim()
        if (text.isEmpty() || senderKey.isBlank()) return null

        for (rule in rules) {
            if (!rule.enabled || rule.pattern.isBlank() || rule.replyText.isBlank()) continue
            if (!matchesScope(rule.scope, isGroup)) continue
            if (!isWithinActiveHours(rule, nowHour, nowMinute)) continue
            if (!matchesPattern(text, rule.pattern, rule.matchType)) continue

            val effectiveCooldownMs = rule.cooldownSeconds.coerceAtLeast(MIN_COOLDOWN_SECONDS) * 1000L
            val cooldownKey = "${rule.id}|$senderKey"
            val lastSent = lastRepliedBySender[cooldownKey] ?: 0L
            if (nowMillis - lastSent < effectiveCooldownMs) continue

            lastRepliedBySender[cooldownKey] = nowMillis
            return rule
        }
        return null
    }

    fun matchesPattern(text: String, pattern: String, matchType: MatchType): Boolean {
        val normalizedText = text.trim()
        val normalizedPattern = pattern.trim()
        return when (matchType) {
            MatchType.EXACT -> normalizedText.equals(normalizedPattern, ignoreCase = true)
            MatchType.CONTAINS -> normalizedText.lowercase(Locale.ROOT)
                .contains(normalizedPattern.lowercase(Locale.ROOT))
            MatchType.REGEX -> runCatching {
                Regex(normalizedPattern, RegexOption.IGNORE_CASE).containsMatchIn(normalizedText)
            }.getOrDefault(false)
        }
    }

    private fun matchesScope(scope: TargetScope, isGroup: Boolean): Boolean = when (scope) {
        TargetScope.ALL -> true
        TargetScope.CONTACTS_ONLY -> !isGroup
        TargetScope.GROUPS_ONLY -> isGroup
    }

    private fun isWithinActiveHours(rule: AutoReplyRule, nowHour: Int, nowMinute: Int): Boolean {
        if (rule.activeStartHour == rule.activeEndHour) return true // 24/7
        return PrivacyProfileScheduler.isInsideWindow(
            nowHour = nowHour,
            nowMinute = nowMinute,
            startHour = rule.activeStartHour,
            startMinute = 0,
            endHour = rule.activeEndHour,
            endMinute = 0
        )
    }

    fun serializeRules(rules: List<AutoReplyRule>): String {
        val arr = JSONArray()
        for (r in rules) {
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("enabled", r.enabled)
                    .put("pattern", r.pattern)
                    .put("matchType", r.matchType.name)
                    .put("replyText", r.replyText)
                    .put("scope", r.scope.name)
                    .put("activeStartHour", r.activeStartHour)
                    .put("activeEndHour", r.activeEndHour)
                    .put("cooldownSeconds", r.cooldownSeconds.coerceAtLeast(MIN_COOLDOWN_SECONDS))
            )
        }
        return arr.toString()
    }

    fun parseRules(raw: String?): List<AutoReplyRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<AutoReplyRule>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val matchType = runCatching {
                    MatchType.valueOf(obj.optString("matchType", MatchType.CONTAINS.name))
                }.getOrDefault(MatchType.CONTAINS)
                val scope = runCatching {
                    TargetScope.valueOf(obj.optString("scope", TargetScope.CONTACTS_ONLY.name))
                }.getOrDefault(TargetScope.CONTACTS_ONLY)
                list.add(
                    AutoReplyRule(
                        id = obj.optString("id", "rule_$i"),
                        enabled = obj.optBoolean("enabled", true),
                        pattern = obj.optString("pattern", ""),
                        matchType = matchType,
                        replyText = obj.optString("replyText", ""),
                        scope = scope,
                        activeStartHour = obj.optInt("activeStartHour", 0),
                        activeEndHour = obj.optInt("activeEndHour", 0),
                        cooldownSeconds = obj.optInt("cooldownSeconds", 120).coerceAtLeast(MIN_COOLDOWN_SECONDS)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }
}

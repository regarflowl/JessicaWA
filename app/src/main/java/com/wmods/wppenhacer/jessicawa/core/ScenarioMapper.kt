package com.wmods.wppenhacer.jessicawa.core

import androidx.annotation.ColorRes
import com.wmods.wppenhacer.R
import com.wmods.wppenhacer.model.SearchableFeature

/**
 * Maps legacy WaEnhancer feature categories into JessicaWA's scenario-based pillars:
 * Privacy, Appearance, Productivity, Diagnostics.
 */
object ScenarioMapper {

    enum class Scenario(
        val displayName: String,
        @ColorRes val textColorRes: Int,
        @ColorRes val badgeBgRes: Int,
        val searchTokens: List<String>
    ) {
        PRIVACY(
            displayName = "Privacy",
            textColorRes = R.color.accent_cobalt,
            badgeBgRes = R.color.accent_cobalt_tint,
            searchTokens = listOf("privacy", "privasi", "stealth", "ghost")
        ),
        APPEARANCE(
            displayName = "Appearance",
            textColorRes = R.color.primary_accessible,
            badgeBgRes = R.color.primary_tint_soft,
            searchTokens = listOf("appearance", "tampilan", "theme", "ui", "customization")
        ),
        PRODUCTIVITY(
            displayName = "Productivity",
            textColorRes = R.color.status_active,
            badgeBgRes = R.color.status_active_tint,
            searchTokens = listOf("productivity", "produktivitas", "media", "chat", "general", "preset")
        ),
        DIAGNOSTICS(
            displayName = "Diagnostics",
            textColorRes = R.color.obsidian_ink,
            badgeBgRes = R.color.surface_container_subtle,
            searchTokens = listOf("diagnostics", "diagnostik", "debug", "logs", "health", "version")
        )
    }

    private val diagnosticsKeys = setOf(
        "enablelogs",
        "bypass_version_check",
        "disable_expiration",
        "update_check",
        "bootloader_spoofer_custom",
        "force_restore_backup_feature"
    )

    fun resolve(key: String?, category: SearchableFeature.Category): Scenario {
        if (key != null && key in diagnosticsKeys) return Scenario.DIAGNOSTICS
        return when (category) {
            SearchableFeature.Category.PRIVACY -> Scenario.PRIVACY
            SearchableFeature.Category.CUSTOMIZATION -> Scenario.APPEARANCE
            SearchableFeature.Category.HOME_ACTIONS -> Scenario.DIAGNOSTICS
            SearchableFeature.Category.GENERAL,
            SearchableFeature.Category.GENERAL_HOME,
            SearchableFeature.Category.GENERAL_HOMESCREEN,
            SearchableFeature.Category.GENERAL_CONVERSATION,
            SearchableFeature.Category.MEDIA,
            SearchableFeature.Category.RECORDINGS -> Scenario.PRODUCTIVITY
        }
    }
}

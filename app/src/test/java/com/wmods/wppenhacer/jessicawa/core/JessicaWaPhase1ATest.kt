package com.wmods.wppenhacer.jessicawa.core

import com.wmods.wppenhacer.model.SearchableFeature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JessicaWaPhase1ATest {

    @Test
    fun riskRegistryClassifiesKnownAndDefaultKeys() {
        assertEquals(
            FeatureRiskRegistry.RiskTier.HIGH_RISK,
            FeatureRiskRegistry.resolve("bootloader_spoofer_custom").tier
        )
        assertEquals(
            FeatureRiskRegistry.RiskTier.HIGH_RISK,
            FeatureRiskRegistry.resolve("hidereceipt").tier
        )
        assertEquals(
            FeatureRiskRegistry.RiskTier.MODERATE,
            FeatureRiskRegistry.resolve("hideread").tier
        )
        assertEquals(
            FeatureRiskRegistry.RiskTier.SAFE,
            FeatureRiskRegistry.resolve("bubble_color").tier
        )
        assertEquals(
            FeatureRiskRegistry.RiskTier.SAFE,
            FeatureRiskRegistry.resolve("unknown_ui_key").tier
        )
    }

    @Test
    fun scenarioMapperRoutesKeysIntoFourPillars() {
        assertEquals(
            ScenarioMapper.Scenario.PRIVACY,
            ScenarioMapper.resolve("hideread", SearchableFeature.Category.PRIVACY)
        )
        assertEquals(
            ScenarioMapper.Scenario.APPEARANCE,
            ScenarioMapper.resolve("bubble_color", SearchableFeature.Category.CUSTOMIZATION)
        )
        assertEquals(
            ScenarioMapper.Scenario.PRODUCTIVITY,
            ScenarioMapper.resolve("copystatus", SearchableFeature.Category.GENERAL)
        )
        assertEquals(
            ScenarioMapper.Scenario.DIAGNOSTICS,
            ScenarioMapper.resolve("enablelogs", SearchableFeature.Category.GENERAL_HOME)
        )
    }

    @Test
    fun searchableFeatureMatchesRiskAndScenarioQueries() {
        val feature = SearchableFeature(
            key = "hidereceipt",
            title = "Hide delivery receipt",
            summary = "Blocks double ticks",
            category = SearchableFeature.Category.PRIVACY,
            fragmentType = SearchableFeature.FragmentType.PRIVACY
        )
        assertTrue(feature.matches("high risk"))
        assertTrue(feature.matches("privacy"))
        assertFalse(feature.matches("appearance"))
    }

    @Test
    fun presetConfigExcludesSensitiveKeysAndRoundTripsQr() {
        val source: Map<String, Any> = mapOf(
            "hideread" to true,
            "primary_color" to -1943500,
            "hidetabs" to setOf("STATUS", "CALLS"),
            "thememode" to "1",
            "api_key" to "sk-secret-should-not-export",
            "bootloader_spoofer_custom" to true,
            "wallpaper_file" to "/sdcard/private.jpg",
            "custom_privacy_628123456" to "{\"HideSeen\":true}"
        )

        val json = PresetConfigManager.exportToJson(
            source = source,
            name = "Work Minimal",
            sections = setOf(
                PresetConfigManager.Section.PRIVACY,
                PresetConfigManager.Section.APPEARANCE
            ),
            nowMillis = 1735000000000L
        )

        val parsedFromJson = PresetConfigManager.parseBundle(json)
        assertEquals("Work Minimal", parsedFromJson.name)
        assertEquals(true, parsedFromJson.values["hideread"])
        assertEquals(-1943500, parsedFromJson.values["primary_color"])
        assertEquals(setOf("STATUS", "CALLS"), parsedFromJson.values["hidetabs"])
        assertEquals("1", parsedFromJson.values["thememode"])
        assertFalse(parsedFromJson.values.containsKey("api_key"))
        assertFalse(parsedFromJson.values.containsKey("bootloader_spoofer_custom"))
        assertFalse(parsedFromJson.values.containsKey("wallpaper_file"))
        assertFalse(parsedFromJson.values.containsKey("custom_privacy_628123456"))

        val qrPayload = PresetConfigManager.encodeForQr(json)
        assertTrue(qrPayload.startsWith(PresetConfigManager.QR_PREFIX))
        val parsedFromQr = PresetConfigManager.parseBundle(qrPayload)
        assertEquals(parsedFromJson.name, parsedFromQr.name)
        assertEquals(parsedFromJson.values, parsedFromQr.values)
    }
}

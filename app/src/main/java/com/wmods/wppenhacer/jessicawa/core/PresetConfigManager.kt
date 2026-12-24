package com.wmods.wppenhacer.jessicawa.core

import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Exports and imports portable JessicaWA preset bundles (Privacy + Appearance settings)
 * as JSON or compact QR-ready payloads (`JWA1:...`), strictly excluding sensitive keys/tokens.
 */
object PresetConfigManager {

    const val SCHEMA_VERSION = "jessicawa_preset_v1"
    const val QR_PREFIX = "JWA1:"
    const val MAX_QR_PAYLOAD_LENGTH = 2200

    enum class Section(val id: String) {
        PRIVACY("privacy"),
        APPEARANCE("appearance")
    }

    data class PresetBundle(
        val name: String,
        val createdAt: Long,
        val sections: Set<Section>,
        val values: Map<String, Any>
    )

    val PRIVACY_KEYS: Set<String> = setOf(
        "typearchive",
        "show_freezeLastSeen",
        "ghostmode",
        "always_online",
        "lockedchats_enhancer",
        "custom_privacy_type",
        "freezelastseen",
        "hideread",
        "hide_seen_view",
        "blueonreply",
        "hideread_group",
        "hidereceipt",
        "hidereceipt_unknown",
        "ghostmode_t",
        "ghostmode_r",
        "hideonceseen",
        "hideaudioseen",
        "viewonce",
        "seentick",
        "hidestatusview",
        "call_info",
        "call_privacy",
        "call_type",
        "call_block_notification_enabled",
        "dndmode",
        "antirevoke",
        "antirevokestatus",
        "showeditmessage"
    )

    val APPEARANCE_KEYS: Set<String> = setOf(
        "thememode",
        "wae_color_mode",
        "wae_color_preset",
        "changecolor",
        "changecolor_mode",
        "primary_color",
        "background_color",
        "text_color",
        "wallpaper",
        "wallpaper_alpha",
        "wallpaper_alpha_toolbar",
        "wallpaper_alpha_navigation",
        "hidetabs",
        "custom_filters",
        "change_dpi",
        "animation_list",
        "admin_grp",
        "floatingmenu",
        "animation_emojis",
        "bubble_color",
        "bubble_left",
        "bubble_right",
        "floating_bottom_bar",
        "native_floating_navigation",
        "igstatus",
        "oldstatus",
        "verticalstatus",
        "separategroups",
        "filtergroups",
        "ampm"
    )

    private val SENSITIVE_KEY_FRAGMENTS = listOf(
        "api_key",
        "apikey",
        "token",
        "secret",
        "password",
        "passwd",
        "keybox",
        "bootloader",
        "custom_privacy_",
        "contact",
        "phone",
        "jid",
        "recording",
        "file",
        "path",
        "transcript"
    )

    fun isSensitiveKey(key: String): Boolean {
        val lower = key.lowercase(Locale.ROOT)
        return SENSITIVE_KEY_FRAGMENTS.any { lower.contains(it) }
    }

    fun exportToJson(
        source: Map<String, *>,
        name: String,
        sections: Set<Section>,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val allowedKeys = buildSet {
            if (Section.PRIVACY in sections) addAll(PRIVACY_KEYS)
            if (Section.APPEARANCE in sections) addAll(APPEARANCE_KEYS)
        }

        val valuesObj = JSONObject()
        for ((key, rawValue) in source) {
            if (key !in allowedKeys || isSensitiveKey(key) || rawValue == null) continue
            val encoded = encodeValue(rawValue) ?: continue
            valuesObj.put(key, encoded)
        }

        val sectionsArr = JSONArray().apply {
            sections.map { it.id }.sorted().forEach { put(it) }
        }

        val root = JSONObject().apply {
            put("schema", SCHEMA_VERSION)
            put("name", name.trim().ifEmpty { "JessicaWA Preset" })
            put("createdAt", nowMillis)
            put("sections", sectionsArr)
            put("values", valuesObj)
        }
        return root.toString(2)
    }

    fun parseBundle(rawInput: String): PresetBundle {
        val trimmed = rawInput.trim()
        val jsonText = if (trimmed.startsWith(QR_PREFIX)) {
            decompressQrPayload(trimmed)
        } else {
            trimmed
        }

        val root = JSONObject(jsonText)
        val schema = root.optString("schema", "")
        require(schema == SCHEMA_VERSION) { "Unsupported preset schema: $schema" }

        val name = root.optString("name", "JessicaWA Preset").ifBlank { "JessicaWA Preset" }
        val createdAt = root.optLong("createdAt", 0L)
        val sectionsArr = root.optJSONArray("sections") ?: JSONArray()
        val sections = buildSet {
            for (i in 0 until sectionsArr.length()) {
                when (sectionsArr.optString(i)) {
                    Section.PRIVACY.id -> add(Section.PRIVACY)
                    Section.APPEARANCE.id -> add(Section.APPEARANCE)
                }
            }
        }

        val allowedKeys = PRIVACY_KEYS + APPEARANCE_KEYS
        val valuesObj = root.optJSONObject("values") ?: JSONObject()
        val parsedValues = LinkedHashMap<String, Any>()
        val keys = valuesObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key !in allowedKeys || isSensitiveKey(key)) continue
            val entry = valuesObj.optJSONObject(key) ?: continue
            val decoded = decodeValue(entry) ?: continue
            parsedValues[key] = decoded
        }

        return PresetBundle(
            name = name,
            createdAt = createdAt,
            sections = sections,
            values = parsedValues
        )
    }

    fun applyBundle(prefs: SharedPreferences, bundle: PresetBundle): Int {
        var applied = 0
        prefs.edit {
            for ((key, value) in bundle.values) {
                if (isSensitiveKey(key)) continue
                when (value) {
                    is Boolean -> {
                        putBoolean(key, value)
                        applied++
                    }
                    is Int -> {
                        putInt(key, value)
                        applied++
                    }
                    is Long -> {
                        putLong(key, value)
                        applied++
                    }
                    is Float -> {
                        putFloat(key, value)
                        applied++
                    }
                    is String -> {
                        putString(key, value)
                        applied++
                    }
                    is Set<*> -> {
                        putStringSet(key, value.filterIsInstance<String>().toSet())
                        applied++
                    }
                }
            }
        }
        return applied
    }

    fun encodeForQr(jsonText: String): String {
        val compact = JSONObject(jsonText).toString()
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { gzip ->
            gzip.write(compact.toByteArray(StandardCharsets.UTF_8))
        }
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
        return QR_PREFIX + b64
    }

    private fun decompressQrPayload(payload: String): String {
        val encoded = payload.removePrefix(QR_PREFIX).trim()
        val compressed = Base64.getUrlDecoder().decode(encoded)
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
            return gzip.readBytes().toString(StandardCharsets.UTF_8)
        }
    }

    private fun encodeValue(value: Any): JSONObject? = when (value) {
        is Boolean -> JSONObject().put("t", "b").put("v", value)
        is Int -> JSONObject().put("t", "i").put("v", value)
        is Long -> JSONObject().put("t", "l").put("v", value)
        is Float -> JSONObject().put("t", "f").put("v", value.toDouble())
        is String -> JSONObject().put("t", "s").put("v", value)
        is Set<*> -> {
            val arr = JSONArray()
            value.filterIsInstance<String>().sorted().forEach { arr.put(it) }
            JSONObject().put("t", "ss").put("v", arr)
        }
        else -> null
    }

    private fun decodeValue(entry: JSONObject): Any? = when (entry.optString("t")) {
        "b" -> if (entry.has("v")) entry.optBoolean("v") else null
        "i" -> if (entry.has("v")) entry.optInt("v") else null
        "l" -> if (entry.has("v")) entry.optLong("v") else null
        "f" -> if (entry.has("v")) entry.optDouble("v").toFloat() else null
        "s" -> if (entry.has("v")) entry.optString("v") else null
        "ss" -> {
            val arr = entry.optJSONArray("v") ?: return null
            val set = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                set.add(arr.optString(i))
            }
            set
        }
        else -> null
    }
}

package com.wmods.wppenhacer.jessicawa.profiles

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.wmods.wppenhacer.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manages 1-Tap Privacy Profiles (Normal, Ghost Mode, Work Mode, Focus Mode + custom profiles)
 * by atomically applying existing upstream WaEnhancer privacy preference keys.
 */
object PrivacyProfileManager {

    const val PREF_ACTIVE_PROFILE = "jessicawa_active_profile"
    private const val PREF_CUSTOM_PROFILES = "jessicawa_custom_profiles_json"

    data class PrivacyProfile(
        val id: String,
        val name: String,
        val description: String,
        val builtIn: Boolean,
        val flags: Map<String, Boolean>
    )

    val NORMAL = PrivacyProfile(
        id = "normal",
        name = "Normal",
        description = "Standard WhatsApp visibility and receipts.",
        builtIn = true,
        flags = mapOf(
            "hideread" to false,
            "hideread_group" to false,
            "freezelastseen" to false,
            "ghostmode" to false,
            "ghostmode_t" to false,
            "ghostmode_r" to false,
            "hidestatusview" to false,
            "dndmode" to false
        )
    )

    val GHOST_MODE = PrivacyProfile(
        id = "ghost",
        name = "Ghost Mode",
        description = "Hide blue ticks, freeze last seen, hide typing & status views.",
        builtIn = true,
        flags = mapOf(
            "hideread" to true,
            "hideread_group" to true,
            "freezelastseen" to true,
            "ghostmode" to true,
            "ghostmode_t" to true,
            "ghostmode_r" to true,
            "hidestatusview" to true,
            "dndmode" to false
        )
    )

    val WORK_MODE = PrivacyProfile(
        id = "work",
        name = "Work Mode",
        description = "Hide group read receipts, typing indicator & status views; keep direct chats responsive.",
        builtIn = true,
        flags = mapOf(
            "hideread" to false,
            "hideread_group" to true,
            "freezelastseen" to false,
            "ghostmode" to false,
            "ghostmode_t" to true,
            "ghostmode_r" to false,
            "hidestatusview" to true,
            "dndmode" to false
        )
    )

    val FOCUS_MODE = PrivacyProfile(
        id = "focus",
        name = "Focus Mode",
        description = "Full DND with hidden receipts and frozen last seen for uninterrupted focus.",
        builtIn = true,
        flags = mapOf(
            "hideread" to true,
            "hideread_group" to true,
            "freezelastseen" to true,
            "ghostmode" to false,
            "ghostmode_t" to true,
            "ghostmode_r" to true,
            "hidestatusview" to true,
            "dndmode" to true
        )
    )

    val BUILT_IN_PROFILES: List<PrivacyProfile> = listOf(NORMAL, GHOST_MODE, WORK_MODE, FOCUS_MODE)

    fun getAllProfiles(context: Context): List<PrivacyProfile> {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val raw = prefs.getString(PREF_CUSTOM_PROFILES, null)
        return BUILT_IN_PROFILES + parseCustomProfiles(raw)
    }

    fun getActiveProfileId(context: Context): String =
        PreferenceManager.getDefaultSharedPreferences(context)
            .getString(PREF_ACTIVE_PROFILE, NORMAL.id) ?: NORMAL.id

    fun getActiveProfile(context: Context): PrivacyProfile {
        val activeId = getActiveProfileId(context)
        return getAllProfiles(context).firstOrNull { it.id == activeId } ?: NORMAL
    }

    fun applyProfile(context: Context, profileId: String): PrivacyProfile {
        val profile = getAllProfiles(context).firstOrNull { it.id == profileId } ?: NORMAL
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit {
            profile.flags.forEach { (key, value) -> putBoolean(key, value) }
            putString(PREF_ACTIVE_PROFILE, profile.id)
        }
        // Trigger live RemotePrefs invalidation in the WhatsApp process without forcing restart.
        context.applicationContext.sendBroadcast(
            Intent("${BuildConfig.APPLICATION_ID}.PREFS_CHANGED")
        )
        return profile
    }

    fun nextProfileId(currentId: String, profiles: List<PrivacyProfile> = BUILT_IN_PROFILES): String {
        if (profiles.isEmpty()) return NORMAL.id
        val idx = profiles.indexOfFirst { it.id == currentId }
        return profiles[(idx + 1) % profiles.size].id
    }

    fun cycleNextProfile(context: Context): PrivacyProfile {
        val profiles = getAllProfiles(context)
        val nextId = nextProfileId(getActiveProfileId(context), profiles)
        return applyProfile(context, nextId)
    }

    fun saveCustomProfile(context: Context, profile: PrivacyProfile) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val existing = parseCustomProfiles(prefs.getString(PREF_CUSTOM_PROFILES, null))
            .filterNot { it.id == profile.id }
            .plus(profile.copy(builtIn = false))
        prefs.edit {
            putString(PREF_CUSTOM_PROFILES, serializeCustomProfiles(existing))
        }
    }

    fun serializeCustomProfiles(profiles: List<PrivacyProfile>): String {
        val arr = JSONArray()
        for (p in profiles) {
            val flagsObj = JSONObject()
            p.flags.forEach { (k, v) -> flagsObj.put(k, v) }
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("description", p.description)
                    .put("flags", flagsObj)
            )
        }
        return arr.toString()
    }

    fun parseCustomProfiles(raw: String?): List<PrivacyProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val result = ArrayList<PrivacyProfile>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val flagsObj = obj.optJSONObject("flags") ?: JSONObject()
                val flags = LinkedHashMap<String, Boolean>()
                val keys = flagsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    flags[k] = flagsObj.optBoolean(k, false)
                }
                result.add(
                    PrivacyProfile(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        description = obj.optString("description"),
                        builtIn = false,
                        flags = flags
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }
}

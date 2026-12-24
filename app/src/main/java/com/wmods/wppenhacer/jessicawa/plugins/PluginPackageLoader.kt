package com.wmods.wppenhacer.jessicawa.plugins

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Loads `.jwaplugin` ZIP archives (`manifest.json` + entry JS) and provides built-in sample plugins.
 */
object PluginPackageLoader {

    const val PREF_INSTALLED_PLUGINS_JSON = "jessicawa_installed_plugins_json"

    val QUICK_SLASH_TOOLS: InstalledPlugin = InstalledPlugin(
        manifest = PluginManifest(
            id = "org.jessicawa.plugin.quicktools",
            name = "Quick Slash Tools",
            version = "1.0.0",
            author = "regarflowl",
            entry = "index.js",
            permissions = setOf(
                PluginManifest.PERM_CHAT_MODIFY_OUTGOING,
                PluginManifest.PERM_STORAGE_LOCAL,
                PluginManifest.PERM_UI_TOAST
            )
        ),
        scriptSource = """
            jwa.onSlashCommand("calc", function(args, ctx) {
              var expr = String(args || "").trim();
              if (!/^[0-9+\-*\/().\s]+$/.test(expr)) {
                jwa.toast("Invalid /calc expression");
                return { cancel: true };
              }
              try {
                var result = Function('"use strict"; return (' + expr + ')')();
                var formatted = String(result);
                return { text: expr + " = *" + formatted + "*" };
              } catch (e) {
                jwa.toast("Failed to evaluate expression");
                return { cancel: true };
              }
            });

            jwa.onSlashCommand("rek", function(args, ctx) {
              var bank = String(args || "bca").trim().toLowerCase() || "bca";
              var templates = {
                bca: "BCA 1234567890 a.n. JessicaWA User",
                mandiri: "Mandiri 0987654321 a.n. JessicaWA User"
              };
              if (!templates[bank]) {
                jwa.toast("Template '" + bank + "' not found");
                return { cancel: true };
              }
              return { text: "Transfer details:\n" + templates[bank] };
            });
        """.trimIndent(),
        enabled = true,
        builtIn = true
    )

    fun loadFromZipStream(inputStream: InputStream): InstalledPlugin {
        var manifestRaw: String? = null
        val files = HashMap<String, String>()
        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.substringAfterLast('/')
                    files[name] = zis.readBytes().decodeToString()
                    if (name == "manifest.json") {
                        manifestRaw = files[name]
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val manifest = PluginManifest.fromJson(
            requireNotNull(manifestRaw) { "Missing manifest.json in .jwaplugin archive" }
        )
        val entryFile = manifest.entry.substringAfterLast('/')
        val script = requireNotNull(files[entryFile]) { "Missing entry script '$entryFile' in .jwaplugin" }
        return InstalledPlugin(manifest = manifest, scriptSource = script, enabled = true, builtIn = false)
    }

    fun getAllPlugins(context: Context): List<InstalledPlugin> {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val stored = parseStoredPlugins(prefs.getString(PREF_INSTALLED_PLUGINS_JSON, null))
        val hasQuickTools = stored.any { it.manifest.id == QUICK_SLASH_TOOLS.manifest.id }
        return if (hasQuickTools) stored else listOf(QUICK_SLASH_TOOLS) + stored
    }

    fun savePlugin(context: Context, plugin: InstalledPlugin) {
        val all = getAllPlugins(context).filterNot { it.manifest.id == plugin.manifest.id } + plugin
        saveAll(context, all)
    }

    fun setPluginEnabled(context: Context, pluginId: String, enabled: Boolean) {
        val all = getAllPlugins(context).map {
            if (it.manifest.id == pluginId) it.copy(enabled = enabled) else it
        }
        saveAll(context, all)
    }

    fun removePlugin(context: Context, pluginId: String) {
        val all = getAllPlugins(context).filterNot { it.manifest.id == pluginId && !it.builtIn }
        saveAll(context, all)
    }

    private fun saveAll(context: Context, plugins: List<InstalledPlugin>) {
        PreferenceManager.getDefaultSharedPreferences(context).edit {
            putString(PREF_INSTALLED_PLUGINS_JSON, serializePlugins(plugins))
        }
    }

    fun serializePlugins(plugins: List<InstalledPlugin>): String {
        val arr = JSONArray()
        for (p in plugins) {
            arr.put(
                JSONObject()
                    .put("manifest", p.manifest.toJson())
                    .put("script", p.scriptSource)
                    .put("enabled", p.enabled)
                    .put("builtIn", p.builtIn)
            )
        }
        return arr.toString()
    }

    fun parseStoredPlugins(raw: String?): List<InstalledPlugin> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<InstalledPlugin>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val manifestObj = obj.optJSONObject("manifest") ?: continue
                val manifest = PluginManifest.fromJson(manifestObj.toString())
                val script = obj.optString("script", "")
                if (script.isBlank()) continue
                list.add(
                    InstalledPlugin(
                        manifest = manifest,
                        scriptSource = script,
                        enabled = obj.optBoolean("enabled", true),
                        builtIn = obj.optBoolean("builtIn", false)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }
}

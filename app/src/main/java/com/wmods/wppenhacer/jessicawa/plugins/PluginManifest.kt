package com.wmods.wppenhacer.jessicawa.plugins

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale

data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val entry: String = "index.js",
    val permissions: Set<String> = emptySet(),
    val allowedDomains: Set<String> = emptySet()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("version", version)
        .put("author", author)
        .put("entry", entry)
        .put("permissions", JSONArray(permissions.sorted()))
        .put("allowed_domains", JSONArray(allowedDomains.sorted()))

    companion object {
        const val PERM_CHAT_MODIFY_OUTGOING = "chat.modify_outgoing"
        const val PERM_CHAT_READ = "chat.read"
        const val PERM_CHAT_SEND = "chat.send"
        const val PERM_STORAGE_LOCAL = "storage.local"
        const val PERM_UI_TOAST = "ui.toast"
        const val PERM_NETWORK_HTTP = "network.http"

        fun fromJson(raw: String): PluginManifest {
            val obj = JSONObject(raw)
            val id = obj.optString("id").trim()
            val name = obj.optString("name").trim()
            require(id.isNotBlank() && name.isNotBlank()) { "Plugin manifest requires id and name" }

            val perms = LinkedHashSet<String>()
            obj.optJSONArray("permissions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val p = arr.optString(i).trim()
                    if (p.isNotEmpty()) perms.add(p)
                }
            }
            val domains = LinkedHashSet<String>()
            obj.optJSONArray("allowed_domains")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val d = arr.optString(i).trim().lowercase(Locale.ROOT)
                    if (d.isNotEmpty()) domains.add(d)
                }
            }

            return PluginManifest(
                id = id,
                name = name,
                version = obj.optString("version", "1.0.0"),
                author = obj.optString("author", "unknown"),
                entry = obj.optString("entry", "index.js").ifBlank { "index.js" },
                permissions = perms,
                allowedDomains = domains
            )
        }
    }
}

data class InstalledPlugin(
    val manifest: PluginManifest,
    val scriptSource: String,
    val enabled: Boolean = true,
    val builtIn: Boolean = false
)

/**
 * Enforces explicit granular manifest permissions and mandatory allowed_domains whitelist for HTTP.
 */
object PluginPermissionGate {

    fun hasPermission(manifest: PluginManifest, permission: String): Boolean =
        permission in manifest.permissions

    fun requirePermission(manifest: PluginManifest, permission: String) {
        if (!hasPermission(manifest, permission)) {
            throw SecurityException("Plugin '${manifest.id}' denied permission '$permission'")
        }
    }

    fun isUrlAllowed(manifest: PluginManifest, url: String): Boolean {
        if (!hasPermission(manifest, PluginManifest.PERM_NETWORK_HTTP)) return false
        if (manifest.allowedDomains.isEmpty()) return false
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "https" && scheme != "http") return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false

        return manifest.allowedDomains.any { allowed ->
            host == allowed || host.endsWith(".$allowed")
        }
    }

    fun requireUrlAllowed(manifest: PluginManifest, url: String) {
        requirePermission(manifest, PluginManifest.PERM_NETWORK_HTTP)
        if (!isUrlAllowed(manifest, url)) {
            throw SecurityException("Plugin '${manifest.id}' blocked from accessing URL: $url")
        }
    }
}

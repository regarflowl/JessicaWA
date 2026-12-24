package com.wmods.wppenhacer.jessicawa.plugins

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit

/**
 * Fetches remote `plugins.json` registry entries and `.jwaplugin` ZIP archives
 * strictly inside the JessicaWA Manager process.
 */
object PluginStoreClient {

    const val DEFAULT_REGISTRY_URL =
        "https://raw.githubusercontent.com/regarflowl/JessicaWA/main/plugins.json"

    data class StoreEntry(
        val id: String,
        val name: String,
        val version: String,
        val author: String,
        val description: String,
        val downloadUrl: String
    )

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun fetchRegistry(registryUrl: String = DEFAULT_REGISTRY_URL): List<StoreEntry> {
        val req = Request.Builder().url(registryUrl).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            return parseRegistryJson(resp.body.string())
        }
    }

    fun parseRegistryJson(raw: String): List<StoreEntry> {
        val arr = JSONArray(raw)
        val out = ArrayList<StoreEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("download_url").trim()
            if (url.isBlank()) continue
            out.add(
                StoreEntry(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    version = obj.optString("version", "1.0.0"),
                    author = obj.optString("author", "community"),
                    description = obj.optString("description", ""),
                    downloadUrl = url
                )
            )
        }
        return out
    }

    fun downloadPlugin(downloadUrl: String): InstalledPlugin {
        val req = Request.Builder().url(downloadUrl).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val bytes = resp.body.bytes()
            return PluginPackageLoader.loadFromZipStream(ByteArrayInputStream(bytes))
        }
    }
}

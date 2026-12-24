package com.wmods.wppenhacer.jessicawa.plugins

import android.content.Context
import android.os.Bundle
import androidx.core.content.edit
import com.wmods.wppenhacer.jessicawa.bridge.JessicaWABridgeProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Manager-process IPC handlers for JessicaWA plugins.
 * All plugin HTTP calls and persistent per-plugin storage execute strictly inside JessicaWA Manager,
 * never inside the hooked WhatsApp process.
 */
object PluginBridgeHandler {

    const val METHOD_HTTP_FETCH = "plugin_http_fetch"
    const val METHOD_STORAGE_GET = "plugin_storage_get"
    const val METHOD_STORAGE_SET = "plugin_storage_set"

    const val KEY_PLUGIN_ID = "plugin_id"
    const val KEY_URL = "url"
    const val KEY_OPTIONS = "options"
    const val KEY_STORAGE_KEY = "storage_key"
    const val KEY_STORAGE_VAL = "storage_val"
    const val KEY_RESULT = "result"

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun registerAll() {
        JessicaWABridgeProvider.registerHandler(METHOD_HTTP_FETCH) { ctx, _, extras ->
            handleHttpFetch(ctx, extras)
        }
        JessicaWABridgeProvider.registerHandler(METHOD_STORAGE_GET) { ctx, _, extras ->
            handleStorageGet(ctx, extras)
        }
        JessicaWABridgeProvider.registerHandler(METHOD_STORAGE_SET) { ctx, _, extras ->
            handleStorageSet(ctx, extras)
        }
    }

    private fun handleHttpFetch(ctx: Context, extras: Bundle?): Bundle {
        val pluginId = extras?.getString(KEY_PLUGIN_ID).orEmpty()
        val url = extras?.getString(KEY_URL).orEmpty()
        val optionsRaw = extras?.getString(KEY_OPTIONS).orEmpty()

        val plugin = PluginPackageLoader.getAllPlugins(ctx).firstOrNull { it.manifest.id == pluginId }
        if (plugin == null || !plugin.enabled || !PluginPermissionGate.isUrlAllowed(plugin.manifest, url)) {
            return Bundle().apply {
                putString(KEY_RESULT, JSONObject().put("ok", false).put("status", 403).put("error", "Permission or domain denied").toString())
            }
        }

        val responseJson = runCatching {
            val opts = runCatching { JSONObject(optionsRaw) }.getOrDefault(JSONObject())
            val method = opts.optString("method", "GET").uppercase()
            val reqBuilder = Request.Builder().url(url)
            opts.optJSONObject("headers")?.let { headers ->
                val keys = headers.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    reqBuilder.addHeader(k, headers.optString(k))
                }
            }
            if (method == "POST" || method == "PUT") {
                val bodyStr = opts.optString("body", "")
                val contentType = opts.optString("contentType", "application/json; charset=utf-8").toMediaType()
                reqBuilder.method(method, bodyStr.toRequestBody(contentType))
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                JSONObject()
                    .put("ok", resp.isSuccessful)
                    .put("status", resp.code)
                    .put("body", resp.body.string().take(65_536))
                    .toString()
            }
        }.getOrElse { err ->
            JSONObject()
                .put("ok", false)
                .put("status", 0)
                .put("error", err.message.orEmpty())
                .toString()
        }

        return Bundle().apply { putString(KEY_RESULT, responseJson) }
    }

    private fun handleStorageGet(ctx: Context, extras: Bundle?): Bundle {
        val pluginId = extras?.getString(KEY_PLUGIN_ID).orEmpty().replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val key = extras?.getString(KEY_STORAGE_KEY).orEmpty()
        val value = ctx.getSharedPreferences("jwa_plugin_store_$pluginId", Context.MODE_PRIVATE)
            .getString(key, null)
        return Bundle().apply { putString(KEY_STORAGE_VAL, value) }
    }

    private fun handleStorageSet(ctx: Context, extras: Bundle?): Bundle {
        val pluginId = extras?.getString(KEY_PLUGIN_ID).orEmpty().replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val key = extras?.getString(KEY_STORAGE_KEY).orEmpty()
        val value = extras?.getString(KEY_STORAGE_VAL).orEmpty()
        ctx.getSharedPreferences("jwa_plugin_store_$pluginId", Context.MODE_PRIVATE).edit {
            putString(key, value)
        }
        return Bundle().apply { putBoolean(JessicaWABridgeProvider.KEY_OK, true) }
    }
}

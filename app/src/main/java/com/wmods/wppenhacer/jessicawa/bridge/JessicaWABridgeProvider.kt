package com.wmods.wppenhacer.jessicawa.bridge

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import androidx.core.content.edit
import androidx.core.net.toUri
import com.wmods.wppenhacer.BuildConfig

/**
 * Isolated Manager-process IPC provider for JessicaWA features.
 * Keeps upstream WaeIIFace.aidl untouched while enabling WhatsApp -> Manager sync and bridge calls.
 */
class JessicaWABridgeProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        return when (method) {
            METHOD_SYNC_HOOK_HEALTH -> {
                val json = extras?.getString(KEY_PAYLOAD) ?: return null
                ctx.getSharedPreferences(PREFS_BRIDGE, Context.MODE_PRIVATE).edit {
                    putString(KEY_HOOK_HEALTH_JSON, json)
                    putLong(KEY_HOOK_HEALTH_UPDATED_AT, System.currentTimeMillis())
                }
                Bundle().apply { putBoolean(KEY_OK, true) }
            }

            METHOD_GET_HOOK_HEALTH -> {
                val prefs = ctx.getSharedPreferences(PREFS_BRIDGE, Context.MODE_PRIVATE)
                Bundle().apply {
                    putString(KEY_PAYLOAD, prefs.getString(KEY_HOOK_HEALTH_JSON, null))
                    putLong(KEY_UPDATED_AT, prefs.getLong(KEY_HOOK_HEALTH_UPDATED_AT, 0L))
                }
            }

            METHOD_SET_SAFE_MODE -> {
                val enabled = extras?.getBoolean(KEY_SAFE_MODE, false) ?: false
                val reason = extras?.getString(KEY_REASON).orEmpty()
                ctx.getSharedPreferences(PREFS_BRIDGE, Context.MODE_PRIVATE).edit {
                    putBoolean(KEY_SAFE_MODE, enabled)
                    putString(KEY_REASON, reason)
                    putLong(KEY_SAFE_MODE_UPDATED_AT, System.currentTimeMillis())
                }
                Bundle().apply { putBoolean(KEY_OK, true) }
            }

            METHOD_GET_SAFE_MODE -> {
                val prefs = ctx.getSharedPreferences(PREFS_BRIDGE, Context.MODE_PRIVATE)
                Bundle().apply {
                    putBoolean(KEY_SAFE_MODE, prefs.getBoolean(KEY_SAFE_MODE, false))
                    putString(KEY_REASON, prefs.getString(KEY_REASON, ""))
                    putLong(KEY_UPDATED_AT, prefs.getLong(KEY_SAFE_MODE_UPDATED_AT, 0L))
                }
            }

            else -> {
                // Extensible hook point for Plugin/AI bridge handlers registered in Manager process.
                extraHandlers[method]?.invoke(ctx, arg, extras)
            }
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<String?>?,
        selection: String?,
        selectionArgs: Array<String?>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String = ""
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String?>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String?>?
    ): Int = 0

    companion object {
        val CONTENT_URI: Uri
            get() = "content://${BuildConfig.APPLICATION_ID}.jessicawa.bridge".toUri()

        const val PREFS_BRIDGE = "jessicawa_bridge_store"
        const val METHOD_SYNC_HOOK_HEALTH = "sync_hook_health"
        const val METHOD_GET_HOOK_HEALTH = "get_hook_health"
        const val METHOD_SET_SAFE_MODE = "set_safe_mode"
        const val METHOD_GET_SAFE_MODE = "get_safe_mode"

        const val KEY_OK = "ok"
        const val KEY_PAYLOAD = "payload"
        const val KEY_UPDATED_AT = "updated_at"
        const val KEY_SAFE_MODE = "safe_mode"
        const val KEY_REASON = "reason"

        private const val KEY_HOOK_HEALTH_JSON = "hook_health_json"
        private const val KEY_HOOK_HEALTH_UPDATED_AT = "hook_health_updated_at"
        private const val KEY_SAFE_MODE_UPDATED_AT = "safe_mode_updated_at"

        private val extraHandlers =
            java.util.concurrent.ConcurrentHashMap<String, (Context, String?, Bundle?) -> Bundle?>()

        fun registerHandler(
            method: String,
            handler: (Context, String?, Bundle?) -> Bundle?
        ) {
            extraHandlers[method] = handler
        }
    }
}

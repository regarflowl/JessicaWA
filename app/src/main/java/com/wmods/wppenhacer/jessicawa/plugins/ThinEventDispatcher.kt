package com.wmods.wppenhacer.jessicawa.plugins

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import com.wmods.wppenhacer.jessicawa.bridge.JessicaWABridgeProvider
import com.wmods.wppenhacer.xposed.core.WppCore
import com.wmods.wppenhacer.xposed.utils.Utils
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Central Thin Event Dispatcher inside the hooked WhatsApp process.
 * Bridges sync (<500ms) and async events to the QuickJS Sandbox and native JessicaWA slash handlers (e.g. AI Companion).
 */
object ThinEventDispatcher {

    fun interface NativeSlashHandler {
        fun handle(command: String, args: String, chatId: String): QuickJsSandbox.SlashResult?
    }

    private val nativeSlashHandlers = CopyOnWriteArrayList<NativeSlashHandler>()

    @Volatile
    private var sandbox: QuickJsSandbox? = null

    private val replyTimestamps = ArrayList<Long>()
    private const val MAX_REPLIES_PER_MINUTE = 5

    fun registerNativeSlashHandler(handler: NativeSlashHandler) {
        nativeSlashHandlers.add(handler)
    }

    fun initialize(context: Context, plugins: List<InstalledPlugin>) {
        val appCtx = context.applicationContext
        val bridge = object : QuickJsSandbox.HostBridge {
            override fun showToast(pluginId: String, text: String) {
                Utils.showToast(text, Toast.LENGTH_SHORT)
            }

            override fun storageGet(pluginId: String, key: String): String? = runCatching {
                val extras = Bundle().apply {
                    putString(PluginBridgeHandler.KEY_PLUGIN_ID, pluginId)
                    putString(PluginBridgeHandler.KEY_STORAGE_KEY, key)
                }
                appCtx.contentResolver.call(
                    JessicaWABridgeProvider.CONTENT_URI,
                    PluginBridgeHandler.METHOD_STORAGE_GET,
                    null,
                    extras
                )?.getString(PluginBridgeHandler.KEY_STORAGE_VAL)
            }.getOrNull()

            override fun storageSet(pluginId: String, key: String, value: String) {
                runCatching {
                    val extras = Bundle().apply {
                        putString(PluginBridgeHandler.KEY_PLUGIN_ID, pluginId)
                        putString(PluginBridgeHandler.KEY_STORAGE_KEY, key)
                        putString(PluginBridgeHandler.KEY_STORAGE_VAL, value)
                    }
                    appCtx.contentResolver.call(
                        JessicaWABridgeProvider.CONTENT_URI,
                        PluginBridgeHandler.METHOD_STORAGE_SET,
                        null,
                        extras
                    )
                }
            }

            override fun httpFetch(pluginId: String, url: String, optionsJson: String): String =
                runCatching {
                    val extras = Bundle().apply {
                        putString(PluginBridgeHandler.KEY_PLUGIN_ID, pluginId)
                        putString(PluginBridgeHandler.KEY_URL, url)
                        putString(PluginBridgeHandler.KEY_OPTIONS, optionsJson)
                    }
                    appCtx.contentResolver.call(
                        JessicaWABridgeProvider.CONTENT_URI,
                        PluginBridgeHandler.METHOD_HTTP_FETCH,
                        null,
                        extras
                    )?.getString(PluginBridgeHandler.KEY_RESULT)
                        ?: """{"ok":false,"status":0,"error":"Bridge unavailable"}"""
                }.getOrDefault("""{"ok":false,"status":0,"error":"Bridge error"}""")

            override fun sendReply(pluginId: String, chatId: String, text: String): Boolean {
                val clean = chatId.replace(Regex("\\D"), "")
                if (clean.isBlank() || text.isBlank()) return false
                if (!consumeReplyQuota()) return false
                WppCore.sendMessage(clean, text)
                return true
            }
        }

        val engine = sandbox ?: QuickJsSandbox(bridge).also { sandbox = it }
        engine.clearPlugins()
        plugins.forEach { engine.registerPlugin(it) }
    }

    @Synchronized
    private fun consumeReplyQuota(): Boolean {
        val now = System.currentTimeMillis()
        replyTimestamps.removeAll { now - it > 60_000L }
        if (replyTimestamps.size >= MAX_REPLIES_PER_MINUTE) return false
        replyTimestamps.add(now)
        return true
    }

    /**
     * Sync hook (<500ms) for outgoing text messages: handles `/cmd args` then `onBeforeSend`.
     */
    fun onOutgoingText(text: String, chatId: String): QuickJsSandbox.SlashResult {
        val trimmed = text.trim()
        if (trimmed.startsWith("/") && trimmed.length > 1) {
            val spaceIdx = trimmed.indexOf(' ')
            val cmd = if (spaceIdx > 0) trimmed.substring(1, spaceIdx) else trimmed.substring(1)
            val args = if (spaceIdx > 0) trimmed.substring(spaceIdx + 1).trim() else ""

            for (handler in nativeSlashHandlers) {
                val res = runCatching { handler.handle(cmd, args, chatId) }.getOrNull()
                if (res != null && res.handled) return res
            }

            val ctx = JSONObject().put("chatId", chatId)
            val slashRes = sandbox?.dispatchSlashCommand(cmd, args, ctx)
            if (slashRes != null && slashRes.handled) return slashRes
        }

        val ctx = JSONObject().put("chatId", chatId)
        return sandbox?.dispatchBeforeSend(text, ctx) ?: QuickJsSandbox.SlashResult(handled = false)
    }

    fun onMessageReceived(sender: String, chatId: String, text: String, isGroup: Boolean) {
        val payload = JSONObject()
            .put("sender", sender)
            .put("chatId", chatId)
            .put("text", text)
            .put("isGroup", isGroup)
        sandbox?.dispatchAsyncEvent("messageReceived", PluginManifest.PERM_CHAT_READ, payload)
    }

    fun onMessageRevoked(chatId: String, messageId: String, sender: String) {
        val payload = JSONObject()
            .put("chatId", chatId)
            .put("messageId", messageId)
            .put("sender", sender)
        sandbox?.dispatchAsyncEvent("messageRevoked", PluginManifest.PERM_CHAT_READ, payload)
    }

    fun onStatusViewed(senderJid: String, isMedia: Boolean, caption: String) {
        val payload = JSONObject()
            .put("sender", senderJid)
            .put("isMedia", isMedia)
            .put("caption", caption)
        sandbox?.dispatchAsyncEvent("statusViewed", PluginManifest.PERM_CHAT_READ, payload)
    }

    fun onChatOpened(chatId: String) {
        val payload = JSONObject().put("chatId", chatId)
        sandbox?.dispatchAsyncEvent("chatOpened", PluginManifest.PERM_CHAT_READ, payload)
    }
}

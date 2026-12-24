package com.wmods.wppenhacer.jessicawa.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.widget.Toast
import com.wmods.wppenhacer.jessicawa.bridge.JessicaWABridgeProvider
import com.wmods.wppenhacer.jessicawa.plugins.QuickJsSandbox
import com.wmods.wppenhacer.jessicawa.plugins.ThinEventDispatcher
import com.wmods.wppenhacer.xposed.core.Feature
import com.wmods.wppenhacer.xposed.core.WppCore
import com.wmods.wppenhacer.xposed.core.components.AlertDialogWpp
import com.wmods.wppenhacer.xposed.core.components.FMessageWpp
import com.wmods.wppenhacer.xposed.core.devkit.Unobfuscator
import com.wmods.wppenhacer.xposed.utils.Utils
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Isolated Xposed Feature for JessicaWA AI Companion (BYOK):
 * - `/sum [N]` summarizes recent messages in the active chat via Manager Bridge
 * - `/rewrite <tone> <draft>` rewrites draft text via Manager Bridge
 * - Voice Note transcript summarization helper
 *
 * Strictly zero direct network calls inside the WhatsApp process.
 */
class JessicaWaAiFeature(
    loader: ClassLoader,
    preferences: SharedPreferences
) : Feature(loader, preferences) {

    private val aiExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "JWA-AiBridgeClient").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val recentMessagesByChat = ConcurrentHashMap<String, ArrayDeque<String>>()

    override fun getPluginName(): String = "JessicaWA AI Companion"

    override fun doHook() {
        registerSlashCommands()
        bufferIncomingMessages()
    }

    private fun registerSlashCommands() {
        ThinEventDispatcher.registerNativeSlashHandler { command, args, chatId ->
            when (command.lowercase()) {
                "sum" -> {
                    val count = args.toIntOrNull()?.coerceIn(3, 40) ?: 20
                    triggerChatSummary(chatId, count)
                    QuickJsSandbox.SlashResult(handled = true, cancelled = true)
                }

                "rewrite" -> {
                    val parsed = AiPromptBuilder.parseRewriteArgs(args)
                    if (parsed == null) {
                        Utils.showToast("Usage: /rewrite <tone> <message>", Toast.LENGTH_SHORT)
                    } else {
                        triggerRewrite(chatId, parsed.first, parsed.second)
                    }
                    QuickJsSandbox.SlashResult(handled = true, cancelled = true)
                }

                else -> null
            }
        }
    }

    private fun bufferIncomingMessages() {
        val receiptMethod = Unobfuscator.loadReceiptMethod(classLoader)
        receiptMethod.hook {
            before {
                if (args[1] == null || args[3] == null) return@before
                val fMsg = FMessageWpp.Key(args[3]).fMessage ?: return@before
                val userJid = fMsg.key.remoteJid
                if (userJid.isStatus || userJid.isNewsletter) return@before
                val msg = fMsg.messageStr ?: return@before
                if (TextUtils.isEmpty(msg)) return@before

                val key = userJid.phoneNumber ?: return@before
                val queue = recentMessagesByChat.computeIfAbsent(key) { ArrayDeque() }
                synchronized(queue) {
                    queue.addLast(msg)
                    while (queue.size > 40) queue.removeFirst()
                }
            }
        }
    }

    private fun triggerChatSummary(chatId: String, count: Int) {
        val key = chatId.replace(Regex("\\D"), "")
        val messages = recentMessagesByChat[key]?.let { q ->
            synchronized(q) { q.toList().takeLast(count) }
        }.orEmpty()

        if (messages.isEmpty()) {
            Utils.showToast("No recent messages cached for this chat yet.", Toast.LENGTH_SHORT)
            return
        }

        Utils.showToast("Summarizing ${messages.size} messages…", Toast.LENGTH_SHORT)
        val prompt = AiPromptBuilder.buildSummaryPrompt(messages)
        callManagerAiAsync(prompt) { text ->
            showResultDialog("Chat Summary", text, allowSendToChatId = null)
        }
    }

    private fun triggerRewrite(chatId: String, tone: String, draft: String) {
        Utils.showToast("Rewriting ($tone)…", Toast.LENGTH_SHORT)
        val prompt = AiPromptBuilder.buildRewritePrompt(tone, draft)
        callManagerAiAsync(prompt) { rewritten ->
            val targetNumber = chatId.replace(Regex("\\D"), "").ifBlank { null }
            showResultDialog("Rewrite ($tone)", rewritten, allowSendToChatId = targetNumber)
        }
    }

    fun summarizeVoiceNoteTranscript(transcript: String) {
        if (transcript.isBlank()) return
        val prompt = AiPromptBuilder.buildVoiceNoteSummaryPrompt(transcript)
        callManagerAiAsync(prompt) { summary ->
            showResultDialog("Voice Note Summary", summary, allowSendToChatId = null)
        }
    }

    private fun callManagerAiAsync(prompt: String, onSuccess: (String) -> Unit) {
        aiExecutor.execute {
            val res = runCatching {
                val extras = Bundle().apply { putString(AiBridgeHandler.KEY_PROMPT, prompt) }
                Utils.application.contentResolver.call(
                    JessicaWABridgeProvider.CONTENT_URI,
                    AiBridgeHandler.METHOD_AI_COMPLETE,
                    null,
                    extras
                )
            }.getOrNull()

            if (res == null) {
                Utils.showToast("JessicaWA AI Bridge unavailable.", Toast.LENGTH_LONG)
                return@execute
            }

            if (res.getBoolean(AiBridgeHandler.KEY_OK, false)) {
                val text = res.getString(AiBridgeHandler.KEY_TEXT).orEmpty()
                if (text.isNotBlank()) {
                    mainHandler.post { onSuccess(text) }
                }
            } else {
                val err = res.getString(AiBridgeHandler.KEY_ERROR) ?: "AI request failed"
                Utils.showToast(err, Toast.LENGTH_LONG)
            }
        }
    }

    private fun showResultDialog(title: String, body: String, allowSendToChatId: String?) {
        val activity = WppCore.getCurrentActivity()
        if (activity == null) {
            Utils.showToast(body, Toast.LENGTH_LONG)
            return
        }
        runCatching {
            val dialog = AlertDialogWpp(activity)
                .setTitle("JessicaWA AI • $title")
                .setMessage(body)
                .setPositiveButton("Copy") { d, _ ->
                    val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("JessicaWA AI", body))
                    Utils.showToast("Copied to clipboard", Toast.LENGTH_SHORT)
                    d.dismiss()
                }
            if (!allowSendToChatId.isNullOrBlank()) {
                dialog.setNegativeButton("Send") { d, _ ->
                    WppCore.sendMessage(allowSendToChatId, body)
                    d.dismiss()
                }
            } else {
                dialog.setNegativeButton(activity.getString(android.R.string.ok), null)
            }
            dialog.show()
        }
    }
}

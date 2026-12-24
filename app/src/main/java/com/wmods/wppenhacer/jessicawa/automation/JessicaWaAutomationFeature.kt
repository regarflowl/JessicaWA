package com.wmods.wppenhacer.jessicawa.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Handler
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.wmods.wppenhacer.xposed.core.Feature
import com.wmods.wppenhacer.xposed.core.WppCore
import com.wmods.wppenhacer.xposed.core.components.FMessageWpp
import com.wmods.wppenhacer.xposed.core.devkit.Unobfuscator
import com.wmods.wppenhacer.xposed.utils.Utils
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/**
 * Isolated Xposed hook feature for JessicaWA Automation:
 * 1. Receives rate-limited scheduled message broadcasts from JessicaWA Manager.
 * 2. Evaluates Rule-Based Auto-Reply on incoming messages asynchronously.
 */
class JessicaWaAutomationFeature(
    loader: ClassLoader,
    preferences: SharedPreferences
) : Feature(loader, preferences) {

    private val lastRepliedMap = ConcurrentHashMap<String, Long>()

    @Volatile
    private var lastOutgoingSendAt = 0L

    override fun getPluginName(): String = "JessicaWA Automation"

    override fun doHook() {
        registerScheduledMessageReceiver()
        hookIncomingForAutoReply()
    }

    private fun registerScheduledMessageReceiver() {
        val filter = IntentFilter(MessageSchedulerDispatcher.ACTION_WPP_SEND_MESSAGE)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val number = intent.getStringExtra(MessageSchedulerDispatcher.EXTRA_NUMBER) ?: return
                val message = intent.getStringExtra(MessageSchedulerDispatcher.EXTRA_MESSAGE) ?: return
                sendRateLimited(number, message)
            }
        }
        ContextCompat.registerReceiver(
            Utils.application,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun hookIncomingForAutoReply() {
        val receiptMethod = Unobfuscator.loadReceiptMethod(classLoader)
        receiptMethod.hook {
            before {
                if (!xprefs.getBoolean(AutoReplyEngine.PREF_AUTOREPLY_ENABLED, false)) return@before
                if (args[4] == "sender" || args[1] == null || args[3] == null) return@before

                val fMsg = FMessageWpp.Key(args[3]).fMessage ?: return@before
                val userJid = fMsg.key.remoteJid
                if (userJid.isStatus || userJid.isNewsletter) return@before
                val number = userJid.phoneNumber ?: return@before
                val msg = fMsg.messageStr ?: return@before
                if (TextUtils.isEmpty(msg)) return@before

                val rulesJson = xprefs.getString(AutoReplyEngine.PREF_AUTOREPLY_RULES_JSON, null)
                if (rulesJson.isNullOrBlank()) return@before

                Utils.databaseExecutor.execute {
                    val rules = AutoReplyEngine.parseRules(rulesJson)
                    val cal = Calendar.getInstance()
                    val matched = AutoReplyEngine.evaluate(
                        rules = rules,
                        incomingText = msg,
                        senderKey = number,
                        isGroup = userJid.isGroup,
                        nowMillis = System.currentTimeMillis(),
                        nowHour = cal.get(Calendar.HOUR_OF_DAY),
                        nowMinute = cal.get(Calendar.MINUTE),
                        lastRepliedBySender = lastRepliedMap
                    ) ?: return@execute

                    Handler(Utils.application.mainLooper).post {
                        sendRateLimited(number, matched.replyText)
                    }
                }
            }
        }
    }

    @Synchronized
    private fun sendRateLimited(number: String, message: String) {
        val now = System.currentTimeMillis()
        if (now - lastOutgoingSendAt < 3_000L) return
        lastOutgoingSendAt = now
        val clean = number.replace(Regex("\\D"), "")
        if (clean.isNotBlank() && message.isNotBlank()) {
            WppCore.sendMessage(clean, message)
        }
    }
}

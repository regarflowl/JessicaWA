package com.wmods.wppenhacer.jessicawa.plugins

import android.content.SharedPreferences
import android.text.TextUtils
import com.wmods.wppenhacer.xposed.core.Feature
import com.wmods.wppenhacer.xposed.core.WppCore
import com.wmods.wppenhacer.xposed.core.components.FMessageWpp
import com.wmods.wppenhacer.xposed.core.devkit.Unobfuscator
import com.wmods.wppenhacer.xposed.utils.ReflectionUtils
import com.wmods.wppenhacer.xposed.utils.Utils

/**
 * Isolated Xposed Feature wiring WhatsApp events into [ThinEventDispatcher]:
 * - Outgoing send (`onSlashCommand` / `onBeforeSend`) via `actionUser` senderMethod
 * - Incoming message (`onMessageReceived`) via `Unobfuscator.loadReceiptMethod`
 * - Chat opened (`onChatOpened`) via `WppCore.addListenerActivity`
 */
class JessicaWaPluginFeature(
    loader: ClassLoader,
    preferences: SharedPreferences
) : Feature(loader, preferences) {

    override fun getPluginName(): String = "JessicaWA Plugin Engine"

    override fun doHook() {
        val storedRaw = xprefs.getString(PluginPackageLoader.PREF_INSTALLED_PLUGINS_JSON, null)
        val parsed = PluginPackageLoader.parseStoredPlugins(storedRaw)
        val plugins = if (parsed.any { it.manifest.id == PluginPackageLoader.QUICK_SLASH_TOOLS.manifest.id }) {
            parsed
        } else {
            listOf(PluginPackageLoader.QUICK_SLASH_TOOLS) + parsed
        }
        ThinEventDispatcher.initialize(Utils.application, plugins)

        hookOutgoingSend()
        hookIncomingMessages()
        hookChatOpened()
    }

    private fun hookOutgoingSend() {
        val actionUserClass = Unobfuscator.loadActionUser(classLoader)
        val senderMethod = ReflectionUtils.findMethodUsingFilterIfExists(actionUserClass) { method ->
            List::class.java.isAssignableFrom(method.returnType) &&
                ReflectionUtils.findIndexOfType(method.parameterTypes, String::class.java) != -1 &&
                ReflectionUtils.findIndexOfType(method.parameterTypes, List::class.java) != -1
        } ?: return

        val textIdx = ReflectionUtils.findIndexOfType(senderMethod.parameterTypes, String::class.java)
        val jidsIdx = ReflectionUtils.findIndexOfType(senderMethod.parameterTypes, List::class.java)

        senderMethod.hook {
            before {
                val text = args.getOrNull(textIdx) as? String ?: return@before
                if (text.isBlank()) return@before
                val jids = args.getOrNull(jidsIdx) as? List<*>
                val firstJid = jids?.firstOrNull()?.toString().orEmpty()
                val res = ThinEventDispatcher.onOutgoingText(text, firstJid)
                if (!res.handled) return@before
                if (res.cancelled) {
                    result = emptyList<Any>()
                } else if (res.modifiedText != null) {
                    args[textIdx] = res.modifiedText
                }
            }
        }
    }

    private fun hookIncomingMessages() {
        val receiptMethod = Unobfuscator.loadReceiptMethod(classLoader)
        receiptMethod.hook {
            before {
                if (args[4] == "sender" || args[1] == null || args[3] == null) return@before
                val fMsg = FMessageWpp.Key(args[3]).fMessage ?: return@before
                val userJid = fMsg.key.remoteJid
                if (userJid.isStatus || userJid.isNewsletter) return@before
                val msg = fMsg.messageStr ?: return@before
                if (TextUtils.isEmpty(msg)) return@before
                val phone = userJid.phoneNumber.orEmpty()
                ThinEventDispatcher.onMessageReceived(phone, phone, msg, userJid.isGroup)
            }
        }
    }

    private fun hookChatOpened() {
        WppCore.addListenerActivity { activity, type ->
            if (type == WppCore.ActivityChangeState.ChangeType.RESUMED &&
                activity.javaClass.simpleName == "Conversation"
            ) {
                val jid = WppCore.getCurrentUserJid()?.phoneNumber.orEmpty()
                if (jid.isNotBlank()) {
                    ThinEventDispatcher.onChatOpened(jid)
                }
            }
        }
    }
}

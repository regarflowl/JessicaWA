package com.wmods.wppenhacer.jessicawa.plugins

import org.json.JSONObject
import org.mozilla.javascript.ClassShutter
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Sandboxed JS execution engine for JessicaWA plugins.
 *
 * Security & Stability Guarantees:
 * - SingleThreadExecutor isolation
 * - 500ms hard execution timeout watchdog + deterministic instruction-count kill (stops while(true){})
 * - 16MB soft heap delta guard
 * - 3-Strike Circuit Breaker (auto-disables plugin after 3 consecutive errors/timeouts)
 * - Zero Java reflection exposure (ClassShutter blocks all Java classes; plain JSON DTOs only)
 */
class QuickJsSandbox(
    private val hostBridge: HostBridge,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val circuitBreakerLimit: Int = DEFAULT_CIRCUIT_BREAKER_LIMIT
) {

    interface HostBridge {
        fun showToast(pluginId: String, text: String)
        fun storageGet(pluginId: String, key: String): String?
        fun storageSet(pluginId: String, key: String, value: String)
        fun httpFetch(pluginId: String, url: String, optionsJson: String): String
        fun sendReply(pluginId: String, chatId: String, text: String): Boolean
    }

    data class SlashResult(
        val handled: Boolean,
        val modifiedText: String? = null,
        val cancelled: Boolean = false
    )

    private class PluginRuntimeState(
        val plugin: InstalledPlugin,
        var consecutiveFailures: Int = 0,
        var circuitBroken: Boolean = false,
        var lastError: String? = null
    )

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "JWA-PluginSandbox").apply { isDaemon = true }
    }

    private val plugins = ConcurrentHashMap<String, PluginRuntimeState>()

    @Volatile
    private var engineWarmed = false

    private class TimedContext(factory: ContextFactory) : Context(factory) {
        @Volatile
        var deadlineMs: Long = Long.MAX_VALUE
    }

    private class TimeoutError : Error("Plugin execution exceeded timeout")

    private val sandboxContextFactory = object : ContextFactory() {
        override fun makeContext(): Context {
            val cx = TimedContext(this)
            @Suppress("DEPRECATION")
            cx.optimizationLevel = -1
            cx.languageVersion = Context.VERSION_ES6
            cx.instructionObserverThreshold = 10_000
            cx.setClassShutter(ClassShutter { false }) // Zero Java reflection
            return cx
        }

        override fun observeInstructionCount(cx: Context, instructionCount: Int) {
            val timed = cx as? TimedContext ?: return
            if (System.currentTimeMillis() > timed.deadlineMs) {
                throw TimeoutError()
            }
        }
    }

    fun registerPlugin(plugin: InstalledPlugin) {
        plugins[plugin.manifest.id] = PluginRuntimeState(plugin = plugin)
    }

    fun unregisterPlugin(pluginId: String) {
        plugins.remove(pluginId)
    }

    fun clearPlugins() {
        plugins.clear()
    }

    fun isCircuitBroken(pluginId: String): Boolean =
        plugins[pluginId]?.circuitBroken == true

    fun getConsecutiveFailures(pluginId: String): Int =
        plugins[pluginId]?.consecutiveFailures ?: 0

    fun getLastError(pluginId: String): String? =
        plugins[pluginId]?.lastError

    fun resetCircuitBreaker(pluginId: String) {
        plugins[pluginId]?.apply {
            consecutiveFailures = 0
            circuitBroken = false
        }
    }

    fun dispatchSlashCommand(command: String, argsText: String, ctxJson: JSONObject): SlashResult {
        val activeStates = plugins.values.filter {
            it.plugin.enabled &&
                !it.circuitBroken &&
                PluginPermissionGate.hasPermission(it.plugin.manifest, PluginManifest.PERM_CHAT_MODIFY_OUTGOING)
        }
        for (state in activeStates) {
            val res = runSandboxed(state) { cx, scope ->
                val invokeJson = executeScriptAndInvoke(
                    cx = cx,
                    scope = scope,
                    state = state,
                    eventType = "slash",
                    commandName = command,
                    argsText = argsText,
                    payloadJson = ctxJson.toString()
                )
                invokeJson
            }
            if (res != null) {
                val obj = runCatching { JSONObject(res) }.getOrNull() ?: continue
                if (obj.optBoolean("handled", false)) {
                    return SlashResult(
                        handled = true,
                        modifiedText = if (obj.has("text") && !obj.isNull("text")) obj.optString("text") else null,
                        cancelled = obj.optBoolean("cancel", false)
                    )
                }
            }
        }
        return SlashResult(handled = false)
    }

    fun dispatchBeforeSend(text: String, ctxJson: JSONObject): SlashResult {
        var currentText = text
        var modified = false
        val activeStates = plugins.values.filter {
            it.plugin.enabled &&
                !it.circuitBroken &&
                PluginPermissionGate.hasPermission(it.plugin.manifest, PluginManifest.PERM_CHAT_MODIFY_OUTGOING)
        }
        for (state in activeStates) {
            val payload = JSONObject(ctxJson.toString()).put("text", currentText)
            val res = runSandboxed(state) { cx, scope ->
                executeScriptAndInvoke(
                    cx = cx,
                    scope = scope,
                    state = state,
                    eventType = "beforeSend",
                    commandName = "",
                    argsText = "",
                    payloadJson = payload.toString()
                )
            } ?: continue
            val obj = runCatching { JSONObject(res) }.getOrNull() ?: continue
            if (obj.optBoolean("cancel", false)) {
                return SlashResult(handled = true, cancelled = true)
            }
            if (obj.has("text") && !obj.isNull("text")) {
                currentText = obj.optString("text")
                modified = true
            }
        }
        return SlashResult(handled = modified, modifiedText = if (modified) currentText else null)
    }

    fun dispatchAsyncEvent(eventType: String, requiredPerm: String, payloadJson: JSONObject) {
        val activeStates = plugins.values.filter {
            it.plugin.enabled &&
                !it.circuitBroken &&
                PluginPermissionGate.hasPermission(it.plugin.manifest, requiredPerm)
        }
        for (state in activeStates) {
            executor.execute {
                runSandboxedInline(state) { cx, scope ->
                    executeScriptAndInvoke(
                        cx = cx,
                        scope = scope,
                        state = state,
                        eventType = eventType,
                        commandName = "",
                        argsText = "",
                        payloadJson = payloadJson.toString()
                    )
                }
            }
        }
    }

    private fun runSandboxed(
        state: PluginRuntimeState,
        block: (TimedContext, Scriptable) -> String?
    ): String? {
        if (state.circuitBroken || !state.plugin.enabled) return null
        val future = executor.submit<String?> {
            runSandboxedInline(state, block)
        }
        val waitBudgetMs = timeoutMs + if (engineWarmed) 150L else 2000L
        return try {
            future.get(waitBudgetMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            state.lastError = "TimeoutException: exceeded ${timeoutMs}ms"
            recordFailure(state)
            null
        } catch (t: Throwable) {
            state.lastError = "${t.javaClass.simpleName}: ${t.message}"
            recordFailure(state)
            null
        }
    }

    private fun runSandboxedInline(
        state: PluginRuntimeState,
        block: (TimedContext, Scriptable) -> String?
    ): String? {
        if (state.circuitBroken || !state.plugin.enabled) return null
        val cx = sandboxContextFactory.enterContext() as TimedContext
        return try {
            val scope = cx.initSafeStandardObjects()
            installJwaGlobals(cx, scope, state.plugin.manifest)
            engineWarmed = true
            cx.deadlineMs = System.currentTimeMillis() + timeoutMs
            val memBefore = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
            val result = block(cx, scope)
            val memAfter = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
            if (memAfter - memBefore > MAX_MEMORY_BYTES) {
                throw OutOfMemoryError("Plugin exceeded 16MB memory cap")
            }
            state.consecutiveFailures = 0
            state.lastError = null
            result
        } catch (t: Throwable) {
            state.lastError = "${t.javaClass.simpleName}: ${t.message}"
            recordFailure(state)
            null
        } finally {
            Context.exit()
        }
    }

    private fun recordFailure(state: PluginRuntimeState) {
        state.consecutiveFailures++
        if (state.consecutiveFailures >= circuitBreakerLimit) {
            state.circuitBroken = true
        }
    }

    private fun installJwaGlobals(cx: Context, scope: Scriptable, manifest: PluginManifest) {
        // Expose plain callback bridge functions with strict permission checks (zero raw Java objects).
        val bridge = NativeObject()

        ScriptableObject.putProperty(bridge, "toast", object : org.mozilla.javascript.BaseFunction() {
            override fun call(c: Context, s: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any? {
                PluginPermissionGate.requirePermission(manifest, PluginManifest.PERM_UI_TOAST)
                val msg = args.getOrNull(0)?.toString().orEmpty()
                hostBridge.showToast(manifest.id, msg)
                return Context.getUndefinedValue()
            }
        })

        ScriptableObject.putProperty(bridge, "storageGet", object : org.mozilla.javascript.BaseFunction() {
            override fun call(c: Context, s: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any? {
                PluginPermissionGate.requirePermission(manifest, PluginManifest.PERM_STORAGE_LOCAL)
                val key = args.getOrNull(0)?.toString().orEmpty()
                return hostBridge.storageGet(manifest.id, key)
            }
        })

        ScriptableObject.putProperty(bridge, "storageSet", object : org.mozilla.javascript.BaseFunction() {
            override fun call(c: Context, s: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any? {
                PluginPermissionGate.requirePermission(manifest, PluginManifest.PERM_STORAGE_LOCAL)
                val key = args.getOrNull(0)?.toString().orEmpty()
                val value = args.getOrNull(1)?.toString().orEmpty()
                hostBridge.storageSet(manifest.id, key, value)
                return Context.getUndefinedValue()
            }
        })

        ScriptableObject.putProperty(bridge, "httpFetch", object : org.mozilla.javascript.BaseFunction() {
            override fun call(c: Context, s: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any? {
                val url = args.getOrNull(0)?.toString().orEmpty()
                val opts = args.getOrNull(1)?.toString() ?: "{}"
                PluginPermissionGate.requireUrlAllowed(manifest, url)
                return hostBridge.httpFetch(manifest.id, url, opts)
            }
        })

        ScriptableObject.putProperty(bridge, "reply", object : org.mozilla.javascript.BaseFunction() {
            override fun call(c: Context, s: Scriptable, thisObj: Scriptable, args: Array<out Any?>): Any {
                PluginPermissionGate.requirePermission(manifest, PluginManifest.PERM_CHAT_SEND)
                val chatId = args.getOrNull(0)?.toString().orEmpty()
                val text = args.getOrNull(1)?.toString().orEmpty()
                return hostBridge.sendReply(manifest.id, chatId, text)
            }
        })

        ScriptableObject.putProperty(scope, "__jwaHost", bridge)
        cx.evaluateString(scope, JWA_SHIM_JS, "jwa_shim.js", 1, null)
    }

    private fun executeScriptAndInvoke(
        cx: Context,
        scope: Scriptable,
        state: PluginRuntimeState,
        eventType: String,
        commandName: String,
        argsText: String,
        payloadJson: String
    ): String? {
        cx.evaluateString(scope, state.plugin.scriptSource, state.plugin.manifest.entry, 1, null)
        val dispatchFn = ScriptableObject.getProperty(scope, "__jwaDispatch") as? Function ?: return null
        val out = dispatchFn.call(
            cx,
            scope,
            scope,
            arrayOf(eventType, commandName, argsText, payloadJson)
        )
        return out?.takeIf { it != Context.getUndefinedValue() }?.toString()
    }

    fun shutdown() {
        executor.shutdownNow()
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 500L
        const val DEFAULT_CIRCUIT_BREAKER_LIMIT = 3
        const val MAX_MEMORY_BYTES = 16L * 1024L * 1024L

        private val JWA_SHIM_JS = """
            var __jwaHandlers = {
              slash: {},
              beforeSend: [],
              messageReceived: [],
              messageRevoked: [],
              statusViewed: [],
              chatOpened: []
            };
            var jwa = {
              onSlashCommand: function(cmd, fn) {
                if (typeof cmd === 'string' && typeof fn === 'function') {
                  __jwaHandlers.slash[cmd.toLowerCase()] = fn;
                }
              },
              onBeforeSend: function(fn) {
                if (typeof fn === 'function') __jwaHandlers.beforeSend.push(fn);
              },
              onMessageReceived: function(fn) {
                if (typeof fn === 'function') __jwaHandlers.messageReceived.push(fn);
              },
              onMessageRevoked: function(fn) {
                if (typeof fn === 'function') __jwaHandlers.messageRevoked.push(fn);
              },
              onStatusViewed: function(fn) {
                if (typeof fn === 'function') __jwaHandlers.statusViewed.push(fn);
              },
              onChatOpened: function(fn) {
                if (typeof fn === 'function') __jwaHandlers.chatOpened.push(fn);
              },
              toast: function(text) { __jwaHost.toast(String(text)); },
              storage: {
                get: function(k) { return __jwaHost.storageGet(String(k)); },
                set: function(k, v) { __jwaHost.storageSet(String(k), String(v)); }
              },
              http: {
                fetch: function(url, opts) {
                  var raw = __jwaHost.httpFetch(String(url), JSON.stringify(opts || {}));
                  try { return JSON.parse(raw); } catch (e) { return { ok: false, body: raw }; }
                }
              },
              reply: function(chatId, text) { return __jwaHost.reply(String(chatId), String(text)); }
            };
            function __jwaDispatch(eventType, cmd, argsText, payloadStr) {
              var payload = {};
              try { payload = JSON.parse(payloadStr || '{}'); } catch (e) {}
              if (eventType === 'slash') {
                var fn = __jwaHandlers.slash[String(cmd || '').toLowerCase()];
                if (!fn) return JSON.stringify({ handled: false });
                var res = fn(String(argsText || ''), payload) || {};
                res.handled = true;
                return JSON.stringify(res);
              }
              if (eventType === 'beforeSend') {
                var text = payload.text || '';
                for (var i = 0; i < __jwaHandlers.beforeSend.length; i++) {
                  var r = __jwaHandlers.beforeSend[i]({ text: text, chatId: payload.chatId || '' });
                  if (r && r.cancel) return JSON.stringify({ cancel: true });
                  if (r && typeof r.text === 'string') text = r.text;
                }
                return JSON.stringify({ text: text });
              }
              var list = __jwaHandlers[eventType] || [];
              for (var j = 0; j < list.length; j++) {
                list[j](payload);
              }
              return JSON.stringify({ ok: true });
            }
        """.trimIndent()
    }
}

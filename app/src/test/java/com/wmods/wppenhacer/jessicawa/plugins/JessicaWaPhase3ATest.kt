package com.wmods.wppenhacer.jessicawa.plugins

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JessicaWaPhase3ATest {

    private fun createNoOpBridge(toasts: MutableList<String> = mutableListOf()): QuickJsSandbox.HostBridge =
        object : QuickJsSandbox.HostBridge {
            override fun showToast(pluginId: String, text: String) {
                toasts.add(text)
            }

            override fun storageGet(pluginId: String, key: String): String? = null
            override fun storageSet(pluginId: String, key: String, value: String) {}
            override fun httpFetch(pluginId: String, url: String, optionsJson: String): String =
                """{"ok":true,"status":200,"body":"ok"}"""

            override fun sendReply(pluginId: String, chatId: String, text: String): Boolean = true
        }

    @Test
    fun builtInQuickSlashToolsEvaluatesCalcAndRek() {
        val sandbox = QuickJsSandbox(createNoOpBridge(), timeoutMs = 500L)
        try {
            sandbox.registerPlugin(PluginPackageLoader.QUICK_SLASH_TOOLS)

            val calc = sandbox.dispatchSlashCommand("calc", "150000 * 3 + 25000", JSONObject())
            assertTrue("calc not handled; lastError=${sandbox.getLastError(PluginPackageLoader.QUICK_SLASH_TOOLS.manifest.id)}", calc.handled)
            assertFalse(calc.cancelled)
            assertEquals("150000 * 3 + 25000 = *475000*", calc.modifiedText)

            val rek = sandbox.dispatchSlashCommand("rek", "bca", JSONObject())
            assertTrue(rek.handled)
            assertFalse(rek.cancelled)
            assertTrue(rek.modifiedText!!.contains("BCA 1234567890"))
        } finally {
            sandbox.shutdown()
        }
    }

    @Test
    fun infiniteLoopPluginIsKilledByWatchdogAndTripsCircuitBreaker() {
        val sandbox = QuickJsSandbox(createNoOpBridge(), timeoutMs = 150L, circuitBreakerLimit = 3)
        try {
            val badPlugin = InstalledPlugin(
                manifest = PluginManifest(
                    id = "org.test.loop",
                    name = "Infinite Loop",
                    version = "1.0.0",
                    author = "test",
                    permissions = setOf(PluginManifest.PERM_CHAT_MODIFY_OUTGOING)
                ),
                scriptSource = """
                    jwa.onSlashCommand("hang", function(args, ctx) {
                      while (true) {}
                    });
                """.trimIndent()
            )
            sandbox.registerPlugin(badPlugin)

            repeat(3) {
                val start = System.currentTimeMillis()
                val res = sandbox.dispatchSlashCommand("hang", "", JSONObject())
                val elapsed = System.currentTimeMillis() - start
                assertFalse(res.handled)
                assertTrue("Watchdog must terminate loop promptly, took ${elapsed}ms", elapsed < 1500L)
            }
            assertTrue("Circuit breaker must trip after 3 consecutive timeouts", sandbox.isCircuitBroken("org.test.loop"))
        } finally {
            sandbox.shutdown()
        }
    }

    @Test
    fun permissionGateEnforcesHttpAndDomainWhitelist() {
        val noNet = PluginManifest(
            id = "p1",
            name = "No Net",
            version = "1.0.0",
            author = "test",
            permissions = setOf(PluginManifest.PERM_CHAT_READ)
        )
        assertFalse(PluginPermissionGate.isUrlAllowed(noNet, "https://api.github.com/repos"))

        val withWhitelist = PluginManifest(
            id = "p2",
            name = "GitHub Only",
            version = "1.0.0",
            author = "test",
            permissions = setOf(PluginManifest.PERM_NETWORK_HTTP),
            allowedDomains = setOf("api.github.com")
        )
        assertTrue(PluginPermissionGate.isUrlAllowed(withWhitelist, "https://api.github.com/users/regarflowl"))
        assertFalse(PluginPermissionGate.isUrlAllowed(withWhitelist, "https://evil.example.com/steal"))
    }

    @Test
    fun sandboxBlocksJavaReflectionAccess() {
        val sandbox = QuickJsSandbox(createNoOpBridge(), timeoutMs = 500L)
        try {
            val reflectPlugin = InstalledPlugin(
                manifest = PluginManifest(
                    id = "org.test.reflect",
                    name = "Reflect Attempt",
                    version = "1.0.0",
                    author = "test",
                    permissions = setOf(PluginManifest.PERM_CHAT_MODIFY_OUTGOING)
                ),
                scriptSource = """
                    jwa.onSlashCommand("pwn", function() {
                      var r = java.lang.Runtime.getRuntime();
                      return { text: String(r) };
                    });
                """.trimIndent()
            )
            sandbox.registerPlugin(reflectPlugin)
            val res = sandbox.dispatchSlashCommand("pwn", "", JSONObject())
            assertFalse(res.handled)
            assertEquals(1, sandbox.getConsecutiveFailures("org.test.reflect"))
        } finally {
            sandbox.shutdown()
        }
    }
}

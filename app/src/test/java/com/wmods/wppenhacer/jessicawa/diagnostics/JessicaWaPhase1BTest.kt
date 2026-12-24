package com.wmods.wppenhacer.jessicawa.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JessicaWaPhase1BTest {

    @Test
    fun crashGuardTriggersSafeModeAfterThreeCrashesWithinSixtySeconds() {
        val t0 = 1_000_000L
        val e1 = CrashGuard.evaluateCrashWindow(emptyList(), t0)
        assertFalse(e1.shouldEnableSafeMode)

        val e2 = CrashGuard.evaluateCrashWindow(e1.recentTimestamps, t0 + 15_000L)
        assertFalse(e2.shouldEnableSafeMode)

        val e3 = CrashGuard.evaluateCrashWindow(e2.recentTimestamps, t0 + 45_000L)
        assertTrue(e3.shouldEnableSafeMode)
        assertEquals(3, e3.recentTimestamps.size)
    }

    @Test
    fun crashGuardExpiresOldCrashesOutsideWindow() {
        val t0 = 1_000_000L
        val e1 = CrashGuard.evaluateCrashWindow(emptyList(), t0)
        val e2 = CrashGuard.evaluateCrashWindow(e1.recentTimestamps, t0 + 70_000L)
        assertFalse(e2.shouldEnableSafeMode)
        assertEquals(1, e2.recentTimestamps.size)
    }

    @Test
    fun hookHealthRegistryRoundTripsJsonAndFormatsReport() {
        HookHealthRegistry.beginSession("2.26.1.10", safeMode = false)
        HookHealthRegistry.recordActive("HideSeen", "Privacy", 12L)
        HookHealthRegistry.recordFallback("StatusDownload", "Media", "Safe Mode active", 0L)
        HookHealthRegistry.recordFailed("AntiRevoke", "General", IllegalStateException("Method not found"), 5L)

        val json = HookHealthRegistry.serialize()
        val parsed = HookHealthRegistry.deserialize(json)
        assertNotNull(parsed)
        assertEquals("2.26.1.10", parsed!!.whatsAppVersion)
        assertEquals(1, parsed.activeCount)
        assertEquals(1, parsed.fallbackCount)
        assertEquals(1, parsed.failedCount)

        val report = HookHealthRegistry.buildDiagnosticsReport(parsed)
        assertTrue(report.contains("2.26.1.10"))
        assertTrue(report.contains("[FAILED] AntiRevoke"))
        assertTrue(report.contains("[ACTIVE] HideSeen"))
    }
}

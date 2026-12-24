package com.wmods.wppenhacer.jessicawa.profiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JessicaWaPhase2ATest {

    @Test
    fun builtInProfilesHaveExpectedFlagsAndCycleOrder() {
        assertEquals(true, PrivacyProfileManager.GHOST_MODE.flags["hideread"])
        assertEquals(true, PrivacyProfileManager.GHOST_MODE.flags["freezelastseen"])
        assertEquals(false, PrivacyProfileManager.GHOST_MODE.flags["dndmode"])

        assertEquals(true, PrivacyProfileManager.FOCUS_MODE.flags["dndmode"])
        assertEquals(false, PrivacyProfileManager.NORMAL.flags["hideread"])
        assertEquals(false, PrivacyProfileManager.NORMAL.flags["dndmode"])

        assertEquals("ghost", PrivacyProfileManager.nextProfileId("normal"))
        assertEquals("work", PrivacyProfileManager.nextProfileId("ghost"))
        assertEquals("focus", PrivacyProfileManager.nextProfileId("work"))
        assertEquals("normal", PrivacyProfileManager.nextProfileId("focus"))
    }

    @Test
    fun customProfilesRoundTripSerialization() {
        val custom = PrivacyProfileManager.PrivacyProfile(
            id = "custom_meeting",
            name = "Meeting",
            description = "Silent mode",
            builtIn = false,
            flags = mapOf("dndmode" to true, "hideread" to true)
        )
        val json = PrivacyProfileManager.serializeCustomProfiles(listOf(custom))
        val parsed = PrivacyProfileManager.parseCustomProfiles(json)
        assertEquals(1, parsed.size)
        assertEquals("custom_meeting", parsed[0].id)
        assertEquals(true, parsed[0].flags["dndmode"])
    }

    @Test
    fun schedulerEvaluatesOvernightAndDaytimeWindows() {
        // Overnight 22:00 -> 07:00
        assertTrue(PrivacyProfileScheduler.isInsideWindow(23, 30, 22, 0, 7, 0))
        assertTrue(PrivacyProfileScheduler.isInsideWindow(6, 59, 22, 0, 7, 0))
        assertFalse(PrivacyProfileScheduler.isInsideWindow(7, 0, 22, 0, 7, 0))
        assertFalse(PrivacyProfileScheduler.isInsideWindow(14, 0, 22, 0, 7, 0))

        // Daytime 09:00 -> 17:00
        assertTrue(PrivacyProfileScheduler.isInsideWindow(9, 0, 9, 0, 17, 0))
        assertTrue(PrivacyProfileScheduler.isInsideWindow(12, 30, 9, 0, 17, 0))
        assertFalse(PrivacyProfileScheduler.isInsideWindow(18, 0, 9, 0, 17, 0))
    }
}

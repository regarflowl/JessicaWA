package com.wmods.wppenhacer.jessicawa.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class JessicaWaPhase2BTest {

    @Test
    fun autoReplyMatchesExactContainsRegexAndEnforcesCooldown() {
        val rules = listOf(
            AutoReplyEngine.AutoReplyRule(
                id = "r1",
                pattern = "ping",
                matchType = AutoReplyEngine.MatchType.EXACT,
                replyText = "pong",
                scope = AutoReplyEngine.TargetScope.CONTACTS_ONLY,
                cooldownSeconds = 60
            ),
            AutoReplyEngine.AutoReplyRule(
                id = "r2",
                pattern = "invoice\\s+#\\d+",
                matchType = AutoReplyEngine.MatchType.REGEX,
                replyText = "Received invoice",
                scope = AutoReplyEngine.TargetScope.ALL,
                cooldownSeconds = 30
            )
        )
        val lastReplied = HashMap<String, Long>()

        // Exact match for contact succeeds
        val hit1 = AutoReplyEngine.evaluate(rules, "Ping", "628111", false, 100_000L, 10, 0, lastReplied)
        assertNotNull(hit1)
        assertEquals("pong", hit1!!.replyText)

        // Within cooldown -> blocked
        val hit2 = AutoReplyEngine.evaluate(rules, "ping", "628111", false, 130_000L, 10, 0, lastReplied)
        assertNull(hit2)

        // After cooldown -> allowed again
        val hit3 = AutoReplyEngine.evaluate(rules, "ping", "628111", false, 165_000L, 10, 1, lastReplied)
        assertNotNull(hit3)

        // Group blocked by CONTACTS_ONLY rule r1, but matched by REGEX rule r2
        assertNull(AutoReplyEngine.evaluate(rules, "ping", "123@g.us", true, 200_000L, 10, 2, lastReplied))
        val regexHit = AutoReplyEngine.evaluate(rules, "Please check invoice #402", "123@g.us", true, 200_000L, 10, 2, lastReplied)
        assertNotNull(regexHit)
        assertEquals("Received invoice", regexHit!!.replyText)
    }

    @Test
    fun smartMediaOrganizerSanitizesFolderNamesSafely() {
        assertEquals("Alice Smith", SmartMediaOrganizer.sanitizeContactFolder("  Alice   Smith  "))
        assertEquals("Bob_Admin", SmartMediaOrganizer.sanitizeContactFolder("../Bob/Admin:*?<>|"))
        assertEquals("Unknown", SmartMediaOrganizer.sanitizeContactFolder("   ...///   "))
        assertEquals("Unknown", SmartMediaOrganizer.sanitizeContactFolder(null))

        assertEquals(
            "JessicaWA/Alice Smith",
            SmartMediaOrganizer.resolveSubfolder("Alice Smith", "Status Images", enabled = true)
        )
        assertEquals(
            "Status Images",
            SmartMediaOrganizer.resolveSubfolder("Alice Smith", "Status Images", enabled = false)
        )
    }
}

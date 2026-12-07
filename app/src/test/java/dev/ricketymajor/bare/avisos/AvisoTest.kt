package dev.ricketymajor.bare.avisos

import dev.ricketymajor.bare.config.Priority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvisoTest {
    private val high = Classification(Priority.HIGH, null, null)

    private fun facts(time: Long, text: String = "t", pkg: String = "com.whatsapp", category: String? = null) =
        Facts("k", pkg, null, category, false, true, false, false, false, time, "s", text, 1)

    @Test
    fun newAlertStartsUnseen() {
        val a = newAviso(facts(time = 900), high, now = 1_000)
        assertEquals("k", a.notifKey)
        assertEquals(1_000, a.arrived)
        assertEquals(900, a.last)
        assertNull(a.seenAt)
        assertEquals(0, a.steps)
    }

    @Test
    fun missingOrFutureTimeFallsBackToNow() {
        assertEquals(1_000, newAviso(facts(time = 0), high, now = 1_000).last)
        assertEquals(1_000, newAviso(facts(time = 5_000), high, now = 1_000).last)
    }

    @Test
    fun newMessageRestartsTheCycle() {
        val seen = newAviso(facts(time = 900), high, 1_000).copy(seenAt = 1_100, steps = 2)
        val m = merge(seen, facts(time = 2_000, text = "nuevo"), high)
        assertNull(m.seenAt)
        assertEquals(0, m.steps)
        assertEquals(2_000, m.last)
        assertEquals("nuevo", m.text)
    }

    @Test
    fun silentUpdateKeepsSeenAndSteps() {
        val seen = newAviso(facts(time = 900), high, 1_000).copy(seenAt = 1_100, steps = 2)
        val m = merge(seen, facts(time = 900), high)
        assertEquals(1_100L, m.seenAt)
        assertEquals(2, m.steps)
    }

    @Test
    fun secondPosterOfTheSameMissedCallIsADuplicate() {
        val dialer = newAviso(facts(time = 0, pkg = "com.google.android.dialer", category = MISSED_CALL), high, now = 10_000)
        val telecom = facts(time = 0, pkg = "com.android.server.telecom", category = MISSED_CALL)
        assertTrue(isDuplicateCall(telecom, listOf(dialer), now = 30_000))
        assertFalse(isDuplicateCall(telecom, listOf(dialer), now = 80_000)) // > 60 s: another call
        assertFalse(isDuplicateCall(facts(0, pkg = "com.google.android.dialer", category = MISSED_CALL), listOf(dialer), 30_000))
        assertFalse(isDuplicateCall(facts(0), listOf(dialer), 30_000))
    }
}

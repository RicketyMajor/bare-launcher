package dev.ricketymajor.bare.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelaxTest {
    private val base = Rules(
        version = 2,
        general = General(defaultMode = Mode.HIDDEN),
        apps = mapOf("wa" to AppRule(Mode.WITH_REASON), "gm" to AppRule(Mode.FREE), "ig" to AppRule(Mode.BLOCKED)),
    )
    private val min = 60_000L
    private val waFree = Ajustes(modes = mapOf("wa" to Mode.FREE))

    @Test
    fun modeOrder() {
        assertTrue(rank(Mode.FREE) < rank(Mode.HIDDEN))
        assertTrue(rank(Mode.HIDDEN) < rank(Mode.WITH_REASON))
        assertEquals(rank(Mode.WITH_REASON), rank(Mode.MICRO_APP))
        assertTrue(rank(Mode.WITH_REASON) < rank(Mode.BLOCKED))
    }

    @Test
    fun pickerOffersFourModesInStrictnessOrder() {
        assertEquals(listOf(Mode.FREE, Mode.HIDDEN, Mode.WITH_REASON, Mode.BLOCKED), PICKABLE_MODES)
        assertEquals(PICKABLE_MODES, PICKABLE_MODES.sortedBy(::rank)) // micro-app is F4's: not offered
    }

    @Test
    fun loweringAModeRelaxes() {
        assertTrue(relaxes(base, Ajustes(), waFree))
        assertTrue(relaxes(base, Ajustes(), Ajustes(modes = mapOf("ig" to Mode.WITH_REASON))))
        assertTrue(relaxes(base, Ajustes(), Ajustes(modes = mapOf("unlisted" to Mode.FREE)))) // oculta by default
        assertFalse(relaxes(base, Ajustes(), Ajustes(modes = mapOf("gm" to Mode.BLOCKED))))
        assertFalse(relaxes(base, Ajustes(), Ajustes(modes = mapOf("unlisted" to Mode.WITH_REASON))))
    }

    @Test
    fun removingAnOverrideCanRelax() =
        assertTrue(relaxes(base, Ajustes(modes = mapOf("gm" to Mode.BLOCKED)), Ajustes()))

    @Test
    fun waitsAndProfiles() {
        assertTrue(relaxes(base, Ajustes(), Ajustes(motiveWaitS = 3)))
        assertFalse(relaxes(base, Ajustes(), Ajustes(motiveWaitS = 8)))
        assertTrue(relaxes(base, Ajustes(), Ajustes(relaxWaitMin = 5)))
        assertFalse(relaxes(base, Ajustes(), Ajustes(relaxWaitMin = 30)))
        assertTrue(relaxes(base, Ajustes(igProfiles = listOf("a")), Ajustes(igProfiles = listOf("a", "b"))))
        assertFalse(relaxes(base, Ajustes(igProfiles = listOf("a", "b")), Ajustes(igProfiles = listOf("a"))))
    }

    @Test
    fun pinnedAndShortcutsNeverRelax() =
        assertFalse(relaxes(base, Ajustes(), Ajustes(pinned = listOf("ig"), shortcuts = emptyList())))

    @Test
    fun hardeningAppliesNow() {
        val a = change(Ajustes(), Ajustes(modes = mapOf("gm" to Mode.BLOCKED)), base, now = 0)
        assertEquals(Mode.BLOCKED, a.modes["gm"])
        assertNull(a.pending)
    }

    @Test
    fun relaxingGoesPendingWithTheWaitBeforeTheChange() {
        val a = change(Ajustes(), waFree, base, now = 0)
        assertTrue(a.modes.isEmpty())
        assertEquals(Pending(waFree, from = 10 * min, until = 70 * min), a.pending)
        assertEquals(30 * min, change(Ajustes(relaxWaitMin = 30), waFree, base, now = 0).pending?.from)
        // lowering the wait is itself relaxing: it waits the old 10 min
        assertEquals(10 * min, change(Ajustes(), Ajustes(relaxWaitMin = 1), base, now = 0).pending?.from)
    }

    @Test
    fun aMixedChangeWaitsWhole() {
        val a = change(Ajustes(), Ajustes(modes = mapOf("gm" to Mode.BLOCKED, "wa" to Mode.FREE)), base, now = 0)
        assertTrue(a.modes.isEmpty())
        assertEquals(Mode.BLOCKED, a.pending?.change?.modes?.get("gm"))
    }

    @Test
    fun aSecondRelaxJoinsAndRestarts() {
        val first = change(Ajustes(), waFree, base, now = 0)
        val second = change(first, Ajustes(motiveWaitS = 2), base, now = 5 * min)
        assertEquals(Ajustes(modes = mapOf("wa" to Mode.FREE), motiveWaitS = 2), second.pending?.change)
        assertEquals(15 * min, second.pending?.from)
    }

    @Test
    fun askingTheSameRelaxAgainKeepsTheWait() { // phone, session 11: re-tapping [libre] restarted the wait
        val first = change(Ajustes(), waFree, base, now = 0)
        assertEquals(first, change(first, waFree, base, now = 5 * min))
        val both = change(first, Ajustes(motiveWaitS = 2), base, now = 0)
        assertEquals(both, change(both, waFree, base, now = 5 * min)) // already inside a bigger pending
    }

    @Test
    fun theWaitEndsOnAWholeMinute() { // `a las HH:MM` turns white at HH:MM:00, not up to 59 s later
        assertEquals(11 * min, change(Ajustes(), waFree, base, now = 1).pending?.from)
        assertEquals(11 * min, change(Ajustes(), waFree, base, now = min - 1).pending?.from)
        assertEquals(11 * min + APPLY_WINDOW_MS, change(Ajustes(), waFree, base, now = 30_000).pending?.until)
        assertEquals(20 * min, change(Ajustes(), waFree, base, now = 10 * min).pending?.from)
    }

    @Test
    fun hardeningKeepsThePending() {
        val p = change(Ajustes(), waFree, base, now = 0)
        val a = change(p, Ajustes(modes = mapOf("gm" to Mode.BLOCKED)), base, now = min)
        assertEquals(Mode.BLOCKED, a.modes["gm"])
        assertEquals(p.pending, a.pending)
    }

    @Test
    fun applyOnlyInsideTheWindow() {
        val p = change(Ajustes(), waFree, base, now = 0)
        assertNull(applyPending(p, now = 10 * min - 1))
        assertEquals(waFree, applyPending(p, now = 10 * min))
        assertEquals(waFree, applyPending(p, now = 70 * min))
        assertNull(applyPending(p, now = 70 * min + 1))
        assertNull(applyPending(Ajustes(), now = 0))
    }

    @Test
    fun expireDropsOnlyAfterTheWindow() {
        val p = change(Ajustes(), waFree, base, now = 0)
        assertEquals(p, expire(p, now = 70 * min))
        assertNull(expire(p, now = 70 * min + 1).pending)
    }

    @Test
    fun describesTheChange() {
        val label = { pkg: String -> if (pkg == "wa") "whatsapp" else pkg }
        assertEquals("whatsapp → libre", describe(waFree, label))
        assertEquals("motivo → 3 s · relajar → 5 min", describe(Ajustes(motiveWaitS = 3, relaxWaitMin = 5), label))
        assertEquals("perfiles de instagram", describe(Ajustes(igProfiles = listOf("a")), label))
    }
}

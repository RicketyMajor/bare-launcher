package dev.ricketymajor.bare.avisos

import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.config.RealertRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

class RealertTest {
    private val cfg = RealertRules() // 10/20/40, 23:00-07:30
    private val zone = ZoneOffset.UTC
    private val min = 60_000L
    private fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 11, 9, h, m, 0, 0, zone).toInstant().toEpochMilli()

    private fun aviso(id: Long, last: Long, steps: Int = 0, seen: Boolean = false, p: Priority = Priority.HIGH, category: String? = null) =
        Aviso(id = id, notifKey = "k$id", pkg = "com.google.android.gm", priority = p, category = category,
            arrived = last, last = last, steps = steps, seenAt = if (seen) last else null)

    @Test
    fun quietHoursCrossMidnight() {
        val q = parseQuiet("23:00-07:30")
        assertTrue(inQuiet(LocalTime.of(23, 0), q))
        assertTrue(inQuiet(LocalTime.of(3, 0), q))
        assertFalse(inQuiet(LocalTime.of(7, 30), q))
        assertFalse(inQuiet(LocalTime.of(12, 0), q))
        assertTrue(inQuiet(LocalTime.of(13, 0), parseQuiet("12:00-14:00")))
        assertNull(parseQuiet("7:30"))
        assertFalse(inQuiet(LocalTime.of(3, 0), null))
    }

    @Test
    fun stepsAt10Then30Then70Minutes() {
        val a = aviso(1, last = 0)
        assertEquals(listOf(10 * min, 30 * min, 70 * min), (0..2).map { stepDueAt(a, it, cfg.minutes) })
    }

    @Test
    fun lateDeliveredMessageCountsFromArrival() {
        val t = at(7, 31)
        val overnight = aviso(1, last = t - 4 * 60 * min).copy(arrived = t) // sent at 03:31, delivered at 07:31
        assertEquals(t + 10 * min, stepDueAt(overnight, 0, cfg.minutes))
        assertFalse(fire(listOf(overnight), t, cfg, zone).notify) // no instant re-alert on arrival
    }

    @Test
    fun nextAtIsTheEarliestWaitingStep() {
        val t = at(12, 0)
        assertEquals(t + 10 * min, nextAt(listOf(aviso(1, t), aviso(2, t + 5 * min)), cfg))
        assertEquals(t + 30 * min, nextAt(listOf(aviso(1, t, steps = 1)), cfg))
        assertNull(nextAt(listOf(aviso(1, t, steps = 3)), cfg)) // all 3 used
        assertNull(nextAt(listOf(aviso(1, t, seen = true)), cfg))
        assertNull(nextAt(listOf(aviso(1, t, p = Priority.NORMAL)), cfg))
        assertNull(nextAt(emptyList(), cfg))
    }

    @Test
    fun emailUnseenTenMinutesGetsExactlyOneRealert() {
        val t = at(12, 0)
        val f = fire(listOf(aviso(1, t)), t + 10 * min, cfg, zone)
        assertTrue(f.notify)
        assertEquals(listOf(1), f.updated.map { it.steps })
        assertFalse(fire(f.updated, t + 11 * min, cfg, zone).notify) // nothing new due a minute later
    }

    @Test
    fun alertsAlmostDueJoinTheSameRealert() {
        val t = at(12, 0)
        val f = fire(listOf(aviso(1, t), aviso(2, t + 30_000)), t + 10 * min, cfg, zone)
        assertEquals(listOf(1L, 2L), f.updated.map { it.id }) // ±1 min: one vibration for both
    }

    @Test
    fun lateAlarmUsesAllDueStepsAtOnce() {
        val t = at(12, 0)
        val f = fire(listOf(aviso(1, t)), t + 45 * min, cfg, zone)
        assertEquals(2, f.updated.single().steps) // 10 and 30 both passed: one notification, not two
    }

    @Test
    fun quietHoursUseStepsSilentlyExceptMissedCalls() {
        val night = at(23, 50)
        val email = fire(listOf(aviso(1, night - 10 * min)), night, cfg, zone)
        assertFalse(email.notify)
        assertEquals(1, email.updated.single().steps) // used, so no catch-up at 07:30
        assertTrue(fire(listOf(aviso(2, night - 10 * min, category = MISSED_CALL)), night, cfg, zone).notify)
    }

    @Test
    fun realertTextNamesSendersForConversationsAndAppsOtherwise() {
        val pending = listOf(
            aviso(1, 100).copy(conversation = true, sender = "mamá", pkg = "com.whatsapp"),
            aviso(2, 50),
            aviso(3, 10, seen = true),
            aviso(4, 20, p = Priority.NORMAL),
        )
        assertEquals("2 avisos sin ver: mamá, gmail", realertText(pending) { if (it.endsWith("gm")) "gmail" else it })
        assertEquals("1 aviso sin ver: gmail", realertText(listOf(aviso(2, 50))) { "gmail" })
        assertNull(realertText(listOf(aviso(3, 10, seen = true))) { it })
    }
}

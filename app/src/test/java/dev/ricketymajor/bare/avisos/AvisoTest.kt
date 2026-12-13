package dev.ricketymajor.bare.avisos

import dev.ricketymajor.bare.config.Priority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class AvisoTest {
    private val high = Classification(Priority.HIGH, null, null)

    private fun facts(time: Long, text: String = "t", pkg: String = "com.whatsapp", category: String? = null) =
        Facts(
            key = "k", pkg = pkg, category = category, group = false, conversation = true, ongoing = false,
            groupSummary = false, media = false, time = time, sender = "s", text = text, messages = 1,
        )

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
        // listener reconnects 10 min later: the second poster still carries the same call time
        assertTrue(isDuplicateCall(facts(time = 10_000, pkg = "com.android.server.telecom", category = MISSED_CALL), listOf(dialer), 600_000))
    }

    @Test
    fun repostWithoutNewMessageIsNotANewAlert() {
        val removed = newAviso(facts(time = 900), high, 1_000).copy(id = 7, seenAt = 1_100, steps = 1, resolvedAt = 2_000, resolution = Resolution.REMOVED)
        assertTrue(isRepost(removed, facts(time = 900)))
        assertFalse(isRepost(removed, facts(time = 950))) // newer message: a new alert
        assertFalse(isRepost(removed, facts(time = 0))) // no usable time: treat as new
        assertFalse(isRepost(removed.copy(resolvedAt = null, resolution = null), facts(time = 900)))

        val back = revive(removed, facts(time = 900), high)!!
        assertNull(back.resolvedAt)
        assertEquals(1_100L, back.seenAt) // comes back as it was: seen, steps kept
        assertEquals(1, back.steps)
        assertNull(revive(removed.copy(resolution = Resolution.OPENED), facts(time = 900), high))
        assertNull(revive(removed.copy(resolution = Resolution.DISMISSED), facts(time = 900), high))
    }

    private fun aviso(id: Long, pkg: String, p: Priority, last: Long, label: String? = null, sender: String? = "s", text: String? = "t") =
        Aviso(id = id, notifKey = "k$id", pkg = pkg, priority = p, label = label, sender = sender, text = text, arrived = last, last = last)

    @Test
    fun homeGroupsHighFirstThenNewest() {
        val home = groupForHome(
            listOf(
                aviso(1, "cl.bancochile.mi_banco", Priority.NORMAL, last = 900),
                aviso(2, "com.google.android.gm", Priority.HIGH, last = 100),
                aviso(3, "com.whatsapp", Priority.HIGH, last = 500),
                aviso(4, "com.google.android.gm", Priority.HIGH, last = 300),
                aviso(5, "com.whatsapp", Priority.SUMMARY, last = 800),
                aviso(6, "com.google.android.dialer", Priority.HIGH, last = 50, label = "llamadas"),
                aviso(7, "com.android.server.telecom", Priority.HIGH, last = 60, label = "llamadas"),
            ),
        ) { it.substringAfterLast('.') }
        assertEquals(listOf("whatsapp", "gm", "llamadas", "mi_banco"), home.groups.map { it.label })
        assertEquals(listOf(4L, 2L), home.groups[1].rows.map { it.id }) // newest row first
        assertEquals(2, home.groups[2].rows.size) // one header for both missed-call posters
        assertEquals(Priority.NORMAL, home.groups.last().priority)
        assertEquals(listOf(5L), home.summary.map { it.id })
    }

    @Test
    fun rowTextJoinsSenderAndText() {
        assertEquals("mamá: hola", rowText(aviso(1, "a", Priority.HIGH, 0, sender = "mamá", text = "hola")))
        assertEquals("hola", rowText(aviso(1, "a", Priority.HIGH, 0, sender = null, text = "hola")))
        assertEquals("aviso", rowText(aviso(1, "a", Priority.HIGH, 0, sender = " ", text = null)))
    }

    @Test
    fun groupTextShowsTitleAndCount() {
        assertEquals("fútbol (5)", groupText(aviso(1, "com.whatsapp", Priority.SUMMARY, 0, sender = "fútbol").copy(messages = 5)))
        assertEquals("grupo (1)", groupText(aviso(1, "com.whatsapp", Priority.SUMMARY, 0, sender = null)))
    }

    @Test
    fun itemTitleShowsAppSenderAndChatCount() {
        val chat = aviso(1, "com.whatsapp", Priority.HIGH, 0, sender = "mamá").copy(conversation = true, messages = 3)
        assertEquals("whatsapp · mamá (3)", itemTitle("whatsapp", chat))
        assertEquals("whatsapp (1)", itemTitle("whatsapp", chat.copy(sender = null, messages = 1)))
        assertEquals("gmail · canvas", itemTitle("gmail", aviso(2, "com.google.android.gm", Priority.HIGH, 0, sender = "canvas")))
        assertEquals("banco de chile", itemTitle("banco de chile", aviso(3, "x", Priority.NORMAL, 0, sender = " ")))
    }

    @Test
    fun itemTextIsTheMessageOrNothing() {
        assertEquals("hola", itemText(aviso(1, "a", Priority.HIGH, 0, text = "hola")))
        assertNull(itemText(aviso(1, "a", Priority.HIGH, 0, text = " ")))
    }

    private val utc = ZoneOffset.UTC
    private fun t(d: Int, h: Int, m: Int) = ZonedDateTime.of(2026, 11, d, h, m, 0, 0, utc).toInstant().toEpochMilli()

    @Test
    fun historyStampTodayYesterdayOrDate() {
        val now = t(9, 15, 0)
        assertEquals("14:22", historyStamp(t(9, 14, 22), now, utc))
        assertEquals("ayer", historyStamp(t(8, 23, 59), now, utc))
        assertEquals("3 nov", historyStamp(t(3, 9, 0), now, utc))
    }

    @Test
    fun historyLineShowsAppRowAndState() {
        val now = t(9, 15, 0)
        val a = aviso(1, "com.whatsapp", Priority.HIGH, t(9, 14, 22), sender = "mamá", text = "hola")
        assertEquals("14:22  whatsapp · mamá: hola", historyLine(a, now, utc) { "whatsapp" })
        assertEquals(
            "14:22  whatsapp · mamá: hola  abierto",
            historyLine(a.copy(resolvedAt = now, resolution = Resolution.OPENED), now, utc) { "whatsapp" },
        )
    }
}

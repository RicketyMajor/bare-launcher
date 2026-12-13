package dev.ricketymajor.bare.avisos

import dev.ricketymajor.bare.config.AvisoRule
import dev.ricketymajor.bare.config.AvisosRules
import dev.ricketymajor.bare.config.Match
import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.config.RulesLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ClassifierTest {
    private val own = "dev.ricketymajor.bare"
    private val rules = RulesLoader.parseOrKeep(File("src/main/assets/reglas.json").readText(), RulesLoader.FALLBACK).rules.avisos

    private fun facts(
        pkg: String,
        category: String? = null,
        group: Boolean = false,
        ongoing: Boolean = false,
        groupSummary: Boolean = false,
        media: Boolean = false,
    ) = Facts(
        key = "k", pkg = pkg, category = category, group = group, conversation = false, ongoing = ongoing,
        groupSummary = groupSummary, media = media, time = 0, sender = null, text = null, messages = 1,
    )

    private fun priority(f: Facts) = classify(f, rules, own)?.priority

    @Test fun whatsappChatIsHigh() = assertEquals(Priority.HIGH, priority(facts("com.whatsapp")))
    @Test fun whatsappGroupIsSummary() = assertEquals(Priority.SUMMARY, priority(facts("com.whatsapp", group = true)))
    @Test fun telegramChatIsHigh() = assertEquals(Priority.HIGH, priority(facts("org.telegram.messenger")))
    @Test fun telegramGroupIsSummary() = assertEquals(Priority.SUMMARY, priority(facts("org.telegram.messenger", group = true)))

    @Test
    fun missedCallsFromEitherPosterAreHighCalls() {
        for (pkg in listOf("com.google.android.dialer", "com.android.server.telecom")) {
            val c = classify(facts(pkg, category = MISSED_CALL), rules, own)!!
            assertEquals(Priority.HIGH, c.priority)
            assertEquals("llamadas", c.label)
        }
    }

    @Test
    fun smsGmailCanvasAreHigh() {
        assertEquals("sms", classify(facts("com.google.android.apps.messaging"), rules, own)!!.label)
        assertEquals(Priority.HIGH, priority(facts("com.google.android.gm")))
        assertEquals(Priority.HIGH, priority(facts("com.instructure.candroid")))
    }

    @Test fun unclassifiedIsNormal() = assertEquals(Priority.NORMAL, priority(facts("cl.bancochile.mi_banco")))

    @Test
    fun instagramMessageOpensMicroApp() {
        val c = classify(facts("com.instagram.android", category = "msg"), rules, own)!!
        assertEquals(Priority.HIGH, c.priority)
        assertEquals("microapp:instagram", c.openWith)
    }

    @Test fun otherInstagramIsIgnored() = assertNull(classify(facts("com.instagram.android"), rules, own))

    @Test
    fun systemNotificationsAreIgnoredButMissedCallsStillCount() { // SPEC M2: `ignorar` system notifications
        assertNull(priority(facts("android")))
        assertNull(priority(facts("com.android.systemui")))
        assertEquals(Priority.HIGH, priority(facts("android", category = MISSED_CALL)))
        assertEquals(Priority.NORMAL, priority(facts("com.android.shell"))) // synthetic test notifications stay visible
    }

    @Test
    fun implicitIgnoresComeBeforeRules() {
        assertNull(priority(facts("com.whatsapp", groupSummary = true))) // "N mensajes de M chats"
        assertNull(priority(facts("com.whatsapp", ongoing = true))) // a WhatsApp call in progress is not a chat
        assertNull(priority(facts("com.spotify.music", media = true)))
        assertNull(priority(facts(own))) // our own re-alert
    }

    @Test
    fun firstMatchWins() {
        val custom = AvisosRules(
            rules = listOf(AvisoRule(Match(pkg = "a"), Priority.SUMMARY), AvisoRule(Match(pkg = "a"), Priority.HIGH)),
        )
        assertEquals(Priority.SUMMARY, classify(facts("a"), custom, own)?.priority)
        assertEquals(Priority.NORMAL, classify(facts("b"), custom, own)?.priority)
    }
}

package dev.ricketymajor.bare.search

import dev.ricketymajor.bare.config.AppRule
import dev.ricketymajor.bare.config.General
import dev.ricketymajor.bare.config.Mode
import dev.ricketymajor.bare.config.Rules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {
    private fun app(label: String, pkg: String) = AppEntry("$pkg/.Main", pkg, label)

    private val gmail = app("Gmail", "com.google.android.gm")
    private val maps = app("Maps", "com.google.android.apps.maps")
    private val whatsapp = app("WhatsApp", "com.whatsapp")
    private val telegram = app("Telegram", "org.telegram.messenger")
    private val banco = app("Mi Banco", "cl.bancochile.mi_banco")
    private val settings = app("Settings", "com.android.settings")
    private val camera = app("Camera", "com.android.camera")
    private val calculator = app("Calculator", "com.miui.calculator")
    private val calendar = app("Calendar", "com.google.android.calendar")
    private val canvas = app("Canvas", "com.instructure.candroid")
    private val youshorts = app("YouShorts", "com.miui.videoplayer")
    private val fandom = app("FANDOM", "com.fandom.app") // not listed → general.defaultMode = HIDDEN
    private val all = listOf(gmail, maps, whatsapp, telegram, banco, settings, camera, calculator, calendar, canvas, youshorts, fandom)

    private val rules = Rules(
        version = 1,
        apps = mapOf(
            gmail.pkg to AppRule(Mode.FREE, listOf("correo", "mail")),
            maps.pkg to AppRule(Mode.FREE),
            whatsapp.pkg to AppRule(Mode.WITH_REASON, listOf("wsp")),
            telegram.pkg to AppRule(Mode.WITH_REASON),
            banco.pkg to AppRule(Mode.FREE),
            settings.pkg to AppRule(Mode.FREE, listOf("ajustes")),
            camera.pkg to AppRule(Mode.FREE),
            calculator.pkg to AppRule(Mode.FREE),
            calendar.pkg to AppRule(Mode.FREE),
            canvas.pkg to AppRule(Mode.FREE),
            youshorts.pkg to AppRule(Mode.BLOCKED),
        ),
    )

    private fun labels(q: String, launches: Map<String, Int> = emptyMap()) =
        searchApps(q, all, rules, launches).hits.map { it.app.label }

    @Test fun blankQueryFindsNothing() = assertEquals(emptyList<String>(), labels("  "))

    @Test fun wordPrefix() = assertEquals(listOf("Mi Banco"), labels("ban"))

    @Test fun accentsAndCaseIgnored() = assertEquals(listOf("Camera"), labels("CÁM")) // 3 letters: no typo tier

    @Test
    fun aliasMatchesLikeAPrefix() {
        assertEquals("Gmail", labels("corr").first())
        assertEquals("Settings", labels("ajus").first())
    }

    @Test fun subsequenceWhenNoPrefix() = assertEquals(listOf("WhatsApp"), labels("wap"))

    @Test
    fun hitsTellPrefixFromLooseMatches() { // U3 Enter: a contact beats a loose app match
        assertTrue(searchApps("ban", all, rules, emptyMap()).hits.single().prefix)
        assertFalse(searchApps("wap", all, rules, emptyMap()).hits.single().prefix)
    }

    @Test
    fun oneTypoFromFourLetters() {
        assertEquals(listOf("Gmail"), labels("gmial"))
        assertEquals(listOf("Telegram"), labels("telegarm"))
        assertEquals(emptyList<String>(), labels("xyzw"))
    }

    @Test
    fun tiesBreakByLaunchesThenAlphabet() {
        assertEquals(listOf("Calculator", "Calendar", "Camera", "Canvas"), labels("ca"))
        assertEquals(listOf("Canvas", "Calculator", "Calendar", "Camera"), labels("ca", mapOf(canvas.pkg to 3)))
    }

    @Test
    fun atMostSixResults() {
        val many = (1..10).map { app("Nota $it", "n.$it") }
        val free = Rules(version = 1, general = General(defaultMode = Mode.FREE))
        assertEquals(MAX_RESULTS, searchApps("nota", many, free, emptyMap()).hits.size)
    }

    @Test
    fun blockedNeverAppears() {
        assertEquals(emptyList<String>(), labels("youshorts"))
        assertEquals(emptyList<String>(), labels("you"))
    }

    @Test
    fun hiddenOnlyOnFullNameAndFlagged() {
        assertEquals(emptyList<String>(), labels("fand"))
        val hit = searchApps("fandom", all, rules, emptyMap()).hits.single()
        assertEquals(fandom, hit.app)
        assertTrue(hit.hidden)
    }

    @Test
    fun autoOpenOnlyOnUniquePrefixOfTwoOrMore() {
        assertEquals(gmail, searchApps("gm", all, rules, emptyMap()).autoOpen)
        assertNull(searchApps("g", all, rules, emptyMap()).autoOpen) // one letter
        assertNull(searchApps("ca", all, rules, emptyMap()).autoOpen) // four prefix matches
        assertNull(searchApps("wap", all, rules, emptyMap()).autoOpen) // subsequence only
        assertNull(searchApps("fandom", all, rules, emptyMap()).autoOpen) // hidden needs confirmation
    }

    @Test
    fun autoOpenCanBeDisabled() {
        val off = rules.copy(general = General(autoOpenUnique = false))
        assertNull(searchApps("gm", all, off, emptyMap()).autoOpen)
    }

    @Test
    fun inputPrefixes() {
        assertEquals(Input.Note("comprar pan"), parseInput("n comprar pan"))
        assertEquals(Input.Command(":notas"), parseInput(":notas "))
        assertEquals(Input.Query("netflix"), parseInput("netflix"))
        assertEquals(Input.Query("n"), parseInput("n"))
    }

    @Test
    fun leadingSpacesDontHidePrefixes() { // Gboard can insert a space after the previous action
        assertEquals(Input.Command(":notas"), parseInput(" :notas"))
        assertEquals(Input.Note("comprar pan"), parseInput("  n comprar pan"))
    }

    @Test
    fun oneEdit() {
        assertTrue(withinOneEdit("whatsap", "whatsapp")) // deletion
        assertTrue(withinOneEdit("gmial", "gmail")) // adjacent swap
        assertTrue(withinOneEdit("telegrxm", "telegram")) // substitution
        assertTrue(withinOneEdit("telegrams", "telegram")) // insertion
        assertFalse(withinOneEdit("abc", "xyz"))
        assertFalse(withinOneEdit("gmail", "gm"))
    }
}

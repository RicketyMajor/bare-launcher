package dev.ricketymajor.bare.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RulesTest {
    // Gradle runs unit tests with app/ as working directory.
    private val bundled = File("src/main/assets/reglas.json").readText()

    @Test
    fun bundledFileParses() {
        val loaded = RulesLoader.parseOrKeep(bundled, RulesLoader.FALLBACK)
        assertNull(loaded.error)
        val rules = loaded.rules
        assertEquals(Mode.HIDDEN, rules.general.defaultMode)
        assertFalse(rules.general.autoKeyboard)
        assertEquals(Mode.FREE, rules.modeOf("com.google.android.gm"))
        assertTrue("correo" in rules.aliasesOf("com.google.android.gm"))
        assertEquals(Mode.WITH_REASON, rules.modeOf("com.whatsapp"))
        assertEquals(Mode.BLOCKED, rules.modeOf("com.miui.videoplayer"))
        assertEquals(Mode.HIDDEN, rules.modeOf("com.unlisted.app"))
    }

    @Test
    fun invalidKeepsPrevious() {
        val previous = Rules(version = 7)
        val loaded = RulesLoader.parseOrKeep("{ not json", previous)
        assertSame(previous, loaded.rules)
        assertNotNull(loaded.error)
    }

    @Test
    fun unknownModeIsAnError() {
        val loaded = RulesLoader.parseOrKeep("""{"version":1,"apps":{"a":{"modo":"rara"}}}""", RulesLoader.FALLBACK)
        assertSame(RulesLoader.FALLBACK, loaded.rules)
        assertNotNull(loaded.error)
    }

    @Test
    fun unknownKeysAreIgnored() {
        val loaded = RulesLoader.parseOrKeep("""{"version":2,"filtro_web":{"activo":true},"apps":{}}""", RulesLoader.FALLBACK)
        assertNull(loaded.error)
    }

    @Test
    fun bundledAvisosSection() {
        val avisos = RulesLoader.parseOrKeep(bundled, RulesLoader.FALLBACK).rules.avisos
        assertEquals(12, avisos.rules.size)
        val first = avisos.rules.first()
        assertEquals(Match(category = "missed_call"), first.match)
        assertEquals(Priority.HIGH, first.priority)
        assertEquals("llamadas", first.label)
        assertEquals("microapp:instagram", avisos.rules.single { it.openWith != null }.openWith)
        assertEquals(Priority.NORMAL, avisos.defaultPriority)
        assertEquals(listOf(10, 20, 40), avisos.realert.minutes)
        assertEquals("23:00-07:30", avisos.realert.quiet)
        assertTrue(avisos.showOnUnlock)
    }

    @Test
    fun unknownPriorityIsAnError() {
        val text = """{"version":2,"avisos":{"reglas":[{"si":{"paquete":"a"},"prioridad":"urgente"}]}}"""
        assertNotNull(RulesLoader.parseOrKeep(text, RulesLoader.FALLBACK).error)
    }

    @Test
    fun fallbackKeepsHomeUsable() = assertEquals(Mode.FREE, RulesLoader.FALLBACK.modeOf("any.app"))

    @Test
    fun bundledHomeSection() {
        val home = RulesLoader.parseOrKeep(bundled, RulesLoader.FALLBACK).rules.home
        assertEquals(
            listOf(
                "com.whatsapp", "com.google.android.gm", "com.android.deskclock", "dev.ricketymajor.spindle",
                "cl.bancochile.mi_banco", "org.chromium.webapk.a0eec64c4d4fe59bb_v2", "com.sodexo.consumers.chile",
            ),
            home.pinned,
        )
        assertEquals(Mode.FREE, RulesLoader.parseOrKeep(bundled, RulesLoader.FALLBACK).rules.modeOf("dev.ricketymajor.spindle"))
        assertEquals(listOf("teléfono", "cámara", "qr"), home.shortcuts.map { it.label })
        assertEquals(Shortcut.DIAL, home.shortcuts.first().open)
        assertEquals("com.gamma.scan", home.shortcuts.last().open)
        assertEquals(ClockRule("com.android.deskclock", "next_alarm_clock_formatted", listOf(15, 60)), home.clock)
        assertEquals(WhatsappRule("com.whatsapp", "https://wa.me/"), home.whatsapp)
    }

    @Test
    fun bundledDisplayNames() {
        val apps = RulesLoader.parseOrKeep(bundled, RulesLoader.FALLBACK).rules.apps
        assertEquals("reloj", apps.getValue("com.android.deskclock").name)
        assertEquals("banco de chile", apps.getValue("cl.bancochile.mi_banco").name)
        assertEquals("pluxee", apps.getValue("com.sodexo.consumers.chile").name)
        assertEquals("alba", apps.getValue("org.chromium.webapk.a0eec64c4d4fe59bb_v2").name)
        assertEquals(null, apps.getValue("com.google.android.gm").name) // the system label stays when there's no name
    }

    @Test
    fun homeSectionIsOptional() =
        assertEquals(Home(), RulesLoader.parseOrKeep("""{"version":1}""", RulesLoader.FALLBACK).rules.home)
}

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
        val loaded = RulesLoader.parseOrKeep("""{"version":2,"avisos":{"reglas":[]},"apps":{}}""", RulesLoader.FALLBACK)
        assertNull(loaded.error)
    }

    @Test
    fun fallbackKeepsHomeUsable() = assertEquals(Mode.FREE, RulesLoader.FALLBACK.modeOf("any.app"))

    @Test
    fun bundledHomeSection() {
        val home = RulesLoader.parseOrKeep(bundled, RulesLoader.FALLBACK).rules.home
        assertEquals(
            listOf("com.whatsapp", "com.google.android.gm", "com.android.deskclock", "com.spotify.music", "cl.bancochile.mi_banco"),
            home.pinned,
        )
        assertEquals(listOf("teléfono", "cámara", "qr"), home.shortcuts.map { it.label })
        assertEquals(Shortcut.DIAL, home.shortcuts.first().open)
        assertEquals("com.gamma.scan", home.shortcuts.last().open)
    }

    @Test
    fun homeSectionIsOptional() =
        assertEquals(Home(), RulesLoader.parseOrKeep("""{"version":1}""", RulesLoader.FALLBACK).rules.home)
}

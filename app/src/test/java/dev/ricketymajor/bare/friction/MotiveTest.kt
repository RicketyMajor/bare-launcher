package dev.ricketymajor.bare.friction

import dev.ricketymajor.bare.avisos.Aviso
import dev.ricketymajor.bare.config.Mode
import dev.ricketymajor.bare.config.MotiveRules
import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.config.Rules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotiveTest {
    private fun aviso(pkg: String, p: Priority, resolved: Long? = null) =
        Aviso(notifKey = "k", pkg = pkg, priority = p, arrived = 0, last = 0, resolvedAt = resolved)

    @Test
    fun onlyWithReasonWithoutABlockAsks() {
        assertTrue(needsMotive(Mode.WITH_REASON, hasBlock = false))
        assertFalse(needsMotive(Mode.WITH_REASON, hasBlock = true))
        listOf(Mode.FREE, Mode.HIDDEN, Mode.BLOCKED, Mode.MICRO_APP).forEach { assertFalse(it.name, needsMotive(it, hasBlock = false)) }
    }

    @Test
    fun aGroupSummaryIsNotABlock() {
        assertFalse(hasBlock(listOf(aviso("wa", Priority.SUMMARY)), "wa"))
        assertTrue(hasBlock(listOf(aviso("wa", Priority.HIGH)), "wa"))
        assertTrue(hasBlock(listOf(aviso("wa", Priority.NORMAL)), "wa"))
        assertFalse(hasBlock(listOf(aviso("gm", Priority.HIGH)), "wa"))
        assertFalse(hasBlock(listOf(aviso("wa", Priority.HIGH, resolved = 5)), "wa"))
    }

    @Test
    fun optionsPerAppElseDefaultThenNothing() {
        val rules = Rules(version = 2, motive = MotiveRules(options = listOf("algo puntual"), perApp = mapOf("wa" to listOf("escribirle a alguien"))))
        assertEquals(listOf("escribirle a alguien", NOTHING), motiveOptions(rules, "wa"))
        assertEquals(listOf("algo puntual", NOTHING), motiveOptions(rules, "nf"))
    }
}

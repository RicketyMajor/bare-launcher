package dev.ricketymajor.bare.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandsTest {
    private val all = listOf(":notas", ":avisos", ":ayuda", ":linterna", ":temporizador", ":alarma", ":wifi", ":bluetooth", ":datos")

    @Test
    fun commandsByPrefix() {
        val commands = listOf(":notas", ":ayuda", ":avisos-debug")
        assertEquals(listOf(":ayuda", ":avisos-debug"), matchCommands(":a", commands))
        assertEquals(commands, matchCommands(":", commands))
    }

    @Test
    fun matchesByFirstWord() {
        assertEquals(listOf(":temporizador"), matchCommands(":temporizador 5", all))
        assertEquals(listOf(":temporizador"), matchCommands(":te 5", all))
        assertEquals(listOf(":avisos", ":ayuda", ":alarma"), matchCommands(":a", all))
    }

    @Test
    fun listIsCutToSix() = assertEquals(all.take(6), matchCommands(":", all))

    @Test
    fun argumentIsWhatFollowsTheName() {
        assertEquals("5", commandArg(":temporizador 5"))
        assertEquals("7:30", commandArg(":alarma   7:30 "))
        assertEquals("", commandArg(":linterna"))
    }

    @Test
    fun minutes() {
        assertEquals(5, parseMinutes("5"))
        assertEquals(1440, parseMinutes("1440"))
        assertNull(parseMinutes("0"))
        assertNull(parseMinutes("1441"))
        assertNull(parseMinutes(""))
        assertNull(parseMinutes("cinco"))
        assertNull(parseMinutes("2,5"))
    }

    @Test
    fun clock() {
        assertEquals(7 to 30, parseClock("7:30"))
        assertEquals(7 to 30, parseClock("07:30"))
        assertEquals(23 to 59, parseClock("23:59"))
        assertNull(parseClock("25:00"))
        assertNull(parseClock("7:60"))
        assertNull(parseClock("7:5"))
        assertNull(parseClock("7"))
        assertNull(parseClock(""))
    }
}

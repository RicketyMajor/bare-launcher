package dev.ricketymajor.bare.friction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AjustesEditTest {
    @Test
    fun profiles() {
        assertEquals("ana.perez_9", validProfile("  @Ana.Perez_9 "))
        assertNull(validProfile(""))
        assertNull(validProfile("@"))
        assertNull(validProfile("con espacio"))
        assertNull(validProfile("a".repeat(31)))
    }

    @Test
    fun moveUp() {
        assertEquals(listOf("b", "a", "c"), listOf("a", "b", "c").moveUp(1))
        assertEquals(listOf("a", "b"), listOf("a", "b").moveUp(0))
        assertEquals(listOf("a", "b"), listOf("a", "b").moveUp(5))
    }

    @Test
    fun wordPrefixes() {
        assertTrue(matchesWords("Banco de Chile", "chi"))
        assertTrue(matchesWords("WhatsApp", ""))
        assertTrue(matchesWords("Cámara", "cam"))
        assertFalse(matchesWords("WhatsApp", "app"))
    }
}

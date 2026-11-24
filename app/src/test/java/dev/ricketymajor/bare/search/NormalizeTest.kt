package dev.ricketymajor.bare.search

import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizeTest {
    @Test
    fun stripsAccentsLikeKiss() {
        mapOf(
            "è" to "e", "é" to "e", "ê" to "e", "ë" to "e", "û" to "u", "ù" to "u", "ï" to "i", "î" to "i",
            "à" to "a", "â" to "a", "ô" to "o", "ä" to "a", "ö" to "o", "ü" to "u", "Å" to "a", "Æ" to "æ", "ﬁ" to "fi",
        ).forEach { (input, expected) -> assertEquals(input, expected, normalize(input)) }
    }

    @Test
    fun spanishNamesAndDashes() {
        assertEquals("mi banco", normalize("Mi Banco"))
        assertEquals("senal", normalize("Señal"))
        assertEquals("lineauno", normalize("Línea-Uno"))
        assertEquals("cafe", normalize("CAFÉ"))
    }
}

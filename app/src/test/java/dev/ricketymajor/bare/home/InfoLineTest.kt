package dev.ricketymajor.bare.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class InfoLineTest {
    @Test fun spanishDate() = assertEquals("sábado 7 de noviembre", formatDate(LocalDate.of(2026, 11, 7)))

    @Test
    fun alarmOnlyWhenSet() {
        assertEquals("alarma 07:30 · batería 64%", infoLine("07:30", 64))
        assertEquals("batería 64%", infoLine(null, 64))
    }
}

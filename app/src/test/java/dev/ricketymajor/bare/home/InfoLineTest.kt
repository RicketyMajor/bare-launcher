package dev.ricketymajor.bare.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class InfoLineTest {
    @Test fun spanishDate() = assertEquals("sábado 7 de noviembre", formatDate(LocalDate.of(2026, 11, 7)))

    @Test
    fun nextAlarmOnlyWhenSet() {
        assertEquals("alarma 07:30 · batería 64%", infoLine("alarma 07:30", 64))
        assertEquals("batería 64%", infoLine(null, 64))
    }

    @Test
    fun calendarRemindersAreEvents() {
        assertEquals("evento 21:20", alarmText("21:20", "com.android.providers.calendar")) // HyperOS calendar
        assertEquals("evento 09:00", alarmText("09:00", "com.google.android.calendar"))
        assertEquals("alarma 07:30", alarmText("07:30", "droom.sleepIfUCan")) // Alarmy
        assertEquals("alarma 07:30", alarmText("07:30", "com.android.deskclock"))
        assertEquals("alarma 07:30", alarmText("07:30", null))
    }

    @Test
    fun compactLineForAlertMode() {
        assertEquals("02:22 · evento 21:20 · 64%", compactInfo("02:22", "evento 21:20", 64))
        assertEquals("02:22 · 64%", compactInfo("02:22", null, 64))
    }
}

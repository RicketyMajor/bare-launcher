package dev.ricketymajor.bare.home

import dev.ricketymajor.bare.config.ClockRule
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class InfoLineTest {
    private val desk = "com.android.deskclock"
    private val clock = ClockRule(desk, "next_alarm_clock_formatted", listOf(15, 60))

    @Test fun spanishDate() = assertEquals("sábado 7 de noviembre", formatDate(LocalDate.of(2026, 11, 7)))

    @Test
    fun nextAlarmOnlyWhenSet() {
        assertEquals("alarma 07:30 · batería 64%", infoLine("alarma 07:30", 64))
        assertEquals("batería 64%", infoLine(null, 64))
    }

    @Test
    fun calendarRemindersAreEvents() {
        assertEquals("evento 21:20", alarmText(LocalTime.of(21, 20), "com.android.providers.calendar")) // HyperOS calendar
        assertEquals("evento 09:00", alarmText(LocalTime.of(9, 0), "com.google.android.calendar"))
        assertEquals("alarma 07:30", alarmText(LocalTime.of(7, 30), "droom.sleepIfUCan")) // Alarmy
        assertEquals("alarma 07:30", alarmText(LocalTime.of(7, 30), null))
    }

    @Test
    fun clockAlarmShowsItsRealTimeAtEveryLead() {
        // HyperOS clock registers one 23:58 alarm at 22:58, 23:43 and 23:58 (seen 2026-11-08)
        assertEquals("alarma 23:58", alarmText(LocalTime.of(22, 58), desk, clock, "Sun 23:58"))
        assertEquals("alarma 23:58", alarmText(LocalTime.of(23, 43), desk, clock, "Sun 23:58"))
        assertEquals("alarma 23:58", alarmText(LocalTime.of(23, 58), desk, clock, "Sun 23:58"))
        assertEquals("alarma 00:10", alarmText(LocalTime.of(23, 10), desk, clock, "Mon 00:10"))
    }

    @Test
    fun clockTimerIsLabelledWithItsEndTime() {
        assertEquals("temporizador 22:49", alarmText(LocalTime.of(22, 49, 13), desk, clock, "Sun 23:58"))
        assertEquals("temporizador 22:49", alarmText(LocalTime.of(22, 49, 13), desk, clock, ""))
    }

    @Test
    fun clockWithoutItsSettingStaysPlainAlarm() {
        assertEquals("alarma 22:58", alarmText(LocalTime.of(22, 58), desk, clock, null)) // unreadable
        assertEquals("alarma 22:58", alarmText(LocalTime.of(22, 58), desk, ClockRule(), "Sun 23:58")) // not in reglas.json
    }

    @Test
    fun compactLineForAlertMode() {
        assertEquals("02:22 · evento 21:20 · 64%", compactInfo("02:22", "evento 21:20", 64))
        assertEquals("02:22 · 64%", compactInfo("02:22", null, 64))
    }
}

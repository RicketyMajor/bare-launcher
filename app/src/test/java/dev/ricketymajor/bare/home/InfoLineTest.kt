package dev.ricketymajor.bare.home

import dev.ricketymajor.bare.config.ClockRule
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class InfoLineTest {
    private val desk = "com.android.deskclock"
    private val clock = ClockRule(desk, "next_alarm_clock_formatted", listOf(15, 60))
    private val now = ZonedDateTime.of(2026, 11, 8, 20, 0, 0, 0, ZoneId.of("America/Santiago"))
    private val today = NextEvent(now.withHour(21).withMinute(20), "Cálculo II")
    private val tomorrow = NextEvent(now.plusDays(1).withHour(9).withMinute(0), "Cálculo II")

    @Test fun spanishDate() = assertEquals("sábado 7 de noviembre", formatDate(LocalDate.of(2026, 11, 7)))

    @Test
    fun nextAlarmOnlyWhenSet() {
        assertEquals("alarma 07:30 · batería 64%", infoLine("alarma 07:30", 64))
        assertEquals("batería 64%", infoLine(null, 64))
    }

    @Test
    fun eventOnItsOwnLineTodayAndTomorrow() {
        assertEquals("21:20 cálculo ii", eventText(today, now, INFO_COLS))
        assertEquals("mañana 09:00 cálculo ii", eventText(tomorrow, now, INFO_COLS))
    }

    @Test
    fun calendarAlarmHiddenOnlyWhenTheEventIsShown() {
        assertEquals("batería 64%", infoLine("evento 21:20", 64, eventShown = true))
        assertEquals("alarma 07:30 · batería 64%", infoLine("alarma 07:30", 64, eventShown = true))
        assertEquals("evento 21:20 · batería 64%", infoLine("evento 21:20", 64)) // no event line (no permission, none in 24 h)
    }

    @Test
    fun titleIsCutToFit() {
        assertEquals("21:20 cálculo ii", eventText(today, now, 16))   // fits exactly
        assertEquals("21:20 cálculo…", eventText(today, now, 14))     // cut with …
        assertEquals(INFO_COLS, eventText(NextEvent(tomorrow.start, "una reunión muy larga de verdad, de verdad"), now, INFO_COLS)!!.length)
        assertEquals(null, eventText(today, now, 8))                  // < 3 title chars: omitted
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
        assertEquals("02:22 · evento 21:20 · 64%", compactInfo("02:22", null, "evento 21:20", 64, now))
        assertEquals("02:22 · 64%", compactInfo("02:22", null, null, 64, now))
        assertEquals("02:22 · 21:20 cálculo ii · 64%", compactInfo("02:22", today, "evento 21:20", 64, now, cols = 40))
        assertEquals(28, compactInfo("02:22", NextEvent(today.start, "una reunión muy larga"), null, 64, now).length)
    }
}

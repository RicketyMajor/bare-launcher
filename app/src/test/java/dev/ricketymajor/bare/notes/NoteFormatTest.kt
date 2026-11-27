package dev.ricketymajor.bare.notes

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class NoteFormatTest {
    private val t = ZonedDateTime.of(2026, 11, 7, 14, 22, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test fun stamp() = assertEquals("07 nov 14:22", noteStamp(t, ZoneOffset.UTC))
}

package dev.ricketymajor.bare.notes

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class NoteFormatTest {
    private val t = ZonedDateTime.of(2026, 11, 7, 14, 22, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test fun stamp() = assertEquals("07 nov 14:22", noteStamp(t, ZoneOffset.UTC))

    @Test
    fun markdownTaskListNewestFirst() {
        val md = notesMarkdown(
            listOf(Note(2, "llamar al dentista", t, done = true), Note(1, "comprar pan", t - 86_400_000)),
            ZoneOffset.UTC,
        )
        assertEquals("- [x] 2026-11-07 14:22 · llamar al dentista\n- [ ] 2026-11-06 14:22 · comprar pan\n", md)
    }

    @Test fun noNotesNoText() = assertEquals("", notesMarkdown(emptyList()))
}

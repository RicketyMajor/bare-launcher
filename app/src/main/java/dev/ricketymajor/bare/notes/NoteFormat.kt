package dev.ricketymajor.bare.notes

import dev.ricketymajor.bare.ui.tui.EsCl
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val STAMP = DateTimeFormatter.ofPattern("dd MMM HH:mm", EsCl)

/** "07 nov 14:22". es-CL abbreviations may carry a dot ("nov."), removed for the terminal look. */
fun noteStamp(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    STAMP.format(Instant.ofEpochMilli(millis).atZone(zone)).replace(".", "")

private val EXPORT_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/** notas.md (ADR-007): a Markdown task list mirroring Room, newest first. */
fun notesMarkdown(notes: List<Note>, zone: ZoneId = ZoneId.systemDefault()): String =
    notes.joinToString("") { n ->
        "- [${if (n.done) "x" else " "}] ${EXPORT_STAMP.format(Instant.ofEpochMilli(n.created).atZone(zone))} · ${n.text}\n"
    }

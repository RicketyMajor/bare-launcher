package dev.ricketymajor.bare.notes

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** M1 notes. Every change rewrites notas.md from the database (ADR-007). */
class Notes(private val dao: NoteDao, private val export: DocumentsExport?) {
    val all: Flow<List<Note>> = dao.all()

    /** @return false when the note was saved but could not be exported. */
    suspend fun save(text: String): Boolean {
        dao.insert(Note(text = text, created = System.currentTimeMillis()))
        return exportAll()
    }

    suspend fun setDone(id: Long, done: Boolean) {
        dao.setDone(id, done)
        exportAll()
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        exportAll()
    }

    /** True when export is off (`general.exportar_notas = false`). */
    private suspend fun exportAll(): Boolean {
        val exporter = export ?: return true
        val text = notesMarkdown(dao.snapshot())
        return withContext(Dispatchers.IO) { exporter.write(text) }
    }
}

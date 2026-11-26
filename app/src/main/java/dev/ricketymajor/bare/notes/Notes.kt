package dev.ricketymajor.bare.notes

import kotlinx.coroutines.flow.Flow

/** M1 notes. Task 12 adds the export to Documents/Bare/notas.md. */
class Notes(private val dao: NoteDao) {
    val all: Flow<List<Note>> = dao.all()

    /** @return false when the note was saved but could not be exported. */
    suspend fun save(text: String): Boolean {
        dao.insert(Note(text = text, created = System.currentTimeMillis()))
        return true
    }

    suspend fun setDone(id: Long, done: Boolean) = dao.setDone(id, done)

    suspend fun delete(id: Long) = dao.delete(id)
}

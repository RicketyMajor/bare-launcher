package dev.ricketymajor.bare.notes

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** M1: one line with a timestamp. */
@Entity(tableName = "note")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val created: Long,
    val done: Boolean = false,
)

@Dao
interface NoteDao {
    @Insert
    suspend fun insert(note: Note): Long

    @Query("SELECT * FROM note ORDER BY created DESC")
    fun all(): Flow<List<Note>>

    @Query("SELECT * FROM note ORDER BY created DESC")
    suspend fun snapshot(): List<Note>

    @Query("UPDATE note SET done = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("DELETE FROM note WHERE id = :id")
    suspend fun delete(id: Long)
}

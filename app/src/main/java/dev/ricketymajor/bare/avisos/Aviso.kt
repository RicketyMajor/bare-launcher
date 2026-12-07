package dev.ricketymajor.bare.avisos

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import dev.ricketymajor.bare.config.Priority
import kotlinx.coroutines.flow.Flow

const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

/** How an alert left home; shown as-is in `:avisos`. */
object Resolution {
    const val OPENED = "abierto"
    const val DISMISSED = "descartado"
    const val REMOVED = "retirado"
}

/**
 * One alert (ADR-010). Pending while [resolvedAt] is null; at most one pending row per [notifKey].
 * [last] = time of the newest message; [steps] = re-alert steps used, including ones skipped in quiet hours.
 * [sender] and [text] are content: never log them.
 */
@Entity(tableName = "aviso", indices = [Index("notifKey"), Index("resolvedAt")])
data class Aviso(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val notifKey: String,
    val pkg: String,
    val priority: Priority,
    val label: String? = null,
    val conversation: Boolean = false,
    val sender: String? = null,
    val text: String? = null,
    val openWith: String? = null,
    val category: String? = null,
    val arrived: Long,
    val last: Long,
    val messages: Int = 1,
    val seenAt: Long? = null,
    val steps: Int = 0,
    val resolvedAt: Long? = null,
    val resolution: String? = null,
)

@Dao
interface AvisoDao {
    @Insert
    suspend fun insert(aviso: Aviso): Long

    @Update
    suspend fun update(aviso: Aviso)

    @Query("SELECT * FROM aviso WHERE resolvedAt IS NULL")
    fun pending(): Flow<List<Aviso>>

    @Query("SELECT * FROM aviso WHERE resolvedAt IS NULL")
    suspend fun pendingNow(): List<Aviso>

    @Query("SELECT * FROM aviso WHERE notifKey = :key AND resolvedAt IS NULL LIMIT 1")
    suspend fun pendingByKey(key: String): Aviso?

    @Query("SELECT * FROM aviso WHERE arrived >= :since ORDER BY arrived DESC")
    fun since(since: Long): Flow<List<Aviso>>

    @Query("UPDATE aviso SET resolvedAt = :at, resolution = :how WHERE id = :id AND resolvedAt IS NULL")
    suspend fun resolve(id: Long, at: Long, how: String)

    @Query("UPDATE aviso SET seenAt = :at WHERE id IN (:ids) AND seenAt IS NULL")
    suspend fun markSeen(ids: List<Long>, at: Long)

    @Query("DELETE FROM aviso WHERE resolvedAt IS NOT NULL AND resolvedAt < :before")
    suspend fun purge(before: Long)
}

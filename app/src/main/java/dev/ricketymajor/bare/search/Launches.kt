package dev.ricketymajor.bare.search

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query

/** An app opened from Bare (SPEC 5.4 tie-break) and, since F3, the M3 log: alerts, motive, opened. */
@Entity(tableName = "launch", indices = [Index("time")])
data class Launch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pkg: String,
    val time: Long,
    /** The app had a pending alert block, or this was a tap on one. */
    @ColumnInfo(defaultValue = "0") val withAlerts: Boolean = false,
    /** The option picked on the motive screen; null when none was asked. */
    val motive: String? = null,
    /** False only for `nada en particular`: the app was not opened. */
    @ColumnInfo(defaultValue = "1") val opened: Boolean = true,
)

data class LaunchCount(val pkg: String, val n: Int)

@Dao
interface LaunchDao {
    @Insert
    suspend fun insert(launch: Launch)

    @Query("SELECT pkg, COUNT(*) AS n FROM launch WHERE time >= :since AND opened = 1 GROUP BY pkg")
    suspend fun countsSince(since: Long): List<LaunchCount>

    @Query("SELECT * FROM launch WHERE time >= :since ORDER BY time")
    suspend fun since(since: Long): List<Launch>
}

package dev.ricketymajor.bare.search

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query

/** An app opened from Bare: tie-break for search (SPEC 5.4); M3 adds the reason in F3. */
@Entity(tableName = "launch", indices = [Index("time")])
data class Launch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pkg: String,
    val time: Long,
)

data class LaunchCount(val pkg: String, val n: Int)

@Dao
interface LaunchDao {
    @Insert
    suspend fun insert(launch: Launch)

    @Query("SELECT pkg, COUNT(*) AS n FROM launch WHERE time >= :since GROUP BY pkg")
    suspend fun countsSince(since: Long): List<LaunchCount>
}

package dev.ricketymajor.bare.avisos

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.metrics.BlockSpan
import dev.ricketymajor.bare.ui.tui.EsCl
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import kotlin.math.abs
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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

    @Query("SELECT * FROM aviso WHERE notifKey = :key ORDER BY id DESC LIMIT 1")
    suspend fun latestByKey(key: String): Aviso?

    /** M3 evasions: `alta`/`normal` blocks pending at some point in [start, end] (Room stores Priority by name). */
    @Query("SELECT pkg, arrived, resolvedAt FROM aviso WHERE arrived < :end AND (resolvedAt IS NULL OR resolvedAt >= :start) AND priority IN ('HIGH', 'NORMAL')")
    suspend fun blocksBetween(start: Long, end: Long): List<BlockSpan>

    @Query("SELECT * FROM aviso WHERE arrived >= :since ORDER BY arrived DESC")
    fun since(since: Long): Flow<List<Aviso>>

    @Query("UPDATE aviso SET resolvedAt = :at, resolution = :how WHERE id = :id AND resolvedAt IS NULL")
    suspend fun resolve(id: Long, at: Long, how: String)

    @Query("UPDATE aviso SET seenAt = :at WHERE id IN (:ids) AND seenAt IS NULL")
    suspend fun markSeen(ids: List<Long>, at: Long)

    @Query("DELETE FROM aviso WHERE resolvedAt IS NOT NULL AND resolvedAt < :before")
    suspend fun purge(before: Long)
}

/** Still re-alerts and brings home forward on unlock (design F2). */
val Aviso.isUnseenHigh: Boolean get() = priority == Priority.HIGH && seenAt == null && resolvedAt == null

fun newAviso(f: Facts, c: Classification, now: Long) = Aviso(
    notifKey = f.key,
    pkg = f.pkg,
    priority = c.priority,
    label = c.label,
    conversation = f.conversation,
    sender = f.sender,
    text = f.text,
    openWith = c.openWith,
    category = f.category,
    arrived = now,
    last = f.time.takeIf { it in 1..now } ?: now, // apps that set `when` = 0 or in the future
    messages = f.messages,
)

/** A repost of a pending alert. A newer message restarts the cycle (design F2); a silent update doesn't. */
fun merge(old: Aviso, f: Facts, c: Classification): Aviso {
    val newer = f.time > old.last
    return old.copy(
        priority = c.priority,
        label = c.label,
        openWith = c.openWith,
        conversation = f.conversation,
        sender = f.sender,
        text = f.text,
        messages = f.messages,
        last = if (newer) f.time else old.last,
        seenAt = if (newer) null else old.seenAt,
        steps = if (newer) 0 else old.steps,
    )
}

/**
 * Same message as an already-resolved row (no newer time): the app re-posted it, it isn't a new alert.
 * Apps that send no usable time count as new, as before.
 */
fun isRepost(prev: Aviso, f: Facts) = prev.resolvedAt != null && f.time in 1..prev.last

/**
 * A repost of what the app had removed (Gmail cancels and re-posts all on each new email) comes back as it was:
 * seen and steps kept. Opened or dismissed stays handled: null.
 */
fun revive(prev: Aviso, f: Facts, c: Classification): Aviso? =
    if (prev.resolution == Resolution.REMOVED) merge(prev, f, c).copy(resolvedAt = null, resolution = null) else null

/**
 * Two posters may announce one missed call (dialer + HyperOS Telecom, `canales-notificacion.md`): keep the first.
 * Compared by call time, so it still holds when the listener reconnects later.
 * ponytail: 60 s window by package; assumption until a real sample, then tighten or drop.
 */
fun isDuplicateCall(f: Facts, pending: List<Aviso>, now: Long): Boolean {
    val t = f.time.takeIf { it > 0 } ?: now
    return f.category == MISSED_CALL && pending.any { it.category == MISSED_CALL && it.pkg != f.pkg && abs(t - it.last) < 60_000 }
}

data class AppGroup(val label: String, val priority: Priority, val rows: List<Aviso>)

data class HomeAvisos(val groups: List<AppGroup>, val summary: List<Aviso>)

/**
 * SPEC 5.3 / design F2: `alta` groups before `normal`, the group with the newest alert first, newest row
 * first. Grouped by rule label when there is one (both missed-call posters → `llamadas`).
 */
fun groupForHome(pending: List<Aviso>, appLabel: (String) -> String): HomeAvisos {
    val groups = pending
        .filter { it.priority == Priority.HIGH || it.priority == Priority.NORMAL }
        .groupBy { it.label ?: it.pkg }
        .map { (_, rows) ->
            val first = rows.first()
            AppGroup(
                label = first.label ?: appLabel(first.pkg),
                priority = if (rows.any { it.priority == Priority.HIGH }) Priority.HIGH else Priority.NORMAL,
                rows = rows.sortedByDescending { it.last },
            )
        }
        .sortedWith(compareBy<AppGroup> { it.priority.ordinal }.thenByDescending { it.rows.first().last })
    val summary = pending.filter { it.priority == Priority.SUMMARY }.sortedByDescending { it.last }
    return HomeAvisos(groups, summary)
}

/** Home item title (design F2, 2026-11-08): "whatsapp · mamá (3)"; the count only for conversations. */
fun itemTitle(appLabel: String, a: Aviso): String =
    listOfNotNull(appLabel, a.sender?.takeIf { it.isNotBlank() }).joinToString(" · ") +
        if (a.conversation) " (${a.messages})" else ""

/** Home item second line: the latest message, or nothing. */
fun itemText(a: Aviso): String? = a.text?.takeIf { it.isNotBlank() }

/** One-line form for `:avisos`: "mamá: ¿vienes el domingo?" */
fun rowText(a: Aviso): String =
    listOfNotNull(a.sender, a.text).filter { it.isNotBlank() }.joinToString(": ").ifEmpty { "aviso" }

/** "fútbol (5)": the conversation title (Facts.sender for groups) and its message count. */
fun groupText(a: Aviso): String = "${a.sender?.takeIf { it.isNotBlank() } ?: a.label ?: "grupo"} (${a.messages})"

private val HOUR = DateTimeFormatter.ofPattern("HH:mm")
private val DAY = DateTimeFormatter.ofPattern("d MMM", EsCl)

/** `:avisos`: "14:22" today, "ayer", else "3 nov". */
fun historyStamp(time: Long, now: Long, zone: ZoneId): String {
    val t = Instant.ofEpochMilli(time).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (t.toLocalDate()) {
        today -> HOUR.format(t)
        today.minusDays(1) -> "ayer"
        else -> DAY.format(t).replace(".", "") // es-CL short months come with a dot: "nov."
    }
}

/** "14:22  whatsapp · mamá: hola  abierto" (no state while pending). */
fun historyLine(a: Aviso, now: Long, zone: ZoneId, appLabel: (String) -> String): String =
    "${historyStamp(a.arrived, now, zone)}  ${a.label ?: appLabel(a.pkg)} · ${rowText(a)}" +
        a.resolution?.let { "  $it" }.orEmpty()

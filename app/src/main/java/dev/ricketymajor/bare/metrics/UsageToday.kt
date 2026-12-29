package dev.ricketymajor.bare.metrics

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

/** Subset of android.app.usage.UsageEvents.Event types (same values), so summarize() runs on the JVM. */
object EventType {
    const val RESUMED = 1 // ACTIVITY_RESUMED
    const val PAUSED = 2 // ACTIVITY_PAUSED
    const val SCREEN_OFF = 16 // SCREEN_NON_INTERACTIVE
    const val KEYGUARD_SHOWN = 17
    const val KEYGUARD_HIDDEN = 18
}

data class UsageEvent(val pkg: String, val type: Int, val time: Long)

data class Today(val perApp: Map<String, Long>, val unlocks: Int) {
    val totalMs: Long get() = perApp.values.sum()
}

/**
 * Foreground time per app: one app in front at a time; a segment ends when another app resumes,
 * the app pauses, or the screen turns off or locks. Unlocks = KEYGUARD_HIDDEN events.
 * ponytail: an app already in front at midnight counts from its next resume; split screen counts one app.
 * F3 checks the ±5 % against Digital Wellbeing.
 */
fun summarize(events: List<UsageEvent>, end: Long, exclude: String): Today {
    val perApp = HashMap<String, Long>()
    var unlocks = 0
    var current: String? = null
    var since = 0L
    fun close(at: Long) {
        current?.let { perApp[it] = (perApp[it] ?: 0L) + (at - since) }
        current = null
    }
    for (e in events) {
        when (e.type) {
            EventType.RESUMED -> if (e.pkg != current) {
                close(e.time)
                current = e.pkg
                since = e.time
            }
            EventType.PAUSED -> if (e.pkg == current) close(e.time)
            EventType.SCREEN_OFF, EventType.KEYGUARD_SHOWN -> close(e.time)
            EventType.KEYGUARD_HIDDEN -> unlocks++
        }
    }
    close(end)
    perApp.remove(exclude)
    return Today(perApp, unlocks)
}

fun hm(ms: Long): String = "%d:%02d".format(ms / 3_600_000, ms / 60_000 % 60)

/** Home metrics; the M3 parts (design F3) appear only when > 0. */
fun metricsLine(today: Today?, noReason: Int = 0, evasions: Int = 0): String =
    if (today == null) {
        "sin acceso a uso · :ayuda"
    } else {
        listOfNotNull(
            "hoy: ${today.unlocks} ${if (today.unlocks == 1) "desbloqueo" else "desbloqueos"}",
            "${today.totalMs / 60_000} min",
            "$noReason sin motivo".takeIf { noReason > 0 },
            (if (evasions == 1) "1 evasión" else "$evasions evasiones").takeIf { evasions > 0 },
        ).joinToString(" · ")
    }

class UsageReader(private val context: Context) {
    @Suppress("DEPRECATION") // deprecated at API 36+, still the call for the SDK 34 phone and minSdk 30
    fun hasAccess(): Boolean = context.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName,
    ) == AppOpsManager.MODE_ALLOWED

    fun startOfToday(): Long = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Events since local midnight; null without usage access. Call off the main thread. */
    fun events(now: Long = System.currentTimeMillis()): List<UsageEvent>? {
        if (!hasAccess()) return null
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(startOfToday(), now)
        val e = UsageEvents.Event()
        val list = ArrayList<UsageEvent>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            list += UsageEvent(e.packageName, e.eventType, e.timeStamp)
        }
        return list
    }

    fun today(now: Long = System.currentTimeMillis()): Today? = events(now)?.let { summarize(it, now, context.packageName) }
}

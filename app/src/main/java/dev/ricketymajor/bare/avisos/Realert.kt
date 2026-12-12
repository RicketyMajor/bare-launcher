package dev.ricketymajor.bare.avisos

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.ricketymajor.bare.BareApp
import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.config.RealertRules
import dev.ricketymajor.bare.home.HomeActivity
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private const val MINUTE = 60_000L
private const val TOLERANCE = MINUTE // ±1 min: one alarm also covers alerts almost due (ADR-008)

/** "23:00-07:30" → (23:00, 07:30); anything else → null (no quiet hours). */
fun parseQuiet(s: String): Pair<LocalTime, LocalTime>? = runCatching {
    val parts = s.split('-').map { LocalTime.parse(it.trim()) }
    if (parts.size == 2) parts[0] to parts[1] else null
}.getOrNull()

fun inQuiet(t: LocalTime, q: Pair<LocalTime, LocalTime>?): Boolean {
    val (start, end) = q ?: return false
    return if (start <= end) t >= start && t < end else t >= start || t < end
}

/**
 * Step k (0-based) is due at last message + minutes[0] + … + minutes[k], counted from arrival when the message
 * was delivered late (phone offline overnight): nobody has seen it yet, so no instant re-alert.
 */
fun stepDueAt(a: Aviso, k: Int, minutes: List<Int>): Long = maxOf(a.last, a.arrived) + minutes.take(k + 1).sum() * MINUTE

private fun waiting(a: Aviso, steps: Int) =
    a.priority == Priority.HIGH && a.seenAt == null && a.resolvedAt == null && a.steps < steps

/** The single alarm (ADR-008): the earliest pending step among unseen `alta` alerts. */
fun nextAt(pending: List<Aviso>, cfg: RealertRules): Long? =
    pending.filter { waiting(it, cfg.minutes.size) }.minOfOrNull { stepDueAt(it, it.steps, cfg.minutes) }

data class Fire(val updated: List<Aviso>, val notify: Boolean)

/**
 * The alarm went off. Each waiting alert uses every step due by now (±1 min) at once, so a late alarm
 * never notifies twice. In quiet hours steps are used silently (no catch-up later), except missed calls.
 */
fun fire(pending: List<Aviso>, now: Long, cfg: RealertRules, zone: ZoneId): Fire {
    val n = cfg.minutes.size
    val updated = pending.filter { waiting(it, n) }.mapNotNull { a ->
        val due = (0 until n).count { stepDueAt(a, it, cfg.minutes) <= now + TOLERANCE }
        if (due > a.steps) a.copy(steps = due) else null
    }
    val quiet = inQuiet(Instant.ofEpochMilli(now).atZone(zone).toLocalTime(), parseQuiet(cfg.quiet))
    return Fire(updated, updated.any { !quiet || it.category == MISSED_CALL })
}

/** "2 avisos sin ver: gmail, mamá" — who wrote for conversations, the app otherwise. Never the message text. */
fun realertText(pending: List<Aviso>, appLabel: (String) -> String): String? {
    val unseen = pending.filter { it.priority == Priority.HIGH && it.seenAt == null && it.resolvedAt == null }
    if (unseen.isEmpty()) return null
    val names = unseen.sortedByDescending { it.last }
        .map { a -> (if (a.conversation) a.sender else null) ?: a.label ?: appLabel(a.pkg) }
        .distinct()
    return "${unseen.size} ${if (unseen.size == 1) "aviso" else "avisos"} sin ver: ${names.joinToString(", ")}"
}

/** ADR-008: one exact alarm while idle when allowed (USE_EXACT_ALARM), inexact otherwise; null cancels. */
class RealertAlarm(context: Context) {
    private val am = context.getSystemService(AlarmManager::class.java)
    private val pi = PendingIntent.getBroadcast(
        context, 0, Intent(context, RealertReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun set(at: Long?) {
        when {
            at == null -> am.cancel(pi)
            Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms() ->
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}

/** Design F2: "2 avisos sin ver: gmail, mamá", long–short–long + system sound; tap opens home. */
class RealertNotifier(private val context: Context) {
    private val nm = context.getSystemService(NotificationManager::class.java)

    init {
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "re-avisos", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "avisos importantes sin ver"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 200, 200, 200, 600)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC // user choice: names visible when locked
            },
        )
    }

    fun enabled(): Boolean = nm.areNotificationsEnabled()

    fun show(text: String) {
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder) // Android requires an icon; framework one
                .setContentTitle("bare")
                .setContentText(text)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun clear() = nm.cancel(ID)

    private companion object {
        const val CHANNEL = "reavisos"
        const val ID = 1
    }
}

class RealertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        (context.applicationContext as BareApp).container.avisos.realert { result.finish() }
    }
}

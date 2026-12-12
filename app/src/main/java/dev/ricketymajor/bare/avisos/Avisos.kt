package dev.ricketymajor.bare.avisos

import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.util.Log
import dev.ricketymajor.bare.config.AvisosRules
import dev.ricketymajor.bare.config.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * M2 alerts (ADR-010): Room is the source of truth. Every change is a job on one queue, so listener
 * events stay in order and each read-modify-write is atomic. contentIntents can't be stored: they live
 * here in memory and `resync` rebuilds them when the listener reconnects.
 */
class Avisos(
    private val dao: AvisoDao,
    private val rules: AvisosRules,
    private val ownPackage: String,
    scope: CoroutineScope,
    private val alarm: RealertAlarm,
    private val notifier: RealertNotifier,
    private val appLabel: (String) -> String,
) {
    val pending: Flow<List<Aviso>> = dao.pending()
    fun history(since: Long): Flow<List<Aviso>> = dao.since(since)

    /** Set by AvisosService while connected; cancelling notifications needs it. */
    @Volatile var service: NotificationListenerService? = null

    private val intents = ConcurrentHashMap<String, PendingIntent>()
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (job in queue) {
                // Error text never includes notification content (Room/SQL messages only).
                runCatching {
                    job()
                    refresh()
                }.onFailure { Log.w(TAG, "avisos job failed", it) }
            }
        }
    }

    private fun enqueue(job: suspend () -> Unit) {
        queue.trySend(job)
    }

    fun intentOf(key: String): PendingIntent? = intents[key]

    fun posted(f: Facts, intent: PendingIntent?) = enqueue { post(f, intent) }

    private suspend fun post(f: Facts, intent: PendingIntent?) {
        val c = classify(f, rules, ownPackage)
        if (c == null) { // now ignored (an update, or rules changed since it was stored): it leaves home
            dao.pendingByKey(f.key)?.let { dao.resolve(it.id, System.currentTimeMillis(), Resolution.REMOVED) }
            return
        }
        intent?.let { intents[f.key] = it }
        val now = System.currentTimeMillis()
        val old = dao.pendingByKey(f.key)
        val prev = if (old == null) dao.latestByKey(f.key)?.takeIf { isRepost(it, f) } else null
        when {
            old != null -> dao.update(merge(old, f, c))
            prev != null -> revive(prev, f, c)?.let { dao.update(it) }
            !isDuplicateCall(f, dao.pendingNow(), now) -> dao.insert(newAviso(f, c, now))
        }
        if (c.openWith != null) cancel(f.key) // SPEC M2: `abrir_con` alerts never stay in the tray
    }

    fun removed(key: String, reason: Int) = enqueue {
        intents.remove(key)
        val how = if (reason == NotificationListenerService.REASON_CLICK) Resolution.OPENED else Resolution.REMOVED
        dao.pendingByKey(key)
            ?.takeIf { it.openWith == null } // abrir_con: we removed it ourselves; descartar already resolved its row
            ?.let { dao.resolve(it.id, System.currentTimeMillis(), how) }
    }

    /** After (re)connecting: alerts whose notification vanished while Bare was dead are resolved. */
    fun resync(active: List<Pair<Facts, PendingIntent?>>) = enqueue {
        val now = System.currentTimeMillis()
        val keys = active.mapTo(HashSet()) { it.first.key }
        dao.pendingNow()
            .filter { it.notifKey !in keys && it.openWith == null } // abrir_con ones were removed by us
            .forEach { dao.resolve(it.id, now, Resolution.REMOVED) }
        active.forEach { (f, pi) -> post(f, pi) }
    }

    fun markSeen(ids: List<Long>) = enqueue { dao.markSeen(ids, System.currentTimeMillis()) }

    fun realertsEnabled(): Boolean = notifier.enabled()

    /** ADR-009: on unlock, home comes forward only for an `alta` nobody has seen yet. */
    fun onUnlock(showHome: () -> Unit) = enqueue {
        if (rules.showOnUnlock && dao.pendingNow().any { it.priority == Priority.HIGH && it.seenAt == null }) {
            withContext(Dispatchers.Main) { showHome() }
        }
    }

    /** RealertReceiver: notify what is due, use the steps, and let refresh() set the next alarm. */
    fun realert(done: () -> Unit) = enqueue {
        try {
            val f = fire(dao.pendingNow(), System.currentTimeMillis(), rules.realert, ZoneId.systemDefault())
            f.updated.forEach { dao.update(it) }
            if (f.notify) realertText(dao.pendingNow(), appLabel)?.let(notifier::show)
            refresh()
        } finally {
            done()
        }
    }

    /** After every job: purge (design F2: content kept 7 days), one alarm for the earliest due step, our notification away once nothing unseen is left. */
    private suspend fun refresh() {
        dao.purge(System.currentTimeMillis() - WEEK_MS)
        val pending = dao.pendingNow()
        alarm.set(nextAt(pending, rules.realert))
        if (realertText(pending, appLabel) == null) notifier.clear()
    }

    fun resolve(id: Long, how: String) = enqueue { dao.resolve(id, System.currentTimeMillis(), how) }

    fun dismiss(a: Aviso) = enqueue {
        cancel(a.notifKey)
        dao.resolve(a.id, System.currentTimeMillis(), Resolution.DISMISSED)
    }

    private fun cancel(key: String) {
        service?.cancelNotification(key)
    }

    private companion object {
        const val TAG = "Avisos"
    }
}

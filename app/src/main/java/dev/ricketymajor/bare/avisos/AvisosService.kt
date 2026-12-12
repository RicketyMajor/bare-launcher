package dev.ricketymajor.bare.avisos

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.ricketymajor.bare.BareApp
import dev.ricketymajor.bare.home.HomeActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Notification metadata only — never titles, texts or people (SPEC §0, M2). */
data class AvisoEvent(
    val kind: Char, // '+' posted, '-' removed, '=' already active when the listener connected
    val time: Long,
    val pkg: String,
    val channel: String?,
    val category: String?,
    val groupConversation: Boolean,
    val conversation: Boolean,
    val ongoing: Boolean,
    val importance: Int,
    val template: String?,
    val messages: Int,
    val extrasKeys: List<String>,
)

class AvisosService : NotificationListenerService() {

    private val avisos by lazy { (application as BareApp).container.avisos }

    private var unlockRegistered = false
    private val unlock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            avisos.onUnlock {
                startActivity(Intent(this@AvisosService, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    override fun onListenerConnected() {
        if (!unlockRegistered) {
            // USER_PRESENT can't be declared in the manifest; protected system broadcast, no export flag needed.
            registerReceiver(unlock, IntentFilter(Intent.ACTION_USER_PRESENT))
            unlockRegistered = true
        }
        avisos.service = this
        val ranking = currentRanking
        val active = activeNotifications.orEmpty()
        active.forEach { record(it, ranking, '=') }
        avisos.resync(active.map { factsOf(it, ranking) to it.notification.contentIntent })
    }

    override fun onListenerDisconnected() {
        avisos.service = null
        unregisterUnlock()
    }

    override fun onDestroy() {
        unregisterUnlock()
        super.onDestroy()
    }

    private fun unregisterUnlock() {
        if (unlockRegistered) {
            unregisterReceiver(unlock)
            unlockRegistered = false
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        record(sbn, rankingMap, '+')
        avisos.posted(factsOf(sbn, rankingMap), sbn.notification.contentIntent)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        record(sbn, rankingMap, '-')
        avisos.removed(sbn.key, reason)
    }

    private fun record(sbn: StatusBarNotification, rankingMap: RankingMap, kind: Char) {
        val ranking = Ranking().also { rankingMap.getRanking(sbn.key, it) }
        val n = sbn.notification
        val event = AvisoEvent(
            kind = kind,
            time = System.currentTimeMillis(),
            pkg = sbn.packageName,
            channel = redact(n.channelId),
            category = n.category,
            groupConversation = n.extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION),
            conversation = ranking.isConversation,
            ongoing = sbn.isOngoing,
            importance = ranking.channel?.importance ?: -1,
            template = n.extras.getString(Notification.EXTRA_TEMPLATE)?.substringAfter('$'),
            messages = messagesOf(n)?.size ?: 0,
            extrasKeys = n.extras.keySet().sorted(),
        )
        events.update { (listOf(event) + it).take(MAX_EVENTS) }
    }

    companion object {
        private const val MAX_EVENTS = 100

        // ponytail: in-memory metadata log for :avisos-debug only; alerts themselves live in Room (ADR-010)
        val events = MutableStateFlow(emptyList<AvisoEvent>())

        // Conversation channel ids embed the shortcut id, often a phone number.
        private val longDigits = Regex("\\d{6,}")
        private fun redact(s: String?) = s?.replace(longDigits, "#")
    }
}

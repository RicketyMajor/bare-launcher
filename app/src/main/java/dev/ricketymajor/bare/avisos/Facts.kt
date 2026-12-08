package dev.ricketymajor.bare.avisos

import android.app.Notification
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Notification.CATEGORY_MISSED_CALL, without Android types so JVM tests can use it. */
const val MISSED_CALL = "missed_call"

/**
 * What Bare keeps from one notification. [sender], [text] are content: Room and the screen only,
 * never logs (SPEC §0). [time] is the last message's time (or `when`); a newer one means a new message.
 */
data class Facts(
    val key: String,
    val pkg: String,
    val channel: String?,
    val category: String?,
    val group: Boolean,
    val conversation: Boolean,
    val ongoing: Boolean,
    val groupSummary: Boolean,
    val media: Boolean,
    val time: Long,
    val sender: String?,
    val text: String?,
    val messages: Int,
)

/**
 * Design F2 assumptions until real samples confirm them: the group count is the size of
 * EXTRA_MESSAGES (else `number`), and the last message's "time" (else `when`) moves on each new message.
 */
fun factsOf(sbn: StatusBarNotification, rankingMap: NotificationListenerService.RankingMap): Facts {
    val ranking = NotificationListenerService.Ranking().also { rankingMap.getRanking(sbn.key, it) }
    val n = sbn.notification
    val x = n.extras
    val template = x.getString(Notification.EXTRA_TEMPLATE)?.substringAfter('$')
    val messages = messagesOf(n)
    val last = messages?.lastOrNull() as? Bundle
    val group = x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION)
    val title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    return Facts(
        key = sbn.key,
        pkg = sbn.packageName,
        channel = n.channelId,
        category = n.category,
        group = group,
        conversation = ranking.isConversation || template == "MessagingStyle",
        // Android 14 drops FLAG_ONGOING_EVENT from foreground-service notifications (Tailscale, MIUI security):
        // a running service is still status, never a message.
        ongoing = sbn.isOngoing || (n.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0,
        groupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
        media = template == "MediaStyle" || x.containsKey(Notification.EXTRA_MEDIA_SESSION),
        time = last?.getLong("time")?.takeIf { it > 0 } ?: n.`when`,
        sender = if (group) x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString() ?: title else title,
        text = last?.getCharSequence("text")?.toString() ?: x.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        messages = messages?.size ?: n.number.takeIf { it > 0 } ?: 1,
    )
}

@Suppress("DEPRECATION") // the typed overload is API 33+; minSdk is 30
fun messagesOf(n: Notification): Array<Parcelable>? = n.extras.getParcelableArray(Notification.EXTRA_MESSAGES)

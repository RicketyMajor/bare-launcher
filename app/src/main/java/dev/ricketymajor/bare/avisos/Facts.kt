package dev.ricketymajor.bare.avisos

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

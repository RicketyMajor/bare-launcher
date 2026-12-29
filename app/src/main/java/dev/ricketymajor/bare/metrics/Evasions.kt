package dev.ricketymajor.bare.metrics

/** An open started by Bare: results, pinned apps, shortcuts, alert taps, `[whatsapp]`. */
data class BareOpen(val pkg: String, val time: Long)

/** An `alta`/`normal` alert block and when it stopped being pending (null = still pending). */
data class BlockSpan(val pkg: String, val arrived: Long, val resolvedAt: Long?)

const val OPEN_BEFORE_MS = 5_000L
const val OPEN_AFTER_MS = 1_000L

/**
 * M3 evasions (design F3): a new foreground session (RESUMED after another app) of a [watched] app with
 * no Bare open of it from 5 s before to 1 s after, and no pending block of it then. A block resolved up to
 * 5 s earlier still counts as pending: a tap in the system shade resolves it just before the resume.
 * ponytail: [watched] uses today's modes, not the mode at that hour; screen-off doesn't end a session.
 */
fun evasions(events: List<UsageEvent>, opens: List<BareOpen>, blocks: List<BlockSpan>, watched: (String) -> Boolean): Int {
    var last: String? = null
    var n = 0
    for (e in events) {
        if (e.type != EventType.RESUMED) continue
        val newSession = e.pkg != last
        last = e.pkg
        if (!newSession || !watched(e.pkg)) continue
        val fromBare = opens.any { it.pkg == e.pkg && it.time in (e.time - OPEN_BEFORE_MS)..(e.time + OPEN_AFTER_MS) }
        val hadBlock = blocks.any {
            it.pkg == e.pkg && it.arrived <= e.time && (it.resolvedAt == null || it.resolvedAt >= e.time - OPEN_BEFORE_MS)
        }
        if (!fromBare && !hadBlock) n++
    }
    return n
}

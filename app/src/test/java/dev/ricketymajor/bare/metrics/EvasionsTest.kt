package dev.ricketymajor.bare.metrics

import org.junit.Assert.assertEquals
import org.junit.Test

class EvasionsTest {
    private fun r(pkg: String, s: Long) = UsageEvent(pkg, EventType.RESUMED, s * 1000)
    private val watched = { pkg: String -> pkg == "wa" || pkg == "ig" }
    private fun count(events: List<UsageEvent>, opens: List<BareOpen> = emptyList(), blocks: List<BlockSpan> = emptyList()) =
        evasions(events, opens, blocks, watched)

    @Test
    fun aSessionFromOutsideBareCounts() = assertEquals(1, count(listOf(r("bare", 0), r("ig", 10))))

    @Test
    fun screensInsideTheAppAreOneSession() = assertEquals(1, count(listOf(r("ig", 10), r("ig", 20), r("ig", 30))))

    @Test
    fun otherEventsDontSplitASession() =
        assertEquals(1, count(listOf(r("ig", 10), UsageEvent("android", EventType.SCREEN_OFF, 20_000), r("ig", 30))))

    @Test
    fun aBareOpenInTheWindowDoesntCount() {
        val ev = listOf(r("bare", 0), r("wa", 10))
        assertEquals(0, count(ev, opens = listOf(BareOpen("wa", 5_000)))) // 5 s before
        assertEquals(0, count(ev, opens = listOf(BareOpen("wa", 11_000)))) // 1 s after
        assertEquals(1, count(ev, opens = listOf(BareOpen("wa", 4_999))))
        assertEquals(1, count(ev, opens = listOf(BareOpen("gm", 9_000))))
    }

    @Test
    fun aPendingBlockExcludesTheShadeTap() {
        val ev = listOf(r("wa", 10))
        assertEquals(0, count(ev, blocks = listOf(BlockSpan("wa", 1_000, null))))
        assertEquals(0, count(ev, blocks = listOf(BlockSpan("wa", 1_000, 9_800)))) // resolved by the tap itself
        assertEquals(1, count(ev, blocks = listOf(BlockSpan("wa", 1_000, 2_000)))) // resolved long before
        assertEquals(1, count(ev, blocks = listOf(BlockSpan("wa", 11_000, null)))) // arrived after
        assertEquals(1, count(ev, blocks = listOf(BlockSpan("gm", 1_000, null))))
    }

    @Test
    fun unwatchedAppsNeverCount() = assertEquals(0, count(listOf(r("bare", 0), r("gm", 10))))
}

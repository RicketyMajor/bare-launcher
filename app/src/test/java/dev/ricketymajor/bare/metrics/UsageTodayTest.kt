package dev.ricketymajor.bare.metrics

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageTodayTest {
    private val home = "dev.ricketymajor.bare"
    private fun ev(pkg: String, type: Int, minute: Long) = UsageEvent(pkg, type, minute * 60_000)

    @Test
    fun segmentsEndOnNextResumePauseOrScreenOff() {
        val today = summarize(
            listOf(
                ev(home, EventType.RESUMED, 0),
                ev("wa", EventType.RESUMED, 1), // home → whatsapp
                ev("wa", EventType.PAUSED, 6), // 5 min
                ev("gm", EventType.RESUMED, 6),
                ev("android", EventType.SCREEN_OFF, 8), // gmail 2 min
                ev("android", EventType.KEYGUARD_HIDDEN, 30),
                ev("gm", EventType.RESUMED, 30), // + 3 min until end
            ),
            end = 33 * 60_000,
            exclude = home,
        )
        assertEquals(mapOf("wa" to 5 * 60_000L, "gm" to 5 * 60_000L), today.perApp)
        assertEquals(1, today.unlocks)
        assertEquals(10 * 60_000L, today.totalMs)
    }

    @Test
    fun switchingActivitiesInsideAnAppKeepsCounting() {
        val today = summarize(
            listOf(
                ev("wa", EventType.RESUMED, 0),
                ev("wa", EventType.PAUSED, 2),
                ev("wa", EventType.RESUMED, 2),
                ev("wa", EventType.PAUSED, 4),
            ),
            end = 10 * 60_000,
            exclude = home,
        )
        assertEquals(mapOf("wa" to 4 * 60_000L), today.perApp)
    }

    @Test
    fun formats() {
        assertEquals("0:03", hm(3 * 60_000))
        assertEquals("1:05", hm(65 * 60_000))
        assertEquals("hoy: 1 desbloqueo · 52 min", metricsLine(Today(mapOf("a" to 52 * 60_000L), 1)))
        assertEquals("hoy: 14 desbloqueos · 0 min", metricsLine(Today(emptyMap(), 14)))
        assertEquals("sin acceso a uso · :ayuda", metricsLine(null))
    }
    @Test
    fun frictionPartsOnlyWhenPositive() {
        val t = Today(mapOf("wa" to 95 * 60_000L), unlocks = 23)
        assertEquals("hoy: 23 desbloqueos · 95 min", metricsLine(t))
        assertEquals("hoy: 23 desbloqueos · 95 min · 2 sin motivo · 1 evasión", metricsLine(t, noReason = 2, evasions = 1))
        assertEquals("hoy: 23 desbloqueos · 95 min · 3 evasiones", metricsLine(t, evasions = 3))
        assertEquals("sin acceso a uso · :ayuda", metricsLine(null, noReason = 2))
    }
}

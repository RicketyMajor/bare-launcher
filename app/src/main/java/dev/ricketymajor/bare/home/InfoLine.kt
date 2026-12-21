package dev.ricketymajor.bare.home

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.Settings
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.ricketymajor.bare.config.ClockRule
import dev.ricketymajor.bare.ui.tui.EsCl
import dev.ricketymajor.bare.ui.tui.Tui
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")
private val DATE = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", EsCl)

fun formatDate(date: LocalDate): String = DATE.format(date)

fun infoLine(nextAlarm: String?, battery: Int): String =
    listOfNotNull(nextAlarm, "batería $battery%").joinToString(" · ")

/** Alert mode (SPEC 5.3): "02:22 · evento 21:20 · 64%". */
fun compactInfo(time: String, nextAlarm: String?, battery: Int): String =
    listOfNotNull(time, nextAlarm, "$battery%").joinToString(" · ")

/**
 * Android only exposes the next "alarm clock", whoever set it; HyperOS's calendar provider sets
 * one per event reminder. Label by the app that created it (user decision 2026-11-07).
 * HyperOS's clock registers each alarm at every lead (1 h and 15 min before) and at its time, and a timer
 * once, all with the same showIntent; [clockSetting] is its own record of the real alarm (null: unreadable).
 * ponytail: package-name heuristic, enough for the system and Google calendars. 24-hour setting only;
 * a timer that ends exactly one lead before an alarm shows as that alarm.
 */
fun alarmText(trigger: LocalTime, creatorPackage: String?, clock: ClockRule = ClockRule(), clockSetting: String? = null): String {
    val at = trigger.truncatedTo(ChronoUnit.MINUTES)
    val time = CLOCK.format(at)
    if (creatorPackage?.contains("calendar") == true) return "evento $time"
    if (creatorPackage != clock.pkg || clockSetting == null) return "alarma $time"
    val real = HH_MM.find(clockSetting)?.destructured?.let { (h, m) -> runCatching { LocalTime.of(h.toInt(), m.toInt()) }.getOrNull() }
    return if (real != null && (listOf(0) + clock.leadMinutes).any { at.plusMinutes(it.toLong()) == real }) "alarma ${CLOCK.format(real)}"
    else "temporizador $time"
}

private val HH_MM = Regex("""(\d{1,2}):(\d{2})""")

/** SPEC 5.2 top block: clock, Spanish date, next alarm, battery; one line when [compact] (5.3). Broadcast-driven only. */
@Composable
fun InfoBlock(clock: ClockRule, compact: Boolean = false) {
    val now by broadcastState(
        Intent.ACTION_TIME_TICK,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        Intent.ACTION_SCREEN_ON, // ticks stop while asleep
    ) { ZonedDateTime.now() }
    // TIME_TICK too: the clock may write its setting after the broadcast.
    val alarm by broadcastState(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED, Intent.ACTION_TIME_TICK) { nextAlarm(it, clock) }
    val battery by broadcastState(Intent.ACTION_BATTERY_CHANGED) {
        it.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }
    if (compact) {
        BasicText(compactInfo(CLOCK.format(now), alarm, battery), style = Tui.Item)
        return
    }
    BasicText(CLOCK.format(now), style = Tui.Clock)
    BasicText(formatDate(now.toLocalDate()), style = Tui.Item)
    BasicText(infoLine(alarm, battery), Modifier.padding(top = 4.dp), style = Tui.Small)
}

private fun nextAlarm(context: Context, clock: ClockRule): String? =
    context.getSystemService(AlarmManager::class.java).nextAlarmClock?.let {
        val creator = it.showIntent?.creatorPackage
        alarmText(
            Instant.ofEpochMilli(it.triggerTime).atZone(ZoneId.systemDefault()).toLocalTime(),
            creator,
            clock,
            clock.setting.takeIf { s -> s.isNotEmpty() && creator == clock.pkg }?.let { s -> systemSetting(context, s) },
        )
    }

/** Android 12+ refuses hidden settings to apps (SecurityException); then the line falls back to the plain next alarm. */
private fun systemSetting(context: Context, name: String): String? =
    try {
        Settings.System.getString(context.contentResolver, name)
    } catch (e: RuntimeException) { // never crash home
        null
    }

/**
 * Value read now and again on each of [actions]. All callers use protected system broadcasts,
 * which Android 14 lets a receiver register without RECEIVER_EXPORTED/NOT_EXPORTED.
 */
@Composable
fun <T> broadcastState(vararg actions: String, read: (Context) -> T): State<T> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(read(context)) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                state.value = read(c)
            }
        }
        context.registerReceiver(receiver, IntentFilter().apply { actions.forEach(::addAction) })
        onDispose { context.unregisterReceiver(receiver) }
    }
    return state
}

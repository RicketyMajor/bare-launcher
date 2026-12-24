package dev.ricketymajor.bare.home

import android.Manifest
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.Settings
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.ricketymajor.bare.config.ClockRule
import dev.ricketymajor.bare.search.parseClock
import dev.ricketymajor.bare.ui.tui.EsCl
import dev.ricketymajor.bare.ui.tui.Tui
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")
private val DATE = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", EsCl)

fun formatDate(date: LocalDate): String = DATE.format(date)

/** ponytail: columns that fit at 393 dp minus 48 dp margins (JetBrains Mono ≈ 0.6 em); re-measure on another phone. */
const val INFO_COLS = 40   // 14 sp event line
const val COMPACT_COLS = 28 // 20 sp compact line

/** U4: the next calendar event that hasn't started, within 24 h, not all-day. */
data class NextEvent(val start: ZonedDateTime, val title: String)

/** "21:20 cálculo ii" / "mañana 09:00 cálculo ii", title cut with "…" to [cols]; null when < 3 title chars fit. */
fun eventText(e: NextEvent, now: ZonedDateTime, cols: Int): String? {
    val head = (if (e.start.toLocalDate() == now.toLocalDate()) "" else "mañana ") + CLOCK.format(e.start) + " "
    val room = cols - head.length
    val title = e.title.lowercase()
    return when {
        title.length <= room -> head + title
        room < 3 -> null
        else -> head + title.take(room - 1) + "…"
    }
}

/** U4: the calendar's own "alarm" (an event reminder) is hidden once the event itself is shown. */
private fun visibleAlarm(alarm: String?, eventShown: Boolean) = alarm?.takeUnless { eventShown && it.startsWith("evento ") }

/** Room for the event assumes the calendar alarm is hidden: that's exactly when the event shows, so it never overflows. */
private fun withEvent(event: NextEvent?, now: ZonedDateTime, cols: Int, rest: (Boolean) -> List<String>): String {
    val shown = event?.let { e -> eventText(e, now, cols - rest(true).joinToString(" · ").length - 3) }
    return (listOfNotNull(shown) + rest(shown != null)).joinToString(" · ")
}

/** "alarma 07:30 · batería 64%"; the event has its own line below (review 2026-11-09: it didn't fit here). */
fun infoLine(nextAlarm: String?, battery: Int, eventShown: Boolean = false): String =
    listOfNotNull(visibleAlarm(nextAlarm, eventShown), "batería $battery%").joinToString(" · ")

/** Alert mode (SPEC 5.3): "02:22 · 21:20 cálculo… · 64%". */
fun compactInfo(time: String, event: NextEvent?, nextAlarm: String?, battery: Int, now: ZonedDateTime, cols: Int = COMPACT_COLS): String {
    val line = withEvent(event, now, cols - time.length - 3) { shown -> listOfNotNull(visibleAlarm(nextAlarm, shown), "$battery%") }
    return "$time · $line"
}

/** U4: first non-all-day event of a visible calendar starting in [now, now + 24 h]; null without READ_CALENDAR. */
fun queryNextEvent(context: Context, now: ZonedDateTime): NextEvent? {
    if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null
    val begin = now.toInstant().toEpochMilli()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
        .also { ContentUris.appendId(it, begin); ContentUris.appendId(it, begin + 24 * 60 * 60 * 1000L) }.build()
    return context.contentResolver.query(
        uri,
        arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.TITLE),
        "${CalendarContract.Instances.ALL_DAY} = 0 AND ${CalendarContract.Instances.VISIBLE} = 1 AND ${CalendarContract.Instances.BEGIN} >= ?",
        arrayOf(begin.toString()),
        "${CalendarContract.Instances.BEGIN} ASC",
    )?.use { c ->
        if (!c.moveToFirst()) null
        else NextEvent(Instant.ofEpochMilli(c.getLong(0)).atZone(ZoneId.systemDefault()), c.getString(1).orEmpty())
    }
}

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
    val real = parseClock(clockSetting.substringAfterLast(' '))?.let { (h, m) -> LocalTime.of(h, m) } // "Sun 23:58"
    return if (real != null && (listOf(0) + clock.leadMinutes).any { at.plusMinutes(it.toLong()) == real }) "alarma ${CLOCK.format(real)}"
    else "temporizador $time"
}

/** SPEC 5.2 top block: clock, Spanish date, next alarm, battery; one line when [compact] (5.3). Broadcast-driven only. */
@Composable
fun InfoBlock(clock: ClockRule, event: NextEvent?, compact: Boolean = false) {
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
        BasicText(compactInfo(CLOCK.format(now), event, alarm, battery, now), style = Tui.Item)
        return
    }
    BasicText(CLOCK.format(now), style = Tui.Clock)
    BasicText(formatDate(now.toLocalDate()), style = Tui.Item)
    val eventLine = event?.let { eventText(it, now, INFO_COLS) }
    BasicText(infoLine(alarm, battery, eventShown = eventLine != null), Modifier.padding(top = 4.dp), style = Tui.Small)
    eventLine?.let { BasicText(it, style = Tui.Small) }
}

/**
 * U4: re-queried on calendar changes (ContentObserver), once the shown event starts, on the first grant
 * and every hour (the 24 h window slides), all off TIME_TICK. Called once from home, above both screens,
 * so switching alerts ↔ apps keeps the event instead of re-querying it from null.
 */
@Composable
fun nextEvent(): NextEvent? {
    val context = LocalContext.current
    val now by broadcastState(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_SCREEN_ON) { ZonedDateTime.now() }
    val granted = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    var changes by remember { mutableIntStateOf(0) }
    var event by remember { mutableStateOf<NextEvent?>(null) }
    DisposableEffect(granted) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                changes++
            }
        }
        val registered = granted && runCatching {
            context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        }.isSuccess
        onDispose { if (registered) context.contentResolver.unregisterContentObserver(observer) }
    }
    val started = event?.let { !now.isBefore(it.start) } ?: false
    LaunchedEffect(granted, changes, started, now.hour) {
        event = withContext(Dispatchers.IO) { runCatching { queryNextEvent(context, ZonedDateTime.now()) }.getOrNull() } // never crash home
    }
    return event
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

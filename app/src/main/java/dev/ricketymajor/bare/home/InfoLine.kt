package dev.ricketymajor.bare.home

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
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
import dev.ricketymajor.bare.ui.tui.EsCl
import dev.ricketymajor.bare.ui.tui.Tui
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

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
 * ponytail: package-name heuristic, enough for the system and Google calendars.
 */
fun alarmText(time: String, creatorPackage: String?): String =
    if (creatorPackage?.contains("calendar") == true) "evento $time" else "alarma $time"

/** SPEC 5.2 top block: clock, Spanish date, next alarm, battery; one line when [compact] (5.3). Broadcast-driven only. */
@Composable
fun InfoBlock(compact: Boolean = false) {
    val now by broadcastState(
        Intent.ACTION_TIME_TICK,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        Intent.ACTION_SCREEN_ON, // ticks stop while asleep
    ) { ZonedDateTime.now() }
    val alarm by broadcastState(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED) { nextAlarm(it) }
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

private fun nextAlarm(context: Context): String? =
    context.getSystemService(AlarmManager::class.java).nextAlarmClock?.let {
        alarmText(
            CLOCK.format(Instant.ofEpochMilli(it.triggerTime).atZone(ZoneId.systemDefault())),
            it.showIntent?.creatorPackage,
        )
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

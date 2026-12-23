package dev.ricketymajor.bare.search

/** `:` commands match by their first word (`:te 5` → `:temporizador`), at most [MAX_RESULTS] (design utilidades). */
fun matchCommands(text: String, commands: List<String>): List<String> =
    commands.filter { it.startsWith(text.substringBefore(' ')) }.take(MAX_RESULTS)

fun commandArg(text: String): String = text.substringAfter(' ', "").trim()

/** U2 `:temporizador N`: whole minutes, up to 24 h (AlarmClock.EXTRA_LENGTH tops out at 86400 s). */
fun parseMinutes(arg: String): Int? = arg.toIntOrNull()?.takeIf { it in 1..1440 }

private val HH_MM = Regex("""(\d{1,2}):(\d{2})""")

/** U2 `:alarma HH:MM`. */
fun parseClock(arg: String): Pair<Int, Int>? {
    val (h, m) = HH_MM.matchEntire(arg)?.destructured ?: return null
    return (h.toInt() to m.toInt()).takeIf { it.first in 0..23 && it.second in 0..59 }
}

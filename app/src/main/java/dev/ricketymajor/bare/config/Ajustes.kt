package dev.ricketymajor.bare.config

import dev.ricketymajor.bare.friction.validProfile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * `files/ajustes.json` (ADR-011): only what `:ajustes` edits, applied over the APK's `reglas.json`.
 * Null / absent = the APK's value. [modes] merges app by app (mode only; aliases and names stay).
 */
@Serializable
data class Ajustes(
    val version: Int = 1,
    @SerialName("modos") val modes: Map<String, Mode> = emptyMap(),
    @SerialName("espera_motivo_s") val motiveWaitS: Int? = null,
    @SerialName("espera_relajar_min") val relaxWaitMin: Int? = null,
    /** D4, used by the Instagram micro-app in F4. Never in the repo. */
    @SerialName("perfiles_instagram") val igProfiles: List<String>? = null,
    @SerialName("fijas") val pinned: List<String>? = null,
    @SerialName("atajos") val shortcuts: List<Shortcut>? = null,
    @SerialName("pendiente") val pending: Pending? = null,
)

/** A relaxing change waiting for `[aplicar]`, allowed in [from]..[until] (epoch ms). */
@Serializable
data class Pending(
    @SerialName("cambio") val change: Ajustes,
    @SerialName("desde") val from: Long,
    @SerialName("hasta") val until: Long,
)

object AjustesJson {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        prettyPrint = true
    }

    /** Throws IllegalArgumentException (SerializationException is one) when [text] isn't a valid `ajustes.json`. */
    fun parse(text: String): Ajustes = json.decodeFromString(Ajustes.serializer(), text)

    fun encode(a: Ajustes): String = json.encodeToString(Ajustes.serializer(), a)
}

/** The rules the whole app uses: [base] (APK) with [a] on top. */
fun effective(base: Rules, a: Ajustes): Rules = base.copy(
    general = base.general.copy(relaxWaitMin = a.relaxWaitMin ?: base.general.relaxWaitMin),
    home = base.home.copy(pinned = a.pinned ?: base.home.pinned, shortcuts = a.shortcuts ?: base.home.shortcuts),
    motive = base.motive.copy(waitSeconds = a.motiveWaitS ?: base.motive.waitSeconds),
    apps = base.apps + a.modes.mapValues { (pkg, mode) -> (base.apps[pkg] ?: AppRule()).copy(mode = mode) },
)

/** The JSON word for each mode, as `:ajustes` shows it. */
val Mode.label: String
    get() = when (this) {
        Mode.FREE -> "libre"
        Mode.HIDDEN -> "oculta"
        Mode.WITH_REASON -> "con-motivo"
        Mode.MICRO_APP -> "micro-app"
        Mode.BLOCKED -> "bloqueada"
    }

/** `[aplicar]` stays available this long after the wait (design F3). */
const val APPLY_WINDOW_MS = 3_600_000L

/** Strictness (design F3): libre < oculta < con-motivo = micro-app < bloqueada. */
fun rank(m: Mode): Int = when (m) {
    Mode.FREE -> 0
    Mode.HIDDEN -> 1
    Mode.WITH_REASON, Mode.MICRO_APP -> 2
    Mode.BLOCKED -> 3
}

/** `:ajustes` inline picker (user change 2026-11-09: no tap-to-rotate, a stray tap changes nothing). `micro-app` is F4's. */
val PICKABLE_MODES = listOf(Mode.FREE, Mode.HIDDEN, Mode.WITH_REASON, Mode.BLOCKED)

/** [c] over [a]: modes app by app, everything else where [c] has a value. [a]'s pending stays. */
fun merge(a: Ajustes, c: Ajustes): Ajustes = a.copy(
    modes = a.modes + c.modes,
    motiveWaitS = c.motiveWaitS ?: a.motiveWaitS,
    relaxWaitMin = c.relaxWaitMin ?: a.relaxWaitMin,
    igProfiles = c.igProfiles ?: a.igProfiles,
    pinned = c.pinned ?: a.pinned,
    shortcuts = c.shortcuts ?: a.shortcuts,
)

/** Principle 5: true when [after] loosens anything [before] had. Pinned apps and shortcuts never count. */
fun relaxes(base: Rules, before: Ajustes, after: Ajustes): Boolean {
    val b = effective(base, before)
    val n = effective(base, after)
    return (before.modes.keys + after.modes.keys).any { rank(n.modeOf(it)) < rank(b.modeOf(it)) } ||
        n.motive.waitSeconds < b.motive.waitSeconds ||
        n.general.relaxWaitMin < b.general.relaxWaitMin ||
        !before.igProfiles.orEmpty().containsAll(after.igProfiles.orEmpty())
}

/**
 * Every edit and import goes through here. Hardening/neutral: applied now (a pending stays).
 * Relaxing (even mixed): the whole [c] joins the pending and the wait restarts, using the wait in force now.
 * Asking again for what is already pending changes nothing (the wait keeps running). The wait ends on a
 * whole minute, so `[aplicar] a las HH:MM` turns white at HH:MM:00.
 */
fun change(a: Ajustes, c: Ajustes, base: Rules, now: Long): Ajustes {
    val after = merge(a, c)
    if (!relaxes(base, a, after)) return after
    val joined = a.pending?.let { merge(it.change, c) } ?: c
    if (joined == a.pending?.change) return a
    val from = ceilMinute(now + effective(base, a).general.relaxWaitMin * 60_000L)
    return a.copy(pending = Pending(joined, from, from + APPLY_WINDOW_MS))
}

private fun ceilMinute(ms: Long): Long = (ms + 59_999) / 60_000 * 60_000

/** `[aplicar]`: the pending merged in, or null outside its window. */
fun applyPending(a: Ajustes, now: Long): Ajustes? =
    a.pending?.takeIf { now in it.from..it.until }?.let { merge(a, it.change).copy(pending = null) }

/** A pending past its window is dropped (checked when Bare starts and when `:ajustes` opens). */
fun expire(a: Ajustes, now: Long): Ajustes = if (a.pending != null && now > a.pending.until) a.copy(pending = null) else a

/** `pendiente: …` line: `whatsapp → libre · motivo → 3 s`. */
fun describe(c: Ajustes, label: (String) -> String): String = listOfNotNull(
    c.modes.entries.joinToString(" · ") { (pkg, m) -> "${label(pkg)} → ${m.label}" }.ifEmpty { null },
    c.motiveWaitS?.let { "motivo → $it s" },
    c.relaxWaitMin?.let { "relajar → $it min" },
    c.igProfiles?.let { "perfiles de instagram" },
    c.pinned?.let { "fijas" },
    c.shortcuts?.let { "atajos" },
).joinToString(" · ")

/** Import is a trust boundary (design F3): same limits as `:ajustes`. Null = OK. */
fun problems(a: Ajustes): String? = when {
    a.motiveWaitS != null && a.motiveWaitS !in 1..60 -> "espera_motivo_s fuera de 1–60"
    a.relaxWaitMin != null && a.relaxWaitMin !in 1..120 -> "espera_relajar_min fuera de 1–120"
    a.igProfiles.orEmpty().any { validProfile(it) != it } -> "perfil inválido"
    Mode.MICRO_APP in a.modes.values -> "micro-app llega en f4" // until F4 it would act as `libre`, skipping the wait
    else -> null
}

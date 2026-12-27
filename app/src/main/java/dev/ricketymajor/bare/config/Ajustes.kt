package dev.ricketymajor.bare.config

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

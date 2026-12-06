package dev.ricketymajor.bare.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** `reglas.json` (SPEC §7). F1 reads `general` and `apps`; other sections are ignored until their phase. */
@Serializable
data class Rules(
    val version: Int,
    val general: General = General(),
    @SerialName("inicio") val home: Home = Home(),
    val apps: Map<String, AppRule> = emptyMap(),
) {
    fun modeOf(pkg: String): Mode = apps[pkg]?.mode ?: general.defaultMode
    fun aliasesOf(pkg: String): List<String> = apps[pkg]?.alias.orEmpty()
}

@Serializable
data class General(
    @SerialName("teclado_automatico") val autoKeyboard: Boolean = false,
    @SerialName("abrir_con_coincidencia_unica") val autoOpenUnique: Boolean = true,
    @SerialName("exportar_notas") val exportNotes: Boolean = true,
    /** SPEC 4.2: apps not listed are `oculta`. */
    @SerialName("modo_por_defecto") val defaultMode: Mode = Mode.HIDDEN,
)

/** SPEC 5.2 (v0.3): pinned apps never move (emergencies); the shortcut row is always there. */
@Serializable
data class Home(
    @SerialName("fijas") val pinned: List<String> = emptyList(),
    @SerialName("atajos") val shortcuts: List<Shortcut> = emptyList(),
)

/** [open] is a package name, or [DIAL] for the dial pad. */
@Serializable
data class Shortcut(@SerialName("etiqueta") val label: String, @SerialName("abrir") val open: String) {
    companion object {
        const val DIAL = "marcar"
    }
}

@Serializable
data class AppRule(
    @SerialName("modo") val mode: Mode = Mode.HIDDEN,
    val alias: List<String> = emptyList(),
)

@Serializable
enum class Mode {
    @SerialName("libre") FREE,
    @SerialName("con-motivo") WITH_REASON,
    @SerialName("micro-app") MICRO_APP,
    @SerialName("oculta") HIDDEN,
    @SerialName("bloqueada") BLOCKED,
}

object RulesLoader {
    /** When nothing valid was ever loaded: every app free, so home stays usable. */
    val FALLBACK = Rules(version = 0, general = General(defaultMode = Mode.FREE))

    private val json = Json { ignoreUnknownKeys = true }

    data class Loaded(val rules: Rules, val error: String?)

    /** SPEC §7: if [text] is invalid, keep [previous] and report the error. */
    fun parseOrKeep(text: String, previous: Rules): Loaded = try {
        Loaded(json.decodeFromString(Rules.serializer(), text), null)
    } catch (e: IllegalArgumentException) { // SerializationException is an IllegalArgumentException
        Loaded(previous, e.message ?: "reglas.json inválido")
    }
}

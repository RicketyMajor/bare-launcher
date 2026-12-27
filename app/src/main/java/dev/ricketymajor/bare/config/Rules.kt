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
    @SerialName("avisos") val avisos: AvisosRules = AvisosRules(),
    val apps: Map<String, AppRule> = emptyMap(),
    /** M3 motive screen (design F3): wait and options; `nada en particular` is always added last by Bare. */
    @SerialName("motivo") val motive: MotiveRules = MotiveRules(),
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
    /** D7: minutes a relaxing change waits before `[aplicar]` (principle 5). */
    @SerialName("espera_para_relajar_min") val relaxWaitMin: Int = 10,
)

@Serializable
data class MotiveRules(
    /** D8: seconds after picking an option before `[abrir]`. */
    @SerialName("espera_segundos") val waitSeconds: Int = 5,
    /** Options for apps without their own list. */
    @SerialName("opciones") val options: List<String> = listOf("algo puntual"),
    /** Package → its options (third-party apps: config, not code). */
    @SerialName("por_app") val perApp: Map<String, List<String>> = emptyMap(),
)

/** SPEC 5.2 (v0.3): pinned apps never move (emergencies); the shortcut row is always there. */
@Serializable
data class Home(
    @SerialName("fijas") val pinned: List<String> = emptyList(),
    @SerialName("atajos") val shortcuts: List<Shortcut> = emptyList(),
    @SerialName("reloj") val clock: ClockRule = ClockRule(),
    /** U3 `[whatsapp]`: the app and its chat link (third-party route: config, CLAUDE.md). */
    @SerialName("whatsapp") val whatsapp: WhatsappRule? = null,
)

/** U3: `link` + E.164 digits opens a chat in `pkg`, e.g. `https://wa.me/56911111111`. */
@Serializable
data class WhatsappRule(
    @SerialName("paquete") val pkg: String,
    @SerialName("enlace") val link: String,
)

/** The system clock app: where it keeps its real next alarm, and how early it registers each one (utilidades.md). */
@Serializable
data class ClockRule(
    @SerialName("paquete") val pkg: String = "",
    @SerialName("ajuste") val setting: String = "",
    @SerialName("adelantos_min") val leadMinutes: List<Int> = emptyList(),
)

/** [open] is a package name, or [DIAL] for the dial pad. */
@Serializable
data class Shortcut(@SerialName("etiqueta") val label: String, @SerialName("abrir") val open: String) {
    companion object {
        const val DIAL = "marcar"
    }
}

/** SPEC §7 `avisos`, as changed by design F2: `reaviso.minutos` is the interval list, no `limpiar_bandeja_sistema`. */
@Serializable
data class AvisosRules(
    @SerialName("reglas") val rules: List<AvisoRule> = emptyList(),
    @SerialName("prioridad_por_defecto") val defaultPriority: Priority = Priority.NORMAL,
    @SerialName("reaviso") val realert: RealertRules = RealertRules(),
    @SerialName("mostrar_al_desbloquear") val showOnUnlock: Boolean = true,
)

/** Evaluated in order; the first match wins (SPEC §7). */
@Serializable
data class AvisoRule(
    @SerialName("si") val match: Match,
    @SerialName("prioridad") val priority: Priority,
    @SerialName("abrir_con") val openWith: String? = null,
    /** Header on home instead of the app name, e.g. `llamadas` for every missed-call poster. */
    @SerialName("etiqueta") val label: String? = null,
)

/** Null fields match anything. Never the exact channelId: WhatsApp/Telegram suffixes change (SPEC §11). */
@Serializable
data class Match(
    @SerialName("paquete") val pkg: String? = null,
    @SerialName("categoria") val category: String? = null,
    @SerialName("es_grupo") val group: Boolean? = null,
)

/** Declaration order is the display order on home. */
@Serializable
enum class Priority {
    @SerialName("alta") HIGH,
    @SerialName("normal") NORMAL,
    @SerialName("resumen") SUMMARY,
    @SerialName("ignorar") IGNORE,
}

/** Steps after the last message: 10, then 20, then 40 more minutes (design F2). Quiet `HH:mm-HH:mm`. */
@Serializable
data class RealertRules(
    @SerialName("minutos") val minutes: List<Int> = listOf(10, 20, 40),
    @SerialName("silencio") val quiet: String = "23:00-07:30",
)

@Serializable
data class AppRule(
    @SerialName("modo") val mode: Mode = Mode.HIDDEN,
    val alias: List<String> = emptyList(),
    /** Shown instead of the system label (pinned apps, alerts), e.g. `clock` → `reloj`. */
    @SerialName("nombre") val name: String? = null,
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

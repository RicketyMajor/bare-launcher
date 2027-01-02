package dev.ricketymajor.bare.friction

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dev.ricketymajor.bare.BareApp
import dev.ricketymajor.bare.config.Ajustes
import dev.ricketymajor.bare.config.AjustesJson
import dev.ricketymajor.bare.config.PICKABLE_MODES
import dev.ricketymajor.bare.config.describe
import dev.ricketymajor.bare.config.Shortcut
import dev.ricketymajor.bare.config.label
import dev.ricketymajor.bare.config.problems
import dev.ricketymajor.bare.home.HomeScreen
import dev.ricketymajor.bare.search.AppEntry
import dev.ricketymajor.bare.search.normalize
import dev.ricketymajor.bare.ui.tui.EsCl
import dev.ricketymajor.bare.ui.tui.Tui
import dev.ricketymajor.bare.ui.tui.TuiItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** `:ajustes` (design F3): tappable lines over `ajustes.json`; relaxing changes wait (principle 5). */
class AjustesActivity : ComponentActivity() {
    private val container by lazy { (application as BareApp).container }
    private val store by lazy { container.ajustes }
    private var query by mutableStateOf("")
    private var message by mutableStateOf<String?>(null)
    private var ask by mutableStateOf<Ask?>(null)

    /** The app whose inline mode picker is open (user change 2026-11-09: no tap-to-rotate). */
    private var picking by mutableStateOf<String?>(null)

    /** `[importar]`: the system picker (SAF), so no storage permission. */
    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::import) }

    /** The sorted app list on screen, for `[agregar]` (Enter takes the first match). */
    private var shown = emptyList<AppEntry>()

    /** What the input is for after tapping a line; null = filter the app list. */
    private enum class Ask(val hint: String) {
        MOTIVE("escribe los segundos de motivo (1–60) y enter"),
        RELAX("escribe los minutos para relajar (1–120) y enter"),
        PROFILE("escribe el @ y enter"),
        PINNED("escribe una app y enter"),
        SHORTCUT("escribe una app, o marcar, y enter"),
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent { Screen() }
    }

    override fun onResume() {
        super.onResume()
        store.expireNow()
    }

    @Composable
    private fun Screen() {
        val rules by store.rules.collectAsState()
        val ajustes by store.ajustes.collectAsState()
        val apps by container.catalog.apps.collectAsState()
        val focus = remember { FocusRequester() }
        LaunchedEffect(message) {
            if (message != null) {
                delay(2_000)
                message = null
            }
        }
        val listed = remember(apps) { apps.map { it.entry }.distinctBy { it.pkg }.sortedBy { it.label.lowercase(EsCl) } }
        SideEffect { shown = listed }
        val q = if (ask == null) normalize(query.trim()) else ""
        HomeScreen(
            query = query,
            onQueryChange = { query = it },
            onEnter = ::enter,
            lines = emptyList(),
            footer = message ?: ask?.hint ?: store.error?.let { "ajustes.json: $it" },
            focus = focus,
        ) {
            BasicText("bare › ajustes", Modifier.padding(bottom = 16.dp), style = Tui.Item)
            ajustes.pending?.let { p ->
                var tick by remember(p) { mutableIntStateOf(0) }
                LaunchedEffect(p) { // one delay until the window opens; not polling
                    val wait = p.from - System.currentTimeMillis()
                    if (wait > 0) {
                        delay(wait)
                        tick++
                    }
                }
                val ready = tick >= 0 && System.currentTimeMillis() >= p.from // reads tick: recomposes when the wait ends
                BasicText("pendiente: ${describe(p.change, container::appLabel)}", style = Tui.Small.copy(color = Tui.Text))
                Row {
                    TuiItem(
                        if (ready) "[aplicar]" else "[aplicar] a las ${hhmm(p.from)}",
                        Fit,
                        style = if (ready) Tui.Item else Tui.Item.copy(color = Tui.Secondary),
                    ) {
                        message = when {
                            store.apply() -> "aplicado"
                            System.currentTimeMillis() > p.until -> {
                                store.expireNow()
                                "caducó: pídelo de nuevo"
                            }
                            else -> "todavía no"
                        }
                    }
                    TuiItem("  [cancelar]", Fit) {
                        store.cancel()
                        message = "cancelado"
                    }
                }
            }
            Section("apps")
            listed.filter { matchesWords(it.label, q) }.forEach { app ->
                val mode = rules.modeOf(app.pkg)
                val next = ajustes.pending?.change?.modes?.get(app.pkg)?.let { " → ${it.label}" }.orEmpty()
                TuiItem("${app.label.lowercase()} · ${mode.label}$next") { picking = app.pkg.takeIf { it != picking } }
                if (picking == app.pkg) PICKABLE_MODES.forEach { m ->
                    // the current mode is grey and inert; picking another closes the picker
                    TuiItem("  [${m.label}]", style = if (m == mode) Tui.Item.copy(color = Tui.Secondary) else Tui.Item) {
                        if (m != mode) {
                            picking = null
                            submit(Ajustes(modes = mapOf(app.pkg to m)))
                        }
                    }
                }
            }
            Section("esperas")
            TuiItem("motivo · ${rules.motive.waitSeconds} s") { ask = Ask.MOTIVE; query = "" }
            TuiItem("relajar · ${rules.general.relaxWaitMin} min") { ask = Ask.RELAX; query = "" }
            Section("perfiles de instagram")
            ajustes.igProfiles.orEmpty().forEach { p -> // the @ is shown only here, on the phone (D4)
                TuiItem("@$p  [quitar]") { submit(Ajustes(igProfiles = ajustes.igProfiles.orEmpty() - p)) }
            }
            TuiItem("[agregar]") { ask = Ask.PROFILE; query = "" }
            Section("fijas")
            rules.home.pinned.forEachIndexed { i, pkg ->
                EditRow(container.appLabel(pkg), { Ajustes(pinned = rules.home.pinned.moveUp(i)) }, { Ajustes(pinned = rules.home.pinned - pkg) })
            }
            TuiItem("[agregar]") { ask = Ask.PINNED; query = "" }
            Section("atajos")
            rules.home.shortcuts.forEachIndexed { i, s ->
                EditRow(s.label, { Ajustes(shortcuts = rules.home.shortcuts.moveUp(i)) }, { Ajustes(shortcuts = rules.home.shortcuts - s) })
            }
            TuiItem("[agregar]") { ask = Ask.SHORTCUT; query = "" }
            Row(Modifier.padding(top = 16.dp)) {
                TuiItem("[exportar]", Fit) { export() }
                TuiItem("  [importar]", Fit) { pick.launch(arrayOf("*/*")) }
            }
        }
    }

    private fun export() = lifecycleScope.launch {
        val ok = withContext(Dispatchers.IO) { container.ajustesExport.write(AjustesJson.encode(store.ajustes.value.copy(pending = null))) }
        message = if (ok) "exportado a documents/bare/ajustes.json" else "no se pudo exportar"
    }

    /** An imported file never applies a relaxing change directly: it goes through change() like any edit. */
    private fun import(uri: Uri) = lifecycleScope.launch {
        val text = withContext(Dispatchers.IO) {
            try {
                contentResolver.openInputStream(uri)?.use { s -> readLimited(s, 65_536) }
            } catch (e: Exception) { // IOException, SecurityException
                null
            }
        } ?: run {
            message = "no se pudo leer el archivo"
            return@launch
        }
        val a = try {
            AjustesJson.parse(text)
        } catch (e: IllegalArgumentException) {
            message = "no se pudo importar: archivo inválido"
            return@launch
        }
        problems(a)?.let {
            message = "no se pudo importar: $it"
            return@launch
        }
        submit(a.copy(pending = null))
    }

    /** A pinned app or shortcut with its actions. [Fit]: TuiItem fills the width, so actions take only their text. */
    @Composable
    private fun EditRow(label: String, up: () -> Ajustes, remove: () -> Ajustes) {
        val action = Tui.Small.copy(color = Tui.Text)
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(label, Modifier.weight(1f), style = Tui.Item, maxLines = 1)
            TuiItem("[subir]", Fit, style = action) { submit(up()) }
            TuiItem("  [quitar]", Fit, style = action) { submit(remove()) }
        }
    }

    @Composable
    private fun Section(title: String) = BasicText(title, Modifier.padding(top = 16.dp, bottom = 4.dp), style = Tui.Small)

    private fun rules() = store.rules.value

    private fun enter() {
        val a = ask ?: return
        val text = query.trim()
        val n = text.toIntOrNull()
        val first = shown.firstOrNull { text.isNotEmpty() && matchesWords(it.label, normalize(text)) } // empty Enter adds nothing
        val c = when (a) {
            Ask.MOTIVE -> n?.takeIf { it in 1..60 }?.let { Ajustes(motiveWaitS = it) }
            Ask.RELAX -> n?.takeIf { it in 1..120 }?.let { Ajustes(relaxWaitMin = it) }
            Ask.PROFILE -> validProfile(text)?.let { p -> Ajustes(igProfiles = (store.ajustes.value.igProfiles.orEmpty() + p).distinct()) }
            Ask.PINNED -> first?.let { Ajustes(pinned = (rules().home.pinned + it.pkg).distinct()) }
            Ask.SHORTCUT -> if (normalize(text) == Shortcut.DIAL) {
                Ajustes(shortcuts = rules().home.shortcuts + Shortcut("teléfono", Shortcut.DIAL))
            } else {
                first?.let { Ajustes(shortcuts = rules().home.shortcuts + Shortcut(container.appLabel(it.pkg), it.pkg)) }
            }
        } ?: run {
            message = when (a) {
                Ask.MOTIVE, Ask.RELAX -> "fuera de rango"
                Ask.PROFILE -> "perfil inválido"
                Ask.PINNED, Ask.SHORTCUT -> "no encontrado"
            }
            return
        }
        submit(c)
        ask = null
        query = ""
    }

    /** Every edit and import: applied now, or pending; say from when `[aplicar]` works. */
    private fun submit(c: Ajustes) {
        val before = store.ajustes.value.pending
        val relaxing = store.change(c)
        val p = store.ajustes.value.pending
        message = when {
            !relaxing || p == null -> "listo"
            p == before -> "ya está pendiente: aplica desde las ${hhmm(p.from)}" // asking again keeps the wait
            else -> "pendiente: aplica desde las ${hhmm(p.from)}"
        }
    }

    private companion object {
        val Fit = Modifier.width(IntrinsicSize.Max)
        private val HHMM = DateTimeFormatter.ofPattern("HH:mm")
        fun hhmm(ms: Long): String = HHMM.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    }
}

/** At most [max] bytes as UTF-8, or null when the file is bigger (trust boundary). `readNBytes` is API 33+. */
private fun readLimited(s: java.io.InputStream, max: Int): String? {
    val buf = ByteArray(max + 1)
    var n = 0
    while (n < buf.size) {
        val r = s.read(buf, n, buf.size - n)
        if (r < 0) break
        n += r
    }
    return if (n > max) null else buf.decodeToString(0, n)
}

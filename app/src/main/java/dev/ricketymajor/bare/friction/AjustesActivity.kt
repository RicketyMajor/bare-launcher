package dev.ricketymajor.bare.friction

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import dev.ricketymajor.bare.BareApp
import dev.ricketymajor.bare.config.Ajustes
import dev.ricketymajor.bare.config.PICKABLE_MODES
import dev.ricketymajor.bare.config.label
import dev.ricketymajor.bare.home.HomeScreen
import dev.ricketymajor.bare.search.normalize
import dev.ricketymajor.bare.ui.tui.EsCl
import dev.ricketymajor.bare.ui.tui.Tui
import dev.ricketymajor.bare.ui.tui.TuiItem
import kotlinx.coroutines.delay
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

    /** What the input is for after tapping a line; null = filter the app list. */
    private enum class Ask(val hint: String) {
        MOTIVE("escribe los segundos de motivo (1–60) y enter"),
        RELAX("escribe los minutos para relajar (1–120) y enter"),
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
        val apps by container.catalog.apps.collectAsState()
        val focus = remember { FocusRequester() }
        LaunchedEffect(message) {
            if (message != null) {
                delay(2_000)
                message = null
            }
        }
        val listed = remember(apps) { apps.map { it.entry }.distinctBy { it.pkg }.sortedBy { it.label.lowercase(EsCl) } }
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
            Section("apps")
            listed.filter { q.isEmpty() || normalize(it.label).split(' ').any { w -> w.startsWith(q) } }.forEach { app ->
                val mode = rules.modeOf(app.pkg)
                TuiItem("${app.label.lowercase()} · ${mode.label}") { picking = app.pkg.takeIf { it != picking } }
                if (picking == app.pkg) PICKABLE_MODES.forEach { m ->
                    // the current mode is grey and inert; picking another closes the picker
                    TuiItem("  [${m.label}]", style = if (m == mode) Tui.Item.copy(color = Tui.Secondary) else Tui.Item) {
                        if (m != mode) {
                            picking = null
                            say(store.change(Ajustes(modes = mapOf(app.pkg to m))))
                        }
                    }
                }
            }
            Section("esperas")
            TuiItem("motivo · ${rules.motive.waitSeconds} s") { ask = Ask.MOTIVE; query = "" }
            TuiItem("relajar · ${rules.general.relaxWaitMin} min") { ask = Ask.RELAX; query = "" }
        }
    }

    @Composable
    private fun Section(title: String) = BasicText(title, Modifier.padding(top = 16.dp, bottom = 4.dp), style = Tui.Small)

    private fun enter() {
        val a = ask ?: return
        val n = query.trim().toIntOrNull()
        val c = when (a) {
            Ask.MOTIVE -> n?.takeIf { it in 1..60 }?.let { Ajustes(motiveWaitS = it) }
            Ask.RELAX -> n?.takeIf { it in 1..120 }?.let { Ajustes(relaxWaitMin = it) }
        } ?: run {
            message = "fuera de rango"
            return
        }
        say(store.change(c))
        ask = null
        query = ""
    }

    /** After a change: when it went pending, say from when `[aplicar]` works. */
    private fun say(pending: Boolean) {
        message = if (pending) "pendiente: aplica desde las ${hhmm(store.ajustes.value.pending?.from ?: 0)}" else "listo"
    }

    private companion object {
        private val HHMM = DateTimeFormatter.ofPattern("HH:mm")
        fun hhmm(ms: Long): String = HHMM.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    }
}

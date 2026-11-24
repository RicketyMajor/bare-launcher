package dev.ricketymajor.bare.home

import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Color
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import dev.ricketymajor.bare.BareApp
import dev.ricketymajor.bare.search.AppEntry
import dev.ricketymajor.bare.search.Hit
import dev.ricketymajor.bare.search.Input
import dev.ricketymajor.bare.search.Search
import dev.ricketymajor.bare.search.matchCommands
import dev.ricketymajor.bare.search.parseInput
import dev.ricketymajor.bare.search.searchApps
import kotlinx.coroutines.delay

data class LaunchableApp(val entry: AppEntry, val component: ComponentName, val user: UserHandle)

class HomeActivity : ComponentActivity() {

    private val container by lazy { (application as BareApp).container }
    private val launcherApps by lazy { getSystemService(LauncherApps::class.java) }

    private var apps by mutableStateOf(emptyList<LaunchableApp>())
    private var query by mutableStateOf("")
    private var message by mutableStateOf<String?>(null)
    private var confirm by mutableStateOf<LaunchableApp?>(null)
    private var resets by mutableIntStateOf(0)
    private var resumes by mutableIntStateOf(0)

    /** Only the debug build has AvisosDebugActivity (src/debug). */
    private val debugScreen by lazy {
        Intent().setClassName(this, "dev.ricketymajor.bare.avisos.AvisosDebugActivity")
            .takeIf { it.resolveActivity(packageManager) != null }
    }
    private val commands by lazy { listOfNotNull(debugScreen?.let { ":avisos-debug" }) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { } // back on home does nothing (SPEC 5.5)
        setContent { Home() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        resets++ // Home button: clear input and close the keyboard (SPEC 5.5)
    }

    override fun onResume() {
        super.onResume()
        resumes++
        // ponytail: reload on every resume; Task 8 replaces this with AppCatalog + LauncherApps.Callback
        apps = launcherApps.getActivityList(null, Process.myUserHandle())
            .filter { it.componentName.packageName != packageName }
            .map {
                LaunchableApp(
                    AppEntry(it.componentName.flattenToString(), it.componentName.packageName, it.label.toString()),
                    it.componentName,
                    it.user,
                )
            }
    }

    @Composable
    private fun Home() {
        val focus = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(resets) {
            if (resets > 0) {
                query = ""
                confirm = null
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }
        LaunchedEffect(resumes) {
            if (resumes > 0 && container.rules.general.autoKeyboard) focus.requestFocus() // D6
        }
        LaunchedEffect(message) {
            if (message != null) {
                delay(2_000)
                message = null
            }
        }

        val input = parseInput(query)
        val byId = remember(apps) { apps.associateBy { it.entry.id } }
        val search = remember(query, apps) {
            (input as? Input.Query)?.let { searchApps(it.text, apps.map(LaunchableApp::entry), container.rules, emptyMap()) }
        }
        val matched = (input as? Input.Command)?.let { matchCommands(it.text, commands) }.orEmpty()
        LaunchedEffect(search?.autoOpen) {
            search?.autoOpen?.let { entry -> byId[entry.id]?.let(::open) }
        }

        val pending = confirm
        val lines = when {
            pending != null -> listOf(
                Line("¿abrir ${pending.entry.label.lowercase()}?", dim = true),
                Line("[sí]") { open(pending) },
                Line("[no]") { confirm = null },
            )
            search != null -> search.hits.mapNotNull { hit ->
                byId[hit.app.id]?.let { app -> Line(hit.app.label.lowercase()) { request(app, hit) } }
            }
            else -> matched.map { command -> Line(command) { runCommand(command) } }
        }
        HomeScreen(
            query = query,
            onQueryChange = {
                query = it
                confirm = null
            },
            onEnter = { enter(input, search, matched, byId) },
            lines = lines,
            footer = message ?: container.rulesError?.let { "reglas.json: $it" } ?: HINT.takeIf { query.isNotBlank() },
            focus = focus,
        ) { }
    }

    private fun enter(input: Input, search: Search?, matched: List<String>, byId: Map<String, LaunchableApp>) {
        when (input) {
            is Input.Query -> confirm?.let(::open)
                ?: search?.hits?.firstOrNull()?.let { hit -> byId[hit.app.id]?.let { request(it, hit) } }
            is Input.Command -> matched.firstOrNull()?.let(::runCommand)
            is Input.Note -> Unit // Task 10
        }
    }

    private fun request(app: LaunchableApp, hit: Hit) {
        if (hit.hidden) confirm = app else open(app) // SPEC 4.1: `oculta` asks for confirmation
    }

    private fun open(app: LaunchableApp) {
        try {
            launcherApps.startMainActivity(app.component, app.user, null, null)
        } catch (e: RuntimeException) { // ActivityNotFoundException, SecurityException
            message = "no se pudo abrir ${app.entry.label.lowercase()}"
            return
        }
        query = ""
        confirm = null
    }

    private fun runCommand(command: String) {
        query = ""
        when (command) {
            ":avisos-debug" -> debugScreen?.let(::startActivity)
        }
    }

    private companion object {
        const val HINT = "enter: abrir el primero"
    }
}

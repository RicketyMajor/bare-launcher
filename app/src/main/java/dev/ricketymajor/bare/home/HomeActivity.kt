package dev.ricketymajor.bare.home

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telephony.PhoneNumberUtils
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import dev.ricketymajor.bare.BareApp
import dev.ricketymajor.bare.avisos.Aviso
import dev.ricketymajor.bare.avisos.AvisosActivity
import dev.ricketymajor.bare.avisos.AvisosBlock
import dev.ricketymajor.bare.avisos.AvisosService
import dev.ricketymajor.bare.avisos.GroupsLine
import dev.ricketymajor.bare.avisos.HomeAvisos
import dev.ricketymajor.bare.avisos.groupForHome
import dev.ricketymajor.bare.avisos.openAviso
import dev.ricketymajor.bare.friction.AjustesActivity
import dev.ricketymajor.bare.friction.NOTHING
import dev.ricketymajor.bare.friction.hasBlock
import dev.ricketymajor.bare.friction.motiveOptions
import dev.ricketymajor.bare.friction.needsMotive
import dev.ricketymajor.bare.avisos.openPackage
import dev.ricketymajor.bare.config.Mode
import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.config.Shortcut
import dev.ricketymajor.bare.metrics.BareOpen
import dev.ricketymajor.bare.metrics.Today
import dev.ricketymajor.bare.metrics.evasions
import dev.ricketymajor.bare.metrics.hm
import dev.ricketymajor.bare.metrics.metricsLine
import dev.ricketymajor.bare.metrics.summarize
import dev.ricketymajor.bare.notes.NotasActivity
import dev.ricketymajor.bare.ui.tui.Tui
import dev.ricketymajor.bare.ui.tui.TuiItem
import dev.ricketymajor.bare.search.Contact
import dev.ricketymajor.bare.search.Hit
import dev.ricketymajor.bare.search.Input
import dev.ricketymajor.bare.search.MAX_RESULTS
import dev.ricketymajor.bare.search.Search
import dev.ricketymajor.bare.search.commandArg
import dev.ricketymajor.bare.search.evaluate
import dev.ricketymajor.bare.search.formatResult
import dev.ricketymajor.bare.search.looksLikeMath
import dev.ricketymajor.bare.search.matchCommands
import dev.ricketymajor.bare.search.parseClock
import dev.ricketymajor.bare.search.parseInput
import dev.ricketymajor.bare.search.parseMinutes
import dev.ricketymajor.bare.search.searchApps
import dev.ricketymajor.bare.search.searchContacts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val MissingPinned = Tui.Item.copy(color = Tui.Secondary)
private val PendingHigh = Tui.Item.copy(color = Tui.Accent)

class HomeActivity : ComponentActivity() {

    private val container by lazy { (application as BareApp).container }
    private val launcherApps by lazy { getSystemService(LauncherApps::class.java) }

    private var query by mutableStateOf("")
    private var message by mutableStateOf<String?>(null)
    private var confirm by mutableStateOf<LaunchableApp?>(null)
    private var menu by mutableStateOf<LaunchableApp?>(null)
    private var avisoMenu by mutableStateOf<Aviso?>(null)
    private var contactMenu by mutableStateOf<Contact?>(null)
    private var help by mutableStateOf(false)
    private var resets by mutableIntStateOf(0)
    private var resumes by mutableIntStateOf(0)
    private var launches by mutableStateOf(emptyMap<String, Int>())
    private var today by mutableStateOf<Today?>(null)
    private var usageChecked by mutableStateOf(false)
    private var listenerOk by mutableStateOf(true)
    private var realertsOn by mutableStateOf(true)
    private var showApps by mutableStateOf(false) // design F2 (2026-11-08): only the user switches; reset when alerts run out; not saved

    /** M3 motive screen (design F3): the app waiting to open and the option picked. */
    private data class MotiveAsk(val app: LaunchableApp, val chosen: String? = null)
    private var motiveAsk by mutableStateOf<MotiveAsk?>(null)
    private var motiveLeft by mutableIntStateOf(0)

    /** Latest pending alerts, from the collector in onCreate (launch() runs outside Compose). */
    private var pendingNow = emptyList<Aviso>()

    /** M3 metrics line (design F3): today's `nada en particular` picks and evasions. */
    private var noReason by mutableIntStateOf(0)
    private var evasionCount by mutableIntStateOf(0)

    /** Only the debug build has AvisosDebugActivity (src/debug). */
    private val debugScreen by lazy {
        Intent().setClassName(this, "dev.ricketymajor.bare.avisos.AvisosDebugActivity")
            .takeIf { it.resolveActivity(packageManager) != null }
    }
    private val commands by lazy {
        listOfNotNull(
            ":notas", ":avisos", ":ajustes", ":ayuda", ":linterna", ":temporizador", ":alarma", ":wifi", ":bluetooth", ":datos",
            debugScreen?.let { ":avisos-debug" },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val wanted = listOfNotNull(
            Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 }, // re-alerts (design F2)
            Manifest.permission.READ_CONTACTS, // U3; denied = no contacts in results
            Manifest.permission.READ_CALENDAR, // U4; denied = no event line
        )
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 0) // once per creation, no loop
        onBackPressedDispatcher.addCallback(this) { motiveAsk = null } // closes the motive screen; else nothing (SPEC 5.5)
        // No alerts left → the next one opens on avisos. Collected here, not in Compose, which pauses while home is stopped.
        lifecycleScope.launch {
            container.avisos.pending.collect { list ->
                pendingNow = list
                if (list.all { it.priority == Priority.SUMMARY }) showApps = false
            }
        }
        setContent { Home() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        resets++ // Home button: clear input and close the keyboard (SPEC 5.5)
    }

    override fun onResume() {
        super.onResume()
        resumes++
        val nm = getSystemService(NotificationManager::class.java)
        listenerOk = nm.isNotificationListenerAccessGranted(ComponentName(this, AvisosService::class.java))
        realertsOn = nm.areNotificationsEnabled()
        container.contacts.start() // no-op once started; runs again after the permission dialog closes
        lifecycleScope.launch {
            val since = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
            launches = container.db.launches().countsSince(since).associate { it.pkg to it.n }
        }
        lifecycleScope.launch {
            val now = System.currentTimeMillis()
            val start = container.usage.startOfToday()
            val events = withContext(Dispatchers.IO) { container.usage.events(now) }
            val opens = container.db.launches().since(start)
            val blocks = container.db.avisos().blocksBetween(start, now)
            val rules = container.rules.value
            val (summary, evaded) = withContext(Dispatchers.Default) { // a day of events can be tens of thousands
                val bareOpens = opens.filter { it.opened }.map { BareOpen(it.pkg, it.time) }
                events?.let { summarize(it, now, packageName) } to
                    (events?.let { evasions(it, bareOpens, blocks) { pkg -> rules.modeOf(pkg) in WATCHED } } ?: 0)
            }
            today = summary
            noReason = opens.count { !it.opened }
            evasionCount = evaded
            usageChecked = true
        }
    }

    override fun onStop() {
        super.onStop()
        motiveAsk = null // leaving home closes the motive screen; the next open asks again
    }

    @Composable
    private fun Home() {
        val apps by container.catalog.apps.collectAsState()
        val rules by container.rules.collectAsState()
        val focus = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(resets) {
            if (resets > 0) {
                query = ""
                motiveAsk = null
                confirm = null
                menu = null
                avisoMenu = null
                contactMenu = null
                help = false
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }
        LaunchedEffect(motiveAsk != null) {
            if (motiveAsk != null) { focusManager.clearFocus(); keyboard?.hide() } // room for the options
        }
        LaunchedEffect(motiveAsk?.chosen != null) {
            if (motiveAsk?.chosen != null) while (motiveLeft > 0) { delay(1_000); motiveLeft-- } // D8; not polling: ≤ 60 steps while shown
        }
        LaunchedEffect(resumes) {
            if (resumes > 0 && rules.general.autoKeyboard) focus.requestFocus() // D6
        }
        LaunchedEffect(message) {
            if (message != null) {
                delay(2_000)
                message = null
            }
        }

        val input = parseInput(query)
        val math = (input as? Input.Query)?.text?.takeIf(::looksLikeMath) // U1: never searched, never a note
        val result = math?.let(::evaluate)?.let(::formatResult)
        val byId = remember(apps) { apps.associateBy { it.entry.id } }
        val byPkg = remember(apps) { apps.distinctBy { it.entry.pkg }.associateBy { it.entry.pkg } }
        val typing = query.isNotBlank() || confirm != null || menu != null || contactMenu != null || help || motiveAsk != null
        val pendingAvisos by container.avisos.pending.collectAsState(initial = emptyList())
        val shown = remember(pendingAvisos, apps) { groupForHome(pendingAvisos, container::appLabel) }
        val counts = remember(pendingAvisos) { pendingAvisos.filter { it.priority != Priority.SUMMARY }.groupingBy { it.pkg }.eachCount() }
        val hasAlerts = shown.groups.isNotEmpty()
        val alertMode = !typing && hasAlerts && !showApps
        val openAlert: (Aviso) -> Unit = { a -> if (!openAviso(a, container.avisos)) message = "no se pudo abrir ${container.appLabel(a.pkg)}" }
        // Design F2: seen = on screen 2 s while home is resumed; stops re-alerts, the row stays amber.
        // ponytail: rows scrolled out of view count as seen too (user OK 2026-11-08); track per-row visibility if lists get long.
        val unseen = remember(shown) { shown.groups.flatMap { it.rows }.filter { it.seenAt == null }.map { it.id } }
        LaunchedEffect(alertMode, unseen) {
            if (alertMode && unseen.isNotEmpty()) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    delay(2_000)
                    container.avisos.markSeen(unseen)
                }
            }
        }
        val search = remember(query, apps, launches, rules) {
            (input as? Input.Query)?.takeIf { math == null }?.let { searchApps(it.text, apps.map(LaunchableApp::entry), rules, launches) }
        }
        val contacts by container.contacts.contacts.collectAsState()
        val contactHits = remember(query, contacts) {
            (input as? Input.Query)?.takeIf { math == null }?.let { searchContacts(it.text, contacts) }.orEmpty()
        }
        val matched = (input as? Input.Command)?.let { matchCommands(it.text, commands) }.orEmpty()
        val arg = (input as? Input.Command)?.text?.let(::commandArg).orEmpty()
        // U3: a contact never auto-opens, and while one matches an app doesn't either.
        LaunchedEffect(search?.autoOpen, contactHits.isEmpty()) {
            search?.autoOpen?.takeIf { contactHits.isEmpty() }?.let { entry -> byId[entry.id]?.let(::launch) }
        }

        val event = nextEvent() // one call for both screens (no flicker on switch)
        val pending = confirm
        val target = menu
        val alert = avisoMenu
        val person = contactMenu
        val ask = motiveAsk
        val lines = when {
            ask != null -> buildList {
                val pkg = ask.app.entry.pkg
                add(Line(container.appLabel(pkg), dim = true))
                add(Line("no tienes avisos nuevos.", dim = true))
                add(Line("¿para qué lo abres?", dim = true))
                motiveOptions(rules, pkg).forEach { o -> add(Line("› $o", dim = ask.chosen != null && o != ask.chosen) { choose(o) }) }
                val ready = ask.chosen != null && motiveLeft == 0
                add(Line(if (ready) "[abrir]" else "[abrir]  disponible en $motiveLeft s", dim = !ready) { if (ready) open(ask.app, motive = ask.chosen) })
            }
            alert != null -> listOf(
                Line(container.appLabel(alert.pkg), dim = true),
                Line("[abrir la app]") {
                    avisoMenu = null
                    if (openPackage(alert.pkg)) container.recordLaunch(alert.pkg, withAlerts = true) else message = "no se pudo abrir ${container.appLabel(alert.pkg)}"
                },
                Line("[descartar]") {
                    avisoMenu = null
                    container.avisos.dismiss(alert)
                },
            )
            person != null -> listOfNotNull(
                Line(person.name.lowercase(), dim = true),
                Line("[llamar]") {
                    contactMenu = null
                    dialNumber(person.number)
                },
                rules.home.whatsapp?.takeIf { it.pkg in byPkg }?.let { wa ->
                    whatsappUri(person.number, wa.link)?.let { uri ->
                        Line("[whatsapp]") {
                            contactMenu = null
                            openWhatsapp(uri, wa.pkg)
                        }
                    }
                },
            )
            pending != null -> listOf(
                Line("¿abrir ${pending.entry.label.lowercase()}?", dim = true),
                Line("[sí]") { open(pending) },
                Line("[no]") { confirm = null },
            )
            target != null -> listOf(
                Line(target.entry.label.lowercase(), dim = true),
                Line("[info de la app]") {
                    menu = null
                    launcherApps.startAppDetailsActivity(target.component, target.user, null, null)
                },
                Line("[desinstalar]") {
                    menu = null
                    startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", target.entry.pkg, null)))
                },
            )
            help -> (HELP + listOfNotNull(NO_PERMISSION.takeIf { !granted(Manifest.permission.READ_CONTACTS) || !granted(Manifest.permission.READ_CALENDAR) })).map { Line(it, dim = true) }
            math != null -> listOfNotNull(result?.let { Line("= $it") })
            // SPEC 5.4: ≤ 6 lines, apps first, then contacts (U3).
            search != null -> search.hits.take(MAX_RESULTS - contactHits.size).mapNotNull { hit ->
                byId[hit.app.id]?.let { app ->
                    val time = today?.let { "[${hm(it.perApp[hit.app.pkg] ?: 0L)}]  " }.orEmpty()
                    val count = counts[hit.app.pkg]?.let { " ($it)" }.orEmpty() // SPEC 5.4
                    Line(time + hit.app.label.lowercase() + count, onLongClick = { menu = app }) { request(app, hit) }
                }
            } + contactHits.map { c -> Line("${c.name.lowercase()} · contacto") { contactMenu = c } }
            else -> matched.map { command -> Line(command) { runCommand(command, arg) } }
        }
        HomeScreen(
            query = query,
            onQueryChange = {
                query = it
                motiveAsk = null
                confirm = null
                menu = null
                avisoMenu = null
                contactMenu = null
                help = false
            },
            onEnter = { if (math != null) result?.let(::copyResult) else enter(input, search, contactHits, matched, byId) }, // invalid math: nothing
            lines = lines,
            footer = message ?: container.rulesError?.let { "reglas.json: $it" }
                ?: container.ajustes.error?.let { "ajustes.json: $it" }
                ?: when {
                    math != null -> CALC_HINT.takeIf { result != null }
                    query.isNotBlank() -> HINT
                    else -> null
                } ?: OFF.takeUnless { realertsOn },
            focus = focus,
            middle = if (alertMode) ({
                Alerts(shown, openAlert) { container.avisos.markSeen(unseen); showApps = true } // tapping it = seen
            }) else null,
            bottom = {
                if (!typing) {
                    val shortcuts = rules.home.shortcuts.filter { it.open == Shortcut.DIAL || it.open in byPkg }
                    ShortcutRow(shortcuts) { s -> if (s.open == Shortcut.DIAL) dial() else byPkg[s.open]?.let(::launch) }
                }
            },
        ) {
            if (alertMode) {
                InfoBlock(rules.home.clock, event, compact = true)
            } else {
                InfoBlock(rules.home.clock, event)
                Spacer(Modifier.height(24.dp))
                if (!typing) {
                    if (hasAlerts) {
                        val n = shown.groups.sumOf { it.rows.size }
                        val high = shown.groups.any { it.priority == Priority.HIGH }
                        SwitchRow(if (n == 1) "1 aviso" else "$n avisos", if (high) PendingHigh else Tui.Item, "[ver avisos]") {
                            showApps = false
                        }
                    } else {
                        BasicText(if (listenerOk) "sin avisos" else "sin acceso a avisos · :ayuda", style = Tui.Small)
                    }
                    GroupsLine(shown.summary, openAlert)
                    Spacer(Modifier.height(16.dp))
                    // ponytail: an empty catalog means "not loaded yet" (a phone always has launchable apps); avoids a grey flash on cold start.
                    if (apps.isNotEmpty()) rules.home.pinned.forEach { pkg ->
                        val app = byPkg[pkg]
                        val label = container.appLabel(pkg) // `nombre` from reglas.json, else the system label
                        if (app != null) {
                            TuiItem(label, onLongClick = { menu = app }) { launch(app) }
                        } else { // design F2 (2026-11-08): keep its slot so nothing below moves
                            TuiItem(label, style = MissingPinned) { message = "$label no está instalada" }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                MusicLine()
                if (usageChecked) BasicText(metricsLine(today, noReason, evasionCount), style = Tui.Small)
            }
        }
    }

    /** SPEC 5.3 alert mode: AVISOS replaces the pinned apps and the metrics line; `[ver apps]` brings them back. */
    @Composable
    private fun Alerts(shown: HomeAvisos, onOpen: (Aviso) -> Unit, onApps: () -> Unit) {
        Spacer(Modifier.height(16.dp))
        SwitchRow("AVISOS", Tui.Small, "[ver apps]", onApps)
        AvisosBlock(
            shown.groups,
            onOpen = onOpen,
            onLong = { avisoMenu = it },
        )
        GroupsLine(shown.summary, onOpen)
        Spacer(Modifier.height(16.dp))
        MusicLine()
    }

    private fun enter(input: Input, search: Search?, contactHits: List<Contact>, matched: List<String>, byId: Map<String, LaunchableApp>) {
        when (input) {
            // U3 (review 2026-11-09): prefix app → first contact → loose app match → note
            is Input.Query -> confirm?.let(::open)
                ?: search?.hits?.firstOrNull { it.prefix }?.let { hit -> byId[hit.app.id]?.let { request(it, hit) } }
                ?: contactHits.firstOrNull()?.let { contactMenu = it } // a contact name never becomes a note
                ?: search?.hits?.firstOrNull()?.let { hit -> byId[hit.app.id]?.let { request(it, hit) } }
                ?: saveNote(input.text)
            is Input.Command -> matched.firstOrNull()?.let { runCommand(it, commandArg(input.text)) } // same arg as a tap
            is Input.Note -> saveNote(input.text)
        }
    }

    /** M1: unmatched text or `n <texto>` becomes a note, saved in well under 1 s. */
    private fun saveNote(text: String) {
        if (text.isBlank()) return
        query = ""
        window.decorView.performHapticFeedback(HapticFeedbackConstants.CONFIRM) // SPEC 5.1 short vibration
        lifecycleScope.launch {
            message = if (container.notes.save(text)) "nota guardada" else "nota guardada (sin exportar)"
        }
    }

    /** U1: Enter copies the result as shown (decimal comma). */
    private fun copyResult(text: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("bare", text))
        message = "copiado"
    }

    private fun request(app: LaunchableApp, hit: Hit) {
        if (hit.hidden) confirm = app else launch(app) // SPEC 4.1: `oculta` asks for confirmation (never `con-motivo`)
    }

    /** One path for results, Enter, auto-open, pinned apps and shortcuts (design F3). */
    private fun launch(app: LaunchableApp) {
        val pkg = app.entry.pkg
        val block = hasBlock(pendingNow, pkg)
        val rules = container.rules.value
        if (rules.modeOf(pkg) == Mode.BLOCKED) { // pinned apps and shortcuts bypass search (SPEC 4.1)
            message = "${app.entry.label.lowercase()} está bloqueada"
            return
        }
        if (needsMotive(rules.modeOf(pkg), block)) {
            motiveAsk = MotiveAsk(app)
            motiveLeft = rules.motive.waitSeconds
            query = ""
            confirm = null
        } else {
            open(app, withAlerts = block)
        }
    }

    private fun choose(option: String) {
        val ask = motiveAsk ?: return
        if (option == NOTHING) {
            container.recordLaunch(ask.app.entry.pkg, motive = NOTHING, opened = false)
            motiveAsk = null
        } else if (ask.chosen != option) {
            motiveAsk = ask.copy(chosen = option) // another option doesn't restart the countdown
        }
    }

    private fun open(app: LaunchableApp, withAlerts: Boolean = false, motive: String? = null) {
        try {
            launcherApps.startMainActivity(app.component, app.user, null, null)
        } catch (e: RuntimeException) { // ActivityNotFoundException, SecurityException
            message = "no se pudo abrir ${app.entry.label.lowercase()}"
            return
        }
        container.recordLaunch(app.entry.pkg, withAlerts, motive)
        query = ""
        confirm = null
        motiveAsk = null
    }

    /** Shortcut `teléfono`: the dial pad, fastest in an emergency (design F2). */
    private fun dial() {
        try {
            startActivity(Intent(Intent.ACTION_DIAL))
        } catch (e: ActivityNotFoundException) {
            message = "no se pudo abrir el marcador"
        }
    }

    /** `arg` = what follows the command's first word; empty → argument commands show their usage. */
    private fun runCommand(command: String, arg: String) {
        query = ""
        when (command) {
            ":notas" -> startActivity(Intent(this, NotasActivity::class.java))
            ":avisos" -> startActivity(Intent(this, AvisosActivity::class.java))
            ":ajustes" -> startActivity(Intent(this, AjustesActivity::class.java))
            ":ayuda" -> help = true
            ":avisos-debug" -> debugScreen?.let(::startActivity)
            ":linterna" -> message = when (container.torch.toggle()) {
                true -> "linterna encendida"
                false -> "linterna apagada"
                null -> "no se pudo usar la linterna"
            }
            ":temporizador" -> message = parseMinutes(arg)?.let { m ->
                if (start(timerIntent(m))) "temporizador de $m min" else "no se pudo crear el temporizador"
            } ?: "uso: :temporizador <minutos>"
            ":alarma" -> message = parseClock(arg)?.let { (h, m) ->
                val hhmm = "%02d:%02d".format(h, m)
                if (start(alarmIntent(h, m))) "alarma $hhmm" else "no se pudo crear la alarma"
            } ?: "uso: :alarma hh:mm"
            ":wifi" -> start(Intent(Settings.Panel.ACTION_WIFI))
            ":datos" -> start(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
            ":bluetooth" -> start(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) // no panel for bluetooth
        }
    }

    /** Starts a system screen or action; false (and a message) when nothing handles it. */
    private fun start(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: RuntimeException) { // ActivityNotFoundException, SecurityException: never crash home
        message = "no se pudo abrir"
        false
    }

    /** U3 `[llamar]`: dial pad with the number, one tap from calling, no CALL_PHONE. */
    private fun dialNumber(number: String) = start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

    /** U3 `[whatsapp]`: the link takes E.164 digits without '+'. ponytail: region CL is the user's; config if Bare leaves Chile. */
    private fun whatsappUri(number: String, link: String): Uri? =
        PhoneNumberUtils.formatNumberToE164(number, "CL")?.let { Uri.parse(link + it.removePrefix("+")) }

    private fun openWhatsapp(uri: Uri, pkg: String) {
        // explicit package: no chooser, no browser. U3 `[whatsapp]` is a Bare open, so never an evasion (F3)
        if (start(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg))) container.recordLaunch(pkg)
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        /** M3 evasions watch these modes (design F3). */
        val WATCHED = setOf(Mode.WITH_REASON, Mode.BLOCKED)
        const val HINT = "enter: abrir el primero · sin resultados: guardar como nota"
        const val CALC_HINT = "enter: copiar resultado"
        const val OFF = "re-avisos apagados: falta permiso de notificaciones"
        const val NO_PERMISSION = "sin contactos o evento: ajustes › apps › bare › permisos"
        val HELP = listOf(
            "escribe para abrir una app · enter abre la primera",
            "escribe un nombre: contactos con [llamar] [whatsapp]",
            "n <texto>  guarda una nota · sin resultados, enter también",
            ":notas  notas · :avisos  avisos de 7 días · :ajustes · :ayuda  esta ayuda",
            ":linterna · :temporizador n · :alarma hh:mm · :wifi · :bluetooth · :datos",
            "mantén presionada una app: info o desinstalar",
            "sin acceso a uso, música o avisos: corre scripts/setup-device.ps1",
            "salida de emergencia: ajustes › apps › apps predeterminadas › pantalla de inicio, o en el pc: adb uninstall dev.ricketymajor.bare",
        )
    }
}

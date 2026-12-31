package dev.ricketymajor.bare

import android.content.Context
import androidx.room.Room
import dev.ricketymajor.bare.avisos.Avisos
import dev.ricketymajor.bare.avisos.RealertAlarm
import dev.ricketymajor.bare.avisos.RealertNotifier
import dev.ricketymajor.bare.config.AjustesStore
import dev.ricketymajor.bare.config.Rules
import dev.ricketymajor.bare.config.RulesLoader
import dev.ricketymajor.bare.home.AppCatalog
import dev.ricketymajor.bare.home.Torch
import dev.ricketymajor.bare.metrics.UsageReader
import dev.ricketymajor.bare.notes.Notes
import dev.ricketymajor.bare.notes.DocumentsExport
import dev.ricketymajor.bare.search.ContactsSource
import dev.ricketymajor.bare.search.Launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Manual DI (CLAUDE.md): everything long-lived is created once, here. */
class AppContainer(private val context: Context) {
    private val loaded = RulesLoader.parseOrKeep(
        context.assets.open("reglas.json").bufferedReader().use { it.readText() },
        RulesLoader.FALLBACK,
    )
    val rulesError: String? = loaded.error

    /** F3: `:ajustes` edits over the APK's rules (ADR-011). */
    val ajustes = AjustesStore(File(context.filesDir, "ajustes.json"), loaded.rules)

    /** Effective rules: home reads the current value, so `:ajustes` applies without a restart. */
    val rules: StateFlow<Rules> = ajustes.rules

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val catalog = AppCatalog(context, scope)

    val db: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "bare.db").build()
    val avisos = Avisos(
        db.avisos(), loaded.rules.avisos, context.packageName, scope, // alert rules aren't editable on the phone
        RealertAlarm(context), RealertNotifier(context), ::appLabel,
    )
    val notes = Notes(db.notes(), DocumentsExport(context.contentResolver, "notas.md", "text/markdown").takeIf { loaded.rules.general.exportNotes })

    /** F3 `:ajustes` › `[exportar]`: Documents/Bare/ajustes.json. */
    val ajustesExport = DocumentsExport(context.contentResolver, "ajustes.json", "application/json")

    val usage = UsageReader(context)

    /** Lazy: the camera list is read on the first `:linterna`, never at startup. */
    val torch by lazy { Torch(context) }

    /** U3: in memory only; loads once READ_CONTACTS is granted (`start()` from onResume). */
    val contacts = ContactsSource(context, scope)

    /** Header for an alert without a rule label: the app name, else the package's last segment. */
    fun appLabel(pkg: String): String = rules.value.apps[pkg]?.name
        ?: catalog.apps.value.firstOrNull { it.entry.pkg == pkg }?.entry?.label?.lowercase() ?: pkg.substringAfterLast('.')

    /** Every open Bare starts (M3 log); [opened] = false only for `nada en particular`. */
    fun recordLaunch(pkg: String, withAlerts: Boolean = false, motive: String? = null, opened: Boolean = true) {
        scope.launch {
            db.launches().insert(Launch(pkg = pkg, time = System.currentTimeMillis(), withAlerts = withAlerts, motive = motive, opened = opened))
        }
    }
}

package dev.ricketymajor.bare

import android.content.Context
import androidx.room.Room
import dev.ricketymajor.bare.avisos.Avisos
import dev.ricketymajor.bare.avisos.RealertAlarm
import dev.ricketymajor.bare.avisos.RealertNotifier
import dev.ricketymajor.bare.config.Rules
import dev.ricketymajor.bare.config.RulesLoader
import dev.ricketymajor.bare.home.AppCatalog
import dev.ricketymajor.bare.home.Torch
import dev.ricketymajor.bare.metrics.UsageReader
import dev.ricketymajor.bare.notes.Notes
import dev.ricketymajor.bare.notes.NotesExport
import dev.ricketymajor.bare.search.ContactsSource
import dev.ricketymajor.bare.search.Launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual DI (CLAUDE.md): everything long-lived is created once, here. */
class AppContainer(private val context: Context) {
    private val loaded = RulesLoader.parseOrKeep(
        context.assets.open("reglas.json").bufferedReader().use { it.readText() },
        RulesLoader.FALLBACK,
    )
    val rules: Rules = loaded.rules
    val rulesError: String? = loaded.error

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val catalog = AppCatalog(context, scope)

    val db: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "bare.db").build()
    val avisos = Avisos(
        db.avisos(), rules.avisos, context.packageName, scope,
        RealertAlarm(context), RealertNotifier(context), ::appLabel,
    )
    val notes = Notes(db.notes(), NotesExport(context.contentResolver).takeIf { rules.general.exportNotes })

    val usage = UsageReader(context)

    /** Lazy: the camera list is read on the first `:linterna`, never at startup. */
    val torch by lazy { Torch(context) }

    /** U3: in memory only; loads once READ_CONTACTS is granted (`start()` from onResume). */
    val contacts = ContactsSource(context, scope)

    /** Header for an alert without a rule label: the app name, else the package's last segment. */
    fun appLabel(pkg: String): String = rules.apps[pkg]?.name
        ?: catalog.apps.value.firstOrNull { it.entry.pkg == pkg }?.entry?.label?.lowercase() ?: pkg.substringAfterLast('.')

    fun recordLaunch(pkg: String) {
        scope.launch { db.launches().insert(Launch(pkg = pkg, time = System.currentTimeMillis())) }
    }
}

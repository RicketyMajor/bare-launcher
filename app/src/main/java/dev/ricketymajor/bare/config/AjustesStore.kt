package dev.ricketymajor.bare.config

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * `files/ajustes.json` over the APK's rules (ADR-011). A file that can't be read leaves only the base
 * and [error]; it is replaced on the next save.
 */
class AjustesStore(private val file: File, private val base: Rules, private val now: () -> Long = System::currentTimeMillis) {
    val error: String?
    private val _ajustes: MutableStateFlow<Ajustes>
    private val _rules: MutableStateFlow<Rules>

    init {
        var err: String? = null
        val loaded = if (!file.exists()) {
            Ajustes()
        } else {
            try {
                AjustesJson.parse(file.readText())
            } catch (e: IllegalArgumentException) {
                err = e.message?.take(80) ?: "inválido"
                Ajustes()
            } catch (e: IOException) { // home must never crash over a settings file
                err = "no se pudo leer"
                Ajustes()
            }
        }
        error = err
        val current = expire(loaded, now())
        _ajustes = MutableStateFlow(current)
        _rules = MutableStateFlow(effective(base, current))
    }

    val ajustes: StateFlow<Ajustes> = _ajustes
    val rules: StateFlow<Rules> = _rules

    /** True when [c] relaxes something and went pending (principle 5). */
    fun change(c: Ajustes): Boolean {
        val before = _ajustes.value
        save(dev.ricketymajor.bare.config.change(before, c, base, now())) // qualified: the member change(c) shadows it
        return relaxes(base, before, merge(before, c))
    }

    fun apply(): Boolean = applyPending(_ajustes.value, now())?.let { save(it); true } ?: false

    fun cancel() = save(_ajustes.value.copy(pending = null))

    fun expireNow() {
        val a = expire(_ajustes.value, now())
        if (a != _ajustes.value) save(a)
    }

    /**
     * Write a temp file, then move it over the old one (`Files.move` replaces on Android and on the JVM
     * tests' Windows, where `File.renameTo` doesn't). ponytail: < 1 KB on the caller's thread; a failed
     * write keeps the change in memory until Bare restarts.
     */
    @Synchronized
    private fun save(a: Ajustes) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(AjustesJson.encode(a))
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: IOException) {
            // keep going: see the kdoc
        }
        _ajustes.value = a
        _rules.value = effective(base, a)
    }
}

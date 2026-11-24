package dev.ricketymajor.bare

import android.content.Context
import dev.ricketymajor.bare.config.Rules
import dev.ricketymajor.bare.config.RulesLoader

/** Manual DI (CLAUDE.md): everything long-lived is created once, here. */
class AppContainer(context: Context) {
    private val loaded = RulesLoader.parseOrKeep(
        context.assets.open("reglas.json").bufferedReader().use { it.readText() },
        RulesLoader.FALLBACK,
    )
    val rules: Rules = loaded.rules
    val rulesError: String? = loaded.error
}

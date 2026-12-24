package dev.ricketymajor.bare.search

import dev.ricketymajor.bare.config.Mode
import dev.ricketymajor.bare.config.Rules
import kotlin.math.abs

/** A launchable activity without Android types, so search stays a pure JVM-testable function. */
data class AppEntry(val id: String, val pkg: String, val label: String)

/** [prefix]: name, word or alias prefix (or a hidden app's exact name); false for subsequence/typo matches. */
data class Hit(val app: AppEntry, val hidden: Boolean, val prefix: Boolean)

data class Search(val hits: List<Hit>, val autoOpen: AppEntry?)

sealed interface Input {
    data class Query(val text: String) : Input
    data class Note(val text: String) : Input
    data class Command(val text: String) : Input
}

/** SPEC 5.4 prefixes: `n <texto>` forces a note, `:` starts a command, anything else searches. */
fun parseInput(raw: String): Input {
    val text = raw.trimStart() // Gboard may insert a space after the previous action
    return when {
        text.startsWith("n ") -> Input.Note(text.substring(2).trim())
        text.startsWith(":") -> Input.Command(text.trim())
        else -> Input.Query(text.trim())
    }
}

const val MAX_RESULTS = 6

/**
 * SPEC 5.4: word prefix or alias first, then subsequence, then one typo (4+ letters).
 * Ties: opens in the last 30 days, then alphabetical. `oculta` only on the full name, `bloqueada` never.
 * Auto-open (design F1): exactly one non-hidden app matches by prefix or alias, with 2+ letters.
 */
fun searchApps(query: String, apps: List<AppEntry>, rules: Rules, launches: Map<String, Int>): Search {
    val q = normalize(query.trim())
    if (q.isEmpty()) return Search(emptyList(), null)
    val ranked = apps.mapNotNull { app ->
        val name = normalize(app.label)
        when (rules.modeOf(app.pkg)) {
            Mode.BLOCKED -> null
            Mode.HIDDEN -> if (name == q) Ranked(app, name, hidden = true, tier = 0, score = 0) else null
            else -> rank(app, name, rules.aliasesOf(app.pkg).map(::normalize), q)
        }
    }.sortedWith(
        compareBy<Ranked> { it.tier }
            .thenByDescending { it.score }
            .thenByDescending { launches[it.app.pkg] ?: 0 }
            .thenBy { it.name },
    )
    val prefixMatches = ranked.filter { it.tier == 0 && !it.hidden }
    val auto = prefixMatches.singleOrNull()?.app?.takeIf { rules.general.autoOpenUnique && q.length >= 2 }
    return Search(ranked.take(MAX_RESULTS).map { Hit(it.app, it.hidden, prefix = it.tier == 0) }, auto)
}

private class Ranked(val app: AppEntry, val name: String, val hidden: Boolean, val tier: Int, val score: Int)

private fun rank(app: AppEntry, name: String, aliases: List<String>, q: String): Ranked? {
    val words = name.split(' ').filter { it.isNotEmpty() }
    if (name.startsWith(q) || words.any { it.startsWith(q) } || aliases.any { it.startsWith(q) }) {
        return Ranked(app, name, hidden = false, tier = 0, score = 0)
    }
    FuzzyScore.score(q, name)?.let { return Ranked(app, name, hidden = false, tier = 1, score = it) }
    val typo = q.length >= 4 && (words + aliases).any { w ->
        (q.length - 1..q.length + 1).any { n -> n <= w.length && withinOneEdit(w.take(n), q) }
    }
    return if (typo) Ranked(app, name, hidden = false, tier = 2, score = 0) else null
}

/** Optimal string alignment distance ≤ 1: one insertion, deletion, substitution or adjacent swap. */
internal fun withinOneEdit(a: String, b: String): Boolean {
    if (a == b) return true
    if (abs(a.length - b.length) > 1) return false
    var i = 0
    while (i < a.length && i < b.length && a[i] == b[i]) i++
    return when {
        a.length == b.length ->
            a.substring(i + 1) == b.substring(i + 1) ||
                (i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2))
        a.length > b.length -> a.substring(i + 1) == b.substring(i)
        else -> a.substring(i) == b.substring(i + 1)
    }
}

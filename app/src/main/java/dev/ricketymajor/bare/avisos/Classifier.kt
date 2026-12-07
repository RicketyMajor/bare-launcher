package dev.ricketymajor.bare.avisos

import dev.ricketymajor.bare.config.AvisosRules
import dev.ricketymajor.bare.config.Match
import dev.ricketymajor.bare.config.Priority

data class Classification(val priority: Priority, val openWith: String?, val label: String?)

/**
 * SPEC M2 / design F2. Implicit rules first: our own notifications, group summaries (WhatsApp and Gmail
 * post one besides each message), ongoing and media are never alerts. Then the first matching rule,
 * else the default priority. Null means ignored.
 */
fun classify(f: Facts, rules: AvisosRules, ownPackage: String): Classification? {
    if (f.pkg == ownPackage || f.groupSummary || f.ongoing || f.media) return null
    val rule = rules.rules.firstOrNull { it.match.matches(f) }
    val c = if (rule != null) {
        Classification(rule.priority, rule.openWith, rule.label)
    } else {
        Classification(rules.defaultPriority, null, null)
    }
    return c.takeUnless { it.priority == Priority.IGNORE }
}

private fun Match.matches(f: Facts) =
    (pkg == null || pkg == f.pkg) && (category == null || category == f.category) && (group == null || group == f.group)

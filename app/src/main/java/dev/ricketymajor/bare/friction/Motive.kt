package dev.ricketymajor.bare.friction

import dev.ricketymajor.bare.avisos.Aviso
import dev.ricketymajor.bare.config.Mode
import dev.ricketymajor.bare.config.Priority
import dev.ricketymajor.bare.config.Rules

/** Always the last option; returns home without opening and counts as `sin motivo` (design F3). */
const val NOTHING = "nada en particular"

/** M3: `con-motivo` without a pending alert block asks first. Micro-apps ask in F4. */
fun needsMotive(mode: Mode, hasBlock: Boolean): Boolean = mode == Mode.WITH_REASON && !hasBlock

/** A pending `alta`/`normal` alert of [pkg], seen or not. The group summary line doesn't count (design F3). */
fun hasBlock(pending: List<Aviso>, pkg: String): Boolean =
    pending.any { it.pkg == pkg && it.resolvedAt == null && it.priority != Priority.SUMMARY }

fun motiveOptions(rules: Rules, pkg: String): List<String> = (rules.motive.perApp[pkg] ?: rules.motive.options) + NOTHING

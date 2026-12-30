package dev.ricketymajor.bare.friction

import dev.ricketymajor.bare.search.normalize

private val PROFILE = Regex("[a-z0-9._]{1,30}")

/** D4: an Instagram username without '@', lowercase; null if it can't be one. */
fun validProfile(raw: String): String? = raw.trim().removePrefix("@").lowercase().takeIf { PROFILE.matches(it) }

fun <T> List<T>.moveUp(i: Int): List<T> = if (i <= 0 || i >= size) this else toMutableList().apply { add(i - 1, removeAt(i)) }

/** `:ajustes` filter: word prefix without accents, like home's search; empty matches all. */
fun matchesWords(label: String, q: String): Boolean = q.isEmpty() || normalize(label).split(' ').any { it.startsWith(q) }

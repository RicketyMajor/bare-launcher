/*
 * Adapted from KISS launcher (https://github.com/Neamar/KISS), GPL-3.0, commit 14a56e2,
 * app/src/main/java/fr/neamar/kiss/utils/fuzzy/FuzzyScoreV2.java (Sublime Text-style fuzzy match,
 * https://github.com/forrestthewoods/lib_fts/blob/master/docs/fuzzy_match.md).
 * Changes: Kotlin, fixed default weights, chars instead of code points, no camel-case bonus
 * (input is already lowercase), returns null instead of an UNMATCHED MatchInfo.
 */
package dev.ricketymajor.bare.search

object FuzzyScore {
    private const val ADJACENCY_BONUS = 20
    private const val SEPARATOR_BONUS = 30
    private const val FIRST_LETTER_BONUS = 30
    private const val LEADING_LETTER_PENALTY = -5
    private const val MAX_LEADING_LETTER_PENALTY = -45
    private const val UNMATCHED_LETTER_PENALTY = -2
    private const val RECURSION_LIMIT = 7

    private class Match(val matched: Boolean, val score: Int)

    private val NO = Match(false, 0)

    /** Score of [pattern] as an in-order subsequence of [text], or null. Both must be normalized. */
    fun score(pattern: String, text: String): Int? {
        if (pattern.isEmpty()) return null
        val m = match(pattern, text, 0, 0, null, ArrayList(), minOf(pattern.length, text.length), 0, 0)
        return if (m.matched) m.score else null
    }

    private fun match(
        p: String,
        s: String,
        pStart: Int,
        sStart: Int,
        srcMatches: List<Int>?,
        matches: MutableList<Int>,
        maxMatches: Int,
        nextMatchStart: Int,
        depthIn: Int,
    ): Match {
        val depth = depthIn + 1
        if (depth >= RECURSION_LIMIT) return NO
        if (pStart == p.length || sStart == s.length) return NO

        var pIdx = pStart
        var sIdx = sStart
        var nextMatch = nextMatchStart
        var recursiveMatch = false
        val bestRecursiveMatches = ArrayList<Int>()
        var bestRecursiveScore = 0
        var firstMatch = true

        while (pIdx < p.length && sIdx < s.length) {
            if (p[pIdx] == s[sIdx]) {
                if (nextMatch >= maxMatches) return NO
                if (firstMatch && srcMatches != null) {
                    matches.clear()
                    matches.addAll(srcMatches)
                    firstMatch = false
                }
                val recursiveMatches = ArrayList<Int>()
                val r = match(p, s, pIdx, sIdx + 1, matches, recursiveMatches, maxMatches, nextMatch, depth)
                if (r.matched) {
                    if (!recursiveMatch || r.score > bestRecursiveScore) {
                        bestRecursiveMatches.clear()
                        bestRecursiveMatches.addAll(recursiveMatches)
                        bestRecursiveScore = r.score
                    }
                    recursiveMatch = true
                }
                matches.add(sIdx)
                nextMatch++
                pIdx++
            }
            sIdx++
        }

        val matched = pIdx == p.length
        var out = 0
        if (matched) {
            out = 100
            out += maxOf(MAX_LEADING_LETTER_PENALTY, LEADING_LETTER_PENALTY * matches[0])
            out += UNMATCHED_LETTER_PENALTY * (s.length - nextMatch)
            for (i in matches.indices) {
                val cur = matches[i]
                if (i > 0 && cur == matches[i - 1] + 1) out += ADJACENCY_BONUS
                if (cur > 0) {
                    if (s[cur - 1].isWhitespace()) out += SEPARATOR_BONUS
                } else {
                    out += FIRST_LETTER_BONUS
                }
            }
        }
        return when {
            recursiveMatch && (!matched || bestRecursiveScore > out) -> {
                matches.clear()
                matches.addAll(bestRecursiveMatches)
                Match(true, bestRecursiveScore)
            }
            matched -> Match(true, out)
            else -> NO
        }
    }
}

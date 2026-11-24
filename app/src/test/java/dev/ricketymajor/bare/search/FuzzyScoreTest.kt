package dev.ricketymajor.bare.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Expected scores come from KISS's default weights; if one fails, check the port against FuzzyScoreV2.java. */
class FuzzyScoreTest {
    @Test fun noMatchIsNull() = assertNull(FuzzyScore.score("no match", "some string"))

    @Test fun patternLongerThanTextIsNull() = assertNull(FuzzyScore.score("first second third word", "firss"))

    @Test fun exactWord() = assertEquals(150, FuzzyScore.score("js", "js")) // 100 + adjacency 20 + first letter 30

    @Test fun gapsCostPerUnmatchedLetter() = assertEquals(120, FuzzyScore.score("yt", "youtube")) // 100 + 30 − 5×2

    @Test fun wordInitials() = assertEquals(144, FuzzyScore.score("js", "john smith")) // 100 + 30 + separator 30 − 8×2

    @Test
    fun prefersAdjacentRunAfterSeparator() {
        assertEquals(166, FuzzyScore.score("second", "first second third word")) // 100 + 5×20 + 30 − 30 − 17×2
        assertEquals(129, FuzzyScore.score("third", "first second third word")) // 100 + 4×20 + 30 − 45 − 18×2
    }

    @Test
    fun comparableForSamePattern() {
        assertTrue(FuzzyScore.score("gm", "gmail")!! > FuzzyScore.score("gm", "google maps")!!) // 144 > 142
    }
}

package dev.ricketymajor.bare.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    private fun calc(s: String) = evaluate(s)?.let(::formatResult)

    @Test
    fun looksLikeMathNeedsADigitAndAnOperator() {
        assertTrue(looksLikeMath("12*1,19"))
        assertTrue(looksLikeMath("200*19%"))
        assertTrue(looksLikeMath("(3 + 4) / 2"))
        assertFalse(looksLikeMath("12")) // no operator: a number alone stays a search/note
        assertFalse(looksLikeMath("+")) // no digit
        assertFalse(looksLikeMath("gmail"))
        assertFalse(looksLikeMath("2 de marzo"))
        assertFalse(looksLikeMath(""))
    }

    @Test
    fun precedenceAndParentheses() {
        assertEquals("14", calc("2+3*4"))
        assertEquals("20", calc("(2+3)*4"))
        assertEquals("3,5", calc("(3 + 4) / 2"))
        assertEquals("1", calc("10-4-5")) // left-associative
        assertEquals("1", calc("8/4/2"))
    }

    @Test
    fun unaryMinusAndPower() {
        assertEquals("-5", calc("-5"))
        assertEquals("1", calc("-2+3"))
        assertEquals("-4", calc("-2^2")) // ^ binds tighter than unary minus
        assertEquals("512", calc("2^3^2")) // right-associative
        assertEquals("0,5", calc("2^-1"))
        assertEquals("6", calc("-(-6)"))
    }

    @Test
    fun percent() {
        assertEquals("38", calc("200*19%"))
        assertEquals("0,5", calc("50%"))
    }

    @Test
    fun commaOrPointDecimals() {
        assertEquals("14,28", calc("12*1,19"))
        assertEquals("14,28", calc("12*1.19"))
    }

    @Test
    fun resultFormat() {
        assertEquals("0,3333333333", calc("1/3")) // 10 significant digits
        assertEquals("2", calc("4/2")) // no trailing zeros
        assertEquals("1000000", calc("1000*1000")) // no exponent
        assertEquals("0", calc("-1+1")) // no "-0"
    }

    @Test
    fun invalidIsNull() {
        assertNull(evaluate("12*"))
        assertNull(evaluate("(3"))
        assertNull(evaluate("3)"))
        assertNull(evaluate("1/0"))
        assertNull(evaluate("1,2,3+1"))
        assertNull(evaluate("56 9 + 1")) // two numbers side by side
        assertNull(evaluate("+56912345678")) // phone number: no unary plus
        assertNull(evaluate(""))
    }
}

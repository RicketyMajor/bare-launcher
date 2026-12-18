package dev.ricketymajor.bare.search

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.pow

private const val OPERATORS = "+-*/^%"

/** Design utilidades U1: only digits, operators, parentheses, spaces and , or .; at least one digit and one operator. */
fun looksLikeMath(text: String): Boolean =
    text.any(Char::isDigit) && text.any { it in OPERATORS } && text.all { it.isDigit() || it in "$OPERATORS()., " }

/** U1 result: up to 10 significant digits, decimal comma, no trailing zeros, no exponent. */
fun formatResult(x: Double): String =
    BigDecimal(x).round(MathContext(10)).stripTrailingZeros().toPlainString().replace('.', ',')
        .let { if (it == "-0") "0" else it }

/** U1: `+ - * / ^ ( )`, `x%` = x/100, unary minus. Null when invalid, incomplete or not finite (1/0). */
fun evaluate(text: String): Double? {
    val tokens = tokenize(text) ?: return null
    if (tokens.isEmpty()) return null
    val parser = Parser(tokens)
    val value = parser.expr() ?: return null
    return value.takeIf { parser.done && it.isFinite() }
}

/** Numbers (one `,` or `.` at most) and single-char operators; spaces separate tokens. */
private fun tokenize(text: String): List<Any>? {
    val out = mutableListOf<Any>()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            c == ' ' -> i++
            c.isDigit() || c == ',' || c == '.' -> {
                val start = i
                while (i < text.length && (text[i].isDigit() || text[i] == ',' || text[i] == '.')) i++
                val raw = text.substring(start, i)
                if (raw.count { it == ',' || it == '.' } > 1) return null
                out += raw.replace(',', '.').toDoubleOrNull() ?: return null
            }
            c in "$OPERATORS()" -> {
                out += c
                i++
            }
            else -> return null
        }
    }
    return out
}

/**
 * expr := term (('+'|'-') term)* · term := unary (('*'|'/') unary)* · unary := '-' unary | power
 * power := postfix ('^' unary)? · postfix := primary '%'* · primary := number | '(' expr ')'
 */
private class Parser(private val tokens: List<Any>) {
    private var i = 0
    val done get() = i == tokens.size

    private fun eat(c: Char) = (tokens.getOrNull(i) == c).also { if (it) i++ }

    fun expr(): Double? {
        var v = term() ?: return null
        while (true) {
            v = when {
                eat('+') -> v + (term() ?: return null)
                eat('-') -> v - (term() ?: return null)
                else -> return v
            }
        }
    }

    private fun term(): Double? {
        var v = unary() ?: return null
        while (true) {
            v = when {
                eat('*') -> v * (unary() ?: return null)
                eat('/') -> v / (unary() ?: return null)
                else -> return v
            }
        }
    }

    private fun unary(): Double? = if (eat('-')) unary()?.let { -it } else power()

    private fun power(): Double? {
        val base = postfix() ?: return null
        return if (eat('^')) unary()?.let { base.pow(it) } else base
    }

    private fun postfix(): Double? {
        var v = primary() ?: return null
        while (eat('%')) v /= 100
        return v
    }

    private fun primary(): Double? {
        val token = tokens.getOrNull(i)
        if (token is Double) {
            i++
            return token
        }
        if (!eat('(')) return null
        val v = expr() ?: return null
        return if (eat(')')) v else null
    }
}

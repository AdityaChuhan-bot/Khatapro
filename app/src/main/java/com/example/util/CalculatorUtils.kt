package com.example.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pure, safe arithmetic expression evaluator for the built-in ledger calculator.
 * Supports +, -, *, ×, /, ÷, parentheses, unary signs, and decimals with standard operator precedence.
 */
object CalculatorUtils {

    private val operatorChars = setOf('+', '-', '*', '×', '/', '÷')

    fun isArithmeticExpression(raw: String): Boolean {
        val cleaned = raw.replace(",", "").replace("₹", "").trim()
        if (cleaned.length < 3) return false
        // Must contain at least one operator after index 0
        return cleaned.drop(1).any { it in operatorChars }
    }

    fun evaluateExpression(raw: String): Double? {
        val normalized = raw
            .replace(",", "")
            .replace("₹", "")
            .replace("×", "*")
            .replace("x", "*")
            .replace("X", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace(" ", "")
            .trim()
        if (normalized.isEmpty()) return null
        return try {
            val parser = ExprParser(normalized)
            val value = parser.parseExpression()
            if (!parser.isAtEnd() || value.isNaN() || value.isInfinite()) null else value
        } catch (_: Exception) {
            null
        }
    }

    fun formatResultForInput(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return ""
        val bd = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return bd.toPlainString()
    }

    private class ExprParser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        private fun peek(): Char? = if (pos < input.length) input[pos] else null

        fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> {
                        pos++
                        left += parseTerm()
                    }
                    '-' -> {
                        pos++
                        left -= parseTerm()
                    }
                    else -> return left
                }
            }
        }

        private fun parseTerm(): Double {
            var left = parseFactor()
            while (true) {
                when (peek()) {
                    '*' -> {
                        pos++
                        left *= parseFactor()
                    }
                    '/' -> {
                        pos++
                        val right = parseFactor()
                        if (right == 0.0) throw ArithmeticException("Division by zero")
                        left /= right
                    }
                    else -> return left
                }
            }
        }

        private fun parseFactor(): Double {
            return when (peek()) {
                '+' -> {
                    pos++
                    parseFactor()
                }
                '-' -> {
                    pos++
                    -parseFactor()
                }
                '(' -> {
                    pos++
                    val value = parseExpression()
                    if (peek() != ')') throw IllegalArgumentException("Unclosed parenthesis")
                    pos++
                    value
                }
                else -> parseNumber()
            }
        }

        private fun parseNumber(): Double {
            val start = pos
            var dotSeen = false
            while (pos < input.length) {
                val ch = input[pos]
                if (ch.isDigit()) {
                    pos++
                } else if (ch == '.' && !dotSeen) {
                    dotSeen = true
                    pos++
                } else {
                    break
                }
            }
            if (pos == start) throw IllegalArgumentException("Expected number at position $pos")
            return input.substring(start, pos).toDouble()
        }
    }
}

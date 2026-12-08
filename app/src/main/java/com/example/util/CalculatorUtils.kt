package com.example.util

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Pure, safe arithmetic expression evaluator for the built-in ledger calculator.
 * Uses exact BigDecimal arithmetic internally so decimal sums (e.g. 0.1 + 0.2) and large
 * rupee amounts never suffer binary floating-point rounding drift.
 * Supports +, -, *, ×, /, ÷, parentheses, unary signs, and decimals with standard precedence.
 */
object CalculatorUtils {

    private val operatorChars = setOf('+', '-', '*', '×', '/', '÷')
    private val CALC_CONTEXT = MathContext.DECIMAL128

    fun isArithmeticExpression(raw: String): Boolean {
        val cleaned = raw.replace(",", "").replace("₹", "").trim()
        if (cleaned.length < 3) return false
        return cleaned.drop(1).any { it in operatorChars }
    }

    /**
     * Exact BigDecimal evaluation for financial precision.
     */
    fun evaluateExpressionExact(raw: String): BigDecimal? {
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
            if (!parser.isAtEnd()) null else value
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Backward-compatible Double wrapper backed by exact BigDecimal evaluation.
     */
    fun evaluateExpression(raw: String): Double? {
        val exact = evaluateExpressionExact(raw) ?: return null
        val d = exact.setScale(4, RoundingMode.HALF_UP).toDouble()
        return if (d.isNaN() || d.isInfinite()) null else d
    }

    fun formatResultForInput(value: BigDecimal): String {
        val bd = value.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (bd.compareTo(BigDecimal.ZERO) == 0) "0" else bd.toPlainString()
    }

    fun formatResultForInput(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return ""
        return formatResultForInput(BigDecimal.valueOf(value))
    }

    private class ExprParser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        private fun peek(): Char? = if (pos < input.length) input[pos] else null

        fun parseExpression(): BigDecimal {
            var left = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> {
                        pos++
                        left = left.add(parseTerm(), CALC_CONTEXT)
                    }
                    '-' -> {
                        pos++
                        left = left.subtract(parseTerm(), CALC_CONTEXT)
                    }
                    else -> return left
                }
            }
        }

        private fun parseTerm(): BigDecimal {
            var left = parseFactor()
            while (true) {
                when (peek()) {
                    '*' -> {
                        pos++
                        left = left.multiply(parseFactor(), CALC_CONTEXT)
                    }
                    '/' -> {
                        pos++
                        val right = parseFactor()
                        if (right.compareTo(BigDecimal.ZERO) == 0) {
                            throw ArithmeticException("Division by zero")
                        }
                        left = left.divide(right, 8, RoundingMode.HALF_UP)
                    }
                    else -> return left
                }
            }
        }

        private fun parseFactor(): BigDecimal {
            return when (peek()) {
                '+' -> {
                    pos++
                    parseFactor()
                }
                '-' -> {
                    pos++
                    parseFactor().negate()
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

        private fun parseNumber(): BigDecimal {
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
            val token = input.substring(start, pos)
            if (token == ".") throw IllegalArgumentException("Invalid standalone decimal point")
            return BigDecimal(token)
        }
    }
}

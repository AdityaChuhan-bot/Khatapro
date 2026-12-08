package com.example.util

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Strict integer-paise financial calculation and Indian Rupee (₹) formatting utilities.
 * All persisted monetary values in KhataPro are stored as Long paise (₹1.00 = 100L).
 * Never uses binary floating-point (Double/Float) for financial math.
 */
object MoneyUtils {

    /**
     * Parses a user-entered rupee string (e.g. "1250", "1,250.5", "₹ 99.75") into exact paise.
     * Returns null if invalid, empty, or overflowing.
     */
    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input
            .replace("₹", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("INR", "", ignoreCase = true)
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.any { it == 'e' || it == 'E' }) return null
        return try {
            val bd = BigDecimal(cleaned)
            val paise = bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
            val exact = paise.longValueExact()
            if (exact < -ValidationUtils.MAX_AMOUNT_PAISE || exact > ValidationUtils.MAX_AMOUNT_PAISE) {
                null
            } else {
                exact
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Formats paise into editable decimal string (e.g. 125050L -> "1250.50", 50000L -> "500").
     */
    fun paiseToPlainRupees(paise: Long): String {
        val negative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val remPaise = absPaise % 100
        val prefix = if (negative) "-" else ""
        return if (remPaise == 0L) {
            "$prefix$rupees"
        } else {
            "$prefix$rupees.${remPaise.toString().padStart(2, '0')}"
        }
    }

    /**
     * Formats paise in Indian numbering system (e.g. ₹1,25,000.50 or ₹1,25,000).
     */
    fun formatRupees(
        paise: Long,
        showSign: Boolean = false,
        showZeroPaise: Boolean = false,
        symbol: String = "₹"
    ): String {
        val isNegative = paise < 0
        val absVal = abs(paise)
        val wholeRupees = absVal / 100
        val fractional = absVal % 100

        val formattedWhole = formatIndianInteger(wholeRupees)
        val decimalPart = if (fractional != 0L || showZeroPaise) {
            ".${fractional.toString().padStart(2, '0')}"
        } else {
            ""
        }
        val sign = when {
            isNegative -> "-"
            showSign && paise > 0 -> "+"
            else -> ""
        }
        return "$sign$symbol$formattedWhole$decimalPart"
    }

    /**
     * Formats an integer using Indian comma grouping (3 digits from right, then every 2 digits).
     * Example: 12345678 -> "1,23,45,678"
     */
    fun formatIndianInteger(value: Long): String {
        val str = abs(value).toString()
        if (str.length <= 3) return str
        val lastThree = str.substring(str.length - 3)
        val remaining = str.substring(0, str.length - 3)
        val sb = StringBuilder()
        var i = remaining.length
        while (i > 0) {
            val start = maxOf(0, i - 2)
            if (sb.isNotEmpty()) sb.insert(0, ',')
            sb.insert(0, remaining.substring(start, i))
            i = start
        }
        return "$sb,$lastThree"
    }

    /**
     * Calculates line total in paise from milli-units quantity (1000 = 1.0) and unit price in paise.
     */
    fun calculateLineBasePaise(quantityMilliUnits: Long, unitPricePaise: Long): Long {
        val q = BigDecimal.valueOf(quantityMilliUnits)
        val p = BigDecimal.valueOf(unitPricePaise)
        return q.multiply(p)
            .divide(BigDecimal.valueOf(1000L), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Calculates tax in paise from base paise and tax rate in basis points (e.g. 1800 = 18.00%).
     */
    fun calculateTaxPaise(basePaise: Long, taxRateBps: Int): Long {
        if (taxRateBps <= 0 || basePaise <= 0L) return 0L
        return BigDecimal.valueOf(basePaise)
            .multiply(BigDecimal.valueOf(taxRateBps.toLong()))
            .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Parses a decimal quantity string (e.g. "2.5") to milli-units (2500L).
     */
    fun parseQuantityToMilliUnits(input: String): Long? {
        val cleaned = input.trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.any { it == 'e' || it == 'E' }) return null
        return try {
            val exact = BigDecimal(cleaned)
                .multiply(BigDecimal(1000))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            if (exact < 0L || exact > 1_000_000_000_000L) null else exact
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Formats milli-units (e.g. 2500L -> "2.5", 3000L -> "3").
     */
    fun formatMilliUnits(milliUnits: Long): String {
        val bd = BigDecimal.valueOf(milliUnits).divide(BigDecimal.valueOf(1000L))
        return bd.stripTrailingZeros().toPlainString()
    }

    /**
     * Parses percentage string (e.g. "18", "12.5") into basis points (1800, 1250).
     */
    fun parsePercentToBps(input: String): Int? {
        val cleaned = input.replace("%", "").trim()
        if (cleaned.isEmpty()) return 0
        return try {
            BigDecimal(cleaned)
                .multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .intValueExact()
                .coerceIn(0, 10_000)
        } catch (_: Exception) {
            null
        }
    }

    fun formatBpsAsPercent(bps: Int): String {
        val bd = BigDecimal.valueOf(bps.toLong()).divide(BigDecimal.valueOf(100L))
        return "${bd.stripTrailingZeros().toPlainString()}%"
    }
}

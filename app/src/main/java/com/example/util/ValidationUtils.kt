package com.example.util

import java.util.Locale

/**
 * Centralized domain input validators for Khata Pro financial and account records.
 * Used across ViewModels, Repositories, and UI forms to enforce consistent data integrity.
 */
object ValidationUtils {

    /** Maximum single monetary value: ₹1,00,00,00,00,000.00 (₹100 Billion = 10^13 paise). */
    const val MAX_AMOUNT_PAISE: Long = 10_000_000_000_000L

    /** Earliest valid transaction timestamp: 2000-01-01T00:00:00Z. */
    const val MIN_VALID_TIMESTAMP_MILLIS: Long = 946_684_800_000L

    /** Maximum allowed future timestamp offset: 10 years ahead. */
    private const val MAX_FUTURE_SKEW_MILLIS: Long = 10L * 365L * 86_400_000L

    private val PHONE_ALLOWED_CHARS = Regex("^[0-9+\\-()\\s]+$")
    private val GSTIN_REGEX = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$")

    /**
     * Validates an optional phone number. Blank values are allowed.
     * Returns an error message string if invalid, or null if valid.
     */
    fun validateOptionalPhone(phone: String): String? {
        val trimmed = phone.trim()
        if (trimmed.isEmpty()) return null
        if (!PHONE_ALLOWED_CHARS.matches(trimmed)) {
            return "Phone number can only contain digits, +, -, spaces, or parentheses."
        }
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length !in 7..15) {
            return "Enter a valid phone number (7 to 15 digits)."
        }
        return null
    }

    /**
     * Extracts a normalized comparison key from a phone number (last 10 digits when >= 10 digits,
     * otherwise all digits if >= 7 digits, or empty string if too short).
     */
    fun normalizePhoneKey(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return when {
            digits.length >= 10 -> digits.takeLast(10)
            digits.length >= 7 -> digits
            else -> ""
        }
    }

    /**
     * Validates an optional Indian 15-character GSTIN. Blank values are allowed.
     */
    fun validateOptionalGstin(gstin: String): String? {
        val trimmed = gstin.trim().uppercase(Locale.US)
        if (trimmed.isEmpty()) return null
        if (!GSTIN_REGEX.matches(trimmed)) {
            return "Enter a valid 15-character GSTIN (e.g. 27ABCDE1234F1Z5)."
        }
        return null
    }

    /**
     * Validates an optional UPI VPA ID. Blank values are allowed.
     */
    fun validateOptionalUpiId(upiId: String): String? {
        val trimmed = upiId.trim()
        if (trimmed.isEmpty()) return null
        if (!UpiAndQrUtils.isValidUpiId(trimmed)) {
            return "Enter a valid UPI ID (e.g. shopname@okaxis)."
        }
        return null
    }

    /**
     * Validates a transaction or entry timestamp is positive and within realistic future bounds.
     */
    fun validateTimestamp(timestampMillis: Long): String? {
        if (timestampMillis <= 0L) {
            return "Please select a valid date."
        }
        val maxAllowed = System.currentTimeMillis() + MAX_FUTURE_SKEW_MILLIS
        if (timestampMillis > maxAllowed) {
            return "Date cannot be more than 10 years in the future."
        }
        return null
    }

    /**
     * Validates a monetary amount in paise is strictly positive and within safe overflow bounds.
     */
    fun validatePositiveAmountPaise(amountPaise: Long): String? {
        if (amountPaise <= 0L) return "Amount must be greater than ₹0."
        if (amountPaise > MAX_AMOUNT_PAISE) return "Amount exceeds the maximum supported limit."
        return null
    }

    /**
     * Validates a signed opening balance in paise is within safe overflow bounds.
     */
    fun validateSignedAmountPaise(amountPaise: Long): String? {
        if (amountPaise < -MAX_AMOUNT_PAISE || amountPaise > MAX_AMOUNT_PAISE) {
            return "Opening balance exceeds the maximum supported limit."
        }
        return null
    }

    /**
     * Validates a 4 to 6 digit numeric App Lock PIN.
     */
    fun validatePin(pin: String): String? {
        if (pin.length !in 4..6 || !pin.all { it.isDigit() }) {
            return "PIN must be 4 to 6 numeric digits."
        }
        return null
    }
}

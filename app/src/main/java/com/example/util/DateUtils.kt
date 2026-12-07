package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Indian date/time formatting and multi-format date parsing for ledger & OKCredit imports.
 */
object DateUtils {

    private val indianLocale = Locale.forLanguageTag("en-IN")

    private val shortDateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy", indianLocale)
    }
    private val numericDateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("dd/MM/yyyy", indianLocale)
    }
    private val dateTimeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", indianLocale)
    }
    private val timeOnlyFormat = ThreadLocal.withInitial {
        SimpleDateFormat("hh:mm a", indianLocale)
    }
    private val monthYearFormat = ThreadLocal.withInitial {
        SimpleDateFormat("MMMM yyyy", indianLocale)
    }
    private val fileTimestampFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    }

    fun formatShortDate(millis: Long): String =
        shortDateFormat.get()!!.format(Date(millis))

    fun formatNumericDate(millis: Long): String =
        numericDateFormat.get()!!.format(Date(millis))

    fun formatDateTime(millis: Long): String =
        dateTimeFormat.get()!!.format(Date(millis))

    fun formatTimeOnly(millis: Long): String =
        timeOnlyFormat.get()!!.format(Date(millis))

    fun formatMonthYear(millis: Long): String =
        monthYearFormat.get()!!.format(Date(millis))

    fun formatFileTimestamp(millis: Long = System.currentTimeMillis()): String =
        fileTimestampFormat.get()!!.format(Date(millis))

    fun startOfTodayMillis(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(dayMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = dayMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun startOfWeekMillis(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfTodayMillis(now)
            add(Calendar.DAY_OF_YEAR, -6)
        }
        return cal.timeInMillis
    }

    fun startOfMonthMillis(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfTodayMillis(now)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    fun daysAgoMillis(days: Int, now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfTodayMillis(now)
            add(Calendar.DAY_OF_YEAR, -days)
        }
        return cal.timeInMillis
    }

    /**
     * Parses diverse date strings or epoch numbers commonly found in OKCredit backups & CSVs.
     */
    fun parseFlexibleDate(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()

        // Numeric epoch seconds or milliseconds
        trimmed.toLongOrNull()?.let { num ->
            return when {
                num in 1_000_000_000L..9_999_999_999L -> num * 1000L
                num in 1_000_000_000_000L..9_999_999_999_999L -> num
                else -> null
            }
        }

        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "dd/MM/yyyy HH:mm:ss",
            "dd/MM/yyyy hh:mm a",
            "dd-MM-yyyy HH:mm:ss",
            "dd-MM-yyyy hh:mm a",
            "dd MMM yyyy, hh:mm a",
            "dd MMM yyyy hh:mm a",
            "dd MMM yyyy",
            "dd-MMM-yyyy",
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "yyyy-MM-dd",
            "MM/dd/yyyy",
            "d/M/yyyy",
            "d-M-yyyy"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.ENGLISH).apply {
                    isLenient = false
                }
                val parsed = sdf.parse(trimmed)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next format
            }
        }
        return null
    }
}

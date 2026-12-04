package com.example.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.ui.i18n.AppLanguage
import java.io.File

enum class DirectSmsResult {
    SENT,
    PERMISSION_DENIED,
    INVALID_PHONE,
    FAILED
}

/**
 * Direct SMS (SmsManager), Native SMS Intent fallback, WhatsApp chat launch, and File Sharing helpers.
 */
object CommunicationUtils {

    fun sanitizePhoneNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() || it == '+' }
        return when {
            digits.startsWith("+") -> digits
            digits.length == 10 -> "+91$digits"
            digits.length == 12 && digits.startsWith("91") -> "+$digits"
            else -> digits
        }
    }

    fun hasSendSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Sends an SMS directly in the background via Android SmsManager without opening
     * the device's messaging app or showing another confirmation screen.
     * Supports multipart messages for long receipts / Unicode (Hindi) templates.
     */
    fun sendDirectSms(context: Context, phone: String, message: String): DirectSmsResult {
        val destination = sanitizePhoneNumber(phone)
        val digitCount = destination.count { it.isDigit() }
        if (digitCount < 6 || message.isBlank()) return DirectSmsResult.INVALID_PHONE
        if (!hasSendSmsPermission(context)) return DirectSmsResult.PERMISSION_DENIED

        return try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: return DirectSmsResult.FAILED

            val parts = smsManager.divideMessage(message)
            if (parts != null && parts.size > 1) {
                smsManager.sendMultipartTextMessage(destination, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(destination, null, message, null, null)
            }
            DirectSmsResult.SENT
        } catch (_: SecurityException) {
            DirectSmsResult.PERMISSION_DENIED
        } catch (_: Exception) {
            DirectSmsResult.FAILED
        }
    }

    /**
     * Opens the device's default SMS app pre-filled with recipient and message body.
     * Used only as an explicit fallback when direct SMS permission is unavailable.
     */
    fun openSmsComposer(context: Context, phone: String, message: String): Boolean {
        val cleaned = phone.filter { it.isDigit() || it == '+' }
        if (cleaned.isBlank()) return false
        return try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:${Uri.encode(cleaned)}")
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens the device's Phone dialer pre-filled with the contact number.
     * Zero CALL_PHONE permission required; user explicitly taps Call.
     */
    fun openDialer(context: Context, phone: String): Boolean {
        val cleaned = phone.filter { it.isDigit() || it == '+' }
        if (cleaned.isBlank()) return false
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(cleaned)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens WhatsApp directly to the party's chat with the message pre-filled (supports both
     * WhatsApp and WhatsApp Business), falling back cleanly to the Android Sharesheet if WhatsApp
     * is not installed. Note: Android / WhatsApp OS security requires the user's final tap on
     * WhatsApp's send button — third-party apps cannot silently transmit WhatsApp messages.
     */
    fun shareViaWhatsAppOrChooser(
        context: Context,
        phone: String?,
        message: String,
        title: String = "Share Reminder"
    ): String {
        val normalizedDigits = phone?.let { sanitizePhoneNumber(it).filter { c -> c.isDigit() } }.orEmpty()
        val waPackages = listOf("com.whatsapp", "com.whatsapp.w4b")

        if (normalizedDigits.length >= 10) {
            for (pkg in waPackages) {
                try {
                    context.packageManager.getPackageInfo(pkg, 0)
                    val uri = Uri.parse("https://wa.me/$normalizedDigits?text=${Uri.encode(message)}")
                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                        setPackage(pkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    return "WHATSAPP_OPENED"
                } catch (_: Exception) {
                    // Try next package or fallback
                }
            }
        } else {
            for (pkg in waPackages) {
                try {
                    context.packageManager.getPackageInfo(pkg, 0)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        setPackage(pkg)
                        putExtra(Intent.EXTRA_TEXT, message)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    return "WHATSAPP_OPENED"
                } catch (_: Exception) {
                    // Try next package
                }
            }
        }
        return sharePlainText(context, message, title)
    }

    fun sharePlainText(context: Context, text: String, chooserTitle: String = "Share"): String {
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            "SHARESHEET_OPENED"
        } catch (_: Exception) {
            "FAILED"
        }
    }

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String = "Share Document",
        caption: String? = null
    ): Boolean {
        return try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (!caption.isNullOrBlank()) {
                    putExtra(Intent.EXTRA_TEXT, caption)
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun defaultReminderTemplate(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH ->
            "Dear {customer}, your current outstanding balance with {business} is {amount}. Kindly clear the dues at your convenience.{upi_line} Thank you!"
        AppLanguage.HINDI ->
            "नमस्ते {customer}, {business} पर आपका वर्तमान बकाया {amount} है। कृपया सुविधा अनुसार भुगतान करें।{upi_line} धन्यवाद!"
        AppLanguage.HINGLISH ->
            "Namaste {customer}, {business} par aapka current balance {amount} baaki hai. Kripya jaldi payment kar dein.{upi_line} Dhanyavaad!"
    }

    fun defaultReceiptTemplate(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH ->
            "Payment Receipt from {business}: Received {amount} from {customer} on {date} via {method}. Updated balance: {balance}. Note: {note}"
        AppLanguage.HINDI ->
            "{business} से भुगतान रसीद: {customer} से दिनांक {date} को {method} द्वारा {amount} प्राप्त हुए। नया शेष: {balance}। टिप्पणी: {note}"
        AppLanguage.HINGLISH ->
            "{business} Payment Receipt: {customer} se {date} ko {method} se {amount} mile. Naya balance: {balance}. Note: {note}"
    }

    fun defaultCreditConfirmationTemplate(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH ->
            "Ledger Update from {business}: Credit entry of {amount} added for {customer} on {date}. Updated balance: {balance}. Note: {note}"
        AppLanguage.HINDI ->
            "{business} खाता अपडेट: {customer} के खाते में दिनांक {date} को {amount} की उधार प्रविष्टि जोड़ी गई। कुल शेष: {balance}।"
        AppLanguage.HINGLISH ->
            "{business} Khata Update: {customer} ke khate mein {date} ko {amount} udhaar add hua. Total balance: {balance}."
    }

    fun renderTemplate(
        template: String,
        businessName: String,
        customerName: String,
        amountPaise: Long,
        balancePaise: Long = amountPaise,
        dateMillis: Long = System.currentTimeMillis(),
        method: String = "Cash",
        note: String = "-",
        merchantUpiId: String = ""
    ): String {
        val upiLine = if (merchantUpiId.isNotBlank()) " Pay via UPI: $merchantUpiId." else ""
        return template
            .replace("{business}", businessName.ifBlank { "KhataPro Business" })
            .replace("{customer}", customerName)
            .replace("{amount}", MoneyUtils.formatRupees(amountPaise))
            .replace("{balance}", MoneyUtils.formatRupees(kotlin.math.abs(balancePaise)))
            .replace("{date}", DateUtils.formatShortDate(dateMillis))
            .replace("{method}", method)
            .replace("{note}", note.ifBlank { "-" })
            .replace("{upi_line}", upiLine)
    }
}

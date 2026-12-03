package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/**
 * UPI deep-link generation, QR bitmap rendering, and native UPI intent launching.
 */
object UpiAndQrUtils {

    /**
     * Validates a UPI ID (VPA) format such as merchant@okaxis or shop.name@ybl.
     */
    fun isValidUpiId(upiId: String): Boolean {
        val trimmed = upiId.trim()
        if (trimmed.isEmpty() || trimmed.length > 100) return false
        return Regex("^[a-zA-Z0-9.\\-_]{2,64}@[a-zA-Z0-9]{2,32}$").matches(trimmed)
    }

    /**
     * Builds an NPCI-compliant UPI payment URI.
     * If amountPaise is null or <= 0, generates an open-amount merchant QR URI.
     */
    fun buildUpiUri(
        merchantUpiId: String,
        merchantName: String,
        amountPaise: Long? = null,
        transactionNote: String = "",
        transactionRef: String = ""
    ): String {
        val builder = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", merchantUpiId.trim())
            .appendQueryParameter("pn", merchantName.ifBlank { "KhataPro Merchant" }.trim())
            .appendQueryParameter("cu", "INR")

        if (amountPaise != null && amountPaise > 0L) {
            val rupees = MoneyUtils.paiseToPlainRupees(amountPaise)
            builder.appendQueryParameter("am", rupees)
        }
        if (transactionNote.isNotBlank()) {
            builder.appendQueryParameter("tn", transactionNote.trim().take(80))
        }
        if (transactionRef.isNotBlank()) {
            builder.appendQueryParameter("tr", transactionRef.trim().take(35))
        }
        return builder.build().toString()
    }

    /**
     * Generates a high-contrast QR Bitmap using ZXing core.
     */
    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank() || sizePx <= 0) return null
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            val darkColor = Color.rgb(15, 61, 62) // Deep KhataPro Emerald
            val lightColor = Color.WHITE
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) darkColor else lightColor
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Launches an installed UPI app via standard Android chooser intent.
     * Returns true if at least one handler was opened, false if no UPI app is installed.
     */
    fun openUpiApp(context: Context, upiUriString: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Pay with UPI").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(chooser)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}

package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import java.net.URLDecoder
import java.util.Locale

data class DecodedUpiQr(
    val rawPayload: String,
    val upiId: String?,
    val merchantName: String?
)

/**
 * UPI deep-link generation, QR bitmap rendering, custom QR decoding, and native UPI intent launching.
 */
object UpiAndQrUtils {

    private val vpaExtractRegex = Regex("""[a-zA-Z0-9.\-_]{2,64}@[a-zA-Z0-9]{2,32}""")

    /**
     * Validates a UPI ID (VPA) format such as merchant@okaxis or shop.name@ybl.
     */
    fun isValidUpiId(upiId: String): Boolean {
        val trimmed = upiId.trim()
        if (trimmed.isEmpty() || trimmed.length > 100) return false
        return Regex("^[a-zA-Z0-9.\\-_]{2,64}@[a-zA-Z0-9]{2,32}$").matches(trimmed)
    }

    /**
     * Parses a decoded QR text payload (e.g., upi://pay?pa=shop@okaxis&pn=Sharma%20Store&cu=INR)
     * and extracts the merchant UPI ID (pa) and merchant name (pn).
     */
    fun parseUpiPayload(rawPayload: String): DecodedUpiQr {
        val trimmed = rawPayload.trim()
        var extractedUpi: String? = null
        var extractedName: String? = null

        val queryStart = trimmed.indexOf('?')
        if (queryStart != -1 && queryStart + 1 < trimmed.length) {
            val query = trimmed.substring(queryStart + 1)
            for (pair in query.split('&')) {
                val eq = pair.indexOf('=')
                if (eq <= 0) continue
                val key = pair.substring(0, eq).trim().lowercase(Locale.US)
                val rawVal = pair.substring(eq + 1)
                val decodedVal = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal).trim()
                when (key) {
                    "pa" -> if (isValidUpiId(decodedVal)) extractedUpi = decodedVal
                    "pn" -> if (decodedVal.isNotBlank()) extractedName = decodedVal
                }
            }
        }

        // Fallback: extract VPA via regex if QR embeds UPI ID directly or inside a non-standard wrapper
        if (extractedUpi == null) {
            val candidate = vpaExtractRegex.find(trimmed)?.value
            if (candidate != null && isValidUpiId(candidate)) {
                extractedUpi = candidate
            }
        }

        return DecodedUpiQr(
            rawPayload = trimmed,
            upiId = extractedUpi,
            merchantName = extractedName
        )
    }

    /**
     * Decodes a UPI QR code from an Android content Uri (e.g., Photo Picker image),
     * safely downsampling large photos to avoid out-of-memory errors.
     */
    fun decodeUpiQrFromUri(context: Context, uri: Uri): DecodedUpiQr? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (maxDim > 0 && (maxDim / sampleSize) > 1400) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null
            try {
                decodeUpiQrFromBitmap(bitmap)
            } finally {
                bitmap.recycle()
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Decodes a QR code from a Bitmap using ZXing with multiple binarizers and center-crop fallbacks
     * to reliably handle Indian payment standee screenshots (Paytm, PhonePe, Google Pay, BharatPe, BHIM).
     */
    fun decodeUpiQrFromBitmap(bitmap: Bitmap): DecodedUpiQr? {
        val candidates = buildList {
            add(bitmap)
            // Center 75% crop (helps when standee posters have heavy headers/footers)
            if (bitmap.width >= 200 && bitmap.height >= 200) {
                val cw = (bitmap.width * 0.78f).toInt()
                val ch = (bitmap.height * 0.78f).toInt()
                val cx = (bitmap.width - cw) / 2
                val cy = (bitmap.height - ch) / 2
                runCatching { Bitmap.createBitmap(bitmap, cx, cy, cw, ch) }.getOrNull()?.let { add(it) }
            }
        }

        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.CHARACTER_SET to "UTF-8"
        )
        val reader = MultiFormatReader().apply { setHints(hints) }

        try {
            for (bmp in candidates) {
                val width = bmp.width
                val height = bmp.height
                val pixels = IntArray(width * height)
                bmp.getPixels(pixels, 0, width, 0, 0, width, height)
                val source = RGBLuminanceSource(width, height, pixels)

                val binarizers = listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))
                for (binarizer in binarizers) {
                    val decoded = runCatching {
                        reader.reset()
                        reader.decode(BinaryBitmap(binarizer), hints)
                    }.getOrNull()
                    if (decoded != null && !decoded.text.isNullOrBlank()) {
                        return parseUpiPayload(decoded.text)
                    }
                }
            }
        } finally {
            candidates.drop(1).forEach { it.recycle() }
        }
        return null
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

package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

enum class BusinessCardTheme(
    val label: String,
    val bgStart: Int,
    val bgEnd: Int,
    val accent: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val badgeBg: Int
) {
    ROYAL_EMERALD(
        label = "Emerald & Gold",
        bgStart = Color.parseColor("#0B3233"),
        bgEnd = Color.parseColor("#135D66"),
        accent = Color.parseColor("#D4A259"),
        textPrimary = Color.WHITE,
        textSecondary = Color.parseColor("#CFE7E9"),
        badgeBg = Color.parseColor("#26FFFFFF")
    ),
    CLASSIC_IVORY(
        label = "Ivory Ledger",
        bgStart = Color.parseColor("#FBF8F1"),
        bgEnd = Color.parseColor("#F1E8D6"),
        accent = Color.parseColor("#135D66"),
        textPrimary = Color.parseColor("#142124"),
        textSecondary = Color.parseColor("#516066"),
        badgeBg = Color.parseColor("#18135D66")
    ),
    MIDNIGHT_OBSIDIAN(
        label = "Midnight Slate",
        bgStart = Color.parseColor("#0F172A"),
        bgEnd = Color.parseColor("#1E293B"),
        accent = Color.parseColor("#38BDF8"),
        textPrimary = Color.WHITE,
        textSecondary = Color.parseColor("#CBD5E1"),
        badgeBg = Color.parseColor("#2438BDF8")
    ),
    SAFFRON_VYAPAR(
        label = "Saffron Vyapar",
        bgStart = Color.parseColor("#7C2D12"),
        bgEnd = Color.parseColor("#B45309"),
        accent = Color.parseColor("#FDE68A"),
        textPrimary = Color.WHITE,
        textSecondary = Color.parseColor("#FEF3C7"),
        badgeBg = Color.parseColor("#29FFFFFF")
    )
}

/**
 * Generates crisp, share-ready PNG images for:
 * 1) Digital Business Visiting Cards (1080x620)
 * 2) Branded Payment Due / Balance Reminder Cards with UPI QR (1080x1080)
 */
object CardImageGenerator {

    fun renderBusinessCardBitmap(
        businessName: String,
        tagline: String,
        ownerName: String,
        phone: String,
        address: String,
        gstin: String,
        merchantUpiId: String,
        theme: BusinessCardTheme,
        width: Int = 1080,
        height: Int = 620
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                theme.bgStart, theme.bgEnd, Shader.TileMode.CLAMP
            )
        }
        val cardRect = RectF(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(cardRect, 36f, 36f, bgPaint)

        // Decorative top accent bar
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent }
        canvas.drawRect(0f, 0f, width.toFloat(), 14f, accentPaint)

        // Subtle decorative circle on top-right
        val decoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accent
            alpha = 26
        }
        canvas.drawCircle(width - 90f, 95f, 175f, decoPaint)
        canvas.drawCircle(80f, height - 30f, 120f, decoPaint)

        val hasQr = UpiAndQrUtils.isValidUpiId(merchantUpiId)
        val leftMaxWidth = if (hasQr) width - 380f else width - 120f

        // Business Name
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val displayBiz = businessName.trim().ifBlank { "My Business" }
        var curY = 108f
        for (line in wrapText(displayBiz, titlePaint, leftMaxWidth, maxLines = 2)) {
            canvas.drawText(line, 60f, curY, titlePaint)
            curY += 62f
        }

        // Tagline
        if (tagline.isNotBlank()) {
            val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.accent
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(ellipsize(tagline.trim(), tagPaint, leftMaxWidth), 60f, curY + 4f, tagPaint)
            curY += 44f
        }

        // Divider rule
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accent
            alpha = 140
            strokeWidth = 3f
        }
        canvas.drawLine(60f, curY + 8f, 240f, curY + 8f, rulePaint)
        curY += 54f

        val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = 26f
        }

        if (ownerName.isNotBlank()) {
            canvas.drawText("Prop: ${ellipsize(ownerName.trim(), infoPaint, leftMaxWidth - 80f)}", 60f, curY, infoPaint)
            curY += 44f
        }
        if (phone.isNotBlank()) {
            canvas.drawText("Ph: ${ellipsize(phone.trim(), infoPaint, leftMaxWidth - 60f)}", 60f, curY, infoPaint)
            curY += 44f
        }
        if (address.isNotBlank()) {
            for (line in wrapText(address.trim(), mutedPaint, leftMaxWidth, maxLines = 2)) {
                canvas.drawText(line, 60f, curY, mutedPaint)
                curY += 36f
            }
        }
        if (gstin.isNotBlank()) {
            curY += 8f
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.badgeBg }
            val gstText = "GSTIN: ${gstin.trim().uppercase()}"
            val gstPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.accent
                textSize = 23f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val textW = gstPaint.measureText(gstText)
            val pillRect = RectF(60f, curY - 26f, 60f + textW + 32f, curY + 12f)
            canvas.drawRoundRect(pillRect, 14f, 14f, badgePaint)
            canvas.drawText(gstText, 76f, curY, gstPaint)
        }

        // Right-side UPI QR panel
        if (hasQr) {
            val qrCardLeft = width - 310f
            val qrCardTop = 135f
            val qrCardRight = width - 52f
            val qrCardBottom = qrCardTop + 318f
            val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRoundRect(RectF(qrCardLeft, qrCardTop, qrCardRight, qrCardBottom), 24f, 24f, whitePaint)

            val upiUri = UpiAndQrUtils.buildUpiUri(
                merchantUpiId = merchantUpiId.trim(),
                merchantName = displayBiz
            )
            val qrBmp = UpiAndQrUtils.generateQrBitmap(upiUri, sizePx = 240)
            if (qrBmp != null) {
                val dest = Rect(
                    (qrCardLeft + 18f).toInt(),
                    (qrCardTop + 18f).toInt(),
                    (qrCardRight - 18f).toInt(),
                    (qrCardTop + 240f).toInt()
                )
                canvas.drawBitmap(qrBmp, null, dest, null)
                qrBmp.recycle()
            }
            val scanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F3D3E")
                textSize = 21f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val centerX = (qrCardLeft + qrCardRight) / 2f
            canvas.drawText("SCAN & PAY (UPI)", centerX, qrCardBottom - 44f, scanPaint)
            val upiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 18f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                ellipsize(merchantUpiId.trim(), upiLabelPaint, (qrCardRight - qrCardLeft) - 24f),
                centerX,
                qrCardBottom - 18f,
                upiLabelPaint
            )
        }

        // Footer watermark
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            alpha = 180
            textSize = 20f
        }
        canvas.drawText("Digital Visiting Card • KhataPro", 60f, height - 30f, footerPaint)

        return bitmap
    }

    fun saveBusinessCardPng(
        context: Context,
        businessName: String,
        tagline: String,
        ownerName: String,
        phone: String,
        address: String,
        gstin: String,
        merchantUpiId: String,
        theme: BusinessCardTheme
    ): File? {
        val bmp = renderBusinessCardBitmap(
            businessName = businessName,
            tagline = tagline,
            ownerName = ownerName,
            phone = phone,
            address = address,
            gstin = gstin,
            merchantUpiId = merchantUpiId,
            theme = theme
        )
        return try {
            val dir = File(context.cacheDir, "cards").apply { mkdirs() }
            val file = File(dir, "KhataPro_Card_${DateUtils.formatFileTimestamp()}.png")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            file
        } catch (_: Exception) {
            null
        } finally {
            bmp.recycle()
        }
    }

    /**
     * Generates a crisp OKCredit-style square Balance / Payment Reminder Card PNG
     * ready to share directly on WhatsApp or any Android sharing target.
     */
    fun renderBalanceDueCardBitmap(
        businessName: String,
        businessPhone: String,
        partyName: String,
        netBalancePaise: Long,
        dueDateMillis: Long?,
        merchantUpiId: String,
        width: Int = 1080,
        height: Int = 1080
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Soft off-white canvas background
        canvas.drawColor(Color.parseColor("#F3F5F8"))

        // Top Deep Emerald Brand Header
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), 260f,
                Color.parseColor("#0F3D3E"), Color.parseColor("#135D66"), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), 250f, headerPaint)

        // Gold hairline
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#D4A259") }
        canvas.drawRect(0f, 244f, width.toFloat(), 252f, goldPaint)

        val shopTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val shopSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D6ECEE")
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        val displayBiz = businessName.trim().ifBlank { "My Business" }
        canvas.drawText(ellipsize(displayBiz, shopTitlePaint, width - 120f), width / 2f, 118f, shopTitlePaint)
        val subText = buildString {
            append("PAYMENT STATEMENT CARD")
            if (businessPhone.isNotBlank()) append("  •  $businessPhone")
        }
        canvas.drawText(subText, width / 2f, 168f, shopSubPaint)

        // Main White Card Surface
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val cardRect = RectF(56f, 210f, width - 56f, height - 86f)
        canvas.drawRoundRect(cardRect, 34f, 34f, cardPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(cardRect, 34f, 34f, borderPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        val partyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("ACCOUNT HOLDER", width / 2f, 290f, labelPaint)
        canvas.drawText(ellipsize(partyName, partyPaint, width - 180f), width / 2f, 346f, partyPaint)

        val isReceivable = netBalancePaise > 0L
        val isSettled = netBalancePaise == 0L
        val statusText = when {
            isSettled -> "BALANCE SETTLED"
            isReceivable -> "PENDING PAYMENT DUE"
            else -> "ADVANCE / CREDIT BALANCE"
        }
        val amountColor = when {
            isSettled -> Color.parseColor("#0F3D3E")
            isReceivable -> Color.parseColor("#0D9468")
            else -> Color.parseColor("#DC2626")
        }
        val pillBgColor = when {
            isSettled -> Color.parseColor("#E2E8F0")
            isReceivable -> Color.parseColor("#E6F7F1")
            else -> Color.parseColor("#FEF2F2")
        }

        // Amount Highlight Box
        val amountBox = RectF(108f, 382f, width - 108f, 560f)
        val amountBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pillBgColor }
        canvas.drawRoundRect(amountBox, 26f, 26f, amountBoxPaint)

        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = amountColor
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(statusText, width / 2f, 434f, statusPaint)

        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = amountColor
            textSize = 78f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(MoneyUtils.formatRupees(abs(netBalancePaise)), width / 2f, 526f, amountPaint)

        // Due Date + As-of Date line
        val dateText = if (dueDateMillis != null && isReceivable) {
            "Due Date: ${DateUtils.formatShortDate(dueDateMillis)}   •   As of ${DateUtils.formatShortDate(System.currentTimeMillis())}"
        } else {
            "Statement Date: ${DateUtils.formatShortDate(System.currentTimeMillis())}"
        }
        canvas.drawText(dateText, width / 2f, 610f, labelPaint)

        // Embedded UPI QR if merchant UPI is configured and amount is receivable
        val hasValidUpi = UpiAndQrUtils.isValidUpiId(merchantUpiId)
        if (hasValidUpi && isReceivable) {
            val upiUri = UpiAndQrUtils.buildUpiUri(
                merchantUpiId = merchantUpiId.trim(),
                merchantName = displayBiz,
                amountPaise = netBalancePaise,
                transactionNote = "Khata payment from $partyName"
            )
            val qrBmp = UpiAndQrUtils.generateQrBitmap(upiUri, sizePx = 260)
            if (qrBmp != null) {
                val qrLeft = (width - 250) / 2
                val qrTop = 640
                canvas.drawBitmap(qrBmp, null, Rect(qrLeft, qrTop, qrLeft + 250, qrTop + 250), null)
                qrBmp.recycle()
            }
            val payLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F3D3E")
                textSize = 26f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Scan QR with GPay / PhonePe / Paytm", width / 2f, 926f, payLabel)
            canvas.drawText("UPI ID: ${merchantUpiId.trim()}", width / 2f, 962f, labelPaint)
        } else {
            val thankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 28f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Thank you for your business!", width / 2f, 760f, thankPaint)
            if (hasValidUpi) {
                canvas.drawText("UPI ID: ${merchantUpiId.trim()}", width / 2f, 814f, labelPaint)
            }
        }

        // Bottom Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Generated with KhataPro • 100% Ad-Free Digital Ledger", width / 2f, height - 34f, footerPaint)

        return bitmap
    }

    fun saveBalanceDueCardPng(
        context: Context,
        businessName: String,
        businessPhone: String,
        partyName: String,
        netBalancePaise: Long,
        dueDateMillis: Long?,
        merchantUpiId: String
    ): File? {
        val bmp = renderBalanceDueCardBitmap(
            businessName = businessName,
            businessPhone = businessPhone,
            partyName = partyName,
            netBalancePaise = netBalancePaise,
            dueDateMillis = dueDateMillis,
            merchantUpiId = merchantUpiId
        )
        return try {
            val dir = File(context.cacheDir, "cards").apply { mkdirs() }
            val safeName = partyName.replace(Regex("[^A-Za-z0-9]"), "_").take(18)
            val file = File(dir, "KhataPro_Balance_${safeName}_${DateUtils.formatFileTimestamp()}.png")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            file
        } catch (_: Exception) {
            null
        } finally {
            bmp.recycle()
        }
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "...") > maxWidth) {
            end--
        }
        return text.substring(0, end).trimEnd() + "..."
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current)
                    if (lines.size >= maxLines) {
                        lines[lines.lastIndex] = ellipsize(lines.last() + " " + word, paint, maxWidth)
                        return lines
                    }
                }
                current = word
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) {
            lines.add(ellipsize(current, paint, maxWidth))
        }
        return lines
    }
}

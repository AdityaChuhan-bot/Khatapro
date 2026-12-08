package com.example.data.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.local.AppSettings
import com.example.data.local.dao.TransactionWithParty
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceItemEntity
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.data.repository.LedgerEntryWithRunningBalance
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * Generates crisp A4 PDF statements, business reports, and GST/Non-GST invoices using
 * native android.graphics.pdf.PdfDocument, plus direct Android PrintManager support.
 */
class PdfReportGenerator(private val context: Context) {

    companion object {
        private const val PAGE_WIDTH = 595   // A4 at 72 dpi
        private const val PAGE_HEIGHT = 842
        private const val MARGIN = 36f
        private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)
    }

    private val primaryColor = Color.rgb(15, 31, 61)     // Navy Platinum Primary #0F1F3D
    private val greenColor = Color.rgb(13, 138, 98)      // Navy Platinum Refined Emerald #0D8A62
    private val redColor = Color.rgb(200, 62, 77)        // Navy Platinum Crimson #C83E4D
    private val darkText = Color.rgb(13, 21, 38)         // Navy Platinum Main Text #0D1526
    private val mutedText = Color.rgb(91, 103, 122)      // Navy Platinum Cool Grey #5B677A
    private val borderColor = Color.rgb(223, 229, 238)   // Navy Platinum Border #DFE5EE
    private val tintFill = Color.rgb(236, 239, 244)      // Navy Platinum Secondary Surface #ECEFF4

    /**
     * Generates a complete Customer/Supplier Account Statement PDF with multi-page pagination.
     */
    fun generatePartyStatementPdf(
        settings: AppSettings,
        party: PartyEntity,
        entries: List<LedgerEntryWithRunningBalance>,
        fromMillis: Long? = null,
        toMillis: Long? = null
    ): File {
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 234, 233)
            textSize = 10f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 9.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 8.5f
        }
        val linePaint = Paint().apply {
            color = borderColor
            strokeWidth = 1f
        }
        val fillPaint = Paint()

        // Header banner
        fillPaint.color = primaryColor
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 86f, fillPaint)
        canvas.drawText(settings.businessName.ifBlank { "Khata Pro Business" }, MARGIN, 36f, titlePaint)
        val bizSub = buildList {
            if (settings.businessPhone.isNotBlank()) add("Ph: ${settings.businessPhone}")
            if (settings.businessGstin.isNotBlank()) add("GSTIN: ${settings.businessGstin}")
            if (settings.merchantUpiId.isNotBlank()) add("UPI: ${settings.merchantUpiId}")
        }.joinToString("  |  ")
        if (bizSub.isNotBlank()) {
            canvas.drawText(bizSub, MARGIN, 54f, subtitlePaint)
        }
        canvas.drawText("ACCOUNT STATEMENT  •  Generated ${DateUtils.formatDateTime(System.currentTimeMillis())}", MARGIN, 72f, subtitlePaint)

        var y = 108f

        // Party info card
        fillPaint.color = tintFill
        canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 66f, 8f, 8f, fillPaint)
        canvas.drawText("${party.type}: ${party.name}", MARGIN + 12f, y + 20f, boldPaint)
        val partySub = buildList {
            if (party.phone.isNotBlank()) add("Mobile: ${party.phone}")
            if (party.address.isNotBlank()) add(party.address)
            add("Category: ${party.category}")
        }.joinToString("  •  ")
        canvas.drawText(partySub.take(92), MARGIN + 12f, y + 36f, mutedPaint)

        val datePeriod = if (fromMillis != null && toMillis != null) {
            "Period: ${DateUtils.formatShortDate(fromMillis)} to ${DateUtils.formatShortDate(toMillis)}"
        } else {
            "Period: Complete Ledger History"
        }
        canvas.drawText(datePeriod, MARGIN + 12f, y + 52f, mutedPaint)

        val filtered = entries.filter {
            (fromMillis == null || it.transaction.timestamp >= fromMillis) &&
                (toMillis == null || it.transaction.timestamp <= toMillis)
        }
        val totalDebit = filtered.filter { it.transaction.type == TransactionType.YOU_GAVE.name }.sumOf { it.transaction.amountPaise }
        val totalCredit = filtered.filter { it.transaction.type == TransactionType.YOU_GOT.name }.sumOf { it.transaction.amountPaise }
        val closingBalance = entries.lastOrNull()?.runningBalancePaise ?: party.openingBalancePaise

        // Closing balance right-aligned inside card
        val balPaint = Paint(boldPaint).apply {
            textAlign = Paint.Align.RIGHT
            textSize = 13f
            color = if (closingBalance >= 0) greenColor else redColor
        }
        val balLabel = when {
            closingBalance > 0 -> "Closing (Receivable)"
            closingBalance < 0 -> "Closing (Payable)"
            else -> "Settled"
        }
        canvas.drawText(MoneyUtils.formatRupees(abs(closingBalance), showZeroPaise = true), PAGE_WIDTH - MARGIN - 12f, y + 26f, balPaint)
        val rightMuted = Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(balLabel, PAGE_WIDTH - MARGIN - 12f, y + 42f, rightMuted)

        y += 82f

        // Summary strip
        canvas.drawText("Opening Balance: ${MoneyUtils.formatRupees(party.openingBalancePaise, showSign = true, showZeroPaise = true)}", MARGIN, y, boldPaint)
        canvas.drawText("Total Debit (You Gave): ${MoneyUtils.formatRupees(totalDebit, showZeroPaise = true)}", MARGIN + 195f, y, regularPaint)
        canvas.drawText("Total Credit (You Got): ${MoneyUtils.formatRupees(totalCredit, showZeroPaise = true)}", MARGIN + 370f, y, regularPaint)
        y += 18f

        fun drawTableHeader(c: Canvas, startY: Float): Float {
            fillPaint.color = primaryColor
            c.drawRect(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + 22f, fillPaint)
            val thPaint = Paint(boldPaint).apply { color = Color.WHITE; textSize = 9f }
            val thRight = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }
            c.drawText("Date", MARGIN + 6f, startY + 15f, thPaint)
            c.drawText("Particulars / Payment Note", MARGIN + 78f, startY + 15f, thPaint)
            c.drawText("Debit (Gave)", MARGIN + 345f, startY + 15f, thRight)
            c.drawText("Credit (Got)", MARGIN + 430f, startY + 15f, thRight)
            c.drawText("Balance", PAGE_WIDTH - MARGIN - 6f, startY + 15f, thRight)
            return startY + 24f
        }

        y = drawTableHeader(canvas, y)

        val rightRegular = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightDebit = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT; color = redColor }
        val rightCredit = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT; color = greenColor }

        for ((index, entry) in filtered.withIndex()) {
            val txn = entry.transaction
            val rowHeight = if (txn.note.isNotBlank() || txn.referenceNumber.isNotBlank()) 32f else 22f

            if (y + rowHeight > PAGE_HEIGHT - 56f) {
                drawPageFooter(canvas, pageNum, mutedPaint)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = drawTableHeader(canvas, MARGIN)
            }

            if (index % 2 == 1) {
                fillPaint.color = tintFill
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowHeight, fillPaint)
            }

            canvas.drawText(DateUtils.formatNumericDate(txn.timestamp), MARGIN + 6f, y + 13f, regularPaint)
            val methodLabel = PaymentMethod.fromString(txn.paymentMethod).displayName
            val mainDesc = txn.description.ifBlank {
                if (txn.type == TransactionType.YOU_GAVE.name) "Credit Entry" else "Payment Received"
            }
            canvas.drawText("$mainDesc [$methodLabel]".take(36), MARGIN + 78f, y + 13f, regularPaint)
            if (txn.note.isNotBlank() || txn.referenceNumber.isNotBlank()) {
                val subNote = buildList {
                    if (txn.note.isNotBlank()) add("Note: ${txn.note}")
                    if (txn.referenceNumber.isNotBlank()) add("Ref: ${txn.referenceNumber}")
                }.joinToString(" | ")
                canvas.drawText(subNote.take(44), MARGIN + 78f, y + 25f, mutedPaint)
            }

            if (txn.type == TransactionType.YOU_GAVE.name) {
                canvas.drawText(MoneyUtils.formatRupees(txn.amountPaise, showZeroPaise = true), MARGIN + 345f, y + 13f, rightDebit)
            } else {
                canvas.drawText(MoneyUtils.formatRupees(txn.amountPaise, showZeroPaise = true), MARGIN + 430f, y + 13f, rightCredit)
            }

            val balSuffix = when {
                entry.runningBalancePaise > 0 -> " Dr"
                entry.runningBalancePaise < 0 -> " Cr"
                else -> ""
            }
            canvas.drawText(
                MoneyUtils.formatRupees(abs(entry.runningBalancePaise), showZeroPaise = true) + balSuffix,
                PAGE_WIDTH - MARGIN - 6f,
                y + 13f,
                rightRegular
            )

            canvas.drawLine(MARGIN, y + rowHeight, PAGE_WIDTH - MARGIN, y + rowHeight, linePaint)
            y += rowHeight
        }

        // Totals footer bar
        y += 8f
        if (y + 34f > PAGE_HEIGHT - 44f) {
            drawPageFooter(canvas, pageNum, mutedPaint)
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            y = MARGIN
        }
        fillPaint.color = tintFill
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 26f, fillPaint)
        canvas.drawText("TOTAL (${filtered.size} entries)", MARGIN + 6f, y + 17f, boldPaint)
        val boldRight = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(MoneyUtils.formatRupees(totalDebit, showZeroPaise = true), MARGIN + 345f, y + 17f, boldRight)
        canvas.drawText(MoneyUtils.formatRupees(totalCredit, showZeroPaise = true), MARGIN + 430f, y + 17f, boldRight)
        canvas.drawText(MoneyUtils.formatRupees(abs(closingBalance), showZeroPaise = true), PAGE_WIDTH - MARGIN - 6f, y + 17f, boldRight)

        drawPageFooter(canvas, pageNum, mutedPaint)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = party.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)
        val outFile = File(dir, "Statement_${safeName}_${DateUtils.formatFileTimestamp()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    /**
     * Generates a GST or Non-GST Business Invoice PDF.
     */
    fun generateInvoicePdf(
        settings: AppSettings,
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>
    ): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 234, 233)
            textSize = 10f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 9.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 8.5f
        }
        val fillPaint = Paint()
        val linePaint = Paint().apply { color = borderColor; strokeWidth = 1f }

        // Banner
        fillPaint.color = primaryColor
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 88f, fillPaint)
        canvas.drawText(settings.businessName.ifBlank { "KhataPro Business" }, MARGIN, 34f, titlePaint)
        val invoiceTitle = if (invoice.isGst) "TAX INVOICE (GST)" else "INVOICE / BILL"
        val rightTitle = Paint(titlePaint).apply { textAlign = Paint.Align.RIGHT; textSize = 14f }
        canvas.drawText(invoiceTitle, PAGE_WIDTH - MARGIN, 34f, rightTitle)

        val bizLine = listOfNotNull(
            settings.businessAddress.takeIf { it.isNotBlank() },
            settings.businessPhone.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
            settings.businessGstin.takeIf { it.isNotBlank() }?.let { "GSTIN: $it" }
        ).joinToString(" | ")
        canvas.drawText(bizLine.take(90), MARGIN, 54f, subWhite)
        canvas.drawText("Invoice #: ${invoice.invoiceNumber}   •   Date: ${DateUtils.formatShortDate(invoice.issueDate)}", MARGIN, 72f, subWhite)

        var y = 108f
        canvas.drawText("Billed To: ${invoice.partyName}", MARGIN, y, boldPaint)
        if (invoice.customerGstin.isNotBlank()) {
            canvas.drawText("Customer GSTIN: ${invoice.customerGstin}", MARGIN, y + 15f, mutedPaint)
        }
        val rightBold = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Status: ${invoice.status} (${invoice.invoiceType.replace("_", " ")})", PAGE_WIDTH - MARGIN, y, rightBold)
        invoice.dueDate?.let {
            val rightMuted = Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText("Due Date: ${DateUtils.formatShortDate(it)}", PAGE_WIDTH - MARGIN, y + 15f, rightMuted)
        }
        y += 34f

        // Table Header
        fillPaint.color = primaryColor
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, fillPaint)
        val th = Paint(boldPaint).apply { color = Color.WHITE; textSize = 9f }
        val thRight = Paint(th).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("#  Item Description", MARGIN + 6f, y + 15f, th)
        canvas.drawText("Qty", MARGIN + 290f, y + 15f, thRight)
        canvas.drawText("Rate", MARGIN + 370f, y + 15f, thRight)
        if (invoice.isGst) {
            canvas.drawText("Tax", MARGIN + 430f, y + 15f, thRight)
        }
        canvas.drawText("Amount", PAGE_WIDTH - MARGIN - 6f, y + 15f, thRight)
        y += 24f

        val rightRegular = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT }
        items.forEachIndexed { idx, item ->
            if (idx % 2 == 1) {
                fillPaint.color = tintFill
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, fillPaint)
            }
            canvas.drawText("${idx + 1}. ${item.description}".take(42), MARGIN + 6f, y + 15f, regularPaint)
            canvas.drawText(MoneyUtils.formatMilliUnits(item.quantityMilliUnits), MARGIN + 290f, y + 15f, rightRegular)
            canvas.drawText(MoneyUtils.formatRupees(item.unitPricePaise, showZeroPaise = true), MARGIN + 370f, y + 15f, rightRegular)
            if (invoice.isGst) {
                canvas.drawText(MoneyUtils.formatBpsAsPercent(item.taxRateBps), MARGIN + 430f, y + 15f, rightRegular)
            }
            canvas.drawText(MoneyUtils.formatRupees(item.lineTotalPaise, showZeroPaise = true), PAGE_WIDTH - MARGIN - 6f, y + 15f, rightRegular)
            canvas.drawLine(MARGIN, y + 22f, PAGE_WIDTH - MARGIN, y + 22f, linePaint)
            y += 22f
        }

        y += 18f
        val summaryX = PAGE_WIDTH - MARGIN - 200f
        fun drawSummaryRow(label: String, amount: String, isBold: Boolean = false) {
            val p = if (isBold) boldPaint else regularPaint
            val pr = Paint(p).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(label, summaryX, y, p)
            canvas.drawText(amount, PAGE_WIDTH - MARGIN - 6f, y, pr)
            y += 18f
        }

        drawSummaryRow("Subtotal", MoneyUtils.formatRupees(invoice.subtotalPaise, showZeroPaise = true))
        if (invoice.isGst && invoice.taxPaise > 0L) {
            drawSummaryRow("Total GST", MoneyUtils.formatRupees(invoice.taxPaise, showZeroPaise = true))
        }
        if (invoice.discountPaise > 0L) {
            drawSummaryRow("Discount", "-${MoneyUtils.formatRupees(invoice.discountPaise, showZeroPaise = true)}")
        }
        canvas.drawLine(summaryX, y - 10f, PAGE_WIDTH - MARGIN, y - 10f, linePaint)
        drawSummaryRow("Grand Total", MoneyUtils.formatRupees(invoice.grandTotalPaise, showZeroPaise = true), isBold = true)
        drawSummaryRow("Amount Paid", MoneyUtils.formatRupees(invoice.paidAmountPaise, showZeroPaise = true))
        val balanceDue = (invoice.grandTotalPaise - invoice.paidAmountPaise).coerceAtLeast(0L)
        drawSummaryRow("Balance Due", MoneyUtils.formatRupees(balanceDue, showZeroPaise = true), isBold = true)

        if (invoice.notes.isNotBlank()) {
            y += 12f
            canvas.drawText("Notes: ${invoice.notes}", MARGIN, y, mutedPaint)
        }
        if (settings.merchantUpiId.isNotBlank()) {
            y += 18f
            canvas.drawText("Pay via UPI: ${settings.merchantUpiId}", MARGIN, y, boldPaint)
        }

        drawPageFooter(canvas, 1, mutedPaint)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val safeInv = invoice.invoiceNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(dir, "${safeInv}_${DateUtils.formatFileTimestamp()}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Generates a Business Summary / Date-Range Report PDF.
     */
    fun generateBusinessReportPdf(
        settings: AppSettings,
        reportTitle: String,
        periodLabel: String,
        transactions: List<TransactionWithParty>
    ): File {
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(214, 234, 233)
            textSize = 10f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 9f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 8.5f
        }
        val fillPaint = Paint()
        val linePaint = Paint().apply { color = borderColor; strokeWidth = 1f }

        fillPaint.color = primaryColor
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 78f, fillPaint)
        canvas.drawText("${settings.businessName} — $reportTitle", MARGIN, 34f, titlePaint)
        canvas.drawText("$periodLabel  •  Generated ${DateUtils.formatDateTime(System.currentTimeMillis())}", MARGIN, 56f, subWhite)

        val totalGave = transactions.filter { it.transaction.type == TransactionType.YOU_GAVE.name }.sumOf { it.transaction.amountPaise }
        val totalGot = transactions.filter { it.transaction.type == TransactionType.YOU_GOT.name }.sumOf { it.transaction.amountPaise }

        var y = 100f
        canvas.drawText("Total Given: ${MoneyUtils.formatRupees(totalGave, showZeroPaise = true)}", MARGIN, y, boldPaint)
        canvas.drawText("Total Received: ${MoneyUtils.formatRupees(totalGot, showZeroPaise = true)}", MARGIN + 190f, y, boldPaint)
        canvas.drawText("Net Flow: ${MoneyUtils.formatRupees(totalGot - totalGave, showSign = true, showZeroPaise = true)}", MARGIN + 380f, y, boldPaint)
        y += 20f

        fun drawHeader(c: Canvas, startY: Float): Float {
            fillPaint.color = primaryColor
            c.drawRect(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + 20f, fillPaint)
            val th = Paint(boldPaint).apply { color = Color.WHITE; textSize = 9f }
            val thRight = Paint(th).apply { textAlign = Paint.Align.RIGHT }
            c.drawText("Date", MARGIN + 6f, startY + 14f, th)
            c.drawText("Party", MARGIN + 75f, startY + 14f, th)
            c.drawText("Method / Note", MARGIN + 205f, startY + 14f, th)
            c.drawText("You Gave", MARGIN + 435f, startY + 14f, thRight)
            c.drawText("You Got", PAGE_WIDTH - MARGIN - 6f, startY + 14f, thRight)
            return startY + 22f
        }

        y = drawHeader(canvas, y)
        val rightRed = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT; color = redColor }
        val rightGreen = Paint(regularPaint).apply { textAlign = Paint.Align.RIGHT; color = greenColor }

        transactions.forEachIndexed { idx, item ->
            if (y + 22f > PAGE_HEIGHT - 50f) {
                drawPageFooter(canvas, pageNum, mutedPaint)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, MARGIN)
            }
            val txn = item.transaction
            if (idx % 2 == 1) {
                fillPaint.color = tintFill
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, fillPaint)
            }
            canvas.drawText(DateUtils.formatNumericDate(txn.timestamp), MARGIN + 6f, y + 14f, regularPaint)
            canvas.drawText(item.partyName.take(22), MARGIN + 75f, y + 14f, regularPaint)
            val detail = "${PaymentMethod.fromString(txn.paymentMethod).displayName}: ${txn.note.ifBlank { txn.description }}"
            canvas.drawText(detail.take(30), MARGIN + 205f, y + 14f, mutedPaint)
            if (txn.type == TransactionType.YOU_GAVE.name) {
                canvas.drawText(MoneyUtils.formatRupees(txn.amountPaise, showZeroPaise = true), MARGIN + 435f, y + 14f, rightRed)
            } else {
                canvas.drawText(MoneyUtils.formatRupees(txn.amountPaise, showZeroPaise = true), PAGE_WIDTH - MARGIN - 6f, y + 14f, rightGreen)
            }
            canvas.drawLine(MARGIN, y + 22f, PAGE_WIDTH - MARGIN, y + 22f, linePaint)
            y += 22f
        }

        drawPageFooter(canvas, pageNum, mutedPaint)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "KhataPro_Report_${DateUtils.formatFileTimestamp()}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Launches native Android Print Framework for any generated PDF file.
     */
    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    private fun drawPageFooter(canvas: Canvas, pageNumber: Int, mutedPaint: Paint) {
        canvas.drawText("KhataPro — Your Business. Your Ledger. Your Data. (Offline & Ad-Free)", MARGIN, PAGE_HEIGHT - 22f, mutedPaint)
        val rightMuted = Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Page $pageNumber", PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 22f, rightMuted)
    }
}

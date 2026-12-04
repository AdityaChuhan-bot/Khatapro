package com.example.data.importengine

import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.util.Locale
import kotlin.math.abs

internal data class PdfParseResult(
    val parties: List<ParsedImportParty> = emptyList(),
    val transactions: List<ParsedImportTransaction> = emptyList(),
    val categories: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val unsupportedFields: List<String> = emptyList(),
    val requiresPassphrase: Boolean = false,
    val blockingErrorTitle: String? = null,
    val blockingErrorExplanation: String? = null,
    val remediationSteps: List<String> = emptyList()
)

/**
 * Position-aware offline PDF ledger parser tailored for OKCredit PDF backups/statements:
 * - Multi-party Customer Account Statement PDFs ("Date | Customer | Notes | Payment (N) | Credit (N)")
 * - Multi-party Supplier Account Statement PDFs ("Date | Supplier | Notes | Payment (N) | Credit (N)")
 * - Single-party Customer/Supplier Statement PDFs with optional Running Balance column
 * - All Customers / Suppliers Balance Summary PDFs
 */
internal object OkCreditPdfParser {

    private data class TextCell(
        val x: Float,
        val endX: Float,
        val y: Float,
        val text: String
    ) {
        val centerX: Float get() = (x + endX) / 2f
    }

    private data class ColAnchor(
        val startX: Float,
        val endX: Float
    ) {
        val centerX: Float get() = (startX + endX) / 2f

        /**
         * Distance metric that matches left-aligned, center-aligned, and right-aligned columns equally well.
         */
        fun distanceTo(cell: TextCell): Float {
            return minOf(
                abs(cell.x - startX),
                abs(cell.centerX - centerX),
                abs(cell.endX - endX)
            )
        }
    }

    private data class VisualRow(
        val page: Int,
        val y: Float,
        val cells: List<TextCell>
    ) {
        val fullText: String get() = cells.joinToString(" ") { it.text }.trim()
    }

    private data class TableColumnLayout(
        val dateCol: ColAnchor? = null,
        val partyCol: ColAnchor? = null,
        val partyColumnType: PartyType? = null,
        val phoneCol: ColAnchor? = null,
        val noteCol: ColAnchor? = null,
        val creditCol: ColAnchor? = null,     // Credit / You Gave / Debit / Dr / Udhaar
        val paymentCol: ColAnchor? = null,    // Payment / You Got / Received / Cr / Jama
        val usesOkCreditPaymentCreditLabels: Boolean = false,
        val amountCol: ColAnchor? = null,     // Generic single Amount column
        val typeCol: ColAnchor? = null,       // Type column (Credit/Payment/You Gave/You Got)
        val balanceCol: ColAnchor? = null,    // Balance / Net Balance / Due
        val headerPaymentCount: Int? = null,
        val headerCreditCount: Int? = null
    ) {
        val hasDualAmountCols: Boolean get() = creditCol != null && paymentCol != null
        val partyX: Float? get() = partyCol?.centerX
        val gaveX: Float? get() = creditCol?.centerX
        val gotX: Float? get() = paymentCol?.centerX
        val balanceX: Float? get() = balanceCol?.centerX
    }

    private data class PendingPdfTransaction(
        val page: Int,
        val timestamp: Long,
        var partyName: String,
        var partyPhone: String,
        var partyType: PartyType,
        val txnType: TransactionType,
        val isOkCreditPaymentColumn: Boolean?,
        val amountPaise: Long,
        val noteParts: MutableList<String>,
        val openingBalancePaise: Long,
        val rowOrderIndex: Int
    )

    private val dateRegex = Regex(
        """(?i)(\b\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*[,\s']+\d{2,4}\b|\b\d{1,2}[-/]\d{1,2}[-/]\d{2,4}\b|\b\d{4}[-/]\d{1,2}[-/]\d{1,2}\b)"""
    )
    private val phoneRegex = Regex("""(?:\+?91[\s-]?)?([6-9]\d{9})\b""")
    private val pureTenDigitPhoneRegex = Regex("""^(?:\+?91[\s-]?)?([6-9]\d{9})$""")
    private val amountRegex = Regex("""([+-]?\s*(?:₹|Rs\.?|INR)?\s*\d{1,3}(?:,\d{2,3})*(?:\.\d{1,2})?|[+-]?\s*(?:₹|Rs\.?|INR)?\s*\d+(?:\.\d{1,2})?)""")
    private val paymentCountRegex = Regex("""(?i)payment\s*\((\d+)\)""")
    private val creditCountRegex = Regex("""(?i)credit\s*\((\d+)\)""")
    private val billNumberRegex = Regex("""(?i)bill\s*(?:number|no\.?|#)\s*[:\-]?\s*([A-Za-z0-9\-_/]+)""")

    fun parsePdf(file: File, displayName: String, passphrase: String? = null): PdfParseResult {
        val rows: List<VisualRow>
        val pageCount: Int
        try {
            val doc = if (passphrase.isNullOrEmpty()) {
                PDDocument.load(file)
            } else {
                PDDocument.load(file, passphrase)
            }
            doc.use { pdf ->
                pageCount = pdf.numberOfPages
                rows = extractVisualRows(pdf)
            }
        } catch (_: InvalidPasswordException) {
            return PdfParseResult(
                requiresPassphrase = true,
                blockingErrorTitle = "Password-Protected PDF",
                blockingErrorExplanation = "'$displayName' is encrypted with a PDF password. Enter the password below to inspect and import its ledger records.",
                remediationSteps = listOf(
                    "Enter the PDF password (often your registered mobile number or OKCredit PIN) in the passphrase box above.",
                    "Tap 'Decrypt & Inspect' to extract customers and transactions."
                )
            )
        } catch (e: Exception) {
            return PdfParseResult(
                blockingErrorTitle = "Could Not Read PDF",
                blockingErrorExplanation = "Failed to parse '$displayName': ${e.message ?: "Invalid or corrupted PDF structure."}",
                remediationSteps = listOf(
                    "Verify the PDF opens normally in a PDF viewer.",
                    "Re-download the statement PDF from OKCredit and try selecting it again."
                )
            )
        }

        if (rows.isEmpty() || rows.all { it.fullText.isBlank() }) {
            return PdfParseResult(
                blockingErrorTitle = "No Selectable Text Found in PDF",
                blockingErrorExplanation = "'$displayName' ($pageCount page(s)) appears to be a scanned image-only PDF without embedded text. KhataPro never fabricates entries from unreadable images.",
                remediationSteps = listOf(
                    "Export the digital PDF statement directly from OKCredit (Account Statement / Customer Report / Business Report) rather than taking screenshots.",
                    "Or export as CSV / Excel and select that file here."
                )
            )
        }

        return parseLedgerRows(rows, displayName, pageCount)
    }

    /**
     * Extracts text grouped into visual rows and X-positioned cells across all pages,
     * preserving column X-coordinates needed to accurately distinguish Payment vs Credit columns
     * and merge multi-line party phones and wrapped notes.
     */
    private fun extractVisualRows(document: PDDocument): List<VisualRow> {
        val allRows = mutableListOf<VisualRow>()
        val pageCount = document.numberOfPages
        for (pageIndex in 1..pageCount) {
            val rawCells = mutableListOf<TextCell>()
            val stripper = object : PDFTextStripper() {
                init {
                    sortByPosition = true
                    startPage = pageIndex
                    endPage = pageIndex
                }

                override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                    val trimmed = text?.trim().orEmpty()
                    if (trimmed.isEmpty() || textPositions.isNullOrEmpty()) return
                    // Split spans when there is a large horizontal gap (> 10pt) into separate table cells
                    val buf = StringBuilder()
                    var cellStartX = textPositions.first().xDirAdj
                    var cellEndX = cellStartX + textPositions.first().widthDirAdj
                    var cellY = textPositions.first().yDirAdj
                    var prevEndX = cellStartX

                    for (tp in textPositions) {
                        val x = tp.xDirAdj
                        val endX = x + tp.widthDirAdj
                        val gap = x - prevEndX
                        if (buf.isNotEmpty() && gap > 10f) {
                            val chunk = buf.toString().trim()
                            if (chunk.isNotEmpty()) {
                                rawCells.add(TextCell(cellStartX, cellEndX, cellY, chunk))
                            }
                            buf.setLength(0)
                            cellStartX = x
                            cellY = tp.yDirAdj
                        }
                        buf.append(tp.unicode ?: "")
                        cellEndX = endX
                        prevEndX = endX
                    }
                    val lastChunk = buf.toString().trim()
                    if (lastChunk.isNotEmpty()) {
                        rawCells.add(TextCell(cellStartX, cellEndX, cellY, lastChunk))
                    }
                }
            }
            stripper.getText(document)

            // Group cells on this page into visual rows by Y coordinate (within 4.5pt tolerance)
            val sorted = rawCells.sortedWith(compareBy<TextCell> { it.y }.thenBy { it.x })
            val grouped = mutableListOf<MutableList<TextCell>>()
            for (cell in sorted) {
                val existingRow = grouped.lastOrNull { row -> abs(row.first().y - cell.y) <= 4.5f }
                if (existingRow != null) {
                    existingRow.add(cell)
                } else {
                    grouped.add(mutableListOf(cell))
                }
            }
            for (rowCells in grouped) {
                val ordered = rowCells.sortedBy { it.x }
                allRows.add(VisualRow(page = pageIndex, y = ordered.first().y, cells = ordered))
            }
        }
        return allRows
    }

    private fun parseLedgerRows(
        rows: List<VisualRow>,
        displayName: String,
        pageCount: Int
    ): PdfParseResult {
        val warnings = mutableListOf<String>()
        val unsupported = mutableSetOf<String>()
        val partiesMap = linkedMapOf<String, ParsedImportParty>()
        val finalizedTransactions = mutableListOf<Pair<Int, ParsedImportTransaction>>()

        val topRowsTextLower = rows.take(40).joinToString(" ") { it.fullText }.lowercase(Locale.US)
        val fileNameLower = displayName.lowercase(Locale.US)
        val firstDetectedHeader = rows.firstNotNullOfOrNull { detectTableHeaderLayout(it) }
        val documentHasTableHeader = firstDetectedHeader != null
        val isMultiPartyStatement = firstDetectedHeader?.partyCol != null ||
            topRowsTextLower.contains("all customers") ||
            topRowsTextLower.contains("all suppliers")

        val defaultPartyType = when {
            firstDetectedHeader?.partyColumnType != null -> firstDetectedHeader.partyColumnType
            fileNameLower.contains("supplier") ||
                topRowsTextLower.contains("supplier account statement") ||
                topRowsTextLower.contains("supplier statement") ||
                topRowsTextLower.contains("supplier ledger") ||
                topRowsTextLower.contains("supplier report") ||
                topRowsTextLower.contains("suppliers list") ||
                topRowsTextLower.contains("all suppliers") ||
                topRowsTextLower.contains("you will pay your suppliers") -> PartyType.SUPPLIER
            else -> PartyType.CUSTOMER
        }

        // Only extract document-level party info for single-party statements (never pull business owner's
        // header name/phone like "Aditi Mart / Mobile: 9899167149" onto multi-party customer/supplier rows!)
        var activePartyName = if (isMultiPartyStatement) "" else extractDocumentPartyName(rows, displayName)
        var activePartyPhone = if (isMultiPartyStatement) "" else extractDocumentPartyPhone(rows)
        var activePartyType = defaultPartyType
        var activeOpeningBalancePaise = if (isMultiPartyStatement) 0L else extractOpeningBalancePaise(rows)
        var layout = TableColumnLayout()

        // Track PDF header expected counts & totals for automatic accuracy verification
        var expectedPaymentCount: Int? = null
        var expectedCreditCount: Int? = null
        var expectedPaymentPaise: Long? = null
        var expectedCreditPaise: Long? = null
        var parsedPaymentColCount = 0
        var parsedCreditColCount = 0
        var parsedPaymentColPaise = 0L
        var parsedCreditColPaise = 0L

        fun ensureParty(
            name: String,
            phone: String,
            type: PartyType,
            openingBalancePaise: Long = 0L
        ): ParsedImportParty {
            val cleanName = cleanPartyName(name).ifBlank {
                displayName.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { "Imported Contact" }
            }
            val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)
            val key = if (cleanPhone.length == 10) {
                "pdf_${type.name.lowercase(Locale.US)}_$cleanPhone"
            } else {
                "pdf_${type.name.lowercase(Locale.US)}_${cleanName.lowercase(Locale.US)}"
            }
            val existing = partiesMap[key]
            if (existing != null) {
                val merged = existing.copy(
                    phone = existing.phone.ifBlank { cleanPhone },
                    openingBalancePaise = if (existing.openingBalancePaise != 0L) existing.openingBalancePaise else openingBalancePaise
                )
                partiesMap[key] = merged
                return merged
            }
            val created = ParsedImportParty(
                tempKey = key,
                externalId = null,
                name = cleanName,
                phone = cleanPhone,
                type = type,
                category = "OKCredit PDF",
                openingBalancePaise = openingBalancePaise
            )
            partiesMap[key] = created
            return created
        }

        var pendingTxn: PendingPdfTransaction? = null
        var rowOrderCounter = 0

        fun flushPendingTxn() {
            val pending = pendingTxn ?: return
            pendingTxn = null

            val combinedNotes = pending.noteParts
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(200)

            val refNumber = billNumberRegex.find(combinedNotes)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val noteLower = combinedNotes.lowercase(Locale.US)
            val method = when {
                noteLower.contains("upi") ||
                    noteLower.contains("gpay") ||
                    noteLower.contains("google pay") ||
                    noteLower.contains("phonepe") ||
                    noteLower.contains("phone pay") ||
                    noteLower.contains("paytm") ||
                    noteLower.contains("online") -> PaymentMethod.UPI
                noteLower.contains("bank") || noteLower.contains("neft") || noteLower.contains("imps") -> PaymentMethod.BANK_TRANSFER
                noteLower.contains("cheque") || noteLower.contains("check") -> PaymentMethod.CHEQUE
                noteLower.contains("card") -> PaymentMethod.CARD
                else -> PaymentMethod.CASH
            }

            val party = ensureParty(
                name = pending.partyName,
                phone = pending.partyPhone,
                type = pending.partyType,
                openingBalancePaise = pending.openingBalancePaise
            )

            when (pending.isOkCreditPaymentColumn) {
                true -> {
                    parsedPaymentColCount++
                    parsedPaymentColPaise += pending.amountPaise
                }
                false -> {
                    parsedCreditColCount++
                    parsedCreditColPaise += pending.amountPaise
                }
                null -> Unit
            }

            val defaultLabel = if (pending.txnType == TransactionType.YOU_GAVE) {
                "Credit (PDF Import)"
            } else {
                "Payment (PDF Import)"
            }

            finalizedTransactions.add(
                pending.rowOrderIndex to ParsedImportTransaction(
                    partyTempKey = party.tempKey,
                    partyDisplayName = party.name,
                    externalId = null,
                    type = pending.txnType,
                    amountPaise = pending.amountPaise,
                    timestamp = pending.timestamp,
                    description = combinedNotes.ifBlank { defaultLabel },
                    note = "",
                    paymentMethod = method,
                    referenceNumber = refNumber
                )
            )
        }

        var hasSeenTableHeader = false
        var justSawTableHeader = false
        var inTransactionTable = false
        var inSummaryTable = false
        var skippedUnparsedLines = 0

        for (row in rows) {
            val text = row.fullText
            if (text.isBlank()) continue
            val lower = text.lowercase(Locale.US)

            // Flush pending transaction when transitioning to a new page
            if (pendingTxn != null && pendingTxn!!.page != row.page) {
                flushPendingTxn()
            }

            // Skip page footers & summary totals (e.g., "Powered by", "Total", "Net balance")
            if (isFooterOrTotalsRow(lower)) {
                flushPendingTxn()
                justSawTableHeader = false
                continue
            }

            // Detect inline section switch (e.g., "Customer: Ramesh Traders (+91 9876543210)" or "Supplier: ABC")
            val sectionHeader = detectSectionPartyHeader(text)
            if (sectionHeader != null) {
                flushPendingTxn()
                justSawTableHeader = false
                activePartyName = sectionHeader.first
                activePartyPhone = sectionHeader.second.ifBlank { activePartyPhone }
                activePartyType = sectionHeader.third
                activeOpeningBalancePaise = 0L
                ensureParty(activePartyName, activePartyPhone, activePartyType)
                continue
            }

            // Detect table header row to calibrate column X-coordinates on every page
            val detectedLayout = detectTableHeaderLayout(row)
            if (detectedLayout != null) {
                flushPendingTxn()
                layout = detectedLayout
                hasSeenTableHeader = true
                justSawTableHeader = true
                if (detectedLayout.headerPaymentCount != null && expectedPaymentCount == null) {
                    expectedPaymentCount = detectedLayout.headerPaymentCount
                }
                if (detectedLayout.headerCreditCount != null && expectedCreditCount == null) {
                    expectedCreditCount = detectedLayout.headerCreditCount
                }
                inTransactionTable = detectedLayout.dateCol != null ||
                    (!lower.contains("customer") && !lower.contains("supplier"))
                inSummaryTable = detectedLayout.dateCol == null && detectedLayout.partyCol != null
                continue
            }

            // Skip the repeated header totals row directly below the table header
            // e.g. "₹2,50,685.00    ₹3,18,730.00" under Payment (41) and Credit (134)
            if (justSawTableHeader) {
                val headerTotals = extractHeaderTotalsRow(row, layout)
                if (headerTotals != null) {
                    if (expectedPaymentPaise == null && headerTotals.first != null) {
                        expectedPaymentPaise = headerTotals.first
                    }
                    if (expectedCreditPaise == null && headerTotals.second != null) {
                        expectedCreditPaise = headerTotals.second
                    }
                    justSawTableHeader = false
                    continue
                }
                justSawTableHeader = false
            }

            // If this document has a table header, ignore pre-table metadata lines
            // (e.g. "Created on: 02 Dec 2026, 9:39 PM", "02 Dec 1926 - 02 Dec 2026", "As of 02 Dec 2026")
            if (documentHasTableHeader && !hasSeenTableHeader) {
                continue
            }

            // 1. Check whether this row starts a NEW dated transaction row.
            // When dateCol is calibrated, require the date to actually appear in the Date column so a wrapped
            // date inside the Notes column never falsely starts a new transaction!
            val dateCellMatch = findDateCellMatch(row, layout)
            if (dateCellMatch != null) {
                val (dateCell, dateMatch, parsedDate) = dateCellMatch
                flushPendingTxn()
                val parsed = parseTransactionRow(
                    row = row,
                    dateCell = dateCell,
                    dateMatch = dateMatch,
                    timestamp = parsedDate,
                    layout = layout,
                    defaultPartyName = activePartyName,
                    defaultPartyPhone = activePartyPhone,
                    defaultPartyType = activePartyType,
                    openingBalancePaise = activeOpeningBalancePaise,
                    rowOrderIndex = rowOrderCounter++
                )
                if (parsed != null) {
                    pendingTxn = parsed
                    activeOpeningBalancePaise = 0L
                    continue
                } else {
                    skippedUnparsedLines++
                    if (unsupported.size < 8) {
                        unsupported.add("Unparsed PDF row (p.${row.page}): ${text.take(70)}")
                    }
                    continue
                }
            }

            // 2. If a dated transaction is currently open on the same page, attach continuation lines
            // (Line 2 party mobile number directly below Customer/Supplier name + wrapped Notes lines!)
            val currentPending = pendingTxn
            if (currentPending != null && inTransactionTable && row.page == currentPending.page) {
                val merged = mergeContinuationRow(currentPending, row, layout)
                if (merged) continue
            }

            // 3. Try parsing as a Customer/Supplier Balance Summary row (e.g., OKCredit All Customers PDF)
            if (inSummaryTable || (!inTransactionTable && layout.partyCol != null)) {
                val summaryAdded = parseSummaryPartyRow(
                    row = row,
                    layout = layout,
                    defaultPartyType = activePartyType,
                    ensureParty = ::ensureParty,
                    onSummaryTransaction = { finalizedTransactions.add(rowOrderCounter++ to it) }
                )
                if (summaryAdded) continue
            }
        }

        flushPendingTxn()

        // Fallback pass: if structured table headers weren't found (e.g. minimalist OKCredit customer list PDF
        // with "Name | Mobile | ₹1,200 Due" lines), parse customer summary rows heuristically
        if (partiesMap.isEmpty() && finalizedTransactions.isEmpty()) {
            for (row in rows) {
                val text = row.fullText
                val lower = text.lowercase(Locale.US)
                if (isFooterOrTotalsRow(lower) || isHeaderNoise(lower)) continue
                parseFallbackSummaryLine(row, defaultPartyType, ::ensureParty)
            }
        }

        // If single-customer statement had an opening balance with 0 transactions, still preserve the party
        if (partiesMap.isEmpty() && activePartyName.isNotBlank() && activeOpeningBalancePaise != 0L) {
            ensureParty(activePartyName, activePartyPhone, activePartyType, activeOpeningBalancePaise)
        }

        if (partiesMap.isEmpty() && finalizedTransactions.isEmpty()) {
            return PdfParseResult(
                warnings = listOf("Extracted ${rows.size} text lines across $pageCount page(s) from '$displayName', but no recognizable ledger rows were matched."),
                unsupportedFields = rows.take(5).map { "Sample line: ${it.fullText.take(65)}" },
                blockingErrorTitle = "Unrecognized PDF Statement Layout",
                blockingErrorExplanation = "'$displayName' contains text ($pageCount page(s)), but its table layout did not match standard OKCredit statement or customer report rows. No fake entries were created.",
                remediationSteps = listOf(
                    "In OKCredit, open Account -> Statement / Download Report and export the Customer Statement PDF or Business Statement PDF.",
                    "If exporting from another app, CSV or JSON format preserves every column cleanly."
                )
            )
        }

        if (skippedUnparsedLines > 0) {
            warnings.add("Skipped $skippedUnparsedLines line(s) in '$displayName' that contained a date but no parseable amount.")
        }

        // Verify parsed counts and paisa sums against PDF header totals whenever present
        var totalsVerified = false
        if (expectedPaymentCount != null || expectedCreditCount != null || expectedPaymentPaise != null || expectedCreditPaise != null) {
            val mismatches = mutableListOf<String>()
            if (expectedPaymentCount != null && parsedPaymentColCount != expectedPaymentCount) {
                mismatches.add("Payment count: expected $expectedPaymentCount, extracted $parsedPaymentColCount")
            }
            if (expectedCreditCount != null && parsedCreditColCount != expectedCreditCount) {
                mismatches.add("Credit count: expected $expectedCreditCount, extracted $parsedCreditColCount")
            }
            if (expectedPaymentPaise != null && parsedPaymentColPaise != expectedPaymentPaise) {
                mismatches.add("Payment total: expected ${MoneyUtils.formatRupees(expectedPaymentPaise, showZeroPaise = true)}, extracted ${MoneyUtils.formatRupees(parsedPaymentColPaise, showZeroPaise = true)}")
            }
            if (expectedCreditPaise != null && parsedCreditColPaise != expectedCreditPaise) {
                mismatches.add("Credit total: expected ${MoneyUtils.formatRupees(expectedCreditPaise, showZeroPaise = true)}, extracted ${MoneyUtils.formatRupees(parsedCreditColPaise, showZeroPaise = true)}")
            }
            if (mismatches.isEmpty()) {
                totalsVerified = true
            } else {
                warnings.add("PDF header total mismatch in '$displayName': ${mismatches.joinToString("; ")}")
            }
        }

        // Sort chronologically while keeping original PDF order deterministic for same-day entries
        val sortedTransactions = finalizedTransactions
            .sortedWith(compareBy<Pair<Int, ParsedImportTransaction>> { it.second.timestamp }.thenByDescending { it.first })
            .map { it.second }

        val categories = buildList {
            add("PDF ($pageCount page${if (pageCount == 1) "" else "s"})")
            val custCount = partiesMap.values.count { it.type == PartyType.CUSTOMER }
            val suppCount = partiesMap.values.count { it.type == PartyType.SUPPLIER }
            if (custCount > 0) add("Customers ($custCount)")
            if (suppCount > 0) add("Suppliers ($suppCount)")
            if (sortedTransactions.isNotEmpty()) add("Transactions (${sortedTransactions.size})")
            if (totalsVerified) add("PDF Totals Verified")
        }

        return PdfParseResult(
            parties = partiesMap.values.toList(),
            transactions = sortedTransactions,
            categories = categories,
            warnings = warnings,
            unsupportedFields = unsupported.toList()
        )
    }

    private fun detectTableHeaderLayout(row: VisualRow): TableColumnLayout? {
        val lower = row.fullText.lowercase(Locale.US)
        val hasLedgerKeywords = listOf(
            "date", "credit", "payment", "you gave", "you got",
            "debit", "balance", "amount", "customer", "supplier", "party"
        ).count { lower.contains(it) }
        if (hasLedgerKeywords < 2) return null

        var dateCol: ColAnchor? = null
        var partyCol: ColAnchor? = null
        var partyColumnType: PartyType? = null
        var phoneCol: ColAnchor? = null
        var noteCol: ColAnchor? = null
        var creditCol: ColAnchor? = null
        var paymentCol: ColAnchor? = null
        var sawPaymentLabel = false
        var sawCreditLabel = false
        var sawExplicitGaveGot = false
        var amountCol: ColAnchor? = null
        var typeCol: ColAnchor? = null
        var balanceCol: ColAnchor? = null

        for (cell in row.cells) {
            val c = cell.text.lowercase(Locale.US).trim()
            val anchor = ColAnchor(cell.x, cell.endX)
            when {
                c.contains("date") || c.contains("time") -> if (dateCol == null) dateCol = anchor
                c.contains("supplier") -> {
                    if (partyCol == null) {
                        partyCol = anchor
                        partyColumnType = PartyType.SUPPLIER
                    }
                }
                c.contains("customer") -> {
                    if (partyCol == null) {
                        partyCol = anchor
                        partyColumnType = PartyType.CUSTOMER
                    }
                }
                c.contains("party") || c == "name" -> if (partyCol == null) partyCol = anchor
                c.contains("mobile") || c.contains("phone") || c.contains("contact") ->
                    if (phoneCol == null) phoneCol = anchor
                c.contains("you gave") || c.contains("gave") || c.contains("debit") || c == "dr" ||
                    c.contains("udhaar") || c.contains("udhar") -> {
                    if (creditCol == null) creditCol = anchor
                    sawExplicitGaveGot = true
                }
                c.contains("credit") && !c.contains("okcredit") -> {
                    if (creditCol == null) creditCol = anchor
                    sawCreditLabel = true
                }
                c.contains("you got") || c.contains("got") || c.contains("received") ||
                    c == "cr" || c.contains("jama") -> {
                    if (paymentCol == null) paymentCol = anchor
                    sawExplicitGaveGot = true
                }
                c.contains("payment") -> {
                    if (paymentCol == null) paymentCol = anchor
                    sawPaymentLabel = true
                }
                c.contains("balance") || c.contains("net") || c == "due" ->
                    if (balanceCol == null) balanceCol = anchor
                c.contains("amount") || c.contains("rs") || c.contains("₹") ->
                    if (amountCol == null) amountCol = anchor
                c.contains("type") || c.contains("mode") ->
                    if (typeCol == null) typeCol = anchor
                c.contains("note") || c.contains("detail") || c.contains("particular") || c.contains("remark") || c.contains("desc") ->
                    if (noteCol == null) noteCol = anchor
            }
        }

        if (creditCol == null && paymentCol == null && amountCol == null && balanceCol == null) return null

        val headerPaymentCount = paymentCountRegex.find(row.fullText)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val headerCreditCount = creditCountRegex.find(row.fullText)?.groupValues?.getOrNull(1)?.toIntOrNull()

        return TableColumnLayout(
            dateCol = dateCol,
            partyCol = partyCol,
            partyColumnType = partyColumnType,
            phoneCol = phoneCol,
            noteCol = noteCol,
            creditCol = creditCol,
            paymentCol = paymentCol,
            usesOkCreditPaymentCreditLabels = (sawPaymentLabel && sawCreditLabel && !sawExplicitGaveGot),
            amountCol = amountCol,
            typeCol = typeCol,
            balanceCol = balanceCol,
            headerPaymentCount = headerPaymentCount,
            headerCreditCount = headerCreditCount
        )
    }

    /**
     * Detects the summary-totals line OKCredit prints directly under the table header on every page:
     * e.g., `₹2,50,685.00` (under Payment) and `₹3,18,730.00` (under Credit).
     */
    private fun extractHeaderTotalsRow(row: VisualRow, layout: TableColumnLayout): Pair<Long?, Long?>? {
        if (!layout.hasDualAmountCols) return null
        if (dateRegex.containsMatchIn(row.fullText)) return null
        val paymentCol = layout.paymentCol ?: return null
        val creditCol = layout.creditCol ?: return null

        // Every cell on this line must be a pure money cell positioned under Payment or Credit
        val parsedCells = row.cells.map { cell -> cell to parsePureAmountCell(cell.text) }
        if (parsedCells.isEmpty() || parsedCells.any { it.second == null }) return null

        var paymentTotal: Long? = null
        var creditTotal: Long? = null
        for ((cell, amount) in parsedCells) {
            val distPay = paymentCol.distanceTo(cell)
            val distCred = creditCol.distanceTo(cell)
            if (minOf(distPay, distCred) > 95f) return null
            if (distPay < distCred) {
                paymentTotal = abs(amount!!)
            } else {
                creditTotal = abs(amount!!)
            }
        }
        return if (paymentTotal != null || creditTotal != null) paymentTotal to creditTotal else null
    }

    private fun findDateCellMatch(
        row: VisualRow,
        layout: TableColumnLayout
    ): Triple<TextCell?, MatchResult, Long>? {
        val dateCol = layout.dateCol
        if (dateCol != null) {
            val candidateCell = row.cells.firstOrNull { cell ->
                abs(cell.x - dateCol.startX) <= 50f && dateRegex.containsMatchIn(cell.text)
            } ?: return null
            val match = dateRegex.find(candidateCell.text) ?: return null
            val parsed = DateUtils.parseFlexibleDate(match.value) ?: return null
            return Triple(candidateCell, match, parsed)
        }
        val match = dateRegex.find(row.fullText) ?: return null
        val parsed = DateUtils.parseFlexibleDate(match.value) ?: return null
        val cell = row.cells.firstOrNull { it.text.contains(match.value) }
        return Triple(cell, match, parsed)
    }

    private fun parseTransactionRow(
        row: VisualRow,
        dateCell: TextCell?,
        dateMatch: MatchResult,
        timestamp: Long,
        layout: TableColumnLayout,
        defaultPartyName: String,
        defaultPartyPhone: String,
        defaultPartyType: PartyType,
        openingBalancePaise: Long,
        rowOrderIndex: Int
    ): PendingPdfTransaction? {
        val text = row.fullText
        val lower = text.lowercase(Locale.US)

        // Extract party name & phone if this is a multi-party table row
        var rowPartyName = defaultPartyName
        var rowPartyPhone = defaultPartyPhone
        var rowPartyType = layout.partyColumnType ?: defaultPartyType
        var matchedPartyCell: TextCell? = null

        val partyCol = layout.partyCol
        if (partyCol != null) {
            val partyZoneMaxX = layout.noteCol?.startX?.minus(8f)
                ?: minOf(layout.paymentCol?.startX ?: Float.MAX_VALUE, layout.creditCol?.startX ?: Float.MAX_VALUE).minus(8f)
            val partyCell = row.cells
                .filter { cell ->
                    cell !== dateCell &&
                        !dateRegex.matches(cell.text.trim()) &&
                        parsePureAmountCell(cell.text) == null &&
                        cell.x >= partyCol.startX - 25f &&
                        cell.x < partyZoneMaxX
                }
                .minByOrNull { abs(it.x - partyCol.startX) }
            if (partyCell != null && abs(partyCell.x - partyCol.startX) <= 65f) {
                matchedPartyCell = partyCell
                val inlinePhone = phoneRegex.find(partyCell.text)?.groupValues?.getOrNull(1)
                if (inlinePhone != null) {
                    rowPartyPhone = inlinePhone
                }
                val cleaned = cleanPartyName(partyCell.text.replace(phoneRegex, ""))
                if (cleaned.length >= 2) rowPartyName = cleaned
            }
        } else {
            // Single-party statement: only override phone if explicitly found on this row
            phoneRegex.find(text)?.groupValues?.getOrNull(1)?.let { foundPhone ->
                rowPartyPhone = foundPhone
            }
            if (lower.contains("supplier")) rowPartyType = PartyType.SUPPLIER
        }

        // Compute the X start of the amount column zone so numbers typed inside Notes
        // (e.g. "100 Mistri", "₹330-phone pay") are never treated as transaction amounts
        val amountZoneThresholdX = when {
            layout.hasDualAmountCols -> {
                val leftAmountAnchor = if (layout.paymentCol!!.startX <= layout.creditCol!!.startX) {
                    layout.paymentCol
                } else {
                    layout.creditCol
                }
                val noteStart = layout.noteCol?.startX
                if (noteStart != null && leftAmountAnchor.startX > noteStart) {
                    // Anything clearly inside the amount half (past the midpoint between Notes start and Payment/Credit start)
                    maxOf(noteStart + 80f, leftAmountAnchor.startX - 75f)
                } else {
                    leftAmountAnchor.startX - 75f
                }
            }
            layout.amountCol != null -> layout.amountCol.startX - 65f
            else -> null
        }

        // Identify all numeric money cells in the amount zone (excluding date & 10-digit phone numbers)
        val moneyCells = mutableListOf<Pair<TextCell, Long>>()
        for (cell in row.cells) {
            if (cell === dateCell || cell === matchedPartyCell) continue
            if (dateRegex.containsMatchIn(cell.text) && cell.text.length <= 24) continue
            val digitsOnly = cell.text.filter { it.isDigit() }
            if (digitsOnly.length == 10 && !cell.text.contains(".") && !cell.text.contains(",") && !cell.text.contains("₹")) {
                continue // Phone number, not money!
            }
            val paise = parsePureAmountCell(cell.text)
            if (paise != null && paise != 0L) {
                if (amountZoneThresholdX == null || cell.endX >= amountZoneThresholdX || cell.x >= amountZoneThresholdX - 20f) {
                    moneyCells.add(cell to paise)
                }
            }
        }

        if (moneyCells.isEmpty()) return null

        // Only drop a trailing running-balance cell when a Balance column exists (or when layout has no dual columns)
        val candidateMoneyCells = if (moneyCells.size >= 2) {
            val balanceCol = layout.balanceCol
            if (balanceCol != null) {
                val balanceCell = moneyCells.minByOrNull { balanceCol.distanceTo(it.first) }
                if (balanceCell != null && balanceCol.distanceTo(balanceCell.first) < 95f) {
                    moneyCells.filterNot { it === balanceCell }
                } else {
                    moneyCells.dropLast(1)
                }
            } else if (!layout.hasDualAmountCols) {
                moneyCells.dropLast(1)
            } else {
                moneyCells
            }
        } else {
            moneyCells
        }

        if (candidateMoneyCells.isEmpty()) return null

        val txnType: TransactionType
        val amountPaise: Long
        var isOkCreditPaymentColumn: Boolean? = null

        // Priority 1: Use geometric X-coordinate matching against detected Credit vs Payment columns!
        if (layout.hasDualAmountCols) {
            val creditCol = layout.creditCol!!
            val paymentCol = layout.paymentCol!!
            // Pick the money cell closest to either Payment or Credit column
            val chosen = candidateMoneyCells.minBy {
                minOf(creditCol.distanceTo(it.first), paymentCol.distanceTo(it.first))
            }
            val distCredit = creditCol.distanceTo(chosen.first)
            val distPayment = paymentCol.distanceTo(chosen.first)
            val inPaymentColumn = distPayment < distCredit
            isOkCreditPaymentColumn = inPaymentColumn
            amountPaise = abs(chosen.second)

            // CRITICAL ACCOUNTING MAPPING:
            // - In OKCredit Customer Statements: Credit = YOU_GAVE (+receivable), Payment = YOU_GOT (-receivable).
            // - In OKCredit Supplier Statements: Credit = YOU_GOT (-payable, you will pay supplier),
            //                                    Payment = YOU_GAVE (+reduces payable, you paid supplier).
            txnType = if (layout.usesOkCreditPaymentCreditLabels && rowPartyType == PartyType.SUPPLIER) {
                if (inPaymentColumn) TransactionType.YOU_GAVE else TransactionType.YOU_GOT
            } else {
                if (inPaymentColumn) TransactionType.YOU_GOT else TransactionType.YOU_GAVE
            }
        } else {
            val chosen = candidateMoneyCells.first()
            amountPaise = abs(chosen.second)
            val cellLower = chosen.first.text.lowercase(Locale.US)
            txnType = when {
                lower.contains("you got") || lower.contains("payment") || lower.contains("received") ||
                    lower.contains("jama") || cellLower.contains("cr") || chosen.second < 0L ->
                    TransactionType.YOU_GOT
                lower.contains("you gave") || lower.contains("credit") || lower.contains("udhaar") ||
                    lower.contains("udhar") || lower.contains("given") || cellLower.contains("dr") ->
                    TransactionType.YOU_GAVE
                else -> TransactionType.YOU_GAVE
            }
        }

        if (amountPaise <= 0L) return null

        // Build clean description/note from non-date, non-amount, non-party cells.
        // Preserve real notes like "Advance" when they live in the Notes column!
        val noteParts = row.cells
            .filter { cell ->
                cell !== dateCell &&
                    cell !== matchedPartyCell &&
                    cell.text != dateMatch.value &&
                    !dateRegex.matches(cell.text.trim()) &&
                    moneyCells.none { it.first === cell } &&
                    !cell.text.equals(rowPartyName, ignoreCase = true)
            }
            .map { it.text.trim() }
            .filter { token ->
                if (token.isBlank() || token == "-") return@filter false
                // Only filter "due"/"adv"/"advance" if there is a balance column and this isn't in Notes
                val isBalanceSuffix = (token.equals("due", true) || token.equals("adv", true) || token.equals("advance", true)) &&
                    layout.balanceCol != null && layout.noteCol == null
                !isBalanceSuffix
            }
            .toMutableList()

        return PendingPdfTransaction(
            page = row.page,
            timestamp = timestamp,
            partyName = rowPartyName,
            partyPhone = rowPartyPhone,
            partyType = rowPartyType,
            txnType = txnType,
            isOkCreditPaymentColumn = isOkCreditPaymentColumn,
            amountPaise = amountPaise,
            noteParts = noteParts,
            openingBalancePaise = openingBalancePaise,
            rowOrderIndex = rowOrderIndex
        )
    }

    /**
     * Merges a non-dated continuation visual row directly beneath a dated transaction row:
     * - 10-digit phone number under Customer/Supplier column attaches to `pending.partyPhone`.
     * - Wrapped text under Notes column appends to `pending.noteParts`.
     */
    private fun mergeContinuationRow(
        pending: PendingPdfTransaction,
        row: VisualRow,
        layout: TableColumnLayout
    ): Boolean {
        val partyCol = layout.partyCol
        val noteCol = layout.noteCol
        if (partyCol == null && noteCol == null) return false

        val amountStartX = listOfNotNull(
            layout.paymentCol?.startX,
            layout.creditCol?.startX,
            layout.amountCol?.startX
        ).minOrNull() ?: Float.MAX_VALUE

        var attachedAnything = false
        for (cell in row.cells) {
            val trimmed = cell.text.trim()
            if (trimmed.isEmpty()) continue

            // Ignore stray cells sitting strictly in the amount/balance columns on a continuation line
            if (cell.x >= amountStartX - 25f && parsePureAmountCell(trimmed) != null) {
                continue
            }

            // 1. Check if cell belongs to the Customer/Supplier column (typically line 2 mobile number!)
            val inPartyZone = partyCol != null &&
                cell.x >= partyCol.startX - 25f &&
                (noteCol == null || cell.x < noteCol.startX - 10f)
            if (inPartyZone) {
                val phoneMatch = pureTenDigitPhoneRegex.find(trimmed)
                if (phoneMatch != null) {
                    if (pending.partyPhone.isBlank()) {
                        pending.partyPhone = phoneMatch.groupValues[1]
                    }
                    attachedAnything = true
                    continue
                }
                // Wrapped long party name continuation (rare)
                val cleaned = cleanPartyName(trimmed)
                if (cleaned.isNotBlank() && !cleaned.equals(pending.partyName, ignoreCase = true)) {
                    pending.partyName = "${pending.partyName} $cleaned".trim().take(80)
                    attachedAnything = true
                    continue
                }
            }

            // 2. Check if cell belongs to the Notes column (wrapped multi-line note like "Banana" or "₹4200-cash")
            val inNoteZone = noteCol != null &&
                cell.x >= noteCol.startX - 25f &&
                cell.x < amountStartX - 20f
            if (inNoteZone) {
                pending.noteParts.add(trimmed)
                attachedAnything = true
            }
        }
        return attachedAnything
    }

    private fun parseSummaryPartyRow(
        row: VisualRow,
        layout: TableColumnLayout,
        defaultPartyType: PartyType,
        ensureParty: (String, String, PartyType, Long) -> ParsedImportParty,
        onSummaryTransaction: (ParsedImportTransaction) -> Unit
    ): Boolean {
        val text = row.fullText
        val lower = text.lowercase(Locale.US)
        if (isHeaderNoise(lower)) return false

        val phone = phoneRegex.find(text)?.groupValues?.getOrNull(1).orEmpty()
        val partyCol = layout.partyCol
        val partyCell = if (partyCol != null) {
            row.cells
                .filter { parsePureAmountCell(it.text) == null && !phoneRegex.matches(it.text.trim()) }
                .minByOrNull { partyCol.distanceTo(it) }
        } else {
            row.cells.firstOrNull { parsePureAmountCell(it.text) == null && it.text.any(Char::isLetter) }
        } ?: return false

        val name = cleanPartyName(partyCell.text)
        if (name.length < 2) return false

        val moneyCells = row.cells.mapNotNull { cell ->
            val digitsOnly = cell.text.filter { it.isDigit() }
            if (digitsOnly.length == 10 && !cell.text.contains(".") && !cell.text.contains(",") && !cell.text.contains("₹")) {
                null
            } else {
                parsePureAmountCell(cell.text)?.let { cell to it }
            }
        }
        if (moneyCells.isEmpty()) return false

        val balCol = layout.balanceCol
        val balCell = if (balCol != null) {
            moneyCells.minByOrNull { balCol.distanceTo(it.first) }
        } else {
            moneyCells.last()
        }

        val rawBal = balCell?.second ?: 0L
        val balCellText = balCell?.first?.text?.lowercase(Locale.US).orEmpty()
        val isPayable = balCellText.contains("adv") || balCellText.contains("give") ||
            balCellText.contains("cr") || lower.contains("you'll give") || lower.contains("advance") || rawBal < 0L
        val signedOpening = if (isPayable) -abs(rawBal) else abs(rawBal)

        val party = ensureParty(name, phone, defaultPartyType, signedOpening)
        if (signedOpening == 0L && layout.hasDualAmountCols && moneyCells.size >= 2) {
            val creditPaise = moneyCells.minByOrNull { layout.creditCol!!.distanceTo(it.first) }?.second ?: 0L
            val paymentPaise = moneyCells.minByOrNull { layout.paymentCol!!.distanceTo(it.first) }?.second ?: 0L
            if (creditPaise > 0L) {
                val creditType = if (layout.usesOkCreditPaymentCreditLabels && defaultPartyType == PartyType.SUPPLIER) {
                    TransactionType.YOU_GOT
                } else {
                    TransactionType.YOU_GAVE
                }
                onSummaryTransaction(
                    ParsedImportTransaction(
                        partyTempKey = party.tempKey,
                        partyDisplayName = party.name,
                        externalId = null,
                        type = creditType,
                        amountPaise = abs(creditPaise),
                        timestamp = System.currentTimeMillis(),
                        description = "Imported Total Credit (PDF Summary)",
                        note = "",
                        paymentMethod = PaymentMethod.CASH
                    )
                )
            }
            if (paymentPaise > 0L) {
                val paymentType = if (layout.usesOkCreditPaymentCreditLabels && defaultPartyType == PartyType.SUPPLIER) {
                    TransactionType.YOU_GAVE
                } else {
                    TransactionType.YOU_GOT
                }
                onSummaryTransaction(
                    ParsedImportTransaction(
                        partyTempKey = party.tempKey,
                        partyDisplayName = party.name,
                        externalId = null,
                        type = paymentType,
                        amountPaise = abs(paymentPaise),
                        timestamp = System.currentTimeMillis(),
                        description = "Imported Total Payment (PDF Summary)",
                        note = "",
                        paymentMethod = PaymentMethod.CASH
                    )
                )
            }
        }
        return true
    }

    private fun parseFallbackSummaryLine(
        row: VisualRow,
        defaultPartyType: PartyType,
        ensureParty: (String, String, PartyType, Long) -> ParsedImportParty
    ) {
        val text = row.fullText
        val phone = phoneRegex.find(text)?.groupValues?.getOrNull(1).orEmpty()
        val lower = text.lowercase(Locale.US)
        val hasDueHint = lower.contains("due") || lower.contains("advance") || lower.contains("adv") ||
            lower.contains("₹") || lower.contains("rs.") || phone.isNotBlank()
        if (!hasDueHint) return

        val moneyMatches = amountRegex.findAll(text)
            .mapNotNull { m ->
                val raw = m.value.trim()
                val digitsOnly = raw.filter { it.isDigit() }
                if (digitsOnly.length == 10 && !raw.contains(".") && !raw.contains(",") && !raw.contains("₹")) null
                else MoneyUtils.parseRupeesToPaise(raw)
            }
            .toList()
        if (moneyMatches.isEmpty()) return

        val namePart = text
            .replace(phoneRegex, "")
            .replace(amountRegex, "")
            .replace(Regex("(?i)\\b(due|advance|adv|you'll get|you'll give|get|give|rs\\.?|inr|₹)\\b"), "")
            .trim(' ', '-', '|', ':', ',', '.')
        val name = cleanPartyName(namePart)
        if (name.length < 2) return

        val amount = abs(moneyMatches.last())
        val isPayable = lower.contains("advance") || lower.contains("adv") || lower.contains("give")
        val opening = if (isPayable) -amount else amount
        ensureParty(name, phone, defaultPartyType, opening)
    }

    private fun extractDocumentPartyName(rows: List<VisualRow>, displayName: String): String {
        val topRows = rows.take(20)
        for (r in topRows) {
            val t = r.fullText
            val labelMatch = Regex("""(?i)^(?:customer|supplier|party|account|name)\s*(?:name)?\s*[:\-]\s*(.+)$""").find(t)
            if (labelMatch != null) {
                val candidate = cleanPartyName(labelMatch.groupValues[1].replace(phoneRegex, ""))
                if (candidate.length >= 2) return candidate
            }
        }
        val fromFile = displayName.substringBeforeLast('.')
            .replace(Regex("""(?i)\b(okcredit|statement|account|ledger|report|backup|pdf|customer|supplier)\b"""), "")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
        return if (fromFile.length >= 2) fromFile else "Imported Account"
    }

    private fun extractDocumentPartyPhone(rows: List<VisualRow>): String {
        for (r in rows.take(20)) {
            val lower = r.fullText.lowercase(Locale.US)
            // Never pick the business header's "Mobile: ..." as a customer phone when a labeled customer line exists
            if (lower.startsWith("mobile:") || lower.startsWith("shop mobile")) continue
            phoneRegex.find(r.fullText)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return ""
    }

    private fun extractOpeningBalancePaise(rows: List<VisualRow>): Long {
        for (r in rows.take(30)) {
            val lower = r.fullText.lowercase(Locale.US)
            if (lower.contains("opening balance") || lower.contains("balance b/f") || lower.contains("previous balance")) {
                val amt = amountRegex.findAll(r.fullText)
                    .mapNotNull { MoneyUtils.parseRupeesToPaise(it.value) }
                    .lastOrNull() ?: continue
                val isPayable = lower.contains("advance") || lower.contains("adv") || lower.contains("give") || amt < 0L
                return if (isPayable) -abs(amt) else abs(amt)
            }
        }
        return 0L
    }

    private fun detectSectionPartyHeader(text: String): Triple<String, String, PartyType>? {
        val match = Regex("""(?i)^(customer|supplier|party)\s*(?:name)?\s*[:\-]\s*(.+)$""").find(text.trim())
            ?: return null
        val type = if (match.groupValues[1].equals("supplier", ignoreCase = true)) PartyType.SUPPLIER else PartyType.CUSTOMER
        val rest = match.groupValues[2]
        val phone = phoneRegex.find(rest)?.groupValues?.getOrNull(1).orEmpty()
        val name = cleanPartyName(rest.replace(phoneRegex, ""))
        if (name.length < 2) return null
        return Triple(name, phone, type)
    }

    private fun parsePureAmountCell(cellText: String): Long? {
        val cleaned = cellText
            .replace(Regex("""(?i)\b(due|adv|advance|dr|cr|get|give|rs\.?|inr)\b"""), "")
            .replace("₹", "")
            .trim()
        if (cleaned.isEmpty() || cleaned == "-" || cleaned == "--") return null
        if (!Regex("""^[+-]?\s*\d{1,3}(?:,\d{2,3})*(?:\.\d{1,2})?$|^[+-]?\s*\d+(?:\.\d{1,2})?$""").matches(cleaned)) {
            return null
        }
        return MoneyUtils.parseRupeesToPaise(cleaned)
    }

    private fun cleanPartyName(raw: String): String {
        return raw
            .replace(Regex("""[\(\)\[\]]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ':', '|', ',')
            .take(80)
    }

    private fun isFooterOrTotalsRow(lower: String): Boolean {
        return lower.startsWith("total") ||
            lower.startsWith("grand total") ||
            lower.startsWith("net balance") ||
            lower.startsWith("closing balance") ||
            lower.contains("generated by okcredit") ||
            lower.contains("generated on") ||
            (lower.contains("page ") && lower.contains(" of ")) ||
            lower.contains("100% safe") ||
            lower == "powered by" ||
            lower.startsWith("powered by")
    }

    private fun isHeaderNoise(lower: String): Boolean {
        return lower.contains("account statement") ||
            lower.contains("business report") ||
            lower.contains("customer statement") ||
            lower.contains("supplier statement") ||
            lower.contains("statement duration") ||
            lower.contains("report duration")
    }
}

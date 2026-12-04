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
 * Position-aware offline PDF ledger parser tailored for OKCredit PDF backups/statements
 * (Customer Statement PDF, Supplier Statement PDF, Business/Account Report PDF, and
 * Multi-Customer Balance Summary PDFs).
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

    private data class VisualRow(
        val page: Int,
        val y: Float,
        val cells: List<TextCell>
    ) {
        val fullText: String get() = cells.joinToString(" ") { it.text }.trim()
    }

    private data class TableColumnLayout(
        val dateX: Float? = null,
        val partyX: Float? = null,
        val phoneX: Float? = null,
        val noteX: Float? = null,
        val gaveX: Float? = null,     // Credit / You Gave / Debit / Dr / Udhaar
        val gotX: Float? = null,      // Payment / You Got / Received / Cr / Jama
        val amountX: Float? = null,   // Generic single Amount column
        val typeX: Float? = null,     // Type column (Credit/Payment/You Gave/You Got)
        val balanceX: Float? = null   // Balance / Net Balance / Due
    ) {
        val hasDualAmountCols: Boolean get() = gaveX != null && gotX != null
    }

    private val dateRegex = Regex(
        """(?i)(\b\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*[,\s']+\d{2,4}\b|\b\d{1,2}[-/]\d{1,2}[-/]\d{2,4}\b|\b\d{4}[-/]\d{1,2}[-/]\d{1,2}\b)"""
    )
    private val phoneRegex = Regex("""(?:\+?91[\s-]?)?([6-9]\d{9})\b""")
    private val amountRegex = Regex("""([+-]?\s*(?:₹|Rs\.?|INR)?\s*\d{1,3}(?:,\d{2,3})*(?:\.\d{1,2})?|[+-]?\s*(?:₹|Rs\.?|INR)?\s*\d+(?:\.\d{1,2})?)""")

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
     * preserving column X-coordinates needed to accurately distinguish Credit vs Payment columns.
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
                    // Split spans when there is a large horizontal gap (> 12pt) into separate table cells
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
        val transactions = mutableListOf<ParsedImportTransaction>()

        val fullDocLower = rows.take(40).joinToString(" ") { it.fullText }.lowercase(Locale.US)
        val fileNameLower = displayName.lowercase(Locale.US)
        val defaultPartyType = if (
            fileNameLower.contains("supplier") ||
            fullDocLower.contains("supplier statement") ||
            fullDocLower.contains("supplier ledger") ||
            fullDocLower.contains("supplier report") ||
            fullDocLower.contains("suppliers list")
        ) PartyType.SUPPLIER else PartyType.CUSTOMER

        // Detect header party info (for single-customer/supplier OKCredit statement PDFs)
        var activePartyName = extractDocumentPartyName(rows, displayName)
        var activePartyPhone = extractDocumentPartyPhone(rows)
        var activePartyType = defaultPartyType
        var activeOpeningBalancePaise = extractOpeningBalancePaise(rows)
        var layout = TableColumnLayout()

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

        var inTransactionTable = false
        var inSummaryTable = false
        var skippedUnparsedLines = 0

        for (row in rows) {
            val text = row.fullText
            if (text.isBlank()) continue
            val lower = text.lowercase(Locale.US)

            // Skip page footers & summary totals
            if (isFooterOrTotalsRow(lower)) continue

            // Detect inline section switch (e.g., "Customer: Ramesh Traders (+91 9876543210)" or "Supplier: ABC")
            val sectionHeader = detectSectionPartyHeader(text)
            if (sectionHeader != null) {
                activePartyName = sectionHeader.first
                activePartyPhone = sectionHeader.second.ifBlank { activePartyPhone }
                activePartyType = sectionHeader.third
                activeOpeningBalancePaise = 0L
                ensureParty(activePartyName, activePartyPhone, activePartyType)
                continue
            }

            // Detect table header row to calibrate column X-coordinates!
            val detectedLayout = detectTableHeaderLayout(row)
            if (detectedLayout != null) {
                layout = detectedLayout
                inTransactionTable = detectedLayout.dateX != null || !lower.contains("customer") && !lower.contains("supplier")
                inSummaryTable = detectedLayout.dateX == null && detectedLayout.partyX != null
                continue
            }

            // 1. Try parsing as a dated transaction row (works for single-party AND multi-party transaction tables)
            val dateMatch = dateRegex.find(text)
            if (dateMatch != null) {
                val parsedDate = DateUtils.parseFlexibleDate(dateMatch.value)
                if (parsedDate != null) {
                    val parsed = parseTransactionRow(
                        row = row,
                        dateMatch = dateMatch,
                        timestamp = parsedDate,
                        layout = layout,
                        defaultPartyName = activePartyName,
                        defaultPartyPhone = activePartyPhone,
                        defaultPartyType = activePartyType,
                        ensureParty = { n, p, t -> ensureParty(n, p, t, activeOpeningBalancePaise) }
                    )
                    if (parsed != null) {
                        transactions.add(parsed)
                        // Reset opening balance once attached to party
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
            }

            // 2. Try parsing as a Customer/Supplier Balance Summary row (e.g., OKCredit All Customers PDF)
            if (inSummaryTable || (!inTransactionTable && layout.partyX != null)) {
                val summaryAdded = parseSummaryPartyRow(
                    row = row,
                    layout = layout,
                    defaultPartyType = activePartyType,
                    ensureParty = ::ensureParty,
                    onSummaryTransaction = { transactions.add(it) }
                )
                if (summaryAdded) continue
            }
        }

        // Fallback pass: if structured table headers weren't found (e.g. minimalist OKCredit customer list PDF
        // with "Name | Mobile | ₹1,200 Due" lines), parse customer summary rows heuristically
        if (partiesMap.isEmpty() && transactions.isEmpty()) {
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

        if (partiesMap.isEmpty() && transactions.isEmpty()) {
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

        val categories = buildList {
            add("PDF ($pageCount page${if (pageCount == 1) "" else "s"})")
            val custCount = partiesMap.values.count { it.type == PartyType.CUSTOMER }
            val suppCount = partiesMap.values.count { it.type == PartyType.SUPPLIER }
            if (custCount > 0) add("Customers ($custCount)")
            if (suppCount > 0) add("Suppliers ($suppCount)")
            if (transactions.isNotEmpty()) add("Transactions (${transactions.size})")
        }

        return PdfParseResult(
            parties = partiesMap.values.toList(),
            transactions = transactions.sortedBy { it.timestamp },
            categories = categories,
            warnings = warnings,
            unsupportedFields = unsupported.toList()
        )
    }

    private fun detectTableHeaderLayout(row: VisualRow): TableColumnLayout? {
        val lower = row.fullText.lowercase(Locale.US)
        val hasLedgerKeywords = listOf("date", "credit", "payment", "you gave", "you got", "debit", "balance", "amount", "customer", "supplier", "party")
            .count { lower.contains(it) }
        if (hasLedgerKeywords < 2) return null

        var dateX: Float? = null
        var partyX: Float? = null
        var phoneX: Float? = null
        var noteX: Float? = null
        var gaveX: Float? = null
        var gotX: Float? = null
        var amountX: Float? = null
        var typeX: Float? = null
        var balanceX: Float? = null

        for (cell in row.cells) {
            val c = cell.text.lowercase(Locale.US).trim()
            when {
                c.contains("date") || c.contains("time") -> if (dateX == null) dateX = cell.centerX
                c.contains("customer") || c.contains("supplier") || c.contains("party") || c == "name" ->
                    if (partyX == null) partyX = cell.centerX
                c.contains("mobile") || c.contains("phone") || c.contains("contact") ->
                    if (phoneX == null) phoneX = cell.centerX
                c.contains("you gave") || c.contains("gave") || c.contains("debit") || c == "dr" ||
                    c.contains("udhaar") || c.contains("udhar") || (c.contains("credit") && !c.contains("okcredit")) ->
                    if (gaveX == null) gaveX = cell.centerX
                c.contains("you got") || c.contains("got") || c.contains("payment") || c.contains("received") ||
                    c == "cr" || c.contains("jama") ->
                    if (gotX == null) gotX = cell.centerX
                c.contains("balance") || c.contains("net") || c == "due" ->
                    if (balanceX == null) balanceX = cell.centerX
                c.contains("amount") || c.contains("rs") || c.contains("₹") ->
                    if (amountX == null) amountX = cell.centerX
                c.contains("type") || c.contains("mode") ->
                    if (typeX == null) typeX = cell.centerX
                c.contains("note") || c.contains("detail") || c.contains("particular") || c.contains("remark") || c.contains("desc") ->
                    if (noteX == null) noteX = cell.centerX
            }
        }

        if (gaveX == null && gotX == null && amountX == null && balanceX == null) return null
        return TableColumnLayout(
            dateX = dateX,
            partyX = partyX,
            phoneX = phoneX,
            noteX = noteX,
            gaveX = gaveX,
            gotX = gotX,
            amountX = amountX,
            typeX = typeX,
            balanceX = balanceX
        )
    }

    private fun parseTransactionRow(
        row: VisualRow,
        dateMatch: MatchResult,
        timestamp: Long,
        layout: TableColumnLayout,
        defaultPartyName: String,
        defaultPartyPhone: String,
        defaultPartyType: PartyType,
        ensureParty: (String, String, PartyType) -> ParsedImportParty
    ): ParsedImportTransaction? {
        val text = row.fullText
        val lower = text.lowercase(Locale.US)

        // Extract party name & phone if this is a multi-party table row
        var rowPartyName = defaultPartyName
        var rowPartyPhone = defaultPartyPhone
        var rowPartyType = defaultPartyType

        if (layout.partyX != null) {
            val partyCell = row.cells
                .filter { !dateRegex.containsMatchIn(it.text) && parsePureAmountCell(it.text) == null }
                .minByOrNull { abs(it.centerX - layout.partyX) }
            if (partyCell != null && abs(partyCell.centerX - layout.partyX) < 120f) {
                val cleaned = cleanPartyName(partyCell.text)
                if (cleaned.length >= 2) rowPartyName = cleaned
            }
        }
        phoneRegex.find(text)?.groupValues?.getOrNull(1)?.let { foundPhone ->
            rowPartyPhone = foundPhone
        }
        if (lower.contains("supplier")) rowPartyType = PartyType.SUPPLIER

        // Identify all numeric money cells in this row (excluding the date & 10-digit phone numbers)
        val moneyCells = mutableListOf<Pair<TextCell, Long>>()
        for (cell in row.cells) {
            if (dateRegex.containsMatchIn(cell.text) && cell.text.length <= 24) continue
            val digitsOnly = cell.text.filter { it.isDigit() }
            if (digitsOnly.length == 10 && !cell.text.contains(".") && !cell.text.contains(",") && !cell.text.contains("₹")) {
                continue // Phone number, not money!
            }
            val paise = parsePureAmountCell(cell.text)
            if (paise != null && paise != 0L) {
                moneyCells.add(cell to paise)
            }
        }

        if (moneyCells.isEmpty()) return null

        // Exclude trailing running-balance cell if we have >= 2 money cells and balance column is known or on the far right
        val candidateMoneyCells = if (moneyCells.size >= 2) {
            if (layout.balanceX != null) {
                val balanceCell = moneyCells.minByOrNull { abs(it.first.centerX - layout.balanceX) }
                if (balanceCell != null && abs(balanceCell.first.centerX - layout.balanceX) < 85f) {
                    moneyCells.filterNot { it === balanceCell }
                } else {
                    moneyCells.dropLast(1)
                }
            } else {
                // Standard statement format has [Amount, Running Balance] or [Payment, Credit, Balance]
                moneyCells.dropLast(1)
            }
        } else {
            moneyCells
        }

        if (candidateMoneyCells.isEmpty()) return null

        var txnType: TransactionType? = null
        var amountPaise = 0L

        // Priority 1: Use geometric X-coordinate matching against detected Credit (Gave) vs Payment (Got) columns!
        if (layout.hasDualAmountCols) {
            val gaveX = layout.gaveX!!
            val gotX = layout.gotX!!
            val chosen = candidateMoneyCells.first()
            val distGave = abs(chosen.first.centerX - gaveX)
            val distGot = abs(chosen.first.centerX - gotX)
            txnType = if (distGot < distGave) TransactionType.YOU_GOT else TransactionType.YOU_GAVE
            amountPaise = abs(chosen.second)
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

        // Build clean description/note from non-date, non-amount, non-party cells
        val descParts = row.cells
            .filter { cell ->
                cell.text != dateMatch.value &&
                    !dateRegex.matches(cell.text.trim()) &&
                    moneyCells.none { it.first === cell } &&
                    !cell.text.equals(rowPartyName, ignoreCase = true)
            }
            .map { it.text.trim() }
            .filter {
                it.isNotBlank() &&
                    !it.equals("due", true) &&
                    !it.equals("adv", true) &&
                    !it.equals("advance", true) &&
                    !it.equals("-", true)
            }
        val description = descParts.joinToString(" • ").take(140)
        val method = when {
            lower.contains("upi") || lower.contains("gpay") || lower.contains("phonepe") || lower.contains("paytm") -> PaymentMethod.UPI
            lower.contains("bank") || lower.contains("neft") || lower.contains("imps") -> PaymentMethod.BANK_TRANSFER
            lower.contains("cheque") || lower.contains("check") -> PaymentMethod.CHEQUE
            lower.contains("card") -> PaymentMethod.CARD
            else -> PaymentMethod.CASH
        }

        val party = ensureParty(rowPartyName, rowPartyPhone, rowPartyType)
        return ParsedImportTransaction(
            partyTempKey = party.tempKey,
            partyDisplayName = party.name,
            externalId = null,
            type = txnType,
            amountPaise = amountPaise,
            timestamp = timestamp,
            description = description.ifBlank { if (txnType == TransactionType.YOU_GAVE) "Credit (PDF Import)" else "Payment (PDF Import)" },
            note = "",
            paymentMethod = method
        )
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
        val partyCell = if (layout.partyX != null) {
            row.cells
                .filter { parsePureAmountCell(it.text) == null && !phoneRegex.matches(it.text.trim()) }
                .minByOrNull { abs(it.centerX - layout.partyX) }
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

        // If summary row has explicit Balance/Net column, import as openingBalancePaise;
        // if it has both Gave & Got columns and no Net column, derive opening balance cleanly.
        val balCell = if (layout.balanceX != null) {
            moneyCells.minByOrNull { abs(it.first.centerX - layout.balanceX) }
        } else {
            moneyCells.last()
        }

        val rawBal = balCell?.second ?: 0L
        val balCellText = balCell?.first?.text?.lowercase(Locale.US).orEmpty()
        val isPayable = balCellText.contains("adv") || balCellText.contains("give") ||
            balCellText.contains("cr") || lower.contains("you'll give") || lower.contains("advance") || rawBal < 0L
        val signedOpening = if (isPayable) -abs(rawBal) else abs(rawBal)

        val party = ensureParty(name, phone, defaultPartyType, signedOpening)
        // If total credit & payment columns are both explicitly present and opening was 0, record opening as (credit - payment)
        if (signedOpening == 0L && layout.hasDualAmountCols && moneyCells.size >= 2) {
            val gavePaise = moneyCells.minByOrNull { abs(it.first.centerX - layout.gaveX!!) }?.second ?: 0L
            val gotPaise = moneyCells.minByOrNull { abs(it.first.centerX - layout.gotX!!) }?.second ?: 0L
            if (gavePaise > 0L) {
                onSummaryTransaction(
                    ParsedImportTransaction(
                        partyTempKey = party.tempKey,
                        partyDisplayName = party.name,
                        externalId = null,
                        type = TransactionType.YOU_GAVE,
                        amountPaise = abs(gavePaise),
                        timestamp = System.currentTimeMillis(),
                        description = "Imported Total Credit (PDF Summary)",
                        note = "",
                        paymentMethod = PaymentMethod.CASH
                    )
                )
            }
            if (gotPaise > 0L) {
                onSummaryTransaction(
                    ParsedImportTransaction(
                        partyTempKey = party.tempKey,
                        partyDisplayName = party.name,
                        externalId = null,
                        type = TransactionType.YOU_GOT,
                        amountPaise = abs(gotPaise),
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
        // Fallback: check filename like "Ramesh_Kirana_Statement.pdf" or "OKCredit_Ramesh.pdf"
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
        // Must be primarily numeric (allow optional sign, digits, commas, single decimal point)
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
            lower.contains("page ") && lower.contains(" of ") ||
            lower.contains("100% safe") ||
            lower.contains("powered by okcredit")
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

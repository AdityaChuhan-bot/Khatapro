package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupRestoreEngine
import com.example.data.importengine.DetectedBackupFormat
import com.example.data.importengine.DuplicatePolicy
import com.example.data.importengine.OkCreditImportEngine
import com.example.data.local.KhataProDatabase
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.repository.LedgerRepository
import com.example.util.UpiAndQrUtils
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupAndImportTest {

    private lateinit var context: Context
    private lateinit var db: KhataProDatabase
    private lateinit var repository: LedgerRepository
    private lateinit var backupEngine: BackupRestoreEngine
    private lateinit var importEngine: OkCreditImportEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, KhataProDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LedgerRepository(db)
        backupEngine = BackupRestoreEngine(context, db)
        importEngine = OkCreditImportEngine(context, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `plain and AES-256-GCM encrypted backup roundtrip verifies checksum and restores exact balances`() = runBlocking {
        val partyId = repository.saveParty(
            PartyEntity(
                name = "Verma Hardware",
                phone = "9811122233",
                type = PartyType.CUSTOMER.name,
                openingBalancePaise = 25_000L
            )
        )
        repository.addTransaction(
            TransactionEntity(
                partyId = partyId,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 400_000L,
                timestamp = 1_700_000_000_000L,
                description = "Cement 10 bags",
                paymentMethod = PaymentMethod.CASH.name
            )
        )
        repository.addTransaction(
            TransactionEntity(
                partyId = partyId,
                type = TransactionType.YOU_GOT.name,
                amountPaise = 150_000L,
                timestamp = 1_700_100_000_000L,
                description = "Part UPI",
                paymentMethod = PaymentMethod.UPI.name
            )
        )

        // Expected net balance: 250 + 4000 - 1500 = 2750.00 (275_000 paise)
        val plainBackup = backupEngine.createBackupPayload(passphrase = null)
        val plainCheck = backupEngine.verifyBackupPayload(plainBackup, null)
        assertTrue(plainCheck.isValid)
        assertTrue(plainCheck.checksumMatched)
        assertEquals(1, plainCheck.partyCount)
        assertEquals(2, plainCheck.transactionCount)

        // Tamper with plain backup -> checksum must reject
        val tampered = plainBackup.replace("Verma Hardware", "Tampered Store")
        val tamperedCheck = backupEngine.verifyBackupPayload(tampered, null)
        assertFalse(tamperedCheck.isValid)
        assertFalse(tamperedCheck.checksumMatched)

        // Create AES-256-GCM encrypted backup
        val encryptedBackup = backupEngine.createBackupPayload(passphrase = "StrongPass#2026")
        assertFalse(encryptedBackup.contains("Verma Hardware"))

        // Wrong passphrase must fail cleanly
        val wrongPassCheck = backupEngine.verifyBackupPayload(encryptedBackup, "WrongPass")
        assertFalse(wrongPassCheck.isValid)
        assertTrue(wrongPassCheck.isEncrypted)

        // Correct passphrase verifies cleanly
        val goodPassCheck = backupEngine.verifyBackupPayload(encryptedBackup, "StrongPass#2026")
        assertTrue(goodPassCheck.isValid)
        assertTrue(goodPassCheck.checksumMatched)

        // Wipe database and restore from encrypted backup
        db.clearAllTables()
        assertEquals(0, repository.observeActiveParties().first().size)

        val restoreResult = backupEngine.restoreFromPayload(encryptedBackup, "StrongPass#2026")
        assertTrue(restoreResult.success)
        assertEquals(1, restoreResult.partiesRestored)
        assertEquals(2, restoreResult.transactionsRestored)

        val restoredParties = repository.observeActiveParties().first()
        assertEquals(1, restoredParties.size)
        assertEquals("Verma Hardware", restoredParties.first().party.name)
        assertEquals(275_000L, restoredParties.first().netBalancePaise)
    }

    @Test
    fun `OKCredit CSV and ZIP import preserves unmapped columns, skips duplicates, and verifies balance`() = runBlocking {
        val csvContent = """
            Customer Name,Mobile,Type,Amount,Date,Description,ExtraBillCode
            Anil Stores,9899001122,You Gave,2500.50,15-01-2025,Wholesale Sugar,BATCH-77
            Anil Stores,9899001122,You Got,1000.00,20-01-2025,Cash Paid,BATCH-77
            Gupta Dairy,9877665544,Credit,750.00,22-01-2025,Milk Crates,ROUTE-A
        """.trimIndent()

        // Package inside a ZIP to test ZIP inspection + CSV parsing together
        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("okcredit_statement.csv"))
                zos.write(csvContent.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val report = importEngine.inspectBytes(zipBytes, "okcredit_export.zip")
        assertEquals(DetectedBackupFormat.ZIP_ARCHIVE, report.detectedFormat)
        assertTrue(report.canImport)
        assertEquals(2, report.parties.size)
        assertEquals(3, report.transactions.size)
        // Never silently discard unknown columns
        assertTrue(report.unsupportedFields.any { it.contains("ExtraBillCode", ignoreCase = true) })

        val summary = importEngine.executeImport(report, DuplicatePolicy.SKIP_DUPLICATES)
        assertTrue(summary.success)
        assertTrue(summary.balanceVerified)
        assertEquals(2, summary.partiesImported)
        assertEquals(3, summary.transactionsImported)
        // Net delta: Anil (+2500.50 - 1000.00 = +1500.50) + Gupta (+750.00) = +2250.50 (225_050 paise)
        assertEquals(225_050L, summary.verifiedNetBalanceDeltaPaise)

        // Re-importing the exact same archive with SKIP_DUPLICATES must detect and skip duplicates
        val secondReport = importEngine.inspectBytes(zipBytes, "okcredit_export.zip")
        assertEquals(2, secondReport.duplicatePartyCount)
        assertEquals(3, secondReport.duplicateTransactionCount)

        val secondSummary = importEngine.executeImport(secondReport, DuplicatePolicy.SKIP_DUPLICATES)
        assertTrue(secondSummary.success)
        assertEquals(0, secondSummary.partiesImported)
        assertEquals(0, secondSummary.transactionsImported)
        assertEquals(3, secondSummary.transactionsSkipped)
    }

    @Test
    fun `proprietary encrypted binary file is honestly blocked without fabricating records`() = runBlocking {
        // High-entropy random-looking binary payload (non-SQLite, non-ZIP, non-UTF8 JSON/CSV)
        val opaqueBinary = ByteArray(256) { idx -> ((idx * 73 + 19) and 0xFF).toByte() }
        val report = importEngine.inspectBytes(opaqueBinary, "okcredit_proprietary.enc")
        assertFalse(report.canImport)
        assertNotNull(report.blockingErrorTitle)
        assertTrue(report.parties.isEmpty())
        assertTrue(report.transactions.isEmpty())
        assertTrue(report.remediationSteps.isNotEmpty())
    }

    @Test
    fun `multiple OKCredit PDF files merge customers, suppliers, and positioned Payment vs Credit columns`() = runBlocking {
        PDFBoxResourceLoader.init(context)

        val pdf1 = File(context.cacheDir, "okcredit_part1_customers.pdf")
        val pdf2 = File(context.cacheDir, "okcredit_part2_suppliers.pdf")

        // PDF 1: Customer Statement with geometric columns (Date | Payment | Credit | Balance)
        createPositionedLedgerPdf(
            file = pdf1,
            lines = listOf(
                listOf(40f to "OKCredit Account Statement"),
                listOf(40f to "Customer: Mohan General Store (+91 9810011223)"),
                listOf(40f to "Date", 170f to "Note", 290f to "Payment", 390f to "Credit", 490f to "Balance"),
                listOf(40f to "10 Jan 2025", 170f to "Oil Cans", 390f to "1500.00", 490f to "1500.00"),
                listOf(40f to "14 Jan 2025", 170f to "UPI Received", 290f to "500.00", 490f to "1000.00")
            )
        )

        // PDF 2: Second PDF containing overlapping Mohan entry + new Supplier statement
        createPositionedLedgerPdf(
            file = pdf2,
            lines = listOf(
                listOf(40f to "OKCredit Supplier Statement"),
                listOf(40f to "Customer: Mohan General Store (9810011223)"),
                listOf(40f to "Date", 170f to "Note", 290f to "Payment", 390f to "Credit", 490f to "Balance"),
                // Overlapping duplicate of 14 Jan 2025 Payment -> must be deduplicated across PDFs
                listOf(40f to "14 Jan 2025", 170f to "UPI Received", 290f to "500.00", 490f to "1000.00"),
                // New credit entry for Mohan in PDF 2
                listOf(40f to "18 Jan 2025", 170f to "Sugar Bag", 390f to "250.50", 490f to "1250.50"),
                // Supplier section in same PDF
                listOf(40f to "Supplier: Bharat Agro Wholesale (9822334455)"),
                listOf(40f to "20 Jan 2025", 170f to "Stock Bill", 290f to "800.00", 490f to "800.00")
            )
        )

        try {
            val report = importEngine.inspectMultipleFiles(
                listOf(pdf1 to "Customers_Part1.pdf", pdf2 to "Suppliers_Part2.pdf")
            )
            assertEquals(DetectedBackupFormat.MULTI_FILE_BATCH, report.detectedFormat)
            assertTrue("Expected multi-PDF report to be importable, got error: ${report.blockingErrorExplanation}", report.canImport)
            assertEquals(2, report.parties.size)
            assertEquals(4, report.transactions.size) // 3 unique Mohan entries + 1 Bharat Agro entry

            val summary = importEngine.executeImport(report, DuplicatePolicy.SKIP_DUPLICATES)
            assertTrue(summary.success)
            assertTrue(summary.balanceVerified)
            assertEquals(2, summary.partiesImported)
            assertEquals(4, summary.transactionsImported)

            val parties = repository.observeActiveParties().first()
            val mohan = parties.first { it.party.name.contains("Mohan") }
            // Mohan: +1500.00 - 500.00 + 250.50 = +1250.50 (125_050 paise)
            assertEquals(125_050L, mohan.netBalancePaise)
            assertEquals(PartyType.CUSTOMER.name, mohan.party.type)

            val supplier = parties.first { it.party.name.contains("Bharat Agro") }
            // Supplier got 800.00 -> -800.00 (-80_000 paise payable)
            assertEquals(-80_000L, supplier.netBalancePaise)
            assertEquals(PartyType.SUPPLIER.name, supplier.party.type)
        } finally {
            pdf1.delete()
            pdf2.delete()
        }
    }

    @Test
    fun `uploaded business QR code bitmap automatically extracts UPI ID and merchant name`() {
        val upiUri = UpiAndQrUtils.buildUpiUri(
            merchantUpiId = "sharmakiranas@okaxis",
            merchantName = "Sharma Kirana"
        )
        val qrBitmap = UpiAndQrUtils.generateQrBitmap(upiUri, 420)
        assertNotNull(qrBitmap)

        val decoded = UpiAndQrUtils.decodeUpiQrFromBitmap(qrBitmap!!)
        assertNotNull(decoded)
        assertEquals("sharmakiranas@okaxis", decoded!!.upiId)
        assertEquals("Sharma Kirana", decoded.merchantName)
    }

    private fun createPositionedLedgerPdf(file: File, lines: List<List<Pair<Float, String>>>) {
        PDDocument().use { doc ->
            val page = PDPage()
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                var y = 740f
                for (row in lines) {
                    for ((x, text) in row) {
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 10f)
                        cs.newLineAtOffset(x, y)
                        cs.showText(text)
                        cs.endText()
                    }
                    y -= 20f
                }
            }
            doc.save(file)
        }
    }
}

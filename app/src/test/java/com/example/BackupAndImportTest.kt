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
                // Supplier section in same PDF (in OKCredit Supplier Statements, Credit column = payable to supplier)
                listOf(40f to "Supplier: Bharat Agro Wholesale (9822334455)"),
                listOf(40f to "20 Jan 2025", 170f to "Stock Bill", 390f to "800.00", 490f to "800.00")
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

    @Test
    fun `real OKCredit Customer and Supplier Account Statement PDFs parse with 100 percent exact counts and paisa totals`() = runBlocking {
        PDFBoxResourceLoader.init(context)

        val customerPdf = resolveWorkspaceFile(
            "public/assets/aistudio/OkCredit_CustomerAccountStatement_02_Dec_1926_02_Dec_2026_d7d98e72.pdf"
        )
        val supplierPdf = resolveWorkspaceFile(
            "public/assets/aistudio/OkCredit_SupplierAccountStatement_02_Dec_1926_02_Dec_2026_762fbbfc.pdf"
        )
        assertTrue("Expected real Customer PDF at ${customerPdf.absolutePath}", customerPdf.exists())
        assertTrue("Expected real Supplier PDF at ${supplierPdf.absolutePath}", supplierPdf.exists())

        // 1. Inspect Customer Account Statement PDF alone
        val custReport = importEngine.inspectFile(customerPdf, "OkCredit_CustomerAccountStatement.pdf")
        assertTrue("Customer PDF should be importable: ${custReport.blockingErrorExplanation}", custReport.canImport)
        assertEquals("Expected 6 unique customers", 6, custReport.parties.size)
        assertTrue(custReport.parties.all { it.type == PartyType.CUSTOMER })
        assertEquals("Expected 175 customer transactions", 175, custReport.transactions.size)

        val custPayments = custReport.transactions.filter { it.type == TransactionType.YOU_GOT }
        val custCredits = custReport.transactions.filter { it.type == TransactionType.YOU_GAVE }
        assertEquals("Expected 41 customer payments", 41, custPayments.size)
        assertEquals("Expected 134 customer credits", 134, custCredits.size)
        assertEquals("Expected ₹2,50,685.00 customer payments", 25_068_500L, custPayments.sumOf { it.amountPaise })
        assertEquals("Expected ₹3,18,730.00 customer credits", 31_873_000L, custCredits.sumOf { it.amountPaise })
        assertEquals(
            "Expected +₹68,045.00 customer net receivable",
            6_804_500L,
            custCredits.sumOf { it.amountPaise } - custPayments.sumOf { it.amountPaise }
        )
        assertTrue("Expected PDF totals verified badge", custReport.detectedCategories.contains("PDF Totals Verified"))

        // Verify line-2 phone attachment & zero shop-phone leak (shop phone is 9899167149)
        val chetan = custReport.parties.first { it.name.equals("Chetan bhaiya", ignoreCase = true) }
        assertEquals("8595827214", chetan.phone)
        val chori = custReport.parties.first { it.name.equals("Chori Chakari", ignoreCase = true) }
        assertEquals("9711545648", chori.phone)
        val geeta = custReport.parties.first { it.name.equals("Geeta Bua", ignoreCase = true) }
        assertEquals("7703834910", geeta.phone)
        val tiles = custReport.parties.first { it.name.equals("tiles wala bhaiya", ignoreCase = true) }
        assertEquals("Parties without phone must NOT inherit shop owner phone", "", tiles.phone)
        val imran = custReport.parties.first { it.name.equals("Imran furniture", ignoreCase = true) }
        assertEquals("", imran.phone)
        val myLife = custReport.parties.first { it.name.equals("My Life", ignoreCase = true) }
        assertEquals("", myLife.phone)

        // Verify multi-line wrapped note, bill reference extraction, and preserved "Advance" note
        assertTrue(custReport.transactions.any { it.description.contains("1 August Adjusted for Banana", ignoreCase = true) && it.amountPaise == 8_000L })
        assertTrue(custReport.transactions.any { it.referenceNumber == "BILL-57" && it.amountPaise == 5_000L })
        assertTrue(custReport.transactions.any { it.description.equals("Advance", ignoreCase = true) && it.amountPaise == 500_000L })

        // 2. Inspect Supplier Account Statement PDF alone
        val suppReport = importEngine.inspectFile(supplierPdf, "OkCredit_SupplierAccountStatement.pdf")
        assertTrue("Supplier PDF should be importable: ${suppReport.blockingErrorExplanation}", suppReport.canImport)
        assertEquals("Expected 2 unique suppliers", 2, suppReport.parties.size)
        assertTrue(suppReport.parties.all { it.type == PartyType.SUPPLIER })
        assertEquals("Expected 224 supplier transactions", 224, suppReport.transactions.size)

        // For Supplier statements: Payment = YOU_GAVE (+), Credit = YOU_GOT (-) -> Net = -₹1,26,623.00 payable
        val suppPayments = suppReport.transactions.filter { it.type == TransactionType.YOU_GAVE }
        val suppCredits = suppReport.transactions.filter { it.type == TransactionType.YOU_GOT }
        assertEquals("Expected 108 supplier payments", 108, suppPayments.size)
        assertEquals("Expected 116 supplier credits", 116, suppCredits.size)
        assertEquals("Expected ₹9,60,611.00 supplier payments", 96_061_100L, suppPayments.sumOf { it.amountPaise })
        assertEquals("Expected ₹10,87,234.00 supplier credits", 108_723_400L, suppCredits.sumOf { it.amountPaise })
        assertEquals(
            "Expected -₹1,26,623.00 supplier net payable",
            -12_662_300L,
            suppPayments.sumOf { it.amountPaise } - suppCredits.sumOf { it.amountPaise }
        )
        assertTrue("Expected PDF totals verified badge", suppReport.detectedCategories.contains("PDF Totals Verified"))

        val mummy = suppReport.parties.first { it.name.equals("Mummy", ignoreCase = true) }
        assertEquals("9899197149", mummy.phone)
        val sardu = suppReport.parties.first { it.name.equals("Sardu Bhai", ignoreCase = true) }
        assertEquals("9599102076", sardu.phone)

        // Verify multi-line note containing ₹ currency signs did not corrupt amount parsing
        assertTrue(
            suppReport.transactions.any {
                it.description.contains("330-phone pay", ignoreCase = true) &&
                    it.description.contains("4200-cash", ignoreCase = true) &&
                    it.amountPaise == 453_000L &&
                    it.paymentMethod == PaymentMethod.UPI
            }
        )

        // 3. Multi-PDF batch import of BOTH PDFs together
        val batchReport = importEngine.inspectMultipleFiles(
            listOf(
                customerPdf to "OkCredit_CustomerAccountStatement.pdf",
                supplierPdf to "OkCredit_SupplierAccountStatement.pdf"
            )
        )
        assertEquals(DetectedBackupFormat.MULTI_FILE_BATCH, batchReport.detectedFormat)
        assertTrue(batchReport.canImport)
        assertEquals("Expected 8 combined parties (6 customers + 2 suppliers)", 8, batchReport.parties.size)
        assertEquals("Expected 399 combined transactions (175 + 224)", 399, batchReport.transactions.size)

        val summary = importEngine.executeImport(batchReport, DuplicatePolicy.SKIP_DUPLICATES)
        assertTrue(summary.success)
        assertTrue(summary.balanceVerified)
        assertEquals(8, summary.partiesImported)
        assertEquals(399, summary.transactionsImported)
        assertEquals(0, summary.transactionsSkipped)
        // Combined net delta: +6,804,500 (receivable) - 12,662,300 (payable) = -5,857,800 paise
        assertEquals(-5_857_800L, summary.verifiedNetBalanceDeltaPaise)

        // Verify Room ledger dashboard sums match OKCredit statements to the exact paisa
        val storedParties = repository.observeActiveParties().first()
        val totalCustomerNet = storedParties
            .filter { it.party.type == PartyType.CUSTOMER.name }
            .sumOf { it.netBalancePaise }
        val totalSupplierNet = storedParties
            .filter { it.party.type == PartyType.SUPPLIER.name }
            .sumOf { it.netBalancePaise }
        assertEquals(6_804_500L, totalCustomerNet)
        assertEquals(-12_662_300L, totalSupplierNet)

        // 4. Re-importing BOTH PDFs again with SKIP_DUPLICATES must detect and skip all 399 transactions cleanly
        val reimportReport = importEngine.inspectMultipleFiles(
            listOf(
                customerPdf to "OkCredit_CustomerAccountStatement.pdf",
                supplierPdf to "OkCredit_SupplierAccountStatement.pdf"
            )
        )
        assertEquals(8, reimportReport.duplicatePartyCount)
        assertEquals(399, reimportReport.duplicateTransactionCount)

        val reimportSummary = importEngine.executeImport(reimportReport, DuplicatePolicy.SKIP_DUPLICATES)
        assertTrue(reimportSummary.success)
        assertEquals(0, reimportSummary.partiesImported)
        assertEquals(0, reimportSummary.transactionsImported)
        assertEquals(399, reimportSummary.transactionsSkipped)
    }

    private fun resolveWorkspaceFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        val parentRelative = File("..", relativePath)
        if (parentRelative.exists()) return parentRelative
        return direct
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

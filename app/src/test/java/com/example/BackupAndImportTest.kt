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
}

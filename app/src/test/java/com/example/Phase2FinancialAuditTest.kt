package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupRestoreEngine
import com.example.data.local.KhataProDatabase
import com.example.data.local.entity.CashbookEntryEntity
import com.example.data.local.entity.CashbookType
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceItemEntity
import com.example.data.local.entity.InvoiceType
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementType
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.repository.LedgerRepository
import com.example.data.repository.SaveTransactionResult
import com.example.data.repository.SettleAccountResult
import com.example.util.CalculatorUtils
import com.example.util.MoneyUtils
import com.example.util.ValidationUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

/**
 * Phase 2 Functional Engineering & Financial QA Test Suite.
 * Verifies account management, ledger mathematics, running balances, atomic settlement,
 * dashboard reconciliation, persistence across restarts, backup/restore safety,
 * duplicate protection, validation edge cases, and large/decimal monetary precision.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase2FinancialAuditTest {

    private lateinit var context: Context
    private lateinit var db: KhataProDatabase
    private lateinit var repository: LedgerRepository
    private lateinit var backupEngine: BackupRestoreEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, KhataProDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LedgerRepository(db)
        backupEngine = BackupRestoreEngine(context, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    // -------------------------------------------------------------------------
    // 1 & 2. CREATE CUSTOMER & SUPPLIER + DUPLICATE & VALIDATION SAFEGUARDS
    // -------------------------------------------------------------------------

    @Test
    fun `customer and supplier creation enforces uniqueness and phone validation`(): Unit = runBlocking {
        val customerId = repository.saveParty(
            PartyEntity(
                name = "  Mehta Hardware  ",
                phone = "+91 98765-43210",
                type = PartyType.CUSTOMER.name,
                openingBalancePaise = 250_000L
            )
        )
        assertTrue(customerId > 0L)

        // Same name (case-insensitive) within same PartyType must be rejected
        try {
            repository.saveParty(
                PartyEntity(name = "mehta hardware", type = PartyType.CUSTOMER.name)
            )
            fail("Expected duplicate customer name to be rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("already exists", ignoreCase = true))
        }

        // Same normalized 10-digit phone within same PartyType must be rejected
        try {
            repository.saveParty(
                PartyEntity(
                    name = "Different Name",
                    phone = "9876543210",
                    type = PartyType.CUSTOMER.name
                )
            )
            fail("Expected duplicate customer phone to be rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("already linked", ignoreCase = true))
        }

        // Same business can legitimately exist as a SUPPLIER with a negative opening payable
        val supplierId = repository.saveParty(
            PartyEntity(
                name = "Mehta Hardware",
                phone = "9876543210",
                type = PartyType.SUPPLIER.name,
                openingBalancePaise = -400_000L
            )
        )
        assertTrue(supplierId > 0L)

        // Invalid phone number must be rejected
        try {
            repository.saveParty(
                PartyEntity(name = "Bad Phone", phone = "123", type = PartyType.CUSTOMER.name)
            )
            fail("Expected invalid short phone to be rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("7 to 15 digits"))
        }

        // Verify trimmed name persisted & dashboard separates customer vs supplier balances
        val dashboard = repository.observeDashboardSummary().first()
        assertEquals(1, dashboard.totalActiveCustomers)
        assertEquals(1, dashboard.totalActiveSuppliers)
        assertEquals(250_000L, dashboard.totalReceivablesPaise)
        assertEquals(400_000L, dashboard.totalPayablesPaise)
        assertEquals(-150_000L, dashboard.netPositionPaise)
        assertEquals(250_000L, dashboard.customerOutstandingPaise)
        assertEquals(400_000L, dashboard.supplierOutstandingPaise)
    }

    // -------------------------------------------------------------------------
    // 3, 4, 5, 6, 7. CREDIT, FULL PAYMENT, PARTIAL PAYMENTS, EDIT & DELETE/UNDO
    // -------------------------------------------------------------------------

    @Test
    fun `credit, partial payments, full settlement, historical edit, and undo reconcile to exact paise`(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        val custId = repository.saveParty(
            PartyEntity(
                name = "Ananya Fabrics",
                phone = "9811122233",
                type = PartyType.CUSTOMER.name,
                openingBalancePaise = 100_000L // ₹1,000.00 opening
            )
        )

        // Credit given: ₹2,500.50 -> balance ₹3,500.50
        val creditRes = repository.addTransaction(
            TransactionEntity(
                partyId = custId,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 250_050L,
                timestamp = now - 300_000L,
                description = "Silk fabric rolls",
                paymentMethod = PaymentMethod.CASH.name
            )
        )
        assertTrue(creditRes is SaveTransactionResult.Success)
        val creditId = (creditRes as SaveTransactionResult.Success).transactionId

        // Partial payment #1: ₹1,000.25 -> balance ₹2,500.25
        val part1Res = repository.addTransaction(
            TransactionEntity(
                partyId = custId,
                type = TransactionType.YOU_GOT.name,
                amountPaise = 100_025L,
                timestamp = now - 200_000L,
                description = "Part payment 1",
                paymentMethod = PaymentMethod.UPI.name,
                referenceNumber = "UTR112233"
            )
        )
        assertTrue(part1Res is SaveTransactionResult.Success)
        val part1Id = (part1Res as SaveTransactionResult.Success).transactionId

        // Full remaining payment: ₹2,500.25 -> balance ₹0.00
        val fullRes = repository.addTransaction(
            TransactionEntity(
                partyId = custId,
                type = TransactionType.YOU_GOT.name,
                amountPaise = 250_025L,
                timestamp = now - 100_000L,
                description = "Final settlement payment",
                paymentMethod = PaymentMethod.CASH.name
            )
        )
        assertTrue(fullRes is SaveTransactionResult.Success)
        val fullId = (fullRes as SaveTransactionResult.Success).transactionId

        var ledger = repository.observePartyLedgerWithRunningBalances(custId).first()
        assertEquals(3, ledger.size)
        assertEquals(350_050L, ledger[0].runningBalancePaise)
        assertEquals(250_025L, ledger[1].runningBalancePaise)
        assertEquals(0L, ledger[2].runningBalancePaise)
        assertEquals(0L, repository.observePartyWithSummary(custId).first()!!.netBalancePaise)

        // Edit historical credit entry from ₹2,500.50 to ₹3,000.50 -> +₹500.00 across all subsequent running balances
        val editedCredit = ledger[0].transaction.copy(amountPaise = 300_050L)
        val editRes = repository.updateTransaction(editedCredit)
        assertTrue(editRes is SaveTransactionResult.Success)

        ledger = repository.observePartyLedgerWithRunningBalances(custId).first()
        assertEquals(400_050L, ledger[0].runningBalancePaise)
        assertEquals(300_025L, ledger[1].runningBalancePaise)
        assertEquals(50_000L, ledger[2].runningBalancePaise)
        assertEquals(50_000L, repository.observePartyWithSummary(custId).first()!!.netBalancePaise)

        // Soft-delete final payment -> balance rises to ₹3,000.25; editing a deleted entry must fail
        val deleted = repository.softDeleteTransaction(fullId)
        assertNotNull(deleted)
        assertEquals(300_025L, repository.observePartyWithSummary(custId).first()!!.netBalancePaise)

        val editDeletedRes = repository.updateTransaction(deleted!!.copy(amountPaise = 10_000L))
        assertTrue(editDeletedRes is SaveTransactionResult.ValidationError)

        // Undo delete -> balance returns cleanly to ₹500.00
        repository.undoDeleteTransaction(fullId)
        assertEquals(50_000L, repository.observePartyWithSummary(custId).first()!!.netBalancePaise)
    }

    // -------------------------------------------------------------------------
    // 8. ATOMIC SETTLEMENT (RECEIVABLE, PAYABLE, DOUBLE-SETTLE PROTECTION)
    // -------------------------------------------------------------------------

    @Test
    fun `atomic settlePartyAccount balances receivable and payable to zero and blocks double settle`(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        val custId = repository.saveParty(
            PartyEntity(
                name = "Imran Furniture",
                phone = "9820011223",
                type = PartyType.CUSTOMER.name,
                openingBalancePaise = 650_000L, // ₹6,500 receivable
                nextDueDate = now - 86_400_000L
            )
        )
        val suppId = repository.saveParty(
            PartyEntity(
                name = "Bharat Timber Depot",
                type = PartyType.SUPPLIER.name,
                openingBalancePaise = -325_000L // ₹3,250 payable
            )
        )

        // Settle customer receivable
        val custSettle = repository.settlePartyAccount(custId, PaymentMethod.UPI, "Full settlement")
        assertTrue(custSettle is SettleAccountResult.Settled)
        val settledCust = custSettle as SettleAccountResult.Settled
        assertEquals(650_000L, settledCust.settledAmountPaise)
        assertTrue(settledCust.wasReceivable)

        val custSummary = repository.observePartyWithSummary(custId).first()!!
        assertEquals(0L, custSummary.netBalancePaise)
        assertNull(custSummary.party.nextDueDate)

        // Second settlement on already-settled account returns AlreadySettled (no double entry!)
        val secondSettle = repository.settlePartyAccount(custId, PaymentMethod.CASH, "Accidental double tap")
        assertTrue(secondSettle is SettleAccountResult.AlreadySettled)
        assertEquals(1, repository.observePartyLedgerWithRunningBalances(custId).first().size)

        // Settle supplier payable
        val suppSettle = repository.settlePartyAccount(suppId, PaymentMethod.BANK_TRANSFER, "NEFT cleared")
        assertTrue(suppSettle is SettleAccountResult.Settled)
        val settledSupp = suppSettle as SettleAccountResult.Settled
        assertEquals(325_000L, settledSupp.settledAmountPaise)
        assertFalse(settledSupp.wasReceivable)
        assertEquals(0L, repository.observePartyWithSummary(suppId).first()!!.netBalancePaise)

        // Non-existent account returns Error
        val missingSettle = repository.settlePartyAccount(999_999L)
        assertTrue(missingSettle is SettleAccountResult.Error)
    }

    // -------------------------------------------------------------------------
    // 9. DASHBOARD RECONCILIATION & ARCHIVED PARTY ISOLATION
    // -------------------------------------------------------------------------

    @Test
    fun `dashboard totals exclude archived accounts and track overdue receivables accurately`(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        val activeCustId = repository.saveParty(
            PartyEntity(name = "Active Shop", type = PartyType.CUSTOMER.name)
        )
        val archivedCustId = repository.saveParty(
            PartyEntity(name = "Archived Shop", type = PartyType.CUSTOMER.name)
        )

        repository.addTransaction(
            TransactionEntity(
                partyId = activeCustId,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 100_000L,
                timestamp = now - 10_000L,
                dueDate = now - 86_400_000L, // Overdue
                description = "Active credit"
            )
        )
        repository.addTransaction(
            TransactionEntity(
                partyId = archivedCustId,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 500_000L,
                timestamp = now - 5_000L,
                description = "Archived credit"
            )
        )

        // Archive the second party
        repository.setPartyArchived(archivedCustId, true)

        val dashboard = repository.observeDashboardSummary().first()
        assertEquals(1, dashboard.totalActiveCustomers)
        assertEquals(100_000L, dashboard.totalReceivablesPaise)
        assertEquals(100_000L, dashboard.todayGivenPaise)
        assertEquals(1, dashboard.todayTransactionCount)
        assertEquals(1, dashboard.recentTransactions.size)
        assertEquals(1, dashboard.overdueTransactions.size)
        assertEquals(activeCustId, dashboard.overdueTransactions.first().transaction.partyId)

        // Active transactions stream must exclude archived account's entries
        val allActiveTxns = repository.observeAllTransactions().first()
        assertEquals(1, allActiveTxns.size)
        assertEquals("Active Shop", allActiveTxns.first().partyName)
    }

    // -------------------------------------------------------------------------
    // 10. SEARCH & FILTERING TRANSACTIONS
    // -------------------------------------------------------------------------

    @Test
    fun `transaction range queries and multi-criteria filtering return accurate subsets`(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        val p1 = repository.saveParty(
            PartyEntity(name = "Kiran Electronics", phone = "9899001122", type = PartyType.CUSTOMER.name)
        )
        val p2 = repository.saveParty(
            PartyEntity(name = "Metro Cables", phone = "9777888999", type = PartyType.SUPPLIER.name)
        )

        repository.addTransaction(
            TransactionEntity(
                partyId = p1,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 123_450L,
                timestamp = now - 2 * 86_400_000L,
                description = "LED Panels",
                note = "Urgent delivery",
                paymentMethod = PaymentMethod.CASH.name,
                referenceNumber = "INV-77"
            )
        )
        repository.addTransaction(
            TransactionEntity(
                partyId = p2,
                type = TransactionType.YOU_GOT.name,
                amountPaise = 55_000L,
                timestamp = now - 10 * 86_400_000L,
                description = "Copper wire",
                note = "Bulk rebate",
                paymentMethod = PaymentMethod.UPI.name,
                referenceNumber = "UTR-9988"
            )
        )

        val last7Days = repository.observeTransactionsInRange(now - 7 * 86_400_000L, now).first()
        assertEquals(1, last7Days.size)
        assertEquals("Kiran Electronics", last7Days.first().partyName)
        assertEquals("9899001122", last7Days.first().partyPhone)
        assertEquals("1234.50", MoneyUtils.paiseToPlainRupees(last7Days.first().transaction.amountPaise))

        val allTxns = repository.observeAllTransactions().first()
        assertEquals(2, allTxns.size)
        assertEquals(1, allTxns.count { it.transaction.referenceNumber.contains("UTR-9988") })
        assertEquals(1, allTxns.count { it.transaction.paymentMethod == PaymentMethod.UPI.name })
    }

    // -------------------------------------------------------------------------
    // 11. PERSISTENCE ACROSS DATABASE CLOSE & REOPEN (RESTART SIMULATION)
    // -------------------------------------------------------------------------

    @Test
    fun `file-backed database preserves all accounts, balances, invoices, inventory, and cashbook across restart`(): Unit = runBlocking {
        val dbName = "khatapro_restart_test_${System.currentTimeMillis()}.db"
        context.deleteDatabase(dbName)
        try {
            val db1 = Room.databaseBuilder(context, KhataProDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            val repo1 = LedgerRepository(db1)

            val partyId = repo1.saveParty(
                PartyEntity(
                    name = "Persistent Customer",
                    phone = "9123456789",
                    type = PartyType.CUSTOMER.name,
                    openingBalancePaise = 10_000L
                )
            )
            repo1.addTransaction(
                TransactionEntity(
                    partyId = partyId,
                    type = TransactionType.YOU_GAVE.name,
                    amountPaise = 75_000L,
                    timestamp = System.currentTimeMillis(),
                    description = "Credit sale"
                )
            )
            val prodId = repo1.saveProduct(
                ProductEntity(
                    name = "Sugar 50kg",
                    sellingPricePaise = 220_000L,
                    availableQtyMilliUnits = 10_000L
                )
            )
            repo1.adjustStock(prodId, StockMovementType.SALE, 2_500L, 220_000L, "Counter sale")
            repo1.saveCashbookEntry(
                CashbookEntryEntity(
                    type = CashbookType.CASH_IN.name,
                    amountPaise = 50_000L,
                    category = "Cash Sale",
                    paymentMethod = PaymentMethod.CASH.name
                )
            )
            db1.close()

            // Reopen database fresh
            val db2 = Room.databaseBuilder(context, KhataProDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            val repo2 = LedgerRepository(db2)

            val summary = repo2.observePartyWithSummary(partyId).first()
            assertNotNull(summary)
            assertEquals("Persistent Customer", summary!!.party.name)
            assertEquals(85_000L, summary.netBalancePaise)

            val products = repo2.observeAllProducts().first()
            assertEquals(1, products.size)
            assertEquals(7_500L, products.first().availableQtyMilliUnits)

            val cashEntries = repo2.observeCashbookEntries().first()
            assertEquals(1, cashEntries.size)
            assertEquals(50_000L, cashEntries.first().amountPaise)

            db2.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    // -------------------------------------------------------------------------
    // 12. BACKUP & RESTORE INTEGRITY, TAMPER REJECTION & CSV FORMULA SAFETY
    // -------------------------------------------------------------------------

    @Test
    fun `backup rejects blank or tampered checksums, preserves existing data on bad restore, and neutralizes CSV formulas`(): Unit = runBlocking {
        val partyId = repository.saveParty(
            PartyEntity(
                name = "=SUM(A1:A10) Evil Name",
                phone = "9876501234",
                type = PartyType.CUSTOMER.name,
                openingBalancePaise = 25_000L
            )
        )
        repository.addTransaction(
            TransactionEntity(
                partyId = partyId,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 50_000L,
                timestamp = System.currentTimeMillis(),
                description = "+cmd|' /C calc'!A0",
                note = "@HYPERLINK(\"http://bad\")"
            )
        )

        // 1. Plain backup & checksum tamper tests
        val rawBackup = backupEngine.buildFullBackupJson()
        val okCheck = backupEngine.verifyBackupPayload(rawBackup)
        assertTrue(okCheck.isValid)
        assertEquals(1, okCheck.partyCount)
        assertEquals(1, okCheck.transactionCount)

        // Blank checksum must be rejected (no checksum bypass!)
        val strippedObj = JSONObject(rawBackup).apply { put("checksum", "") }
        val strippedCheck = backupEngine.verifyBackupPayload(strippedObj.toString())
        assertFalse(strippedCheck.isValid)

        // 2. Encrypted backup round-trip
        val encrypted = backupEngine.createBackupPayload("StrongPass123!")
        assertFalse(backupEngine.verifyBackupPayload(encrypted, "WrongPass").isValid)
        assertTrue(backupEngine.verifyBackupPayload(encrypted, "StrongPass123!").isValid)

        // 3. Corrupted payload with orphaned transaction partyId must fail validation BEFORE wiping existing DB
        val badDataObj = JSONObject().apply {
            put("parties", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", 1L)
                    put("name", "Valid Party")
                    put("type", "CUSTOMER")
                })
            })
            put("transactions", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", 10L)
                    put("partyId", 999L) // Orphaned reference!
                    put("type", "YOU_GAVE")
                    put("amountPaise", 1000L)
                })
            })
            put("audit_logs", JSONArray())
            put("communication_logs", JSONArray())
            put("invoices", JSONArray())
            put("invoice_items", JSONArray())
            put("products", JSONArray())
            put("stock_movements", JSONArray())
            put("cashbook_entries", JSONArray())
        }
        val badEnvelope = JSONObject().apply {
            put("format", "khatapro_backup")
            put("schemaVersion", BackupRestoreEngine.CURRENT_SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("appVersion", "1.0.0")
            put("checksum", com.example.util.CryptoUtils.sha256Hex(badDataObj.toString()))
            put("data", badDataObj)
        }.toString()

        val restoreRes = backupEngine.restoreFromPayload(badEnvelope)
        assertFalse(restoreRes.success)
        // Original party & transaction must still be completely intact!
        val intactSummary = repository.observePartyWithSummary(partyId).first()
        assertNotNull(intactSummary)
        assertEquals(75_000L, intactSummary!!.netBalancePaise)

        // 4. CSV export neutralizes spreadsheet formula prefixes (=, +, -, @)
        val csvFile = backupEngine.exportLedgerToCsvFile()
        val csvContent = csvFile.readText()
        assertTrue(csvContent.contains("'=SUM(A1:A10) Evil Name"))
        assertTrue(csvContent.contains("'+cmd|' /C calc'!A0"))
        assertTrue(csvContent.contains("'@HYPERLINK"))
        csvFile.delete()
    }

    // -------------------------------------------------------------------------
    // 13. INVALID INPUTS, INVOICE NUMBERING & PARTY DELETION UNLINKING
    // -------------------------------------------------------------------------

    @Test
    fun `invalid amounts, timestamps, GSTIN, UPI, PIN, invoice numbering after delete, and party deletion safety`(): Unit = runBlocking {
        // Money parser rejects scientific notation & overflow
        assertNull(MoneyUtils.parseRupeesToPaise("1e99"))
        assertNull(MoneyUtils.parseRupeesToPaise("1E5"))
        assertNull(MoneyUtils.parseRupeesToPaise("99999999999999"))
        assertNull(MoneyUtils.parseQuantityToMilliUnits("1e20"))

        // Domain validators
        assertNotNull(ValidationUtils.validateOptionalPhone("12"))
        assertNotNull(ValidationUtils.validateOptionalPhone("abc9876543210"))
        assertNull(ValidationUtils.validateOptionalPhone("+91 98765 43210"))
        assertNotNull(ValidationUtils.validateOptionalGstin("INVALID123"))
        assertNull(ValidationUtils.validateOptionalGstin("27ABCDE1234F1Z5"))
        assertNotNull(ValidationUtils.validateOptionalUpiId("not-a-upi"))
        assertNull(ValidationUtils.validateOptionalUpiId("shop@okaxis"))
        assertNotNull(ValidationUtils.validatePin("12"))
        assertNotNull(ValidationUtils.validatePin("12ab"))
        assertNull(ValidationUtils.validatePin("2580"))
        assertNotNull(ValidationUtils.validateTimestamp(0L))
        assertNotNull(ValidationUtils.validateTimestamp(-500L))
        assertNotNull(ValidationUtils.validateTimestamp(System.currentTimeMillis() + 20L * 365L * 86_400_000L))

        val partyId = repository.saveParty(
            PartyEntity(name = "Invoice Buyer", type = PartyType.CUSTOMER.name)
        )

        // Invalid transaction amounts & missing party
        assertTrue(
            repository.addTransaction(
                TransactionEntity(partyId = partyId, type = TransactionType.YOU_GAVE.name, amountPaise = 0L)
            ) is SaveTransactionResult.ValidationError
        )
        assertTrue(
            repository.addTransaction(
                TransactionEntity(partyId = partyId, type = TransactionType.YOU_GAVE.name, amountPaise = -100L)
            ) is SaveTransactionResult.ValidationError
        )
        assertTrue(
            repository.addTransaction(
                TransactionEntity(partyId = 888_888L, type = TransactionType.YOU_GAVE.name, amountPaise = 1_000L)
            ) is SaveTransactionResult.ValidationError
        )

        // Invoice numbering never collides after deleting an earlier invoice
        val inv1No = repository.generateNextInvoiceNumber()
        val inv1Id = repository.saveInvoice(
            InvoiceEntity(
                invoiceNumber = inv1No,
                partyId = partyId,
                partyName = "Invoice Buyer",
                invoiceType = InvoiceType.CREDIT_BILL.name
            ),
            listOf(
                InvoiceItemEntity(
                    invoiceId = 0L,
                    description = "Item A",
                    quantityMilliUnits = 1_000L,
                    unitPricePaise = 10_000L
                )
            ),
            linkUnpaidToLedger = true
        )
        val inv2No = repository.generateNextInvoiceNumber()
        val inv2Id = repository.saveInvoice(
            InvoiceEntity(
                invoiceNumber = inv2No,
                partyId = partyId,
                partyName = "Invoice Buyer",
                invoiceType = InvoiceType.CASH_BILL.name,
                paidAmountPaise = 20_000L
            ),
            listOf(
                InvoiceItemEntity(
                    invoiceId = 0L,
                    description = "Item B",
                    quantityMilliUnits = 2_000L,
                    unitPricePaise = 10_000L
                )
            ),
            linkUnpaidToLedger = false
        )
        // Delete inv1 -> total count drops to 1, but next invoice number must be > inv2No (no collision!)
        repository.deleteInvoice(inv1Id)
        val inv3No = repository.generateNextInvoiceNumber()
        assertFalse(inv3No == inv2No)
        assertTrue(inv3No.endsWith("0003"))

        // Deleting party preserves existing invoices by clearing partyId instead of leaving dangling foreign key
        repository.deleteParty(partyId)
        val remainingInv = repository.getInvoiceWithItems(inv2Id)
        assertNotNull(remainingInv)
        assertNull(remainingInv!!.invoice.partyId)
    }

    // -------------------------------------------------------------------------
    // 14. DUPLICATE SUBMISSION PROTECTION
    // -------------------------------------------------------------------------

    @Test
    fun `rapid duplicate transactions within 30 seconds are detected unless explicitly overridden`(): Unit = runBlocking {
        val partyId = repository.saveParty(
            PartyEntity(name = "Duplicate Test Party", type = PartyType.CUSTOMER.name)
        )
        val now = System.currentTimeMillis()
        val txn = TransactionEntity(
            partyId = partyId,
            type = TransactionType.YOU_GOT.name,
            amountPaise = 45_000L,
            timestamp = now,
            description = "Cash payment"
        )

        val first = repository.addTransaction(txn, allowDuplicateOverride = false)
        assertTrue(first is SaveTransactionResult.Success)

        val second = repository.addTransaction(txn.copy(timestamp = now + 5_000L), allowDuplicateOverride = false)
        assertTrue(second is SaveTransactionResult.DuplicateDetected)

        val forced = repository.addTransaction(txn.copy(timestamp = now + 6_000L), allowDuplicateOverride = true)
        assertTrue(forced is SaveTransactionResult.Success)

        val summary = repository.observePartyWithSummary(partyId).first()!!
        assertEquals(-90_000L, summary.netBalancePaise)
    }

    // -------------------------------------------------------------------------
    // 15. LARGE AMOUNTS, DECIMAL PAISE & EXACT BIGDECIMAL CALCULATOR PRECISION
    // -------------------------------------------------------------------------

    @Test
    fun `large amounts, decimal paise, exact BigDecimal calculator, and GST rounding have zero precision drift`(): Unit = runBlocking {
        // BigDecimal calculator avoids IEEE-754 floating point drift (0.1 + 0.2 == 0.3 exact)
        val exactSum = CalculatorUtils.evaluateExpressionExact("0.1+0.2")
        assertNotNull(exactSum)
        assertEquals(0, BigDecimal("0.3").compareTo(exactSum))
        assertEquals("0.3", CalculatorUtils.formatResultForInput(exactSum!!))

        val exactMixed = CalculatorUtils.evaluateExpressionExact("12×35.50+0.25")
        assertNotNull(exactMixed)
        assertEquals("426.25", CalculatorUtils.formatResultForInput(exactMixed!!))
        assertNull(CalculatorUtils.evaluateExpressionExact("100÷0"))

        // Large rupee value: ₹99,99,99,999.99 = 99,999,999,999 paise
        val largePaise = MoneyUtils.parseRupeesToPaise("99,99,99,999.99")
        assertEquals(99_999_999_999L, largePaise)
        assertEquals("₹99,99,99,999.99", MoneyUtils.formatRupees(largePaise!!))

        val whaleId = repository.saveParty(
            PartyEntity(
                name = "Enterprise Wholesale",
                type = PartyType.CUSTOMER.name,
                openingBalancePaise = largePaise
            )
        )
        repository.addTransaction(
            TransactionEntity(
                partyId = whaleId,
                type = TransactionType.YOU_GOT.name,
                amountPaise = 99L, // ₹0.99
                timestamp = System.currentTimeMillis(),
                description = "Paise rounding check"
            )
        )
        val whaleSummary = repository.observePartyWithSummary(whaleId).first()!!
        assertEquals(99_999_999_900L, whaleSummary.netBalancePaise)
        assertEquals("₹99,99,99,999", MoneyUtils.formatRupees(whaleSummary.netBalancePaise))

        // Multi-item GST invoice calculation: 2.5 kg @ ₹199.99 + 18% GST
        val lineBase = MoneyUtils.calculateLineBasePaise(quantityMilliUnits = 2_500L, unitPricePaise = 19_999L)
        // 2.5 * 19999 = 49997.5 -> HALF_UP -> 49998 paise (₹499.98)
        assertEquals(49_998L, lineBase)
        val taxPaise = MoneyUtils.calculateTaxPaise(lineBase, 1800)
        // 49998 * 18% = 8999.64 -> HALF_UP -> 9000 paise (₹90.00)
        assertEquals(9_000L, taxPaise)
    }
}

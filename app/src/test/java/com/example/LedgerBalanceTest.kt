package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.KhataProDatabase
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceItemEntity
import com.example.data.local.entity.InvoiceStatus
import com.example.data.local.entity.InvoiceType
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.repository.LedgerRepository
import com.example.data.repository.SaveTransactionResult
import com.example.util.MoneyUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LedgerBalanceTest {

    private lateinit var db: KhataProDatabase
    private lateinit var repository: LedgerRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KhataProDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LedgerRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `money parsing and Indian currency formatting are exact integer paise`() {
        assertEquals(12500050L, MoneyUtils.parseRupeesToPaise("1,25,000.50"))
        assertEquals(10000L, MoneyUtils.parseRupeesToPaise("100"))
        assertEquals(99L, MoneyUtils.parseRupeesToPaise("0.99"))
        assertEquals("₹1,25,000.50", MoneyUtils.formatRupees(12500050L))
        assertEquals("₹0", MoneyUtils.formatRupees(0L))
    }

    @Test
    fun `running balances recalculate accurately on historical edit, soft delete, and undo`() = runBlocking {
        // Customer starts with ₹500.00 opening receivable
        val partyId = repository.saveParty(
            PartyEntity(
                name = "Ramesh Kirana",
                phone = "9876543210",
                type = PartyType.CUSTOMER.name,
                openingBalancePaise = 50_000L
            )
        )

        val t1Res = repository.addTransaction(
            TransactionEntity(
                partyId = partyId,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 120_000L, // ₹1,200.00
                timestamp = 1_000_000L,
                description = "Atta & Oil bags",
                paymentMethod = PaymentMethod.CASH.name
            )
        )
        assertTrue(t1Res is SaveTransactionResult.Success)
        val t1Id = (t1Res as SaveTransactionResult.Success).transactionId

        val t2Res = repository.addTransaction(
            TransactionEntity(
                partyId = partyId,
                type = TransactionType.YOU_GOT.name,
                amountPaise = 70_000L, // ₹700.00 partial payment
                timestamp = 2_000_000L,
                description = "UPI settlement",
                paymentMethod = PaymentMethod.UPI.name
            )
        )
        assertTrue(t2Res is SaveTransactionResult.Success)
        val t2Id = (t2Res as SaveTransactionResult.Success).transactionId

        // Verify initial running balances: 500 + 1200 = 1700; 1700 - 700 = 1000
        var ledger = repository.observePartyLedgerWithRunningBalances(partyId).first()
        assertEquals(2, ledger.size)
        assertEquals(170_000L, ledger[0].runningBalancePaise)
        assertEquals(100_000L, ledger[1].runningBalancePaise)

        // Edit historical transaction t1 from ₹1,200 to ₹1,500 -> running balances must become 2000 & 1300
        val editedT1 = ledger[0].transaction.copy(amountPaise = 150_000L)
        val editRes = repository.updateTransaction(editedT1)
        assertTrue(editRes is SaveTransactionResult.Success)

        ledger = repository.observePartyLedgerWithRunningBalances(partyId).first()
        assertEquals(200_000L, ledger[0].runningBalancePaise)
        assertEquals(130_000L, ledger[1].runningBalancePaise)

        val summaryAfterEdit = repository.observePartyWithSummary(partyId).first()!!
        assertEquals(130_000L, summaryAfterEdit.netBalancePaise)

        // Soft delete t2 -> balance jumps back to ₹2,000.00
        repository.softDeleteTransaction(t2Id)
        val summaryAfterDelete = repository.observePartyWithSummary(partyId).first()!!
        assertEquals(200_000L, summaryAfterDelete.netBalancePaise)

        // Undo delete -> balance returns cleanly to ₹1,300.00
        repository.undoDeleteTransaction(t2Id)
        val summaryAfterUndo = repository.observePartyWithSummary(partyId).first()!!
        assertEquals(130_000L, summaryAfterUndo.netBalancePaise)

        // Verify audit trail captured CREATE, UPDATE, DELETE, RESTORE
        val auditLogs = repository.observeRecentAuditLogs().first()
        assertTrue(auditLogs.any { it.entityId == t1Id && it.action == "UPDATE" })
        assertTrue(auditLogs.any { it.entityId == t2Id && it.action == "DELETE" })
        assertTrue(auditLogs.any { it.entityId == t2Id && it.action == "RESTORE" })
    }

    @Test
    fun `credit invoice linked to ledger never creates duplicate entries on edit`() = runBlocking {
        val partyId = repository.saveParty(
            PartyEntity(name = "Sharma Traders", type = PartyType.CUSTOMER.name)
        )

        val invoice = InvoiceEntity(
            invoiceNumber = "INV-0001",
            partyId = partyId,
            partyName = "Sharma Traders",
            invoiceType = InvoiceType.CREDIT_BILL.name,
            isGst = true,
            subtotalPaise = 100_000L,
            taxPaise = 18_000L,
            grandTotalPaise = 118_000L,
            status = InvoiceStatus.UNPAID.name
        )
        val items = listOf(
            InvoiceItemEntity(
                invoiceId = 0L,
                description = "Rice 25kg",
                quantityMilliUnits = 1_000L,
                unitPricePaise = 100_000L,
                taxRateBps = 1800,
                lineTotalPaise = 118_000L
            )
        )

        val savedInvoiceId = repository.saveInvoice(invoice, items, linkUnpaidToLedger = true)
        var txns = repository.observeAllTransactions().first()
        assertEquals(1, txns.size)
        assertEquals(118_000L, txns.first().transaction.amountPaise)

        // Edit the same invoice to ₹236.00 (2 bags) -> must UPDATE the single linked ledger entry, not duplicate
        val updatedInvoice = invoice.copy(
            id = savedInvoiceId,
            subtotalPaise = 200_000L,
            taxPaise = 36_000L,
            grandTotalPaise = 236_000L
        )
        val updatedItems = listOf(
            items.first().copy(
                quantityMilliUnits = 2_000L,
                lineTotalPaise = 236_000L
            )
        )
        repository.saveInvoice(updatedInvoice, updatedItems, linkUnpaidToLedger = true)

        txns = repository.observeAllTransactions().first()
        assertEquals(1, txns.size)
        assertEquals(236_000L, txns.first().transaction.amountPaise)

        val partySummary = repository.observePartyWithSummary(partyId).first()!!
        assertEquals(236_000L, partySummary.netBalancePaise)
    }
}

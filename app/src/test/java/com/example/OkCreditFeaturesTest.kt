package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupRestoreEngine
import com.example.data.local.KhataProDatabase
import com.example.data.local.entity.CashbookEntryEntity
import com.example.data.local.entity.CashbookType
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.repository.LedgerRepository
import com.example.util.BusinessCardTheme
import com.example.util.CalculatorUtils
import com.example.util.CardImageGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OkCreditFeaturesTest {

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

    @Test
    fun `built-in ledger calculator evaluates expressions with proper precedence and rejects division by zero`() {
        assertTrue(CalculatorUtils.isArithmeticExpression("12*35+100"))
        assertFalse(CalculatorUtils.isArithmeticExpression("1250.50"))

        assertEquals(520.0, CalculatorUtils.evaluateExpression("12*35+100")!!, 0.001)
        assertEquals(150.0, CalculatorUtils.evaluateExpression("200÷4+50×2")!!, 0.001)
        assertEquals(180.0, CalculatorUtils.evaluateExpression("(10+20)*6")!!, 0.001)
        assertEquals("520", CalculatorUtils.formatResultForInput(520.0))
        assertEquals("125.5", CalculatorUtils.formatResultForInput(125.50))
        assertNull(CalculatorUtils.evaluateExpression("500/0"))
        assertNull(CalculatorUtils.evaluateExpression("10++*2"))
    }

    @Test
    fun `cashbook entries persist, soft-delete, restore, and round-trip through encrypted backup`() = runBlocking {
        val inId = repository.saveCashbookEntry(
            CashbookEntryEntity(
                type = CashbookType.CASH_IN.name,
                amountPaise = 250_000L, // ₹2,500
                category = "Cash Sale",
                paymentMethod = PaymentMethod.CASH.name,
                description = "Morning counter sales"
            )
        )
        val outId = repository.saveCashbookEntry(
            CashbookEntryEntity(
                type = CashbookType.CASH_OUT.name,
                amountPaise = 65_000L, // ₹650
                category = "Shop Expense",
                paymentMethod = PaymentMethod.CASH.name,
                description = "Tea and transport"
            )
        )

        var active = repository.observeCashbookEntries().first()
        assertEquals(2, active.size)

        repository.softDeleteCashbookEntry(outId)
        active = repository.observeCashbookEntries().first()
        assertEquals(1, active.size)
        assertEquals(inId, active.first().id)

        repository.restoreCashbookEntry(outId)
        active = repository.observeCashbookEntries().first()
        assertEquals(2, active.size)

        // Party due date persistence & backup round-trip
        val dueDate = 1_760_000_000_000L
        val partyId = repository.saveParty(
            PartyEntity(name = "Gupta General Store", phone = "9876543210", type = PartyType.CUSTOMER.name)
        )
        repository.updatePartyNextDueDate(partyId, dueDate)
        assertEquals(dueDate, repository.getPartyById(partyId)?.nextDueDate)

        // Backup -> wipe -> restore verifies Cashbook + nextDueDate preserved
        val payload = backupEngine.createBackupPayload(passphrase = "secret-pin-42")
        db.cashbookDao().deleteAllEntries()
        db.partyDao().deleteAllParties()
        assertEquals(0, repository.observeCashbookEntries().first().size)

        val restore = backupEngine.restoreFromPayload(payload, passphrase = "secret-pin-42")
        assertTrue(restore.success)
        assertEquals(2, repository.observeCashbookEntries().first().size)
        assertEquals(dueDate, repository.getPartyById(partyId)?.nextDueDate)
    }

    @Test
    fun `business visiting card and balance due card bitmaps render crisply with UPI QR`() {
        BusinessCardTheme.entries.forEach { theme ->
            val cardBmp = CardImageGenerator.renderBusinessCardBitmap(
                businessName = "Shree Ganesh Traders",
                tagline = "Wholesale Kirana & Dry Fruits",
                ownerName = "Ramesh Agrawal",
                phone = "9876543210",
                address = "14 Main Market, Jaipur",
                gstin = "08ABCDE1234F1Z5",
                merchantUpiId = "ganeshtraders@okaxis",
                theme = theme
            )
            assertNotNull(cardBmp)
            assertEquals(1080, cardBmp.width)
            assertEquals(620, cardBmp.height)
            cardBmp.recycle()
        }

        val balanceBmp = CardImageGenerator.renderBalanceDueCardBitmap(
            businessName = "Shree Ganesh Traders",
            businessPhone = "9876543210",
            partyName = "Mohan Lal",
            netBalancePaise = 425_000L,
            dueDateMillis = System.currentTimeMillis() + 86_400_000L * 3,
            merchantUpiId = "ganeshtraders@okaxis"
        )
        assertNotNull(balanceBmp)
        assertEquals(1080, balanceBmp.width)
        assertEquals(1080, balanceBmp.height)
        balanceBmp.recycle()
    }
}

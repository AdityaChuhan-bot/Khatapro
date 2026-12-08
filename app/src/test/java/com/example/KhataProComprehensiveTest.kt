package com.example

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppSettings
import com.example.data.local.KhataProDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.local.ThemeMode
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.pdf.PdfReportGenerator
import com.example.data.repository.LedgerRepository
import com.example.data.repository.SaveTransactionResult
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkOnSurface
import com.example.ui.theme.DarkOnSurfaceMuted
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.DarkSecondary
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.EmeraldAccentDark
import com.example.ui.theme.EmeraldAccentLight
import com.example.ui.theme.LightBackground
import com.example.ui.theme.LightBorder
import com.example.ui.theme.LightOnSurface
import com.example.ui.theme.LightOnSurfaceMuted
import com.example.ui.theme.LightSecondary
import com.example.ui.theme.LightSurface
import com.example.ui.theme.LightSurfaceVariant
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PayableRedDark
import com.example.ui.theme.PayableRedLight
import com.example.ui.theme.ReceivableGreenDark
import com.example.ui.theme.ReceivableGreenLight
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KhataProComprehensiveTest {

    @Test
    fun `navy platinum palette matches commercial fintech specification`() {
        // Light theme tokens (Deep Navy, Platinum / Cool Grey, Refined Emerald)
        assertEquals(Color(0xFFF5F7FA), LightBackground)
        assertEquals(Color(0xFFFFFFFF), LightSurface)
        assertEquals(Color(0xFFECEFF4), LightSurfaceVariant)
        assertEquals(Color(0xFF0F1F3D), NavyPrimary)
        assertEquals(Color(0xFF4A5A75), LightSecondary)
        assertEquals(Color(0xFF0D8A62), EmeraldAccentLight)
        assertEquals(Color(0xFF0D1526), LightOnSurface)
        assertEquals(Color(0xFF5B677A), LightOnSurfaceMuted)
        assertEquals(Color(0xFFDFE5EE), LightBorder)
        assertEquals(Color(0xFF0D8A62), ReceivableGreenLight)
        assertEquals(Color(0xFFC83E4D), PayableRedLight)

        // Dark theme tokens (Deep Charcoal-Navy surfaces)
        assertEquals(Color(0xFF0B111C), DarkBackground)
        assertEquals(Color(0xFF131C2B), DarkSurface)
        assertEquals(Color(0xFF1B2638), DarkSurfaceVariant)
        assertEquals(Color(0xFF7AA7E8), DarkPrimary)
        assertEquals(Color(0xFF9AA8BF), DarkSecondary)
        assertEquals(Color(0xFF2AC08C), EmeraldAccentDark)
        assertEquals(Color(0xFFF1F5FA), DarkOnSurface)
        assertEquals(Color(0xFF94A3B8), DarkOnSurfaceMuted)
        assertEquals(Color(0xFF243247), DarkBorder)
        assertEquals(Color(0xFF2AC08C), ReceivableGreenDark)
        assertEquals(Color(0xFFF06D7A), PayableRedDark)
    }

    @Test
    fun `theme preference defaults to follow system and persists across reads`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SettingsDataStore(context)

        // Default must be Follow System
        assertEquals(ThemeMode.SYSTEM, store.settingsFlow.first().themeMode)

        store.updateThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, store.settingsFlow.first().themeMode)

        store.updateThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, store.settingsFlow.first().themeMode)

        store.updateThemeMode(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, store.settingsFlow.first().themeMode)
    }

    @Test
    fun `customers, suppliers, validation, duplicate protection, and persistence survive db restart`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "khatapro_persistence_test_${System.currentTimeMillis()}.db"

        val db1 = Room.databaseBuilder(context, KhataProDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo1 = LedgerRepository(db1)

        val customerId = repo1.saveParty(
            PartyEntity(
                name = "Aarav General Store",
                phone = "9811122233",
                type = PartyType.CUSTOMER.name,
                openingBalancePaise = 25_000L // ₹250 opening receivable
            )
        )
        val supplierId = repo1.saveParty(
            PartyEntity(
                name = "Shree Wholesale Mills",
                phone = "9822233344",
                type = PartyType.SUPPLIER.name,
                openingBalancePaise = -100_000L // ₹1,000 opening payable
            )
        )

        val now = System.currentTimeMillis()

        // Invalid zero/negative amounts must be rejected
        val zeroRes = repo1.addTransaction(
            TransactionEntity(partyId = customerId, type = TransactionType.YOU_GAVE.name, amountPaise = 0L, timestamp = now)
        )
        assertTrue(zeroRes is SaveTransactionResult.ValidationError)

        val negativeRes = repo1.addTransaction(
            TransactionEntity(partyId = customerId, type = TransactionType.YOU_GAVE.name, amountPaise = -500L, timestamp = now)
        )
        assertTrue(negativeRes is SaveTransactionResult.ValidationError)

        // Record valid customer credit + partial payment
        val creditRes = repo1.addTransaction(
            TransactionEntity(
                partyId = customerId,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 75_000L, // ₹750 credit given
                timestamp = now,
                description = "Grocery supply",
                paymentMethod = PaymentMethod.CASH.name
            )
        )
        assertTrue(creditRes is SaveTransactionResult.Success)

        // Accidental rapid duplicate submission within 30s must be detected
        val dupRes = repo1.addTransaction(
            TransactionEntity(
                partyId = customerId,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 75_000L,
                timestamp = now + 5_000L,
                description = "Grocery supply",
                paymentMethod = PaymentMethod.CASH.name
            )
        )
        assertTrue(dupRes is SaveTransactionResult.DuplicateDetected)

        // Record payment received from customer & payment paid to supplier
        val recvRes = repo1.addTransaction(
            TransactionEntity(
                partyId = customerId,
                type = TransactionType.YOU_GOT.name,
                amountPaise = 40_000L, // ₹400 received
                timestamp = now + 10_000L,
                note = "UPI received",
                paymentMethod = PaymentMethod.UPI.name
            )
        )
        assertTrue(recvRes is SaveTransactionResult.Success)

        val paySupplierRes = repo1.addTransaction(
            TransactionEntity(
                partyId = supplierId,
                type = TransactionType.YOU_GAVE.name,
                amountPaise = 30_000L, // ₹300 paid to supplier -> payable drops from ₹1,000 to ₹700
                timestamp = now + 15_000L,
                note = "Part settlement",
                paymentMethod = PaymentMethod.BANK_TRANSFER.name
            )
        )
        assertTrue(paySupplierRes is SaveTransactionResult.Success)

        // Close database completely to simulate app restart
        db1.close()

        val db2 = Room.databaseBuilder(context, KhataProDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo2 = LedgerRepository(db2)

        try {
            val dashboard = repo2.observeDashboardSummary().first()
            // Customer net: 250 + 750 - 400 = ₹600 receivable
            assertEquals(60_000L, dashboard.totalReceivablesPaise)
            // Supplier net: -1000 + 300 = -₹700 -> ₹700 payable
            assertEquals(70_000L, dashboard.totalPayablesPaise)
            assertEquals(-10_000L, dashboard.netPositionPaise)
            assertEquals(3, dashboard.todayTransactionCount)
            assertEquals(40_000L, dashboard.todayReceivedPaise)
            assertEquals(105_000L, dashboard.todayGivenPaise) // 750 + 300

            // Verify full individual customer & supplier ledger snapshots survive restart accurately
            val customerSnapshot = repo2.getPartyLedgerSnapshot(customerId)
            assertNotNull(customerSnapshot)
            assertEquals("Aarav General Store", customerSnapshot!!.first.name)
            assertEquals(2, customerSnapshot.second.size)
            assertEquals(100_000L, customerSnapshot.second[0].runningBalancePaise) // 250 + 750 = 1000
            assertEquals(60_000L, customerSnapshot.second[1].runningBalancePaise)  // 1000 - 400 = 600

            val supplierSnapshot = repo2.getPartyLedgerSnapshot(supplierId)
            assertNotNull(supplierSnapshot)
            assertEquals("Shree Wholesale Mills", supplierSnapshot!!.first.name)
            assertEquals(1, supplierSnapshot.second.size)
            assertEquals(-70_000L, supplierSnapshot.second[0].runningBalancePaise) // -1000 + 300 = -700

            // Verify search/filter over persisted transactions & party ledger
            val allTxns = repo2.observeAllTransactions().first()
            assertEquals(3, allTxns.size)
            assertEquals(1, allTxns.count { it.transaction.description.contains("Grocery", ignoreCase = true) })
            assertEquals(1, allTxns.count { it.partyType == PartyType.SUPPLIER.name })
        } finally {
            db2.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `main activity instantiates cleanly without crashing`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()
        assertNotNull(activity)
        controller.destroy()
    }
}

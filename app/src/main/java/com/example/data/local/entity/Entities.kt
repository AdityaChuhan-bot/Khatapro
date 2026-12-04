package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class PartyType {
    CUSTOMER,
    SUPPLIER
}

enum class TransactionType {
    YOU_GAVE, // Credit given / money paid out (increases net receivable)
    YOU_GOT   // Payment received / credit settled (decreases net receivable)
}

enum class PaymentMethod(val displayName: String) {
    CASH("Cash"),
    UPI("UPI"),
    BANK_TRANSFER("Bank Transfer"),
    CHEQUE("Cheque"),
    CARD("Card"),
    OTHER("Other");

    companion object {
        fun fromString(value: String?): PaymentMethod {
            if (value.isNullOrBlank()) return CASH
            val upper = value.trim().uppercase().replace(" ", "_").replace("-", "_")
            return entries.firstOrNull { it.name == upper || it.displayName.equals(value.trim(), true) }
                ?: when {
                    upper.contains("UPI") || upper.contains("GPAY") || upper.contains("PHONEPE") || upper.contains("PAYTM") -> UPI
                    upper.contains("BANK") || upper.contains("NEFT") || upper.contains("IMPS") || upper.contains("RTGS") -> BANK_TRANSFER
                    upper.contains("CHEQUE") || upper.contains("CHECK") -> CHEQUE
                    upper.contains("CARD") || upper.contains("DEBIT") || upper.contains("CREDIT_CARD") -> CARD
                    upper.contains("CASH") -> CASH
                    else -> OTHER
                }
        }
    }
}

enum class InvoiceType(val displayName: String) {
    CASH_BILL("Cash Bill"),
    CREDIT_BILL("Credit Bill")
}

enum class InvoiceStatus(val displayName: String) {
    PAID("Paid"),
    PARTIAL("Partial"),
    UNPAID("Unpaid")
}

enum class StockMovementType(val displayName: String) {
    PURCHASE("Purchase"),
    SALE("Sale"),
    ADJUSTMENT_IN("Stock In"),
    ADJUSTMENT_OUT("Stock Out")
}

/**
 * Customer or Supplier record.
 * NOTE: Running/outstanding balance is NEVER mutated directly here; it is always derived
 * from openingBalancePaise + all non-deleted TransactionEntity records.
 */
@Entity(
    tableName = "parties",
    indices = [
        Index(value = ["type"]),
        Index(value = ["phone"]),
        Index(value = ["isArchived"]),
        Index(value = ["externalSourceId"])
    ]
)
data class PartyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phone: String = "",
    val type: String = PartyType.CUSTOMER.name,
    val address: String = "",
    val category: String = "General",
    val profileImagePath: String? = null,
    /** Signed paise: >0 means party owes us (You will get); <0 means we owe party (You will give). */
    val openingBalancePaise: Long = 0L,
    val isArchived: Boolean = false,
    val externalSourceId: String? = null,
    val nextDueDate: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Individual ledger entry (YOU_GAVE or YOU_GOT).
 * All money values stored in positive Long paise.
 */
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = PartyEntity::class,
            parentColumns = ["id"],
            childColumns = ["partyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["partyId"]),
        Index(value = ["timestamp"]),
        Index(value = ["type"]),
        Index(value = ["isDeleted"]),
        Index(value = ["linkedInvoiceId"]),
        Index(value = ["externalSourceId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val partyId: Long,
    val type: String, // YOU_GAVE or YOU_GOT
    val amountPaise: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val description: String = "",
    val note: String = "",
    val paymentMethod: String = PaymentMethod.CASH.name,
    val referenceNumber: String = "",
    val attachmentPath: String? = null,
    val dueDate: Long? = null,
    val category: String = "",
    val linkedInvoiceId: Long? = null,
    val externalSourceId: String? = null,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Immutable audit trail of all financial modifications, deletions, restorations, and imports.
 */
@Entity(
    tableName = "audit_logs",
    indices = [
        Index(value = ["entityType", "entityId"]),
        Index(value = ["timestamp"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entityType: String,
    val entityId: Long,
    val action: String, // CREATE, UPDATE, DELETE, RESTORE, IMPORT, BACKUP_RESTORE
    val summary: String,
    val previousSnapshotJson: String = "",
    val newSnapshotJson: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Locally recorded SMS / WhatsApp / Sharesheet communication attempts.
 */
@Entity(
    tableName = "communication_logs",
    indices = [
        Index(value = ["partyId"]),
        Index(value = ["timestamp"])
    ]
)
data class CommunicationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val partyId: Long,
    val partyName: String,
    val channel: String, // SMS_INTENT, WHATSAPP_SHARE, SHARESHEET
    val messageType: String, // REMINDER, CONFIRMATION, RECEIPT, BALANCE_UPDATE, STATEMENT
    val recipientPhone: String,
    val messagePreview: String,
    val status: String, // OPENED_SMS_APP, WHATSAPP_OPENED, SHARESHEET_OPENED, FAILED
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Cash or Credit Invoice (GST and Non-GST supported).
 */
@Entity(
    tableName = "invoices",
    indices = [
        Index(value = ["invoiceNumber"], unique = true),
        Index(value = ["partyId"]),
        Index(value = ["issueDate"])
    ]
)
data class InvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val invoiceNumber: String,
    val partyId: Long?,
    val partyName: String,
    val invoiceType: String = InvoiceType.CREDIT_BILL.name,
    val isGst: Boolean = false,
    val customerGstin: String = "",
    val subtotalPaise: Long = 0L,
    val discountPaise: Long = 0L,
    val taxPaise: Long = 0L,
    val grandTotalPaise: Long = 0L,
    val paidAmountPaise: Long = 0L,
    val status: String = InvoiceStatus.UNPAID.name,
    val notes: String = "",
    val issueDate: Long = System.currentTimeMillis(),
    val dueDate: Long? = null,
    val linkedTransactionId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = InvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["invoiceId"]), Index(value = ["productId"])]
)
data class InvoiceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val invoiceId: Long,
    val productId: Long? = null,
    val description: String,
    /** Quantity stored in milli-units (1000L = 1.000) for exact integer math. */
    val quantityMilliUnits: Long = 1000L,
    val unitPricePaise: Long = 0L,
    /** Tax rate in basis points (e.g., 1800 = 18.00%). */
    val taxRateBps: Int = 0,
    val lineTotalPaise: Long = 0L
)

/**
 * Optional Inventory product catalog.
 */
@Entity(
    tableName = "products",
    indices = [Index(value = ["sku"])]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sku: String = "",
    val unit: String = "pcs",
    val purchasePricePaise: Long = 0L,
    val sellingPricePaise: Long = 0L,
    val availableQtyMilliUnits: Long = 0L,
    val lowStockThresholdMilliUnits: Long = 5000L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "stock_movements",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["productId"]), Index(value = ["timestamp"])]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val productId: Long,
    val movementType: String,
    /** Positive for stock-in, negative for stock-out. */
    val deltaMilliUnits: Long,
    val unitPricePaise: Long = 0L,
    val note: String = "",
    val linkedInvoiceId: Long? = null,
    val timestamp: Long = System.currentTimeMillis()
)

enum class CashbookType(val displayName: String) {
    CASH_IN("Cash In"),
    CASH_OUT("Cash Out")
}

/**
 * Daily Cashbook entry for shop cash-in (sales/receipts) and cash-out (expenses/purchases).
 */
@Entity(
    tableName = "cashbook_entries",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["type"]),
        Index(value = ["isDeleted"])
    ]
)
data class CashbookEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String, // CASH_IN or CASH_OUT
    val amountPaise: Long,
    val category: String = "Cash Sale",
    val paymentMethod: String = PaymentMethod.CASH.name,
    val description: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)


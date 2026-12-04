package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.KhataProDatabase
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.dao.TransactionWithParty
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CashbookEntryEntity
import com.example.data.local.entity.CashbookType
import com.example.data.local.entity.CommunicationLogEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceItemEntity
import com.example.data.local.entity.InvoiceStatus
import com.example.data.local.entity.InvoiceType
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.StockMovementType
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONObject
import kotlin.math.abs

data class LedgerEntryWithRunningBalance(
    val transaction: TransactionEntity,
    val runningBalancePaise: Long
)

data class DashboardSummary(
    val totalReceivablesPaise: Long = 0L,
    val totalPayablesPaise: Long = 0L,
    val netPositionPaise: Long = 0L,
    val todayGivenPaise: Long = 0L,
    val todayReceivedPaise: Long = 0L,
    val todayTransactionCount: Int = 0,
    val monthlyGivenPaise: Long = 0L,
    val monthlyReceivedPaise: Long = 0L,
    val customerOutstandingPaise: Long = 0L,
    val supplierOutstandingPaise: Long = 0L,
    val overdueTransactions: List<TransactionWithParty> = emptyList(),
    val recentTransactions: List<TransactionWithParty> = emptyList(),
    val topOutstandingCustomers: List<PartyWithSummary> = emptyList(),
    val topOutstandingSuppliers: List<PartyWithSummary> = emptyList(),
    val totalActiveCustomers: Int = 0,
    val totalActiveSuppliers: Int = 0
)

data class InvoiceWithItems(
    val invoice: InvoiceEntity,
    val items: List<InvoiceItemEntity>
)

sealed class SaveTransactionResult {
    data class Success(val transactionId: Long) : SaveTransactionResult()
    data class DuplicateDetected(val existingId: Long, val message: String) : SaveTransactionResult()
    data class ValidationError(val message: String) : SaveTransactionResult()
}

class LedgerRepository(private val db: KhataProDatabase) {

    private val partyDao = db.partyDao()
    private val transactionDao = db.transactionDao()
    private val auditLogDao = db.auditLogDao()
    private val commLogDao = db.communicationLogDao()
    private val invoiceDao = db.invoiceDao()
    private val inventoryDao = db.inventoryDao()
    private val cashbookDao = db.cashbookDao()

    fun observeActiveParties(): Flow<List<PartyWithSummary>> =
        partyDao.observePartiesWithSummary(archived = false)

    fun observeArchivedParties(): Flow<List<PartyWithSummary>> =
        partyDao.observePartiesWithSummary(archived = true)

    fun observePartyWithSummary(partyId: Long): Flow<PartyWithSummary?> =
        partyDao.observePartyWithSummary(partyId)

    fun observeAllTransactions(): Flow<List<TransactionWithParty>> =
        transactionDao.observeAllActiveTransactions()

    fun observeTransactionsInRange(fromMillis: Long, toMillis: Long): Flow<List<TransactionWithParty>> =
        transactionDao.observeTransactionsInRange(fromMillis, toMillis)

    fun observeRecentAuditLogs(limit: Int = 200): Flow<List<AuditLogEntity>> =
        auditLogDao.observeRecentLogs(limit)

    fun observeEntityAuditLogs(entityType: String, entityId: Long): Flow<List<AuditLogEntity>> =
        auditLogDao.observeLogsForEntity(entityType, entityId)

    fun observeCommunicationLogs(): Flow<List<CommunicationLogEntity>> =
        commLogDao.observeRecentLogs()

    fun observePartyCommunicationLogs(partyId: Long): Flow<List<CommunicationLogEntity>> =
        commLogDao.observeForParty(partyId)

    fun observeAllInvoices(): Flow<List<InvoiceEntity>> = invoiceDao.observeAllInvoices()
    fun observeAllProducts(): Flow<List<ProductEntity>> = inventoryDao.observeAllProducts()
    fun observeLowStockProducts(): Flow<List<ProductEntity>> = inventoryDao.observeLowStockProducts()
    fun observeRecentStockMovements(): Flow<List<StockMovementEntity>> = inventoryDao.observeRecentMovements()
    fun observeProductMovements(productId: Long): Flow<List<StockMovementEntity>> =
        inventoryDao.observeMovementsForProduct(productId)
    fun observeCashbookEntries(): Flow<List<CashbookEntryEntity>> = cashbookDao.observeActiveEntries()

    fun observePartyLedgerWithRunningBalances(partyId: Long): Flow<List<LedgerEntryWithRunningBalance>> {
        return combine(
            partyDao.observePartyWithSummary(partyId),
            transactionDao.observePartyTransactionsChronological(partyId)
        ) { summary, txns ->
            computeRunningBalances(summary?.party?.openingBalancePaise ?: 0L, txns)
        }
    }

    fun computeRunningBalances(
        openingBalancePaise: Long,
        chronologicalTransactions: List<TransactionEntity>
    ): List<LedgerEntryWithRunningBalance> {
        var running = openingBalancePaise
        return chronologicalTransactions.map { txn ->
            running = if (txn.type == TransactionType.YOU_GAVE.name) {
                running + txn.amountPaise
            } else {
                running - txn.amountPaise
            }
            LedgerEntryWithRunningBalance(transaction = txn, runningBalancePaise = running)
        }
    }

    fun observeDashboardSummary(): Flow<DashboardSummary> {
        return combine(
            partyDao.observePartiesWithSummary(archived = false),
            transactionDao.observeAllActiveTransactions()
        ) { parties, transactions ->
            val now = System.currentTimeMillis()
            val startOfToday = DateUtils.startOfTodayMillis(now)
            val startOfMonth = DateUtils.startOfMonthMillis(now)

            var totalReceivables = 0L
            var totalPayables = 0L
            var customerOutstanding = 0L
            var supplierOutstanding = 0L
            val activeCustomers = mutableListOf<PartyWithSummary>()
            val activeSuppliers = mutableListOf<PartyWithSummary>()

            for (p in parties) {
                val bal = p.netBalancePaise
                if (bal > 0L) totalReceivables += bal
                else if (bal < 0L) totalPayables += abs(bal)

                if (p.party.type == PartyType.CUSTOMER.name) {
                    activeCustomers.add(p)
                    if (bal > 0L) customerOutstanding += bal
                } else {
                    activeSuppliers.add(p)
                    if (bal < 0L) supplierOutstanding += abs(bal)
                }
            }

            var todayGiven = 0L
            var todayReceived = 0L
            var todayCount = 0
            var monthGiven = 0L
            var monthReceived = 0L
            val partyBalances = parties.associate { it.party.id to it.netBalancePaise }
            val overdue = mutableListOf<TransactionWithParty>()

            for (t in transactions) {
                val txn = t.transaction
                if (txn.timestamp >= startOfToday) {
                    todayCount++
                    if (txn.type == TransactionType.YOU_GAVE.name) todayGiven += txn.amountPaise
                    else todayReceived += txn.amountPaise
                }
                if (txn.timestamp >= startOfMonth) {
                    if (txn.type == TransactionType.YOU_GAVE.name) monthGiven += txn.amountPaise
                    else monthReceived += txn.amountPaise
                }
                val due = txn.dueDate
                if (due != null && due < now && txn.type == TransactionType.YOU_GAVE.name) {
                    if ((partyBalances[txn.partyId] ?: 0L) > 0L) overdue.add(t)
                }
            }

            DashboardSummary(
                totalReceivablesPaise = totalReceivables,
                totalPayablesPaise = totalPayables,
                netPositionPaise = totalReceivables - totalPayables,
                todayGivenPaise = todayGiven,
                todayReceivedPaise = todayReceived,
                todayTransactionCount = todayCount,
                monthlyGivenPaise = monthGiven,
                monthlyReceivedPaise = monthReceived,
                customerOutstandingPaise = customerOutstanding,
                supplierOutstandingPaise = supplierOutstanding,
                overdueTransactions = overdue.sortedBy { it.transaction.dueDate ?: Long.MAX_VALUE },
                recentTransactions = transactions.take(15),
                topOutstandingCustomers = activeCustomers
                    .filter { it.netBalancePaise > 0L }
                    .sortedByDescending { it.netBalancePaise }
                    .take(5),
                topOutstandingSuppliers = activeSuppliers
                    .filter { it.netBalancePaise < 0L }
                    .sortedBy { it.netBalancePaise }
                    .take(5),
                totalActiveCustomers = activeCustomers.size,
                totalActiveSuppliers = activeSuppliers.size
            )
        }
    }

    suspend fun saveParty(party: PartyEntity): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        require(party.name.isNotBlank()) { "Party name cannot be empty." }
        if (party.id == 0L) {
            val insertedId = partyDao.insertParty(party.copy(createdAt = now, updatedAt = now))
            auditLogDao.insertLog(
                AuditLogEntity(
                    entityType = "PARTY",
                    entityId = insertedId,
                    action = "CREATE",
                    summary = "Added ${party.type.lowercase()} '${party.name}' (Opening: ${MoneyUtils.formatRupees(party.openingBalancePaise, showSign = true)})",
                    newSnapshotJson = partyToJson(party.copy(id = insertedId))
                )
            )
            insertedId
        } else {
            val existing = partyDao.getPartyById(party.id)
            val updated = party.copy(updatedAt = now)
            partyDao.updateParty(updated)
            auditLogDao.insertLog(
                AuditLogEntity(
                    entityType = "PARTY",
                    entityId = party.id,
                    action = "UPDATE",
                    summary = "Updated '${party.name}' profile / opening balance",
                    previousSnapshotJson = existing?.let { partyToJson(it) } ?: "",
                    newSnapshotJson = partyToJson(updated)
                )
            )
            party.id
        }
    }

    suspend fun setPartyArchived(partyId: Long, archived: Boolean) = db.withTransaction {
        val party = partyDao.getPartyById(partyId) ?: return@withTransaction
        partyDao.setArchived(partyId, archived)
        auditLogDao.insertLog(
            AuditLogEntity(
                entityType = "PARTY",
                entityId = partyId,
                action = if (archived) "ARCHIVE" else "RESTORE",
                summary = "${if (archived) "Archived" else "Restored"} '${party.name}'"
            )
        )
    }

    suspend fun updatePartyNextDueDate(partyId: Long, nextDueDate: Long?) = db.withTransaction {
        val party = partyDao.getPartyById(partyId) ?: return@withTransaction
        partyDao.updateNextDueDate(partyId, nextDueDate)
        val label = nextDueDate?.let { DateUtils.formatShortDate(it) } ?: "Cleared"
        auditLogDao.insertLog(
            AuditLogEntity(
                entityType = "PARTY",
                entityId = partyId,
                action = "UPDATE",
                summary = "Updated collection due date for '${party.name}' to $label"
            )
        )
    }

    suspend fun deleteParty(partyId: Long) = db.withTransaction {
        val party = partyDao.getPartyById(partyId) ?: return@withTransaction
        partyDao.deleteParty(party)
        auditLogDao.insertLog(
            AuditLogEntity(
                entityType = "PARTY",
                entityId = partyId,
                action = "DELETE",
                summary = "Deleted party '${party.name}' and its ledger entries",
                previousSnapshotJson = partyToJson(party)
            )
        )
    }

    suspend fun getPartyById(partyId: Long): PartyEntity? = partyDao.getPartyById(partyId)

    suspend fun getPartyLedgerSnapshot(partyId: Long): Pair<PartyEntity, List<LedgerEntryWithRunningBalance>>? {
        val party = partyDao.getPartyById(partyId) ?: return null
        val txns = transactionDao.getPartyTransactionsChronologicalOnce(partyId)
        return party to computeRunningBalances(party.openingBalancePaise, txns)
    }

    suspend fun addTransaction(
        transaction: TransactionEntity,
        allowDuplicateOverride: Boolean = false
    ): SaveTransactionResult {
        if (transaction.amountPaise <= 0L) {
            return SaveTransactionResult.ValidationError("Amount must be greater than ₹0.")
        }
        if (transaction.timestamp <= 0L) {
            return SaveTransactionResult.ValidationError("Invalid transaction date.")
        }
        return db.withTransaction {
            val party = partyDao.getPartyById(transaction.partyId)
                ?: return@withTransaction SaveTransactionResult.ValidationError("Selected customer/supplier not found.")

            if (!allowDuplicateOverride) {
                val duplicate = transactionDao.findPotentialDuplicate(
                    partyId = transaction.partyId,
                    type = transaction.type,
                    amountPaise = transaction.amountPaise,
                    timestamp = transaction.timestamp,
                    windowMillis = 30_000L
                )
                if (duplicate != null) {
                    return@withTransaction SaveTransactionResult.DuplicateDetected(
                        existingId = duplicate.id,
                        message = "An identical ${if (transaction.type == TransactionType.YOU_GAVE.name) "You Gave" else "You Got"} entry of ${MoneyUtils.formatRupees(transaction.amountPaise)} for ${party.name} was just saved. Save anyway?"
                    )
                }
            }

            val now = System.currentTimeMillis()
            val clean = transaction.copy(id = 0L, createdAt = now, updatedAt = now, isDeleted = false, deletedAt = null)
            val id = transactionDao.insertTransaction(clean)
            auditLogDao.insertLog(
                AuditLogEntity(
                    entityType = "TRANSACTION",
                    entityId = id,
                    action = "CREATE",
                    summary = "${if (clean.type == TransactionType.YOU_GAVE.name) "You Gave" else "You Got"} ${MoneyUtils.formatRupees(clean.amountPaise)} (${clean.paymentMethod}) — ${party.name}",
                    newSnapshotJson = transactionToJson(clean.copy(id = id))
                )
            )
            SaveTransactionResult.Success(id)
        }
    }

    suspend fun updateTransaction(updated: TransactionEntity): SaveTransactionResult {
        if (updated.amountPaise <= 0L) {
            return SaveTransactionResult.ValidationError("Amount must be greater than ₹0.")
        }
        return db.withTransaction {
            val existing = transactionDao.getById(updated.id)
                ?: return@withTransaction SaveTransactionResult.ValidationError("Transaction no longer exists.")
            val party = partyDao.getPartyById(updated.partyId)

            val diffs = mutableListOf<String>()
            if (existing.amountPaise != updated.amountPaise) {
                diffs.add("Amount ${MoneyUtils.formatRupees(existing.amountPaise)} -> ${MoneyUtils.formatRupees(updated.amountPaise)}")
            }
            if (existing.type != updated.type) diffs.add("Type ${existing.type} -> ${updated.type}")
            if (existing.timestamp != updated.timestamp) {
                diffs.add("Date ${DateUtils.formatShortDate(existing.timestamp)} -> ${DateUtils.formatShortDate(updated.timestamp)}")
            }
            if (existing.paymentMethod != updated.paymentMethod) diffs.add("Method ${existing.paymentMethod} -> ${updated.paymentMethod}")
            if (existing.note != updated.note) diffs.add("Note updated")
            if (existing.description != updated.description) diffs.add("Description updated")
            if (existing.referenceNumber != updated.referenceNumber) diffs.add("Reference updated")
            if (existing.dueDate != updated.dueDate) diffs.add("Due date updated")

            val saved = updated.copy(updatedAt = System.currentTimeMillis())
            transactionDao.updateTransaction(saved)

            auditLogDao.insertLog(
                AuditLogEntity(
                    entityType = "TRANSACTION",
                    entityId = saved.id,
                    action = "UPDATE",
                    summary = "${party?.name ?: "Party #${saved.partyId}"}: ${diffs.joinToString("; ").ifBlank { "Updated" }}",
                    previousSnapshotJson = transactionToJson(existing),
                    newSnapshotJson = transactionToJson(saved)
                )
            )
            SaveTransactionResult.Success(saved.id)
        }
    }

    suspend fun softDeleteTransaction(transactionId: Long): TransactionEntity? = db.withTransaction {
        val existing = transactionDao.getById(transactionId) ?: return@withTransaction null
        if (existing.isDeleted) return@withTransaction existing
        val party = partyDao.getPartyById(existing.partyId)
        transactionDao.softDelete(transactionId)
        auditLogDao.insertLog(
            AuditLogEntity(
                entityType = "TRANSACTION",
                entityId = transactionId,
                action = "DELETE",
                summary = "Deleted ${if (existing.type == TransactionType.YOU_GAVE.name) "You Gave" else "You Got"} ${MoneyUtils.formatRupees(existing.amountPaise)} (${party?.name ?: ""})",
                previousSnapshotJson = transactionToJson(existing)
            )
        )
        existing
    }

    suspend fun undoDeleteTransaction(transactionId: Long) = db.withTransaction {
        val existing = transactionDao.getById(transactionId) ?: return@withTransaction
        if (!existing.isDeleted) return@withTransaction
        val party = partyDao.getPartyById(existing.partyId)
        transactionDao.restoreSoftDeleted(transactionId)
        auditLogDao.insertLog(
            AuditLogEntity(
                entityType = "TRANSACTION",
                entityId = transactionId,
                action = "RESTORE",
                summary = "Restored deleted entry ${MoneyUtils.formatRupees(existing.amountPaise)} (${party?.name ?: ""})",
                newSnapshotJson = transactionToJson(existing.copy(isDeleted = false))
            )
        )
    }

    suspend fun getTransactionById(id: Long): TransactionEntity? = transactionDao.getById(id)

    suspend fun recordCommunication(log: CommunicationLogEntity): Long = commLogDao.insertLog(log)

    suspend fun generateNextInvoiceNumber(): String {
        val count = invoiceDao.getInvoiceCount() + 1
        val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        return "INV-$year-${count.toString().padStart(4, '0')}"
    }

    suspend fun getInvoiceWithItems(invoiceId: Long): InvoiceWithItems? {
        val inv = invoiceDao.getInvoiceById(invoiceId) ?: return null
        return InvoiceWithItems(inv, invoiceDao.getItemsForInvoice(invoiceId))
    }

    suspend fun saveInvoice(
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        linkUnpaidToLedger: Boolean,
        deductInventoryOnNewInvoice: Boolean = true
    ): Long = db.withTransaction {
        require(items.isNotEmpty()) { "Invoice must contain at least one item." }

        val computedItems = items.map { item ->
            val base = MoneyUtils.calculateLineBasePaise(item.quantityMilliUnits, item.unitPricePaise)
            val tax = if (invoice.isGst) MoneyUtils.calculateTaxPaise(base, item.taxRateBps) else 0L
            item.copy(lineTotalPaise = base + tax)
        }
        val subtotal = items.sumOf { MoneyUtils.calculateLineBasePaise(it.quantityMilliUnits, it.unitPricePaise) }
        val totalTax = if (invoice.isGst) {
            items.sumOf {
                MoneyUtils.calculateTaxPaise(
                    MoneyUtils.calculateLineBasePaise(it.quantityMilliUnits, it.unitPricePaise),
                    it.taxRateBps
                )
            }
        } else 0L
        val safeDiscount = invoice.discountPaise.coerceIn(0L, subtotal + totalTax)
        val grandTotal = (subtotal + totalTax - safeDiscount).coerceAtLeast(0L)
        val paidClamped = invoice.paidAmountPaise.coerceIn(0L, grandTotal)
        val unpaidPaise = grandTotal - paidClamped
        val status = when {
            paidClamped >= grandTotal -> InvoiceStatus.PAID.name
            paidClamped > 0L -> InvoiceStatus.PARTIAL.name
            else -> InvoiceStatus.UNPAID.name
        }

        val now = System.currentTimeMillis()
        val isNew = invoice.id == 0L
        val existingInvoice = if (!isNew) invoiceDao.getInvoiceById(invoice.id) else null

        val baseToSave = invoice.copy(
            subtotalPaise = subtotal,
            discountPaise = safeDiscount,
            taxPaise = totalTax,
            grandTotalPaise = grandTotal,
            paidAmountPaise = paidClamped,
            status = status,
            updatedAt = now,
            createdAt = existingInvoice?.createdAt ?: now
        )

        val invoiceId = if (isNew) {
            invoiceDao.insertInvoice(baseToSave)
        } else {
            invoiceDao.updateInvoice(baseToSave)
            invoiceDao.deleteItemsForInvoice(invoice.id)
            invoice.id
        }

        invoiceDao.insertItems(computedItems.map { it.copy(id = 0L, invoiceId = invoiceId) })

        val partyId = baseToSave.partyId
        val existingLinkedTxn = existingInvoice?.linkedTransactionId?.let { transactionDao.getById(it) }
            ?: transactionDao.getByLinkedInvoiceId(invoiceId)

        var finalLinkedTxnId = existingLinkedTxn?.id

        if (linkUnpaidToLedger && partyId != null && baseToSave.invoiceType == InvoiceType.CREDIT_BILL.name && unpaidPaise > 0L) {
            if (existingLinkedTxn != null) {
                val updatedTxn = existingLinkedTxn.copy(
                    partyId = partyId,
                    type = TransactionType.YOU_GAVE.name,
                    amountPaise = unpaidPaise,
                    timestamp = baseToSave.issueDate,
                    description = "Credit Invoice ${baseToSave.invoiceNumber}",
                    note = baseToSave.notes.ifBlank { "Auto-linked from Invoice ${baseToSave.invoiceNumber}" },
                    referenceNumber = baseToSave.invoiceNumber,
                    dueDate = baseToSave.dueDate,
                    linkedInvoiceId = invoiceId,
                    isDeleted = false,
                    deletedAt = null,
                    updatedAt = now
                )
                transactionDao.updateTransaction(updatedTxn)
                finalLinkedTxnId = updatedTxn.id
            } else {
                finalLinkedTxnId = transactionDao.insertTransaction(
                    TransactionEntity(
                        partyId = partyId,
                        type = TransactionType.YOU_GAVE.name,
                        amountPaise = unpaidPaise,
                        timestamp = baseToSave.issueDate,
                        description = "Credit Invoice ${baseToSave.invoiceNumber}",
                        note = baseToSave.notes.ifBlank { "Auto-linked from Invoice ${baseToSave.invoiceNumber}" },
                        paymentMethod = PaymentMethod.OTHER.name,
                        referenceNumber = baseToSave.invoiceNumber,
                        dueDate = baseToSave.dueDate,
                        category = "Invoice",
                        linkedInvoiceId = invoiceId,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        } else if (existingLinkedTxn != null && (!linkUnpaidToLedger || unpaidPaise == 0L)) {
            transactionDao.softDelete(existingLinkedTxn.id, now)
            finalLinkedTxnId = null
        }

        if (finalLinkedTxnId != baseToSave.linkedTransactionId) {
            invoiceDao.updateInvoice(baseToSave.copy(id = invoiceId, linkedTransactionId = finalLinkedTxnId))
        }

        if (isNew && deductInventoryOnNewInvoice) {
            for (item in computedItems) {
                val prodId = item.productId ?: continue
                val product = inventoryDao.getProductById(prodId) ?: continue
                val newQty = (product.availableQtyMilliUnits - item.quantityMilliUnits).coerceAtLeast(0L)
                inventoryDao.updateProduct(product.copy(availableQtyMilliUnits = newQty, updatedAt = now))
                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = prodId,
                        movementType = StockMovementType.SALE.name,
                        deltaMilliUnits = -item.quantityMilliUnits,
                        unitPricePaise = item.unitPricePaise,
                        note = "Sold via Invoice ${baseToSave.invoiceNumber}",
                        linkedInvoiceId = invoiceId,
                        timestamp = now
                    )
                )
            }
        }

        auditLogDao.insertLog(
            AuditLogEntity(
                entityType = "INVOICE",
                entityId = invoiceId,
                action = if (isNew) "CREATE" else "UPDATE",
                summary = "${if (isNew) "Created" else "Updated"} ${baseToSave.invoiceNumber} (${baseToSave.partyName}) — ${MoneyUtils.formatRupees(grandTotal)} [$status]"
            )
        )
        invoiceId
    }

    suspend fun deleteInvoice(invoiceId: Long) = db.withTransaction {
        val inv = invoiceDao.getInvoiceById(invoiceId) ?: return@withTransaction
        inv.linkedTransactionId?.let { transactionDao.softDelete(it) }
        invoiceDao.deleteInvoiceById(invoiceId)
        auditLogDao.insertLog(
            AuditLogEntity(
                entityType = "INVOICE",
                entityId = invoiceId,
                action = "DELETE",
                summary = "Deleted invoice ${inv.invoiceNumber}"
            )
        )
    }

    suspend fun saveProduct(product: ProductEntity): Long = db.withTransaction {
        require(product.name.isNotBlank()) { "Product name cannot be empty." }
        val now = System.currentTimeMillis()
        if (product.id == 0L) {
            val id = inventoryDao.insertProduct(product.copy(createdAt = now, updatedAt = now))
            if (product.availableQtyMilliUnits > 0L) {
                inventoryDao.insertMovement(
                    StockMovementEntity(
                        productId = id,
                        movementType = StockMovementType.ADJUSTMENT_IN.name,
                        deltaMilliUnits = product.availableQtyMilliUnits,
                        unitPricePaise = product.purchasePricePaise,
                        note = "Opening stock",
                        timestamp = now
                    )
                )
            }
            id
        } else {
            inventoryDao.updateProduct(product.copy(updatedAt = now))
            product.id
        }
    }

    suspend fun adjustStock(
        productId: Long,
        movementType: StockMovementType,
        quantityMilliUnits: Long,
        unitPricePaise: Long,
        note: String
    ) = db.withTransaction {
        require(quantityMilliUnits > 0L) { "Quantity must be greater than zero." }
        val product = inventoryDao.getProductById(productId) ?: return@withTransaction
        val signedDelta = when (movementType) {
            StockMovementType.PURCHASE, StockMovementType.ADJUSTMENT_IN -> quantityMilliUnits
            StockMovementType.SALE, StockMovementType.ADJUSTMENT_OUT -> -quantityMilliUnits
        }
        val newQty = (product.availableQtyMilliUnits + signedDelta).coerceAtLeast(0L)
        val now = System.currentTimeMillis()
        inventoryDao.updateProduct(product.copy(availableQtyMilliUnits = newQty, updatedAt = now))
        inventoryDao.insertMovement(
            StockMovementEntity(
                productId = productId,
                movementType = movementType.name,
                deltaMilliUnits = signedDelta,
                unitPricePaise = unitPricePaise,
                note = note.trim(),
                timestamp = now
            )
        )
    }

    suspend fun deleteProduct(productId: Long) = db.withTransaction {
        inventoryDao.deleteProductById(productId)
    }

    suspend fun saveCashbookEntry(entry: CashbookEntryEntity): Long = db.withTransaction {
        require(entry.amountPaise > 0L) { "Amount must be greater than ₹0." }
        val now = System.currentTimeMillis()
        if (entry.id == 0L) {
            val id = cashbookDao.insertEntry(entry.copy(createdAt = now, updatedAt = now, isDeleted = false))
            auditLogDao.insertLog(
                AuditLogEntity(
                    entityType = "CASHBOOK",
                    entityId = id,
                    action = "CREATE",
                    summary = "${if (entry.type == CashbookType.CASH_IN.name) "Cash In" else "Cash Out"} ${MoneyUtils.formatRupees(entry.amountPaise)} (${entry.category})"
                )
            )
            id
        } else {
            cashbookDao.updateEntry(entry.copy(updatedAt = now))
            auditLogDao.insertLog(
                AuditLogEntity(
                    entityType = "CASHBOOK",
                    entityId = entry.id,
                    action = "UPDATE",
                    summary = "Updated Cashbook ${MoneyUtils.formatRupees(entry.amountPaise)} (${entry.category})"
                )
            )
            entry.id
        }
    }

    suspend fun softDeleteCashbookEntry(entryId: Long): CashbookEntryEntity? = db.withTransaction {
        val existing = cashbookDao.getById(entryId) ?: return@withTransaction null
        if (existing.isDeleted) return@withTransaction existing
        cashbookDao.softDeleteEntry(entryId)
        auditLogDao.insertLog(
            AuditLogEntity(
                entityType = "CASHBOOK",
                entityId = entryId,
                action = "DELETE",
                summary = "Deleted Cashbook ${MoneyUtils.formatRupees(existing.amountPaise)} (${existing.category})"
            )
        )
        existing
    }

    suspend fun restoreCashbookEntry(entryId: Long) = db.withTransaction {
        val existing = cashbookDao.getById(entryId) ?: return@withTransaction
        if (!existing.isDeleted) return@withTransaction
        cashbookDao.restoreEntry(entryId)
        auditLogDao.insertLog(
            AuditLogEntity(
                entityType = "CASHBOOK",
                entityId = entryId,
                action = "RESTORE",
                summary = "Restored Cashbook ${MoneyUtils.formatRupees(existing.amountPaise)}"
            )
        )
    }

    private fun partyToJson(p: PartyEntity): String = JSONObject().apply {
        put("id", p.id); put("name", p.name); put("phone", p.phone)
        put("type", p.type); put("openingBalancePaise", p.openingBalancePaise)
        put("category", p.category); put("isArchived", p.isArchived)
    }.toString()

    private fun transactionToJson(t: TransactionEntity): String = JSONObject().apply {
        put("id", t.id); put("partyId", t.partyId); put("type", t.type)
        put("amountPaise", t.amountPaise); put("timestamp", t.timestamp)
        put("description", t.description); put("note", t.note)
        put("paymentMethod", t.paymentMethod); put("referenceNumber", t.referenceNumber)
        put("dueDate", t.dueDate ?: JSONObject.NULL)
    }.toString()
}

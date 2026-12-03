package com.example.data.repository

import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.dao.TransactionWithParty
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceItemEntity
import com.example.data.local.entity.TransactionEntity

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

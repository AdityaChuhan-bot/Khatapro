package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KhataProApp
import com.example.data.backup.BackupVerificationResult
import com.example.data.backup.LocalBackupSnapshot
import com.example.data.backup.RestoreResult
import com.example.data.importengine.BackupInspectionReport
import com.example.data.importengine.DuplicatePolicy
import com.example.data.importengine.ImportExecutionSummary
import com.example.data.local.AppSettings
import com.example.data.local.ThemeMode
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.dao.TransactionWithParty
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CashbookEntryEntity
import com.example.data.local.entity.CommunicationLogEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceItemEntity
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.StockMovementType
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.repository.DashboardSummary
import com.example.data.repository.InvoiceWithItems
import com.example.data.repository.LedgerEntryWithRunningBalance
import com.example.data.repository.SaveTransactionResult
import com.example.ui.i18n.AppLanguage
import com.example.util.AttachmentStorage
import com.example.util.CryptoUtils
import com.example.util.UpiAndQrUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class UndoableDeleteEvent(
    val transactionId: Long,
    val message: String
)

data class ImportWizardUiState(
    val isInspecting: Boolean = false,
    val isImporting: Boolean = false,
    val selectedFiles: List<Pair<Uri, String>> = emptyList(),
    val selectedUri: Uri? = null,
    val selectedFileName: String = "",
    val inspectionReport: BackupInspectionReport? = null,
    val duplicatePolicy: DuplicatePolicy = DuplicatePolicy.SKIP_DUPLICATES,
    val executionSummary: ImportExecutionSummary? = null
)

class KhataProViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as KhataProApp
    val repository = app.ledgerRepository
    val settingsStore = app.settingsDataStore
    val importEngine = app.importEngine
    val backupEngine = app.backupEngine
    val pdfGenerator = app.pdfGenerator

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val dashboard: StateFlow<DashboardSummary> = repository.observeDashboardSummary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardSummary())

    val activeParties: StateFlow<List<PartyWithSummary>> = repository.observeActiveParties()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val archivedParties: StateFlow<List<PartyWithSummary>> = repository.observeArchivedParties()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTransactions: StateFlow<List<TransactionWithParty>> = repository.observeAllTransactions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allInvoices: StateFlow<List<InvoiceEntity>> = repository.observeAllInvoices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allProducts: StateFlow<List<ProductEntity>> = repository.observeAllProducts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val lowStockProducts: StateFlow<List<ProductEntity>> = repository.observeLowStockProducts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentAuditLogs: StateFlow<List<AuditLogEntity>> = repository.observeRecentAuditLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val communicationLogs: StateFlow<List<CommunicationLogEntity>> = repository.observeCommunicationLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentStockMovements: StateFlow<List<StockMovementEntity>> = repository.observeRecentStockMovements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cashbookEntries: StateFlow<List<CashbookEntryEntity>> = repository.observeCashbookEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val uiMessage: SharedFlow<String> = _uiMessage.asSharedFlow()

    private val _undoDeleteEvent = MutableSharedFlow<UndoableDeleteEvent>(extraBufferCapacity = 2)
    val undoDeleteEvent: SharedFlow<UndoableDeleteEvent> = _undoDeleteEvent.asSharedFlow()

    private val _importState = MutableStateFlow(ImportWizardUiState())
    val importState: StateFlow<ImportWizardUiState> = _importState.asStateFlow()

    private val _localBackups = MutableStateFlow<List<LocalBackupSnapshot>>(emptyList())
    val localBackups: StateFlow<List<LocalBackupSnapshot>> = _localBackups.asStateFlow()

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    init {
        refreshLocalBackups()
    }

    fun emitMessage(message: String) {
        _uiMessage.tryEmit(message)
    }

    fun markUnlocked() {
        _isUnlocked.value = true
    }

    fun lockApp() {
        _isUnlocked.value = false
    }

    // -------------------------------------------------------------------------
    // PARTY & LEDGER
    // -------------------------------------------------------------------------

    fun observePartySummary(partyId: Long): Flow<PartyWithSummary?> =
        repository.observePartyWithSummary(partyId)

    fun observePartyLedger(partyId: Long): Flow<List<LedgerEntryWithRunningBalance>> =
        repository.observePartyLedgerWithRunningBalances(partyId)

    fun observeEntityAuditLogs(entityType: String, entityId: Long): Flow<List<AuditLogEntity>> =
        repository.observeEntityAuditLogs(entityType, entityId)

    fun saveParty(party: PartyEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repository.saveParty(party) }
                .onSuccess { id ->
                    emitMessage(if (party.id == 0L) "Added ${party.name}" else "Updated ${party.name}")
                    onSaved(id)
                }
                .onFailure { emitMessage(it.message ?: "Failed to save contact") }
        }
    }

    fun setPartyArchived(partyId: Long, archived: Boolean) {
        viewModelScope.launch {
            repository.setPartyArchived(partyId, archived)
            emitMessage(if (archived) "Account archived" else "Account restored")
        }
    }

    fun deleteParty(partyId: Long, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteParty(partyId)
            emitMessage("Account deleted")
            onDeleted()
        }
    }

    fun updatePartyNextDueDate(partyId: Long, nextDueDate: Long?) {
        viewModelScope.launch {
            repository.updatePartyNextDueDate(partyId, nextDueDate)
            emitMessage(if (nextDueDate != null) "Collection due date set" else "Collection due date cleared")
        }
    }

    /**
     * Settles an account's outstanding balance cleanly to ₹0 (no money receivable or payable)
     * by recording a balancing settlement transaction while preserving complete ledger history.
     */
    fun settlePartyAccount(
        partyId: Long,
        currentNetBalancePaise: Long,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        note: String = "",
        onSettled: () -> Unit = {}
    ) {
        viewModelScope.launch {
            if (currentNetBalancePaise == 0L) {
                emitMessage("Account is already settled (₹0)")
                return@launch
            }
            val balancingType = if (currentNetBalancePaise > 0L) {
                TransactionType.YOU_GOT
            } else {
                TransactionType.YOU_GAVE
            }
            val balancingAmount = kotlin.math.abs(currentNetBalancePaise)
            val now = System.currentTimeMillis()
            val result = repository.addTransaction(
                transaction = TransactionEntity(
                    partyId = partyId,
                    type = balancingType.name,
                    amountPaise = balancingAmount,
                    timestamp = now,
                    description = "Account Settled",
                    note = note.trim().ifBlank { "Full settlement — no money receivable or payable" },
                    paymentMethod = paymentMethod.name,
                    category = "Settlement",
                    createdAt = now,
                    updatedAt = now
                ),
                allowDuplicateOverride = true
            )
            if (result is SaveTransactionResult.Success) {
                repository.updatePartyNextDueDate(partyId, null)
                emitMessage("Account settled — balance is now ₹0")
                onSettled()
            } else if (result is SaveTransactionResult.ValidationError) {
                emitMessage(result.message)
            }
        }
    }

    fun saveTransaction(
        transaction: TransactionEntity,
        allowDuplicateOverride: Boolean = false,
        onResult: (SaveTransactionResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = if (transaction.id == 0L) {
                repository.addTransaction(transaction, allowDuplicateOverride)
            } else {
                repository.updateTransaction(transaction)
            }
            if (result is SaveTransactionResult.Success) {
                emitMessage(if (transaction.id == 0L) "Entry saved" else "Entry updated & balances recalculated")
            }
            onResult(result)
        }
    }

    fun deleteTransactionWithUndo(transactionId: Long) {
        viewModelScope.launch {
            val deleted = repository.softDeleteTransaction(transactionId)
            if (deleted != null) {
                _undoDeleteEvent.tryEmit(
                    UndoableDeleteEvent(
                        transactionId = deleted.id,
                        message = "Entry deleted & balances updated"
                    )
                )
            }
        }
    }

    fun undoDeleteTransaction(transactionId: Long) {
        viewModelScope.launch {
            repository.undoDeleteTransaction(transactionId)
            emitMessage("Deleted entry restored")
        }
    }

    fun recordCommunication(log: CommunicationLogEntity) {
        viewModelScope.launch {
            repository.recordCommunication(log)
        }
    }

    // -------------------------------------------------------------------------
    // INVOICES & INVENTORY
    // -------------------------------------------------------------------------

    suspend fun generateNextInvoiceNumber(): String = repository.generateNextInvoiceNumber()

    suspend fun getInvoiceWithItems(invoiceId: Long): InvoiceWithItems? =
        repository.getInvoiceWithItems(invoiceId)

    fun saveInvoice(
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>,
        linkToLedger: Boolean,
        onSaved: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching { repository.saveInvoice(invoice, items, linkToLedger) }
                .onSuccess { id ->
                    emitMessage("Invoice ${invoice.invoiceNumber} saved")
                    onSaved(id)
                }
                .onFailure { emitMessage(it.message ?: "Failed to save invoice") }
        }
    }

    fun deleteInvoice(invoiceId: Long) {
        viewModelScope.launch {
            repository.deleteInvoice(invoiceId)
            emitMessage("Invoice deleted")
        }
    }

    fun saveProduct(product: ProductEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repository.saveProduct(product) }
                .onSuccess {
                    emitMessage("Product '${product.name}' saved")
                    onSaved()
                }
                .onFailure { emitMessage(it.message ?: "Failed to save product") }
        }
    }

    fun adjustStock(
        productId: Long,
        movementType: StockMovementType,
        qtyMilliUnits: Long,
        unitPricePaise: Long,
        note: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching { repository.adjustStock(productId, movementType, qtyMilliUnits, unitPricePaise, note) }
                .onSuccess {
                    emitMessage("Stock updated")
                    onDone()
                }
                .onFailure { emitMessage(it.message ?: "Stock adjustment failed") }
        }
    }

    fun deleteProduct(productId: Long) {
        viewModelScope.launch {
            repository.deleteProduct(productId)
            emitMessage("Product removed")
        }
    }

    // -------------------------------------------------------------------------
    // DAILY CASHBOOK
    // -------------------------------------------------------------------------

    fun saveCashbookEntry(entry: CashbookEntryEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repository.saveCashbookEntry(entry) }
                .onSuccess {
                    emitMessage(if (entry.id == 0L) "Cashbook entry saved" else "Cashbook entry updated")
                    onSaved()
                }
                .onFailure { emitMessage(it.message ?: "Failed to save cashbook entry") }
        }
    }

    fun deleteCashbookEntry(entryId: Long, onDeleted: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val deleted = repository.softDeleteCashbookEntry(entryId)
            if (deleted != null) {
                onDeleted(deleted.id)
            }
        }
    }

    fun restoreCashbookEntry(entryId: Long) {
        viewModelScope.launch {
            repository.restoreCashbookEntry(entryId)
            emitMessage("Cashbook entry restored")
        }
    }

    fun exportCashbookCsv(fromMillis: Long? = null, toMillis: Long? = null, onFileReady: (File) -> Unit) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    backupEngine.exportCashbookToCsvFile(fromMillis, toMillis)
                }
            }.onSuccess(onFileReady)
                .onFailure { emitMessage("Cashbook CSV export failed: ${it.message}") }
        }
    }

    // -------------------------------------------------------------------------
    // OKCREDIT & MULTI-FORMAT IMPORT WIZARD
    // -------------------------------------------------------------------------

    fun resetImportWizard() {
        _importState.value = ImportWizardUiState()
    }

    fun inspectBackupUri(uri: Uri, displayName: String, passphrase: String? = null) {
        inspectBackupUris(listOf(uri to displayName), append = false, passphrase = passphrase)
    }

    fun inspectBackupUris(
        files: List<Pair<Uri, String>>,
        append: Boolean = false,
        passphrase: String? = null
    ) {
        val mergedSelection = if (append) {
            val existing = _importState.value.selectedFiles
            val existingUris = existing.map { it.first }.toSet()
            existing + files.filter { it.first !in existingUris }
        } else {
            files.distinctBy { it.first }
        }
        if (mergedSelection.isEmpty()) return

        val label = if (mergedSelection.size == 1) {
            mergedSelection.first().second
        } else {
            "${mergedSelection.size} files selected"
        }

        viewModelScope.launch {
            _importState.value = _importState.value.copy(
                isInspecting = true,
                selectedFiles = mergedSelection,
                selectedUri = mergedSelection.first().first,
                selectedFileName = label,
                executionSummary = null
            )
            val report = withContext(Dispatchers.IO) {
                importEngine.inspectUris(mergedSelection, passphrase)
            }
            _importState.value = _importState.value.copy(
                isInspecting = false,
                inspectionReport = report
            )
        }
    }

    fun removeSelectedImportFile(uri: Uri) {
        val remaining = _importState.value.selectedFiles.filterNot { it.first == uri }
        if (remaining.isEmpty()) {
            resetImportWizard()
        } else {
            inspectBackupUris(remaining, append = false, passphrase = null)
        }
    }

    fun updateImportDuplicatePolicy(policy: DuplicatePolicy) {
        _importState.value = _importState.value.copy(duplicatePolicy = policy)
    }

    fun confirmAndExecuteImport() {
        val current = _importState.value
        val report = current.inspectionReport ?: return
        viewModelScope.launch {
            _importState.value = current.copy(isImporting = true)
            val summary = withContext(Dispatchers.IO) {
                importEngine.executeImport(report, current.duplicatePolicy)
            }
            _importState.value = _importState.value.copy(
                isImporting = false,
                executionSummary = summary
            )
            if (summary.success) {
                emitMessage("Imported ${summary.partiesImported} parties & ${summary.transactionsImported} entries")
            } else {
                emitMessage(summary.errorMessage ?: "Import failed and was rolled back")
            }
        }
    }

    // -------------------------------------------------------------------------
    // BACKUP, RESTORE & EXPORTS
    // -------------------------------------------------------------------------

    fun refreshLocalBackups() {
        viewModelScope.launch(Dispatchers.IO) {
            _localBackups.value = backupEngine.listLocalBackups()
        }
    }

    fun createLocalBackup(passphrase: String? = null, onCreated: (File) -> Unit = {}) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    backupEngine.createLocalBackupFile(isAuto = false, passphrase = passphrase)
                }
            }.onSuccess { file ->
                refreshLocalBackups()
                emitMessage("Local backup created: ${file.name}")
                onCreated(file)
            }.onFailure {
                emitMessage(it.message ?: "Backup failed")
            }
        }
    }

    fun exportBackupToUri(uri: Uri, passphrase: String? = null) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { backupEngine.writeBackupToUri(uri, passphrase) }
            emitMessage(if (ok) "Backup exported successfully" else "Failed to write backup file")
        }
    }

    fun verifyBackupText(rawText: String, passphrase: String? = null): BackupVerificationResult =
        backupEngine.verifyBackupPayload(rawText, passphrase)

    fun restoreBackupPayload(rawText: String, passphrase: String? = null, onDone: (RestoreResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                backupEngine.restoreFromPayload(rawText, passphrase)
            }
            emitMessage(result.message)
            onDone(result)
        }
    }

    fun exportCsv(fromMillis: Long? = null, toMillis: Long? = null, partyId: Long? = null, onFileReady: (File) -> Unit) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    backupEngine.exportLedgerToCsvFile(fromMillis, toMillis, partyId)
                }
            }.onSuccess(onFileReady)
                .onFailure { emitMessage("CSV export failed: ${it.message}") }
        }
    }

    fun generatePartyStatementPdf(partyId: Long, fromMillis: Long? = null, toMillis: Long? = null, onFileReady: (File) -> Unit) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val snapshot = repository.getPartyLedgerSnapshot(partyId)
                        ?: error("Party not found")
                    pdfGenerator.generatePartyStatementPdf(
                        settings = settings.value,
                        party = snapshot.first,
                        entries = snapshot.second,
                        fromMillis = fromMillis,
                        toMillis = toMillis
                    )
                }
            }.onSuccess(onFileReady)
                .onFailure { emitMessage("PDF generation failed: ${it.message}") }
        }
    }

    fun generateBusinessReportPdf(
        title: String,
        periodLabel: String,
        txns: List<TransactionWithParty>,
        onFileReady: (File) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    pdfGenerator.generateBusinessReportPdf(settings.value, title, periodLabel, txns)
                }
            }.onSuccess(onFileReady)
                .onFailure { emitMessage("Report PDF failed: ${it.message}") }
        }
    }

    fun generateInvoicePdf(invoiceId: Long, onFileReady: (File) -> Unit) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val full = repository.getInvoiceWithItems(invoiceId) ?: error("Invoice not found")
                    pdfGenerator.generateInvoicePdf(settings.value, full.invoice, full.items)
                }
            }.onSuccess(onFileReady)
                .onFailure { emitMessage("Invoice PDF failed: ${it.message}") }
        }
    }

    // -------------------------------------------------------------------------
    // SETTINGS & SECURITY
    // -------------------------------------------------------------------------

    fun updateBusinessProfile(
        businessName: String,
        ownerName: String,
        phone: String,
        address: String,
        gstin: String,
        merchantUpiId: String
    ) {
        viewModelScope.launch {
            settingsStore.updateBusinessProfile(businessName, ownerName, phone, address, gstin, merchantUpiId)
            emitMessage("Business profile saved")
        }
    }

    fun uploadCustomBusinessQr(
        uri: Uri,
        onResult: (savedPath: String?, detectedUpiId: String?, detectedName: String?) -> Unit = { _, _, _ -> }
    ) {
        viewModelScope.launch {
            val (savedPath, decoded) = withContext(Dispatchers.IO) {
                val path = AttachmentStorage.copyUriToInternalStorage(app, uri, "merchant_qr")
                val qrInfo = UpiAndQrUtils.decodeUpiQrFromUri(app, uri)
                path to qrInfo
            }
            if (savedPath == null) {
                emitMessage("Could not save selected QR image")
                onResult(null, null, null)
                return@launch
            }
            settingsStore.updateCustomQrAndUpi(
                qrImagePath = savedPath,
                detectedUpiId = decoded?.upiId,
                detectedMerchantName = decoded?.merchantName
            )
            val msg = if (!decoded?.upiId.isNullOrBlank()) {
                "Business QR saved & UPI ID detected: ${decoded?.upiId}"
            } else {
                "Business QR saved. No UPI ID found inside QR — you can enter it manually below."
            }
            emitMessage(msg)
            onResult(savedPath, decoded?.upiId, decoded?.merchantName)
        }
    }

    fun removeCustomBusinessQr() {
        viewModelScope.launch {
            val oldPath = settings.value.customQrImagePath
            settingsStore.clearCustomQrImage()
            if (oldPath.isNotBlank()) {
                withContext(Dispatchers.IO) { runCatching { File(oldPath).delete() } }
            }
            emitMessage("Custom business QR removed")
        }
    }

    fun updateLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsStore.updateLanguage(language) }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.updateThemeMode(mode) }
    }

    fun setPin(newPin: String) {
        viewModelScope.launch {
            val (hash, salt) = CryptoUtils.hashPin(newPin)
            settingsStore.setPinHash(hash, salt)
            _isUnlocked.value = true
            emitMessage("App PIN enabled")
        }
    }

    fun disablePin() {
        viewModelScope.launch {
            settingsStore.clearPin()
            emitMessage("App PIN disabled")
        }
    }

    fun verifyPin(candidate: String): Boolean {
        val s = settings.value
        val ok = CryptoUtils.verifyPin(candidate, s.pinHash, s.pinSalt)
        if (ok) _isUnlocked.value = true
        return ok
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setBiometricEnabled(enabled) }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoBackupEnabled(enabled) }
    }

    fun setAutoSmsOnPaymentEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoSmsOnPaymentEnabled(enabled) }
    }

    fun setAutoWhatsAppOnPaymentEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoWhatsAppOnPaymentEnabled(enabled) }
    }

    fun updateMessageTemplates(reminder: String, receipt: String) {
        viewModelScope.launch {
            settingsStore.updateMessageTemplates(reminder, receipt)
            emitMessage("Message templates saved")
        }
    }
}

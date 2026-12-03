package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.KhataProApp
import com.example.data.backup.BackupVerificationResult
import com.example.data.importengine.BackupInspectionReport
import com.example.data.importengine.DuplicatePolicy
import com.example.data.local.AppSettings
import com.example.data.local.ThemeMode
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.dao.TransactionWithParty
import com.example.data.local.entity.*
import com.example.data.repository.DashboardSummary
import com.example.data.repository.LedgerRepository
import com.example.data.repository.SaveTransactionResult
import com.example.ui.i18n.AppLanguage
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import com.example.util.UpiAndQrUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

private enum class AppTab(val label: String) { HOME("Home"), CUSTOMERS("Customers"), TRANSACTIONS("Transactions"), REPORTS("Reports"), SETTINGS("Settings") }

class KhataProViewModel(app: Application) : AndroidViewModel(app) {
    private val services = app as KhataProApp
    private val repo: LedgerRepository = services.ledger
    val parties = repo.observeActiveParties().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val transactions = repo.observeAllTransactions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val invoices = repo.observeAllInvoices().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val products = repo.observeAllProducts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val dashboard = repo.observeDashboardSummary().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardSummary())
    val settings = services.settings.settingsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    fun saveParty(value: PartyEntity, done: (Result<Long>) -> Unit) = viewModelScope.launch { done(runCatching { repo.saveParty(value) }) }
    fun archiveParty(id: Long, done: () -> Unit) = viewModelScope.launch { repo.setPartyArchived(id, true); done() }
    fun saveTxn(value: TransactionEntity, force: Boolean = false, done: (SaveTransactionResult) -> Unit) = viewModelScope.launch {
        done(if (value.id == 0L) repo.addTransaction(value, force) else repo.updateTransaction(value))
    }
    fun deleteTxn(id: Long, done: () -> Unit) = viewModelScope.launch { repo.softDeleteTransaction(id); done() }
    fun undoDeleted(id: Long, done: () -> Unit) = viewModelScope.launch { repo.undoDeleteTransaction(id); done() }
    fun saveProfile(n: String, o: String, p: String, a: String, g: String, u: String, done: () -> Unit) = viewModelScope.launch {
        services.settings.updateBusinessProfile(n, o, p, a, g, u); done()
    }
    fun theme(v: ThemeMode) = viewModelScope.launch { services.settings.updateThemeMode(v) }
    fun language(v: AppLanguage) = viewModelScope.launch { services.settings.updateLanguage(v) }
    fun statement(id: Long, done: (Result<File>) -> Unit) = viewModelScope.launch {
        done(runCatching {
            val (party, entries) = repo.getPartyLedgerSnapshot(id) ?: error("Account not found.")
            val pref = services.settings.settingsFlow.first()
            withContext(Dispatchers.IO) { services.pdfReports.generatePartyStatementPdf(pref, party, entries) }
        })
    }
    fun createInvoice(partyId: Long, partyName: String, description: String, amountPaise: Long, gst: Boolean, credit: Boolean, done: (Result<Long>) -> Unit) = viewModelScope.launch {
        done(runCatching {
            val tax = if (gst) MoneyUtils.calculateTaxPaise(amountPaise, 1_800) else 0L
            val total = amountPaise + tax
            val number = repo.generateNextInvoiceNumber()
            repo.saveInvoice(
                InvoiceEntity(
                    invoiceNumber = number,
                    partyId = partyId,
                    partyName = partyName,
                    invoiceType = if (credit) InvoiceType.CREDIT_BILL.name else InvoiceType.CASH_BILL.name,
                    isGst = gst,
                    subtotalPaise = amountPaise,
                    taxPaise = tax,
                    grandTotalPaise = total,
                    paidAmountPaise = if (credit) 0L else total,
                    status = if (credit) InvoiceStatus.UNPAID.name else InvoiceStatus.PAID.name
                ),
                listOf(InvoiceItemEntity(invoiceId = 0L, description = description, unitPricePaise = amountPaise, taxRateBps = if (gst) 1_800 else 0)),
                linkUnpaidToLedger = credit,
                deductInventoryOnNewInvoice = false
            )
        })
    }
    fun saveProduct(product: ProductEntity, done: (Result<Long>) -> Unit) = viewModelScope.launch {
        done(runCatching { repo.saveProduct(product) })
    }
    fun adjustStock(id: Long, type: StockMovementType, qty: Long, price: Long, note: String, done: (Result<Unit>) -> Unit) = viewModelScope.launch {
        done(runCatching { repo.adjustStock(id, type, qty, price, note) })
    }
    fun csv(done: (Result<File>) -> Unit) = viewModelScope.launch { done(runCatching { services.backup.exportLedgerToCsvFile() }) }
    fun backup(uri: Uri, done: (Boolean) -> Unit) = viewModelScope.launch { done(services.backup.writeBackupToUri(uri)) }
    fun restore(uri: Uri, done: (Result<String>) -> Unit) = viewModelScope.launch {
        done(runCatching {
            val raw = withContext(Dispatchers.IO) { getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Could not read the backup.") }
            val verified: BackupVerificationResult = services.backup.verifyBackupPayload(raw)
            check(verified.isValid) { verified.errorMessage ?: "Backup verification failed." }
            val result = services.backup.restoreFromPayload(raw)
            check(result.success) { result.message }
            result.message
        })
    }
}
private class KhataProVmFactory(private val app: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = KhataProViewModel(app) as T
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhataProRoot(app: KhataProApp) {
    val context = LocalContext.current
    val vm: KhataProViewModel = viewModel(factory = remember(app) { KhataProVmFactory(app) })
    val parties by vm.parties.collectAsStateWithLifecycle()
    val txns by vm.transactions.collectAsStateWithLifecycle()
    val invoices by vm.invoices.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    val summary by vm.dashboard.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(AppTab.HOME.name) }
    var search by rememberSaveable { mutableStateOf("") }
    var partyType by rememberSaveable { mutableStateOf(PartyType.CUSTOMER.name) }
    var partyOpen by remember { mutableStateOf(false) }
    var partyDraft by remember { mutableStateOf<PartyEntity?>(null) }
    var txnOpen by remember { mutableStateOf(false) }
    var txnDraft by remember { mutableStateOf<TransactionEntity?>(null) }
    var duplicate by remember { mutableStateOf<TransactionEntity?>(null) }
    var importPreview by remember { mutableStateOf<BackupInspectionReport?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val current = AppTab.valueOf(tab)
    fun notify(s: String) { scope.launch { snack.showSnackbar(s) } }
    fun deleteEntry(id: Long) {
        vm.deleteTxn(id) {
            scope.launch {
                if (snack.showSnackbar("Entry deleted and balance recalculated.", actionLabel = "Undo") == SnackbarResult.ActionPerformed) {
                    vm.undoDeleted(id) { notify("Entry restored.") }
                }
            }
        }
    }

    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.backup(uri) { notify(if (it) "Backup saved." else "Backup could not be written.") }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { app.importer.inspectUri(uri, uri.lastPathSegment ?: "selected file") }
                .onSuccess { importPreview = it }.onFailure { notify(it.message ?: "Could not inspect file.") }
        }
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { restoreUri = uri; confirmRestore = true }
    }

    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(settings.businessName.ifBlank { "KhataPro" }, fontWeight = FontWeight.Bold)
                Text(current.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }) },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = { NavigationBar {
            AppTab.entries.forEach { item ->
                val icon = when (item) {
                    AppTab.HOME -> Icons.Default.Home
                    AppTab.CUSTOMERS -> Icons.Default.People
                    AppTab.TRANSACTIONS -> Icons.Default.ReceiptLong
                    AppTab.REPORTS -> Icons.Default.Assessment
                    AppTab.SETTINGS -> Icons.Default.Settings
                }
                NavigationBarItem(current == item, { tab = item.name }, icon = { Icon(icon, item.label) }, label = { Text(item.label) }, alwaysShowLabel = false)
            }
        } },
        floatingActionButton = {
            if (current == AppTab.HOME || current == AppTab.TRANSACTIONS) FloatingActionButton(onClick = { txnDraft = null; txnOpen = true }) { Icon(Icons.Default.Add, "Add transaction") }
            if (current == AppTab.CUSTOMERS) FloatingActionButton(onClick = { partyDraft = PartyEntity(name = "", type = partyType); partyOpen = true }) { Icon(Icons.Default.PersonAdd, "Add account") }
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (current) {
                AppTab.HOME -> Dashboard(summary, txns.take(8), { txnDraft = null; txnOpen = true }) { tab = AppTab.TRANSACTIONS.name }
                AppTab.CUSTOMERS -> Customers(
                    parties, search, { search = it }, partyType, { partyType = it },
                    onAdd = { partyDraft = PartyEntity(name = "", type = it.name); partyOpen = true },
                    onEdit = { partyDraft = it.party; partyOpen = true },
                    onEntry = { txnDraft = TransactionEntity(partyId = it.party.id, type = TransactionType.YOU_GAVE.name); txnOpen = true },
                    onMessage = { p ->
                        if (p.party.phone.isBlank()) notify("Add a mobile number first.")
                        else {
                            val body = CommunicationUtils.renderTemplate(
                                settings.customReminderTemplate.ifBlank { CommunicationUtils.defaultReminderTemplate(settings.language) },
                                settings.businessName, p.party.name, kotlin.math.abs(p.netBalancePaise), p.netBalancePaise,
                                merchantUpiId = settings.merchantUpiId
                            )
                            notify(if (CommunicationUtils.openSmsComposer(context, p.party.phone, body)) "SMS app opened. Review and send the message there." else "Could not open SMS app.")
                        }
                    },
                    onWhatsApp = { p ->
                        if (p.party.phone.isBlank()) notify("Add a mobile number first.")
                        else {
                            val body = CommunicationUtils.renderTemplate(
                                settings.customReminderTemplate.ifBlank { CommunicationUtils.defaultReminderTemplate(settings.language) },
                                settings.businessName, p.party.name, kotlin.math.abs(p.netBalancePaise), p.netBalancePaise,
                                merchantUpiId = settings.merchantUpiId
                            )
                            CommunicationUtils.shareViaWhatsAppOrChooser(context, p.party.phone, body, "Payment reminder")
                            notify("Sharing app opened. Review and send the message there.")
                        }
                    },
                    onArchive = { id -> vm.archiveParty(id) { notify("Account archived.") } }
                )
                AppTab.TRANSACTIONS -> Transactions(txns,
                    onEdit = { txnDraft = it; txnOpen = true },
                    onDelete = { deleteEntry(it.transaction.id) })
                AppTab.REPORTS -> BusinessHub(
                    parties = parties,
                    invoices = invoices,
                    products = products,
                    onCsv = { vm.csv { r -> r.onSuccess { notify(if (CommunicationUtils.shareFile(context, it, "text/csv", "Share ledger")) "CSV ready to share." else "Could not share CSV.") }.onFailure { notify(it.message ?: "Export failed.") } } },
                    onPdf = { p -> vm.statement(p.party.id) { r -> r.onSuccess { notify(if (CommunicationUtils.shareFile(context, it, "application/pdf", "Share statement")) "Statement ready to share." else "Could not share statement.") }.onFailure { notify(it.message ?: "Statement failed.") } } },
                    onInvoice = { id, name, description, amount, gst, credit -> vm.createInvoice(id, name, description, amount, gst, credit) { r ->
                        r.onSuccess { notify("Invoice saved to the ledger.") }.onFailure { notify(it.message ?: "Could not save invoice.") }
                    } },
                    onProduct = { product -> vm.saveProduct(product) { r ->
                        r.onSuccess { notify("Product saved.") }.onFailure { notify(it.message ?: "Could not save product.") }
                    } },
                    onStock = { id, type, qty, price, note -> vm.adjustStock(id, type, qty, price, note) { r ->
                        r.onSuccess { notify("Stock updated.") }.onFailure { notify(it.message ?: "Could not update stock.") }
                    } }
                )
                AppTab.SETTINGS -> Settings(settings,
                    onSave = { n, o, p, a, g, u -> vm.saveProfile(n, o, p, a, g, u) { notify("Business profile saved.") } },
                    onTheme = vm::theme, onLanguage = vm::language,
                    onBackup = { savePicker.launch("khatapro_backup.json") },
                    onImport = { importPicker.launch(arrayOf("*/*")) },
                    onRestore = { restorePicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    onUpi = {
                        if (!UpiAndQrUtils.isValidUpiId(settings.merchantUpiId)) notify("Enter a valid merchant UPI ID first.")
                        else notify(if (UpiAndQrUtils.openUpiApp(context, UpiAndQrUtils.buildUpiUri(settings.merchantUpiId, settings.businessName))) "UPI app opened." else "No UPI app found.")
                    })
            }
        }
    }

    if (partyOpen) PartyEditor(partyDraft, { partyOpen = false }) { p ->
        vm.saveParty(p) { r -> r.onSuccess { partyOpen = false; notify("Account saved.") }.onFailure { notify(it.message ?: "Could not save account.") } }
    }
    if (txnOpen) TxnEditor(txnDraft, parties, { txnOpen = false }) { t ->
        vm.saveTxn(t) { r -> when (r) {
            is SaveTransactionResult.Success -> { txnOpen = false; notify(if (t.id == 0L) "Entry saved." else "Entry updated.") }
            is SaveTransactionResult.ValidationError -> notify(r.message)
            is SaveTransactionResult.DuplicateDetected -> duplicate = t
        } }
    }
    duplicate?.let { pending ->
        AlertDialog(onDismissRequest = { duplicate = null }, title = { Text("Possible duplicate") }, text = { Text("An identical entry was just saved. Save this one too?") },
            confirmButton = { TextButton(onClick = { vm.saveTxn(pending, true) { r ->
                if (r is SaveTransactionResult.Success) { duplicate = null; txnOpen = false; notify("Entry saved.") }
                if (r is SaveTransactionResult.ValidationError) notify(r.message)
            } }) { Text("Save anyway") } },
            dismissButton = { TextButton(onClick = { duplicate = null }) { Text("Cancel") } })
    }
    importPreview?.let { report ->
        AlertDialog(onDismissRequest = { importPreview = null }, title = { Text(report.blockingErrorTitle ?: "Review import") },
            text = { Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                Text(report.blockingErrorExplanation ?: (report.fileName + " · " + report.detectedFormat.label))
                Spacer(Modifier.height(8.dp))
                Text("Detected: " + report.detectedCategories.joinToString().ifBlank { "No recognized categories" })
                Text("Accounts: " + report.parties.size + "   Entries: " + report.transactions.size)
                Text("Given: " + MoneyUtils.formatRupees(report.totalImportedGivenPaise) + "   Received: " + MoneyUtils.formatRupees(report.totalImportedGotPaise))
                if (report.duplicatePartyCount + report.duplicateTransactionCount > 0) Text("Possible duplicates: " + report.duplicatePartyCount + " accounts, " + report.duplicateTransactionCount + " entries. Safe mode skips duplicates.")
                report.warnings.forEach { Text("• " + it, color = MaterialTheme.colorScheme.error) }
                report.unsupportedFields.forEach { Text("Unsupported field: " + it, color = MaterialTheme.colorScheme.error) }
                report.remediationSteps.forEachIndexed { i, s -> Text((i + 1).toString() + ". " + s) }
            } },
            confirmButton = { TextButton(enabled = report.canImport, onClick = { scope.launch {
                val result = app.importer.executeImport(report, DuplicatePolicy.SKIP_DUPLICATES)
                importPreview = null
                notify(if (result.success) { "Imported " + result.partiesImported + " accounts and " + result.transactionsImported + " entries. Balance verification: " + (if (result.balanceVerified) "passed." else "review needed.") } else { result.errorMessage ?: "Import failed; changes rolled back." })
            } }) { Text("Import safely") } },
            dismissButton = { TextButton(onClick = { importPreview = null }) { Text("Cancel") } })
    }
    if (confirmRestore) AlertDialog(onDismissRequest = { confirmRestore = false; restoreUri = null },
        title = { Text("Replace local ledger?") },
        text = { Text("A verified KhataPro backup replaces the current data on this device. Export a backup first if you may need the current ledger.") },
        confirmButton = { TextButton(onClick = {
            val uri = restoreUri; confirmRestore = false; restoreUri = null
            if (uri != null) vm.restore(uri) { result -> result.onSuccess { notify(it) }.onFailure { notify(it.message ?: "Restore failed; no changes were applied.") } }
        }) { Text("Verify and restore") } },
        dismissButton = { TextButton(onClick = { confirmRestore = false; restoreUri = null }) { Text("Cancel") } })
}

@Composable private fun Dashboard(summary: DashboardSummary, recent: List<TransactionWithParty>, add: () -> Unit, all: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your business at a glance", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Column(Modifier.fillMaxWidth().padding(22.dp)) {
                Text("YOU WILL GET", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .8f))
                Text(MoneyUtils.formatRupees(summary.totalReceivablesPaise), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column { Text("You will give", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .8f)); Text(MoneyUtils.formatRupees(summary.totalPayablesPaise), color = MaterialTheme.colorScheme.onPrimary) }
                    Column(horizontalAlignment = Alignment.End) { Text("Net position", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .8f)); Text(MoneyUtils.formatRupees(summary.netPositionPaise), color = MaterialTheme.colorScheme.onPrimary) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("Given today", MoneyUtils.formatRupees(summary.todayGivenPaise), Modifier.weight(1f))
            MetricCard("Received today", MoneyUtils.formatRupees(summary.todayReceivedPaise), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("Customers", summary.totalActiveCustomers.toString(), Modifier.weight(1f))
            MetricCard("Suppliers", summary.totalActiveSuppliers.toString(), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Recent activity", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); TextButton(onClick = all) { Text("See all") } }
        if (recent.isEmpty()) EmptyState("Your ledger is ready", "Add your first credit entry or payment.", add)
        recent.forEach { TxnCard(it, all) }
        if (summary.overdueTransactions.isNotEmpty()) {
            Text("Overdue", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            summary.overdueTransactions.take(4).forEach { TxnCard(it, all) }
        }
        Button(onClick = add, modifier = Modifier.fillMaxWidth()) { Text("＋  Add transaction") }
    }
}
@Composable private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) { Text(label, style = MaterialTheme.typography.labelMedium); Spacer(Modifier.height(4.dp)); Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
    }
}
@Composable private fun EmptyState(title: String, body: String, action: () -> Unit) {
    Card { Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.ImportExport, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(8.dp)); Text(title, fontWeight = FontWeight.Bold); Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = action) { Text("Get started") }
    } }
}
@Composable private fun Customers(
    parties: List<PartyWithSummary>, search: String, searchChanged: (String) -> Unit, filter: String, filterChanged: (String) -> Unit,
    onAdd: (PartyType) -> Unit, onEdit: (PartyWithSummary) -> Unit, onEntry: (PartyWithSummary) -> Unit,
    onMessage: (PartyWithSummary) -> Unit, onWhatsApp: (PartyWithSummary) -> Unit, onArchive: (Long) -> Unit
) {
    val shown = parties.filter { it.party.type == filter && (search.isBlank() || it.party.name.contains(search, true) || it.party.phone.contains(search, true)) }
    Column(Modifier.fillMaxSize().padding(horizontal = 15.dp)) {
        OutlinedTextField(search, searchChanged, Modifier.fillMaxWidth(), label = { Text("Search name or phone") }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(filter == PartyType.CUSTOMER.name, { filterChanged(PartyType.CUSTOMER.name) }, label = { Text("Customers") })
            Spacer(Modifier.width(6.dp)); FilterChip(filter == PartyType.SUPPLIER.name, { filterChanged(PartyType.SUPPLIER.name) }, label = { Text("Suppliers") })
            Spacer(Modifier.weight(1f)); TextButton(onClick = { onAdd(PartyType.valueOf(filter)) }) { Text("Add") }
        }
        if (shown.isEmpty()) EmptyState("No " + filter.lowercase() + " yet", "Add an account with an optional opening balance.") { onAdd(PartyType.valueOf(filter)) }
        else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.party.id }) { p -> Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(p.party.name, fontWeight = FontWeight.SemiBold); Text(p.party.phone.ifBlank { "No mobile number" }, style = MaterialTheme.typography.bodySmall) }
                        Column(horizontalAlignment = Alignment.End) { Text(MoneyUtils.formatRupees(kotlin.math.abs(p.netBalancePaise)), fontWeight = FontWeight.Bold); Text(if (p.netBalancePaise >= 0) "will get" else "will give", style = MaterialTheme.typography.labelSmall) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onEntry(p) }) { Text("+ Entry") }; TextButton(onClick = { onEdit(p) }) { Text("Edit") }
                        if (p.party.phone.isNotBlank()) {
                            IconButton(onClick = { onMessage(p) }) { Icon(Icons.Default.Sms, "Send SMS reminder") }
                            IconButton(onClick = { onWhatsApp(p) }) { Icon(Icons.Default.Share, "Share WhatsApp reminder") }
                        }
                        Spacer(Modifier.weight(1f)); TextButton(onClick = { onArchive(p.party.id) }) { Text("Archive") }
                    }
                }
            } }
        }
    }
}
@Composable private fun Transactions(txns: List<TransactionWithParty>, onEdit: (TransactionEntity) -> Unit, onDelete: (TransactionWithParty) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val shown = txns.filter { q.isBlank() || it.partyName.contains(q, true) || it.transaction.description.contains(q, true) || it.transaction.note.contains(q, true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 15.dp)) {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("Search transactions") }, singleLine = true)
        if (shown.isEmpty()) EmptyState("No transactions yet", "Use + to record credit or payment.") {}
        else LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.transaction.id }) { item -> Card(modifier = Modifier.clickable { onEdit(item.transaction) }, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.partyName, fontWeight = FontWeight.SemiBold)
                            Text(item.transaction.description.ifBlank { if (item.transaction.type == TransactionType.YOU_GAVE.name) "Credit given" else "Payment received" })
                            Text(DateUtils.formatDateTime(item.transaction.timestamp) + " · " + PaymentMethod.fromString(item.transaction.paymentMethod).displayName, style = MaterialTheme.typography.labelSmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text((if (item.transaction.type == TransactionType.YOU_GAVE.name) "+" else "−") + MoneyUtils.formatRupees(item.transaction.amountPaise), fontWeight = FontWeight.Bold)
                            IconButton(onClick = { onDelete(item) }) { Icon(Icons.Default.Delete, "Delete") }
                        }
                    }
                    if (item.transaction.note.isNotBlank()) Text("Note: " + item.transaction.note, style = MaterialTheme.typography.bodySmall)
                }
            } }
        }
    }
}
@Composable private fun TxnCard(item: TransactionWithParty, open: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = open), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(item.partyName, fontWeight = FontWeight.SemiBold); Text(item.transaction.description.ifBlank { if (item.transaction.type == TransactionType.YOU_GAVE.name) "Credit given" else "Payment received" }, style = MaterialTheme.typography.bodySmall) }
            Text(MoneyUtils.formatRupees(item.transaction.amountPaise), fontWeight = FontWeight.Bold)
        }
    }
}
@Composable private fun Reports(parties: List<PartyWithSummary>, onCsv: () -> Unit, onPdf: (PartyWithSummary) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Reports & statements", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Share account statements as PDF or export the complete transaction ledger.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onCsv, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text("Export ledger CSV") }
        Text("ACCOUNT STATEMENTS", color = MaterialTheme.colorScheme.primary)
        parties.forEach { p -> Card { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(p.party.name, fontWeight = FontWeight.SemiBold); Text(p.transactionCount.toString() + " entries · " + MoneyUtils.formatRupees(kotlin.math.abs(p.netBalancePaise)), style = MaterialTheme.typography.bodySmall) }
            TextButton(onClick = { onPdf(p) }) { Text("PDF") }
        } } }
    }
}
@Composable private fun Settings(
    settings: AppSettings, onSave: (String, String, String, String, String, String) -> Unit,
    onTheme: (ThemeMode) -> Unit, onLanguage: (AppLanguage) -> Unit, onBackup: () -> Unit,
    onImport: () -> Unit, onRestore: () -> Unit, onUpi: () -> Unit
) {
    var name by remember(settings.businessName) { mutableStateOf(settings.businessName) }
    var owner by remember(settings.ownerName) { mutableStateOf(settings.ownerName) }
    var phone by remember(settings.businessPhone) { mutableStateOf(settings.businessPhone) }
    var address by remember(settings.businessAddress) { mutableStateOf(settings.businessAddress) }
    var gstin by remember(settings.businessGstin) { mutableStateOf(settings.businessGstin) }
    var upi by remember(settings.merchantUpiId) { mutableStateOf(settings.merchantUpiId) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("Your business", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Business name") }, singleLine = true)
        OutlinedTextField(owner, { owner = it }, Modifier.fillMaxWidth(), label = { Text("Owner") }, singleLine = true)
        OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("Business phone") }, singleLine = true)
        OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("Address") })
        OutlinedTextField(gstin, { gstin = it }, Modifier.fillMaxWidth(), label = { Text("GSTIN") }, singleLine = true)
        OutlinedTextField(upi, { upi = it }, Modifier.fillMaxWidth(), label = { Text("Merchant UPI ID") }, singleLine = true)
        Button(onClick = { onSave(name, owner, phone, address, gstin, upi) }, modifier = Modifier.fillMaxWidth()) { Text("Save business profile") }
        Text("Appearance", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row { ThemeMode.entries.forEach { m -> FilterChip(settings.themeMode == m, { onTheme(m) }, label = { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) }) } }
        Text("Reminder template language")
        Row { AppLanguage.entries.forEach { l -> FilterChip(settings.language == l, { onLanguage(l) }, label = { Text(l.label) }) } }
        Text("Data & payments", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = onBackup, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Backup, null); Spacer(Modifier.width(7.dp)); Text("Export complete backup") }
        OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) { Text("Restore KhataPro backup") }
        OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) { Text("Import existing ledger / OKCredit export") }
        OutlinedButton(onClick = onUpi, modifier = Modifier.fillMaxWidth()) { Text("Open UPI payment app") }
        Text("Data stays on this device. SMS reminders open your messaging app for review; delivery is not tracked.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
    }
}
@Composable private fun PartyEditor(initial: PartyEntity?, dismiss: () -> Unit, save: (PartyEntity) -> Unit) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var phone by remember(initial?.id) { mutableStateOf(initial?.phone.orEmpty()) }
    var address by remember(initial?.id) { mutableStateOf(initial?.address.orEmpty()) }
    var balance by remember(initial?.id) { mutableStateOf(initial?.openingBalancePaise?.let(MoneyUtils::paiseToPlainRupees).orEmpty()) }
    var kind by remember(initial?.id) { mutableStateOf(initial?.type ?: PartyType.CUSTOMER.name) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(if (initial == null) "New account" else "Edit account") },
        text = { Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row { FilterChip(kind == PartyType.CUSTOMER.name, { kind = PartyType.CUSTOMER.name }, label = { Text("Customer") }); FilterChip(kind == PartyType.SUPPLIER.name, { kind = PartyType.SUPPLIER.name }, label = { Text("Supplier") }) }
            OutlinedTextField(name, { name = it; error = null }, Modifier.fillMaxWidth(), label = { Text("Name *") }, singleLine = true)
            OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("Mobile number") }, singleLine = true)
            OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("Address") })
            OutlinedTextField(balance, { balance = it }, Modifier.fillMaxWidth(), label = { Text("Opening balance (₹)") }, singleLine = true)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(onClick = {
            if (name.isBlank()) { error = "Enter a name."; return@TextButton }
            val amount = if (balance.isBlank()) 0L else MoneyUtils.parseRupeesToPaise(balance)
            if (amount == null) { error = "Enter a valid balance."; return@TextButton }
            val base = initial ?: PartyEntity(name = name)
            save(base.copy(name = name.trim(), phone = phone.trim(), address = address.trim(), type = kind, openingBalancePaise = amount))
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}
@Composable private fun TxnEditor(initial: TransactionEntity?, parties: List<PartyWithSummary>, dismiss: () -> Unit, save: (TransactionEntity) -> Unit) {
    var partyId by remember(initial?.id, parties.size) { mutableLongStateOf(initial?.partyId ?: parties.firstOrNull()?.party?.id ?: 0L) }
    var menu by remember { mutableStateOf(false) }
    var kind by remember(initial?.id) { mutableStateOf(initial?.type ?: TransactionType.YOU_GAVE.name) }
    var amount by remember(initial?.id) { mutableStateOf(initial?.amountPaise?.let(MoneyUtils::paiseToPlainRupees).orEmpty()) }
    var date by remember(initial?.id) { mutableStateOf(initial?.timestamp?.let(DateUtils::formatNumericDate) ?: DateUtils.formatNumericDate(System.currentTimeMillis())) }
    var description by remember(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    var note by remember(initial?.id) { mutableStateOf(initial?.note.orEmpty()) }
    var method by remember(initial?.id) { mutableStateOf(PaymentMethod.fromString(initial?.paymentMethod)) }
    var reference by remember(initial?.id) { mutableStateOf(initial?.referenceNumber.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val chosen = parties.firstOrNull { it.party.id == partyId }
    AlertDialog(onDismissRequest = dismiss, title = { Text(if (initial == null) "Add ledger entry" else "Edit ledger entry") },
        text = { Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row { FilterChip(kind == TransactionType.YOU_GAVE.name, { kind = TransactionType.YOU_GAVE.name }, label = { Text("You gave") }); FilterChip(kind == TransactionType.YOU_GOT.name, { kind = TransactionType.YOU_GOT.name }, label = { Text("You got") }) }
            Box {
                OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(chosen?.party?.name ?: "Choose account") }
                DropdownMenu(menu, { menu = false }) { parties.forEach { p -> DropdownMenuItem(text = { Text(p.party.name + " · " + p.party.type.lowercase()) }, onClick = { partyId = p.party.id; menu = false }) } }
            }
            OutlinedTextField(amount, { amount = it; error = null }, Modifier.fillMaxWidth(), label = { Text("Amount (₹) *") }, singleLine = true)
            OutlinedTextField(date, { date = it; error = null }, Modifier.fillMaxWidth(), label = { Text("Date (dd/MM/yyyy)") }, singleLine = true)
            OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("Description") }, singleLine = true)
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Payment note") })
            Text("Payment method", style = MaterialTheme.typography.labelLarge)
            listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER, PaymentMethod.CHEQUE, PaymentMethod.CARD, PaymentMethod.OTHER).chunked(3).forEach { group ->
                Row { group.forEach { m -> FilterChip(method == m, { method = m }, label = { Text(m.displayName) }) } }
            }
            OutlinedTextField(reference, { reference = it }, Modifier.fillMaxWidth(), label = { Text("Reference number") }, singleLine = true)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(enabled = parties.isNotEmpty(), onClick = {
            if (partyId <= 0) { error = "Choose an account."; return@TextButton }
            val paise = MoneyUtils.parseRupeesToPaise(amount)
            if (paise == null || paise <= 0) { error = "Enter an amount greater than zero."; return@TextButton }
            val time = runCatching { SimpleDateFormat("dd/MM/yyyy", Locale("en", "IN")).apply { isLenient = false }.parse(date.trim())?.time }.getOrNull()
            if (time == null) { error = "Enter a valid date."; return@TextButton }
            val base = initial ?: TransactionEntity(partyId = partyId, type = kind)
            save(base.copy(partyId = partyId, type = kind, amountPaise = paise, timestamp = time, description = description.trim(), note = note.trim(), paymentMethod = method.name, referenceNumber = reference.trim()))
        }) { Text("Save entry") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

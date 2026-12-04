package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.CashbookEntryEntity
import com.example.data.local.entity.CashbookType
import com.example.data.local.entity.PaymentMethod
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import kotlinx.coroutines.launch

private enum class CashbookPeriod(val label: String) {
    TODAY("Today"),
    WEEK("7 Days"),
    MONTH("This Month"),
    ALL("All Time")
}

private enum class CashbookModeFilter(val label: String) {
    ALL("All Modes"),
    CASH("Cash Only"),
    ONLINE("Online / UPI")
}

private val CASH_IN_CATEGORIES = listOf(
    "Cash Sale", "Customer Receipt", "Advance", "Commission", "Misc Income"
)

private val CASH_OUT_CATEGORIES = listOf(
    "Shop Expense", "Stock Purchase", "Rent", "Staff Salary", "Electricity", "Transport", "Tea / Misc"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashbookScreen(
    viewModel: KhataProViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current
    val entries by viewModel.cashbookEntries.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedPeriod by remember { mutableStateOf(CashbookPeriod.TODAY) }
    var selectedMode by remember { mutableStateOf(CashbookModeFilter.ALL) }
    var editorType by remember { mutableStateOf<CashbookType?>(null) }
    var editingEntry by remember { mutableStateOf<CashbookEntryEntity?>(null) }

    val now = System.currentTimeMillis()
    val startOfToday = remember(entries.size) { DateUtils.startOfTodayMillis(now) }

    val allTimeIn = remember(entries) {
        entries.filter { it.type == CashbookType.CASH_IN.name }.sumOf { it.amountPaise }
    }
    val allTimeOut = remember(entries) {
        entries.filter { it.type == CashbookType.CASH_OUT.name }.sumOf { it.amountPaise }
    }
    val allTimeCashInHand = remember(entries) {
        entries.filter { it.paymentMethod == PaymentMethod.CASH.name }.sumOf {
            if (it.type == CashbookType.CASH_IN.name) it.amountPaise else -it.amountPaise
        }
    }
    val allTimeOnlineNet = remember(entries) {
        entries.filter { it.paymentMethod != PaymentMethod.CASH.name }.sumOf {
            if (it.type == CashbookType.CASH_IN.name) it.amountPaise else -it.amountPaise
        }
    }

    val todayEntries = remember(entries, startOfToday) {
        entries.filter { it.timestamp >= startOfToday }
    }
    val todayIn = remember(todayEntries) {
        todayEntries.filter { it.type == CashbookType.CASH_IN.name }.sumOf { it.amountPaise }
    }
    val todayOut = remember(todayEntries) {
        todayEntries.filter { it.type == CashbookType.CASH_OUT.name }.sumOf { it.amountPaise }
    }

    val periodFromMillis: Long? = remember(selectedPeriod, startOfToday) {
        when (selectedPeriod) {
            CashbookPeriod.TODAY -> startOfToday
            CashbookPeriod.WEEK -> DateUtils.startOfWeekMillis(now)
            CashbookPeriod.MONTH -> DateUtils.startOfMonthMillis(now)
            CashbookPeriod.ALL -> null
        }
    }

    val filteredEntries = remember(entries, periodFromMillis, selectedMode) {
        entries.filter { entry ->
            val timeOk = periodFromMillis == null || entry.timestamp >= periodFromMillis
            val modeOk = when (selectedMode) {
                CashbookModeFilter.ALL -> true
                CashbookModeFilter.CASH -> entry.paymentMethod == PaymentMethod.CASH.name
                CashbookModeFilter.ONLINE -> entry.paymentMethod != PaymentMethod.CASH.name
            }
            timeOk && modeOk
        }
    }

    val filteredIn = remember(filteredEntries) {
        filteredEntries.filter { it.type == CashbookType.CASH_IN.name }.sumOf { it.amountPaise }
    }
    val filteredOut = remember(filteredEntries) {
        filteredEntries.filter { it.type == CashbookType.CASH_OUT.name }.sumOf { it.amountPaise }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Daily Cashbook", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Shop Cash In / Cash Out Register",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("cashbook_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.exportCashbookCsv(fromMillis = periodFromMillis) { file ->
                                CommunicationUtils.shareFile(
                                    context = context,
                                    file = file,
                                    mimeType = "text/csv",
                                    chooserTitle = "KhataPro Cashbook (${selectedPeriod.label})"
                                )
                            }
                        },
                        modifier = Modifier.testTag("cashbook_export_csv")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "Export Cashbook CSV")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            editingEntry = null
                            editorType = CashbookType.CASH_OUT
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("cashbook_cash_out_btn"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = khataColors.payable,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Cash Out", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("CASH OUT", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            editingEntry = null
                            editorType = CashbookType.CASH_IN
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("cashbook_cash_in_btn"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = khataColors.receivable,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Cash In", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("CASH IN", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                HeroGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "CASH IN HAND (ALL TIME)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = MoneyUtils.formatRupees(allTimeCashInHand, showSign = allTimeCashInHand < 0),
                                style = KhataNumericTypography.heroAmount,
                                color = Color.White
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "Online / UPI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                                Text(
                                    text = MoneyUtils.formatRupees(allTimeOnlineNet, showSign = allTimeOnlineNet < 0),
                                    style = KhataNumericTypography.rowAmount,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Today's In",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                            Text(
                                text = "+${MoneyUtils.formatRupees(todayIn)}",
                                style = KhataNumericTypography.cardAmount,
                                color = Color(0xFF6EE7B7)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Today's Out",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                            Text(
                                text = "-${MoneyUtils.formatRupees(todayOut)}",
                                style = KhataNumericTypography.cardAmount,
                                color = Color(0xFFFCA5A5)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Total Balance",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                            val overallNet = allTimeIn - allTimeOut
                            Text(
                                text = MoneyUtils.formatRupees(overallNet, showSign = overallNet < 0),
                                style = KhataNumericTypography.cardAmount,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CashbookPeriod.entries) { period ->
                        FilterChip(
                            selected = selectedPeriod == period,
                            onClick = { selectedPeriod = period },
                            label = { Text(period.label) },
                            modifier = Modifier.testTag("cashbook_period_${period.name.lowercase()}")
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CashbookModeFilter.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            item {
                GlassCard(cornerRadius = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${selectedPeriod.label} In",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = MoneyUtils.formatRupees(filteredIn),
                                style = KhataNumericTypography.rowAmount,
                                color = khataColors.receivable
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${selectedPeriod.label} Out",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = MoneyUtils.formatRupees(filteredOut),
                                style = KhataNumericTypography.rowAmount,
                                color = khataColors.payable
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val net = filteredIn - filteredOut
                            Text(
                                text = "Period Net",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = MoneyUtils.formatRupees(net, showSign = true),
                                style = KhataNumericTypography.rowAmount,
                                color = if (net >= 0) khataColors.receivable else khataColors.payable
                            )
                        }
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Outlined.AccountBalanceWallet,
                        title = "No Cashbook Entries",
                        subtitle = "Record daily cash sales, counter receipts, rent, staff wages, and shop expenses using the CASH IN and CASH OUT buttons below."
                    )
                }
            } else {
                items(filteredEntries, key = { it.id }) { entry ->
                    CashbookEntryRow(
                        entry = entry,
                        onEdit = {
                            editingEntry = entry
                            editorType = runCatching { CashbookType.valueOf(entry.type) }.getOrDefault(CashbookType.CASH_IN)
                        },
                        onDelete = {
                            viewModel.deleteCashbookEntry(entry.id) { deletedId ->
                                scope.launch {
                                    val result = snackbarHostState.showSnackbar(
                                        message = "Cashbook entry deleted",
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Short
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.restoreCashbookEntry(deletedId)
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    editorType?.let { type ->
        CashbookEntryEditorDialog(
            initialType = type,
            existingEntry = editingEntry,
            onDismiss = {
                editorType = null
                editingEntry = null
            },
            onSave = { entity ->
                viewModel.saveCashbookEntry(entity) {
                    editorType = null
                    editingEntry = null
                }
            }
        )
    }
}

@Composable
private fun CashbookEntryRow(
    entry: CashbookEntryEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    val isCashIn = entry.type == CashbookType.CASH_IN.name
    val accent = if (isCashIn) khataColors.receivable else khataColors.payable
    val bg = if (isCashIn) khataColors.receivableContainer else khataColors.payableContainer
    val modeName = PaymentMethod.fromString(entry.paymentMethod).displayName

    GlassCard(
        cornerRadius = 16.dp,
        onClick = onEdit,
        modifier = Modifier.testTag("cashbook_entry_${entry.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCashIn) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                    contentDescription = if (isCashIn) "Cash In" else "Cash Out",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.description.ifBlank { entry.category },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = entry.category,
                        color = accent,
                        containerColor = bg
                    )
                    Text(
                        text = "$modeName • ${DateUtils.formatDateTime(entry.timestamp)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${if (isCashIn) "+" else "-"}${MoneyUtils.formatRupees(entry.amountPaise)}",
                    style = KhataNumericTypography.rowAmount,
                    color = accent
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete cashbook entry",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CashbookEntryEditorDialog(
    initialType: CashbookType,
    existingEntry: CashbookEntryEntity?,
    onDismiss: () -> Unit,
    onSave: (CashbookEntryEntity) -> Unit
) {
    val khataColors = LocalKhataColors.current
    var type by remember { mutableStateOf(initialType) }
    var amountStr by remember {
        mutableStateOf(existingEntry?.let { MoneyUtils.paiseToPlainRupees(it.amountPaise) } ?: "")
    }
    val categories = if (type == CashbookType.CASH_IN) CASH_IN_CATEGORIES else CASH_OUT_CATEGORIES
    var category by remember(type) {
        mutableStateOf(
            existingEntry?.category?.takeIf { it in categories } ?: categories.first()
        )
    }
    var paymentMethod by remember {
        mutableStateOf(
            existingEntry?.let { PaymentMethod.fromString(it.paymentMethod) } ?: PaymentMethod.CASH
        )
    }
    var description by remember { mutableStateOf(existingEntry?.description ?: "") }
    var timestamp by remember { mutableLongStateOf(existingEntry?.timestamp ?: System.currentTimeMillis()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val isCashIn = type == CashbookType.CASH_IN

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when {
                    existingEntry != null -> "Edit Cashbook Entry"
                    isCashIn -> "Add Cash In"
                    else -> "Add Cash Out"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = isCashIn,
                        onClick = { type = CashbookType.CASH_IN },
                        label = { Text("Cash In (+)") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !isCashIn,
                        onClick = { type = CashbookType.CASH_OUT },
                        label = { Text("Cash Out (−)") },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = {
                        amountStr = it
                        errorText = null
                    },
                    label = { Text("Amount (₹) *") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { err -> { Text(err) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashbook_amount_input")
                )

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Text(
                    text = "Payment Mode",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER).forEach { mode ->
                        FilterChip(
                            selected = paymentMethod == mode,
                            onClick = { paymentMethod = mode },
                            label = { Text(mode.displayName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Note / Description (Optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cashbook_note_input")
                )

                DatePickerField(
                    label = "Entry Date",
                    selectedMillis = timestamp,
                    onDateSelected = { it?.let { picked -> timestamp = picked } }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = MoneyUtils.parseRupeesToPaise(amountStr)
                    if (paise == null || paise <= 0L) {
                        errorText = "Enter a valid amount greater than ₹0"
                        return@Button
                    }
                    onSave(
                        (existingEntry ?: CashbookEntryEntity(
                            type = type.name,
                            amountPaise = paise
                        )).copy(
                            type = type.name,
                            amountPaise = paise,
                            category = category,
                            paymentMethod = paymentMethod.name,
                            description = description.trim(),
                            timestamp = timestamp
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCashIn) khataColors.receivable else khataColors.payable,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("cashbook_save_btn")
            ) {
                Text("Save Entry")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

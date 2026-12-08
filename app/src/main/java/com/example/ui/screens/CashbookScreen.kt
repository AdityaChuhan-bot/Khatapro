package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.CashbookEntryEntity
import com.example.data.local.entity.CashbookType
import com.example.data.local.entity.PaymentMethod
import com.example.ui.components.AnimatedRupeeText
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.KhataPullToRefreshBox
import com.example.ui.components.KhataTopAppBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.KhataMotion
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.springScaleEntrance
import com.example.ui.theme.springScrollReveal
import com.example.ui.theme.staggeredReveal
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
    val haptic = LocalHapticFeedback.current
    val khataColors = LocalKhataColors.current
    val entries by viewModel.cashbookEntries.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedPeriod by remember { mutableStateOf(CashbookPeriod.TODAY) }
    var selectedMode by remember { mutableStateOf(CashbookModeFilter.ALL) }
    var editorType by remember { mutableStateOf<CashbookType?>(null) }
    var editingEntry by remember { mutableStateOf<CashbookEntryEntity?>(null) }

    val now = System.currentTimeMillis()
    val startOfToday = DateUtils.startOfTodayMillis(now)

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
            KhataTopAppBar(
                title = "Daily Cashbook",
                subtitle = "Shop Cash In / Cash Out Register",
                onBack = onNavigateBack,
                backTestTag = "cashbook_back",
                actions = {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.exportCashbookCsv(fromMillis = periodFromMillis) { file ->
                                CommunicationUtils.shareFile(
                                    context = context,
                                    file = file,
                                    mimeType = "text/csv",
                                    chooserTitle = "Khata Pro Cashbook (${selectedPeriod.label})"
                                )
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cashbook_export_csv")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "Export Cashbook CSV")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KhataTokens.ScreenPadding, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpaceMd)
                    ) {
                        val outInteraction = remember { MutableInteractionSource() }
                        val inInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                editingEntry = null
                                editorType = CashbookType.CASH_OUT
                            },
                            interactionSource = outInteraction,
                            modifier = Modifier
                                .weight(1f)
                                .height(KhataTokens.ButtonHeight)
                                .pressScale(outInteraction)
                                .testTag("cashbook_cash_out_btn"),
                            shape = RoundedCornerShape(KhataTokens.ControlRadius),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = khataColors.payable,
                                contentColor = khataColors.onAction
                            )
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Cash Out", modifier = Modifier.size(KhataTokens.IconSizeSm))
                            Spacer(Modifier.width(6.dp))
                            Text("Cash Out", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                editingEntry = null
                                editorType = CashbookType.CASH_IN
                            },
                            interactionSource = inInteraction,
                            modifier = Modifier
                                .weight(1f)
                                .height(KhataTokens.ButtonHeight)
                                .pressScale(inInteraction)
                                .testTag("cashbook_cash_in_btn"),
                            shape = RoundedCornerShape(KhataTokens.ControlRadius),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = khataColors.receivable,
                                contentColor = khataColors.onAction
                            )
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Cash In", modifier = Modifier.size(KhataTokens.IconSizeSm))
                            Spacer(Modifier.width(6.dp))
                            Text("Cash In", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        KhataPullToRefreshBox(
            onRefresh = {},
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = KhataTokens.ScreenPadding,
                end = KhataTokens.ScreenPadding,
                top = KhataTokens.SpaceSm,
                bottom = KhataTokens.SpaceXl
            ),
            verticalArrangement = Arrangement.spacedBy(KhataTokens.SpaceMd)
        ) {
            item {
                HeroGlassCard(modifier = Modifier.staggeredReveal(0)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "CASH IN HAND (ALL TIME)",
                                style = MaterialTheme.typography.labelSmall,
                                color = khataColors.onHeroMuted
                            )
                            Spacer(Modifier.height(KhataTokens.SpaceXs))
                            AnimatedRupeeText(
                                paise = allTimeCashInHand,
                                style = KhataNumericTypography.heroAmount,
                                color = khataColors.onHero,
                                showSign = allTimeCashInHand < 0,
                                animateOnFirstLoad = true
                            )
                        }
                        Surface(
                            color = khataColors.heroSurfaceOverlay,
                            shape = RoundedCornerShape(KhataTokens.CardRadius)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "Online / UPI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = khataColors.onHeroMuted
                                )
                                AnimatedRupeeText(
                                    paise = allTimeOnlineNet,
                                    style = KhataNumericTypography.rowAmount,
                                    color = khataColors.onHero,
                                    showSign = allTimeOnlineNet < 0,
                                    animateOnFirstLoad = true
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = khataColors.heroBorder)
                    Spacer(Modifier.height(KhataTokens.SpaceMd))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Today's In",
                                style = MaterialTheme.typography.labelSmall,
                                color = khataColors.heroPlatinum
                            )
                            AnimatedRupeeText(
                                paise = todayIn,
                                style = KhataNumericTypography.cardAmount,
                                color = khataColors.heroPositive,
                                showSign = todayIn > 0,
                                animateOnFirstLoad = true
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Today's Out",
                                style = MaterialTheme.typography.labelSmall,
                                color = khataColors.heroPlatinum
                            )
                            AnimatedRupeeText(
                                paise = -todayOut,
                                style = KhataNumericTypography.cardAmount,
                                color = khataColors.heroNegative,
                                showSign = todayOut > 0,
                                animateOnFirstLoad = true
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Total Balance",
                                style = MaterialTheme.typography.labelSmall,
                                color = khataColors.onHeroMuted
                            )
                            val overallNet = allTimeIn - allTimeOut
                            AnimatedRupeeText(
                                paise = overallNet,
                                style = KhataNumericTypography.cardAmount,
                                color = khataColors.onHero,
                                showSign = overallNet < 0,
                                animateOnFirstLoad = true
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
                GlassCard(cornerRadius = KhataTokens.CardRadius, modifier = Modifier.staggeredReveal(1)) {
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
                            AnimatedRupeeText(
                                paise = filteredIn,
                                style = KhataNumericTypography.rowAmount,
                                color = khataColors.receivable,
                                animateOnFirstLoad = true
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${selectedPeriod.label} Out",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AnimatedRupeeText(
                                paise = filteredOut,
                                style = KhataNumericTypography.rowAmount,
                                color = khataColors.payable,
                                animateOnFirstLoad = true
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val net = filteredIn - filteredOut
                            Text(
                                text = "Period Net",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AnimatedRupeeText(
                                paise = net,
                                style = KhataNumericTypography.rowAmount,
                                color = if (net >= 0) khataColors.receivable else khataColors.payable,
                                showSign = true,
                                animateOnFirstLoad = true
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
                        subtitle = "Record daily cash sales, counter receipts, rent, staff wages, and shop expenses.",
                        actionLabel = "+ Add Cash In",
                        onAction = {
                            editingEntry = null
                            editorType = CashbookType.CASH_IN
                        }
                    )
                }
            } else {
                items(filteredEntries, key = { it.id }) { entry ->
                    CashbookEntryRow(
                        entry = entry,
                        modifier = Modifier
                            .springScrollReveal()
                            .animateItem(placementSpec = KhataMotion.listPlacementSpring),
                        onEdit = {
                            editingEntry = entry
                            editorType = runCatching { CashbookType.valueOf(entry.type) }.getOrDefault(CashbookType.CASH_IN)
                        },
                        onDelete = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
    }

    editorType?.let { type ->
        CashbookEntryEditorDialog(
            initialType = type,
            existingEntry = editingEntry,
            onDismiss = {
                editorType = null
                editingEntry = null
            },
            onSave = { entity, onResult ->
                viewModel.saveCashbookEntry(
                    entry = entity,
                    onSaved = {
                        onResult(null)
                        editorType = null
                        editingEntry = null
                    },
                    onError = { err -> onResult(err) }
                )
            }
        )
    }
}

@Composable
private fun CashbookEntryRow(
    entry: CashbookEntryEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val khataColors = LocalKhataColors.current
    val isCashIn = entry.type == CashbookType.CASH_IN.name
    val accent = if (isCashIn) khataColors.receivable else khataColors.payable
    val bg = if (isCashIn) khataColors.receivableContainer else khataColors.payableContainer
    val modeName = PaymentMethod.fromString(entry.paymentMethod).displayName

    GlassCard(
        cornerRadius = KhataTokens.CardRadius,
        onClick = onEdit,
        modifier = modifier.testTag("cashbook_entry_${entry.id}")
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
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete cashbook entry",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(KhataTokens.IconSizeSm)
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
    onSave: (CashbookEntryEntity, onResult: (String?) -> Unit) -> Unit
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
    var isSaving by remember { mutableStateOf(false) }

    val isCashIn = type == CashbookType.CASH_IN
    val haptic = LocalHapticFeedback.current

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        modifier = Modifier.springScaleEntrance(),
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
                enabled = !isSaving,
                onClick = {
                    if (isSaving) return@Button
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val paise = MoneyUtils.parseRupeesToPaise(amountStr)
                    if (paise == null || paise <= 0L) {
                        errorText = "Enter a valid amount greater than ₹0"
                        return@Button
                    }
                    isSaving = true
                    errorText = null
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
                    ) { err ->
                        isSaving = false
                        if (err != null) errorText = err
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCashIn) khataColors.receivable else khataColors.payable,
                    contentColor = khataColors.onAction
                ),
                modifier = Modifier.testTag("cashbook_save_btn")
            ) {
                Text(if (isSaving) "Saving..." else "Save Entry")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

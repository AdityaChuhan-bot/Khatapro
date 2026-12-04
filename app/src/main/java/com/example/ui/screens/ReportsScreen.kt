package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.dao.TransactionWithParty
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import kotlin.math.abs

private enum class ReportPeriod(val label: String) {
    DAILY("Today"),
    WEEKLY("7 Days"),
    MONTHLY("This Month"),
    ALL_TIME("All Time"),
    CUSTOM("Custom Range")
}

private enum class ReportCategory(val label: String) {
    ALL("All Entries"),
    CREDIT("Credit Given"),
    PAYMENT("Payments Got"),
    CASH("Cash Collection"),
    OUTSTANDING_CUSTOMERS("Customer Dues"),
    OUTSTANDING_SUPPLIERS("Supplier Dues")
}

@Composable
fun ReportsScreen(
    viewModel: KhataProViewModel,
    allTransactions: List<TransactionWithParty>,
    activeParties: List<PartyWithSummary>,
    onOpenParty: (Long) -> Unit,
    onOpenBilling: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenUpiQr: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current

    var period by remember { mutableStateOf(ReportPeriod.MONTHLY) }
    var category by remember { mutableStateOf(ReportCategory.ALL) }
    var customFromMillis by remember { mutableLongStateOf(DateUtils.daysAgoMillis(30)) }
    var customToMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val (rangeFrom, rangeTo) = remember(period, customFromMillis, customToMillis) {
        val now = System.currentTimeMillis()
        when (period) {
            ReportPeriod.DAILY -> DateUtils.startOfTodayMillis(now) to DateUtils.endOfDayMillis(now)
            ReportPeriod.WEEKLY -> DateUtils.startOfWeekMillis(now) to DateUtils.endOfDayMillis(now)
            ReportPeriod.MONTHLY -> DateUtils.startOfMonthMillis(now) to DateUtils.endOfDayMillis(now)
            ReportPeriod.ALL_TIME -> 0L to Long.MAX_VALUE
            ReportPeriod.CUSTOM -> DateUtils.startOfTodayMillis(customFromMillis) to DateUtils.endOfDayMillis(customToMillis)
        }
    }

    val filteredTxns = remember(allTransactions, rangeFrom, rangeTo, category) {
        allTransactions
            .filter { it.transaction.timestamp in rangeFrom..rangeTo }
            .filter {
                when (category) {
                    ReportCategory.CREDIT -> it.transaction.type == TransactionType.YOU_GAVE.name
                    ReportCategory.PAYMENT -> it.transaction.type == TransactionType.YOU_GOT.name
                    ReportCategory.CASH -> it.transaction.type == TransactionType.YOU_GOT.name &&
                        it.transaction.paymentMethod == PaymentMethod.CASH.name
                    else -> true
                }
            }
    }

    val totalGave = remember(filteredTxns) {
        filteredTxns.filter { it.transaction.type == TransactionType.YOU_GAVE.name }.sumOf { it.transaction.amountPaise }
    }
    val totalGot = remember(filteredTxns) {
        filteredTxns.filter { it.transaction.type == TransactionType.YOU_GOT.name }.sumOf { it.transaction.amountPaise }
    }
    val methodBreakdown = remember(filteredTxns) {
        filteredTxns
            .filter { it.transaction.type == TransactionType.YOU_GOT.name }
            .groupBy { PaymentMethod.fromString(it.transaction.paymentMethod) }
            .mapValues { (_, list) -> list.sumOf { it.transaction.amountPaise } }
            .entries
            .sortedByDescending { it.value }
    }

    val outstandingList = remember(activeParties, category) {
        when (category) {
            ReportCategory.OUTSTANDING_CUSTOMERS -> activeParties
                .filter { it.party.type == PartyType.CUSTOMER.name && it.netBalancePaise != 0L }
                .sortedByDescending { abs(it.netBalancePaise) }
            ReportCategory.OUTSTANDING_SUPPLIERS -> activeParties
                .filter { it.party.type == PartyType.SUPPLIER.name && it.netBalancePaise != 0L }
                .sortedByDescending { abs(it.netBalancePaise) }
            else -> emptyList()
        }
    }

    val periodLabel = if (period == ReportPeriod.CUSTOM) {
        "${DateUtils.formatShortDate(rangeFrom)} – ${DateUtils.formatShortDate(rangeTo)}"
    } else period.label

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("reports_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reports_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Text(text = strings.navReports, style = MaterialTheme.typography.headlineSmall)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenBilling,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("reports_open_billing"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Outlined.Receipt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bills", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onOpenInventory,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("reports_open_inventory"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stock", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onOpenUpiQr,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("reports_open_upi"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("UPI QR", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportPeriod.entries.forEach { p ->
                    FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
                }
            }
        }

        if (period == ReportPeriod.CUSTOM) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DatePickerField(
                        label = "From Date",
                        selectedMillis = customFromMillis,
                        onDateSelected = { it?.let { d -> customFromMillis = d } },
                        modifier = Modifier.weight(1f)
                    )
                    DatePickerField(
                        label = "To Date",
                        selectedMillis = customToMillis,
                        onDateSelected = { it?.let { d -> customToMillis = d } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportCategory.entries.forEach { c ->
                    FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.label) })
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("${category.label} • $periodLabel", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(strings.youGave, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(MoneyUtils.formatRupees(totalGave), style = KhataNumericTypography.cardAmount, color = khataColors.payable)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(strings.youGot, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(MoneyUtils.formatRupees(totalGot), style = KhataNumericTypography.cardAmount, color = khataColors.receivable)
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Net Cash Flow (${filteredTxns.size} entries)", style = MaterialTheme.typography.bodySmall)
                    val netFlow = totalGot - totalGave
                    Text(
                        text = MoneyUtils.formatRupees(netFlow, showSign = true),
                        style = KhataNumericTypography.rowAmount,
                        color = if (netFlow >= 0) khataColors.receivable else khataColors.payable
                    )
                }
                if (methodBreakdown.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Collection by Method", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    methodBreakdown.forEach { (method, sum) ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(method.displayName, style = MaterialTheme.typography.bodySmall)
                            Text(MoneyUtils.formatRupees(sum), style = KhataNumericTypography.badgeAmount, color = khataColors.receivable)
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        viewModel.generateBusinessReportPdf(category.label, periodLabel, filteredTxns) { pdf ->
                            CommunicationUtils.shareFile(context, pdf, "application/pdf", "Share PDF Report")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("export_pdf_report_button")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.exportCsv(
                            fromMillis = if (period == ReportPeriod.ALL_TIME) null else rangeFrom,
                            toMillis = if (period == ReportPeriod.ALL_TIME) null else rangeTo
                        ) { csv ->
                            CommunicationUtils.shareFile(context, csv, "text/csv", "Share CSV Report")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("export_csv_report_button")
                ) {
                    Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.generateBusinessReportPdf(category.label, periodLabel, filteredTxns) { pdf ->
                            viewModel.pdfGenerator.printPdfFile(context, pdf, "KhataPro Report - $periodLabel")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Print")
                }
            }
        }

        if (category == ReportCategory.OUTSTANDING_CUSTOMERS || category == ReportCategory.OUTSTANDING_SUPPLIERS) {
            item { SectionHeader(title = "${category.label} (${outstandingList.size})") }
            if (outstandingList.isEmpty()) {
                item {
                    EmptyStateView(icon = Icons.Outlined.Assessment, title = "All balances settled", subtitle = "No outstanding balances in this category.")
                }
            } else {
                items(outstandingList, key = { it.party.id }) { p ->
                    val bal = p.netBalancePaise
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp, onClick = { onOpenParty(p.party.id) }) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.party.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Gave ${MoneyUtils.formatRupees(p.totalGivenPaise)} • Got ${MoneyUtils.formatRupees(p.totalReceivedPaise)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = MoneyUtils.formatRupees(abs(bal)),
                                style = KhataNumericTypography.rowAmount,
                                color = if (bal > 0) khataColors.receivable else khataColors.payable
                            )
                        }
                    }
                }
            }
        } else {
            item { SectionHeader(title = "Entries in Report (${filteredTxns.size})") }
            if (filteredTxns.isEmpty()) {
                item {
                    EmptyStateView(icon = Icons.Outlined.Assessment, title = "No entries in this period", subtitle = "Try expanding the date range or switching report filters.")
                }
            } else {
                items(filteredTxns, key = { it.transaction.id }) { item ->
                    val txn = item.transaction
                    val isGave = txn.type == TransactionType.YOU_GAVE.name
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp, onClick = { onOpenParty(txn.partyId) }) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.partyName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${DateUtils.formatShortDate(txn.timestamp)} • ${PaymentMethod.fromString(txn.paymentMethod).displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (txn.note.isNotBlank()) Text(txn.note, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = "${if (isGave) "-" else "+"}${MoneyUtils.formatRupees(txn.amountPaise)}",
                                style = KhataNumericTypography.rowAmount,
                                color = if (isGave) khataColors.payable else khataColors.receivable
                            )
                        }
                    }
                }
            }
        }
    }
}

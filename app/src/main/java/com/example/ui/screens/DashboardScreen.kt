package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.data.repository.DashboardSummary
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.MetricPillCard
import com.example.ui.components.PartyAvatar
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import kotlin.math.abs

@Composable
fun DashboardScreen(
    settings: AppSettings,
    summary: DashboardSummary,
    lowStockCount: Int,
    onOpenParty: (Long) -> Unit,
    onOpenTransaction: (Long) -> Unit,
    onOpenCashbook: () -> Unit,
    onOpenBusinessCard: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenBilling: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenUpiQr: () -> Unit,
    onOpenCustomersTab: () -> Unit,
    onOpenSuppliersTab: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenReports: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand & Business Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.businessName.ifBlank { strings.appName },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = khataColors.receivable,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = strings.zeroAdsBanner,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    onClick = onOpenUpiQr,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.testTag("dashboard_upi_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCode2,
                            contentDescription = strings.upiQr,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "UPI QR",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Hero Net Ledger Position Card
        item {
            HeroGlassCard(modifier = Modifier.testTag("dashboard_hero_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.netBalance,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    StatusPill(
                        text = "${summary.totalActiveCustomers} Cust • ${summary.totalActiveSuppliers} Supp",
                        color = Color.White,
                        containerColor = Color.White.copy(alpha = 0.16f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = MoneyUtils.formatRupees(summary.netPositionPaise, showSign = true),
                    style = KhataNumericTypography.heroAmount,
                    color = Color.White
                )
                Text(
                    text = when {
                        summary.netPositionPaise > 0 -> "Net receivable across your active accounts"
                        summary.netPositionPaise < 0 -> "Net payable across your active accounts"
                        else -> "All accounts balanced"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.ArrowDownward,
                                contentDescription = strings.receivables,
                                tint = Color(0xFF6EE7B7),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = strings.receivables,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = MoneyUtils.formatRupees(summary.totalReceivablesPaise),
                            style = KhataNumericTypography.cardAmount,
                            color = Color(0xFF6EE7B7)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(38.dp)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = strings.payables,
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = strings.payables,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = MoneyUtils.formatRupees(summary.totalPayablesPaise),
                            style = KhataNumericTypography.cardAmount,
                            color = Color(0xFFFCA5A5)
                        )
                    }
                }
            }
        }

        // Quick Actions Horizontal Strip (Import OKCredit moved to Settings to keep Home clean)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionChip(
                    icon = Icons.Outlined.AccountBalanceWallet,
                    label = "Cashbook",
                    highlight = true,
                    testTag = "quick_cashbook",
                    onClick = onOpenCashbook
                )
                QuickActionChip(
                    icon = Icons.Outlined.Assessment,
                    label = strings.navReports,
                    testTag = "quick_reports",
                    onClick = onOpenReports
                )
                QuickActionChip(
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    label = strings.navTransactions,
                    testTag = "quick_transactions",
                    onClick = onOpenTransactions
                )
                QuickActionChip(
                    icon = Icons.Outlined.NotificationsActive,
                    label = strings.bulkReminders,
                    testTag = "quick_reminders",
                    onClick = onOpenReminders
                )
                QuickActionChip(
                    icon = Icons.Outlined.Badge,
                    label = "Business Card",
                    testTag = "quick_business_card",
                    onClick = onOpenBusinessCard
                )
                QuickActionChip(
                    icon = Icons.Outlined.Receipt,
                    label = strings.billingInvoices,
                    testTag = "quick_billing",
                    onClick = onOpenBilling
                )
                QuickActionChip(
                    icon = Icons.Outlined.Inventory2,
                    label = if (lowStockCount > 0) "${strings.inventory} ($lowStockCount low)" else strings.inventory,
                    testTag = "quick_inventory",
                    onClick = onOpenInventory
                )
            }
        }

        // Today's Activity & Monthly Collection
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricPillCard(
                    label = "${strings.todaySummary} (${summary.todayTransactionCount})",
                    amountText = MoneyUtils.formatRupees(summary.todayReceivedPaise),
                    accentColor = khataColors.receivable,
                    containerColor = khataColors.receivableContainer,
                    icon = Icons.Default.ArrowDownward,
                    subtitle = "Given: ${MoneyUtils.formatRupees(summary.todayGivenPaise)}",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTransactions
                )
                MetricPillCard(
                    label = strings.monthlyCollection,
                    amountText = MoneyUtils.formatRupees(summary.monthlyReceivedPaise),
                    accentColor = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    subtitle = "Credit: ${MoneyUtils.formatRupees(summary.monthlyGivenPaise)}",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenReports
                )
            }
        }

        // Overdue Payments Alert Card (if any)
        if (summary.overdueTransactions.isNotEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("overdue_card"),
                    onClick = onOpenReminders
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = strings.overduePayments,
                                tint = khataColors.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${strings.overduePayments} (${summary.overdueTransactions.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = khataColors.warning
                            )
                        }
                        Text(
                            text = "Remind",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    summary.overdueTransactions.take(3).forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenParty(item.transaction.partyId) },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.partyName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Due ${item.transaction.dueDate?.let { DateUtils.formatShortDate(it) } ?: ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = khataColors.payable
                                )
                            }
                            Text(
                                text = MoneyUtils.formatRupees(item.transaction.amountPaise),
                                style = KhataNumericTypography.rowAmount,
                                color = khataColors.payable
                            )
                        }
                    }
                }
            }
        }

        // Outstanding Customer & Supplier Balances
        if (summary.topOutstandingCustomers.isNotEmpty() || summary.topOutstandingSuppliers.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Outstanding Balances",
                    actionLabel = "View All",
                    onAction = onOpenCustomersTab
                )
            }
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenCustomersTab)
                                .padding(4.dp)
                        ) {
                            Text("Customer Receivables", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                MoneyUtils.formatRupees(summary.customerOutstandingPaise),
                                style = KhataNumericTypography.rowAmount,
                                color = khataColors.receivable
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenSuppliersTab)
                                .padding(4.dp)
                        ) {
                            Text("Supplier Payables", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                MoneyUtils.formatRupees(summary.supplierOutstandingPaise),
                                style = KhataNumericTypography.rowAmount,
                                color = khataColors.payable
                            )
                        }
                    }
                    if (summary.topOutstandingCustomers.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        summary.topOutstandingCustomers.take(4).forEachIndexed { idx, p ->
                            if (idx > 0) Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenParty(p.party.id) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PartyAvatar(name = p.party.name, imagePath = p.party.profileImagePath, size = 36.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.party.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        p.party.phone.ifBlank { p.party.category },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = MoneyUtils.formatRupees(abs(p.netBalancePaise)),
                                    style = KhataNumericTypography.rowAmount,
                                    color = khataColors.receivable
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions
        item {
            SectionHeader(
                title = strings.recentTransactions,
                actionLabel = if (summary.recentTransactions.isNotEmpty()) "See All" else null,
                onAction = onOpenTransactions
            )
        }

        if (summary.recentTransactions.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        title = "Welcome to KhataPro",
                        subtitle = "Record your first credit or payment entry, or open Customers and Suppliers below to add accounts.",
                        actionLabel = "Open Customers",
                        onAction = onOpenCustomersTab
                    )
                }
            }
        } else {
            items(summary.recentTransactions.take(8), key = { it.transaction.id }) { item ->
                val isGave = item.transaction.type == TransactionType.YOU_GAVE.name
                val amountColor = if (isGave) khataColors.payable else khataColors.receivable
                val badgeBg = if (isGave) khataColors.payableContainer else khataColors.receivableContainer
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                    cornerRadius = 16.dp,
                    onClick = { onOpenTransaction(item.transaction.id) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(badgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isGave) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                contentDescription = if (isGave) strings.youGave else strings.youGot,
                                tint = amountColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.partyName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = buildList {
                                add(DateUtils.formatDateTime(item.transaction.timestamp))
                                add(PaymentMethod.fromString(item.transaction.paymentMethod).displayName)
                            }.joinToString(" • ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.transaction.note.isNotBlank() || item.transaction.description.isNotBlank()) {
                                Text(
                                    text = item.transaction.note.ifBlank { item.transaction.description },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = MoneyUtils.formatRupees(item.transaction.amountPaise),
                                style = KhataNumericTypography.rowAmount,
                                color = amountColor
                            )
                            Text(
                                text = if (isGave) strings.youGave else strings.youGot,
                                style = MaterialTheme.typography.labelSmall,
                                color = amountColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    icon: ImageVector,
    label: String,
    testTag: String,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) MaterialTheme.colorScheme.primary else khataColors.glassSurface,
        border = if (highlight) null else BorderStroke(1.dp, khataColors.glassBorder),
        tonalElevation = 0.dp,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

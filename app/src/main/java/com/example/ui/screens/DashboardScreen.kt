package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.ui.components.AnimatedRupeeText
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.MetricPillCard
import com.example.ui.components.PartyAvatar
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataMotion
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.staggeredReveal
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
    onQuickAddCustomer: () -> Unit,
    onQuickAddSupplier: () -> Unit,
    onQuickGiveCredit: () -> Unit,
    onQuickReceivePayment: () -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand & Business Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredReveal(0),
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                val upiInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = onOpenUpiQr,
                    interactionSource = upiInteraction,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .pressScale(upiInteraction, pressedScale = 0.96f)
                        .testTag("dashboard_upi_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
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

        // Hero Net Ledger Position Card — Total Money to Receive & Total Money to Pay
        item {
            HeroGlassCard(
                modifier = Modifier
                    .staggeredReveal(1)
                    .testTag("dashboard_hero_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.netBalance,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.84f)
                    )
                    StatusPill(
                        text = "${summary.totalActiveCustomers} Cust • ${summary.totalActiveSuppliers} Supp",
                        color = Color.White,
                        containerColor = Color.White.copy(alpha = 0.16f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                AnimatedRupeeText(
                    paise = summary.netPositionPaise,
                    style = KhataNumericTypography.heroAmount,
                    color = Color.White,
                    showSign = true,
                    animateOnFirstLoad = true
                )
                Text(
                    text = when {
                        summary.netPositionPaise > 0 -> "Net receivable across your active accounts"
                        summary.netPositionPaise < 0 -> "Net payable across your active accounts"
                        else -> "All accounts balanced"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.76f)
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.11f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenCustomersTab)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.ArrowDownward,
                                contentDescription = "Total money to receive",
                                tint = Color(0xFF40C995),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "To Receive",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.80f)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        AnimatedRupeeText(
                            paise = summary.totalReceivablesPaise,
                            style = KhataNumericTypography.cardAmount,
                            color = Color(0xFF66E2B1),
                            animateOnFirstLoad = true
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(38.dp)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenSuppliersTab)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = "Total money to pay",
                                tint = Color(0xFFF07878),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "To Pay",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.80f)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        AnimatedRupeeText(
                            paise = summary.totalPayablesPaise,
                            style = KhataNumericTypography.cardAmount,
                            color = Color(0xFFF69999),
                            animateOnFirstLoad = true
                        )
                    }
                }
            }
        }

        // Core Quick Actions: Add Customer, Add Supplier, Give Credit, Receive Payment
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredReveal(2),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrimaryQuickActionTile(
                        icon = Icons.Default.ArrowUpward,
                        title = "Give Credit",
                        subtitle = "Money given / Udhar",
                        accentColor = khataColors.payable,
                        containerColor = khataColors.payableContainer,
                        testTag = "quick_give_credit",
                        onClick = onQuickGiveCredit,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryQuickActionTile(
                        icon = Icons.Default.ArrowDownward,
                        title = "Receive Payment",
                        subtitle = "Money collected",
                        accentColor = khataColors.receivable,
                        containerColor = khataColors.receivableContainer,
                        testTag = "quick_receive_payment",
                        onClick = onQuickReceivePayment,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrimaryQuickActionTile(
                        icon = Icons.Outlined.PersonAdd,
                        title = strings.addCustomer,
                        subtitle = "New customer khata",
                        accentColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        testTag = "quick_add_customer",
                        onClick = onQuickAddCustomer,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryQuickActionTile(
                        icon = Icons.Outlined.Storefront,
                        title = strings.addSupplier,
                        subtitle = "New supplier khata",
                        accentColor = khataColors.goldAccent,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        testTag = "quick_add_supplier",
                        onClick = onQuickAddSupplier,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Today's Activity Card: Today's Transactions, Money Received Today, Money Paid Today
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredReveal(3)
                    .testTag("dashboard_today_card"),
                cornerRadius = 18.dp,
                onClick = onOpenTransactions
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Today,
                                contentDescription = strings.todaySummary,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Today's Activity",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    StatusPill(
                        text = "${summary.todayTransactionCount} txn${if (summary.todayTransactionCount == 1) "" else "s"} today",
                        color = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(khataColors.receivableContainer)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "Received Today",
                            style = MaterialTheme.typography.labelSmall,
                            color = khataColors.receivable
                        )
                        Spacer(Modifier.height(4.dp))
                        AnimatedRupeeText(
                            paise = summary.todayReceivedPaise,
                            style = KhataNumericTypography.cardAmount,
                            color = khataColors.receivable
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(khataColors.payableContainer)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "Paid / Given Today",
                            style = MaterialTheme.typography.labelSmall,
                            color = khataColors.payable
                        )
                        Spacer(Modifier.height(4.dp))
                        AnimatedRupeeText(
                            paise = summary.todayGivenPaise,
                            style = KhataNumericTypography.cardAmount,
                            color = khataColors.payable
                        )
                    }
                }
            }
        }

        // Monthly Summary & Secondary Business Tools Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredReveal(4),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricPillCard(
                    label = strings.monthlyCollection,
                    amountText = MoneyUtils.formatRupees(summary.monthlyReceivedPaise),
                    accentColor = khataColors.receivable,
                    containerColor = khataColors.receivableContainer,
                    icon = Icons.Default.ArrowDownward,
                    subtitle = "Given: ${MoneyUtils.formatRupees(summary.monthlyGivenPaise)}",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenReports
                )
                MetricPillCard(
                    label = "Reports & PDF",
                    amountText = "${summary.totalActiveCustomers + summary.totalActiveSuppliers} Accounts",
                    accentColor = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    icon = Icons.Outlined.Assessment,
                    subtitle = "Statements & export",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenReports
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredReveal(4)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionChip(
                    icon = Icons.Outlined.Assessment,
                    label = strings.navReports,
                    highlight = true,
                    testTag = "quick_reports",
                    onClick = onOpenReports
                )
                QuickActionChip(
                    icon = Icons.Outlined.AccountBalanceWallet,
                    label = "Cashbook",
                    testTag = "quick_cashbook",
                    onClick = onOpenCashbook
                )
                QuickActionChip(
                    icon = Icons.Outlined.NotificationsActive,
                    label = strings.bulkReminders,
                    testTag = "quick_reminders",
                    onClick = onOpenReminders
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
                QuickActionChip(
                    icon = Icons.Outlined.Badge,
                    label = "Business Card",
                    testTag = "quick_business_card",
                    onClick = onOpenBusinessCard
                )
            }
        }

        // Overdue Payments Alert Card (if any)
        if (summary.overdueTransactions.isNotEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredReveal(5)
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

        // Customers with Outstanding Balances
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
                        .staggeredReveal(5)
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
                            Text(
                                "Customer Receivables",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                            Text(
                                "Supplier Payables",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                MoneyUtils.formatRupees(summary.supplierOutstandingPaise),
                                style = KhataNumericTypography.rowAmount,
                                color = khataColors.payable
                            )
                        }
                    }
                    if (summary.topOutstandingCustomers.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        summary.topOutstandingCustomers.take(5).forEachIndexed { idx, p ->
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
                                    Text(
                                        p.party.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
            Box(modifier = Modifier.staggeredReveal(6)) {
                SectionHeader(
                    title = strings.recentTransactions,
                    actionLabel = if (summary.recentTransactions.isNotEmpty()) "See All" else null,
                    onAction = onOpenTransactions
                )
            }
        }

        if (summary.recentTransactions.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        title = "Welcome to Khata Pro",
                        subtitle = "Add your first customer or supplier above, or record a credit or payment entry to start your ledger.",
                        actionLabel = "Add Customer",
                        onAction = onQuickAddCustomer
                    )
                }
            }
        } else {
            items(
                items = summary.recentTransactions.take(8),
                key = { it.transaction.id },
                contentType = { "recent_txn" }
            ) { item ->
                val isGave = item.transaction.type == TransactionType.YOU_GAVE.name
                val amountColor = if (isGave) khataColors.payable else khataColors.receivable
                val badgeBg = if (isGave) khataColors.payableContainer else khataColors.receivableContainer
                val formattedDate = remember(item.transaction.timestamp, item.transaction.paymentMethod) {
                    "${DateUtils.formatDateTime(item.transaction.timestamp)} • ${PaymentMethod.fromString(item.transaction.paymentMethod).displayName}"
                }
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = tween(200, easing = KhataMotion.EmphasizedDecelerate),
                            fadeOutSpec = tween(150),
                            placementSpec = KhataMotion.listPlacementSpring
                        ),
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
                            Text(
                                text = formattedDate,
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
private fun PrimaryQuickActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val khataColors = LocalKhataColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(16.dp),
        color = khataColors.glassSurface,
        border = BorderStroke(1.dp, khataColors.glassBorder),
        tonalElevation = 0.dp,
        shadowElevation = if (khataColors.isDark) 0.dp else 1.dp,
        modifier = modifier
            .pressScale(interactionSource, pressedScale = 0.96f)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) MaterialTheme.colorScheme.primary else khataColors.glassSurface,
        border = if (highlight) null else BorderStroke(1.dp, khataColors.glassBorder),
        tonalElevation = 0.dp,
        modifier = Modifier
            .pressScale(interactionSource, pressedScale = 0.96f)
            .testTag(testTag)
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

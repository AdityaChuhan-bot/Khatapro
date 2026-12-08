package com.example.ui.screens

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppSettings
import com.example.data.local.dao.TransactionWithParty
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.data.repository.DashboardSummary
import com.example.ui.components.AnimatedRupeeText
import com.example.ui.components.CashflowSparkline
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.KhataBalancePill
import com.example.ui.components.KhataPullToRefreshBox
import com.example.ui.components.LocalBottomBarScrollConnection
import com.example.ui.components.PartyAvatar
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TransactionRowContent
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataMotion
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.springScrollReveal
import com.example.ui.theme.staggeredReveal
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import kotlin.math.abs

private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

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
    modifier: Modifier = Modifier,
    allTransactions: List<TransactionWithParty> = emptyList(),
    onRefresh: () -> Unit = {}
) {
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current
    val haptic = LocalHapticFeedback.current
    val bottomBarScrollConnection = LocalBottomBarScrollConnection.current

    // Build 7-day cumulative cashflow sparkline points from recent transactions
    val sparklineSource = if (allTransactions.isNotEmpty()) allTransactions else summary.recentTransactions
    val sparklinePoints = remember(sparklineSource) {
        val todayStart = DateUtils.startOfTodayMillis(System.currentTimeMillis())
        val startWindow = todayStart - 6L * ONE_DAY_MS
        val dailyNet = FloatArray(7) { 0f }
        sparklineSource.forEach { item ->
            val ts = item.transaction.timestamp
            if (ts >= startWindow) {
                val dayIdx = ((DateUtils.startOfTodayMillis(ts) - startWindow) / ONE_DAY_MS).toInt()
                if (dayIdx in 0..6) {
                    val delta = if (item.transaction.type == TransactionType.YOU_GOT.name) {
                        item.transaction.amountPaise / 100f
                    } else {
                        -(item.transaction.amountPaise / 100f)
                    }
                    dailyNet[dayIdx] += delta
                }
            }
        }
        var running = 0f
        dailyNet.map { d ->
            running += d
            running
        }
    }

    KhataPullToRefreshBox(
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(bottomBarScrollConnection)
                .testTag("dashboard_screen"),
            contentPadding = PaddingValues(
                start = KhataTokens.ScreenHorizontalPadding,
                end = KhataTokens.ScreenHorizontalPadding,
                top = KhataTokens.CompactCardPadding,
                bottom = 104.dp
            ),
            verticalArrangement = Arrangement.spacedBy(KhataTokens.SectionSpacing)
        ) {
            // 1. Clean Executive Brand Header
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
                        Spacer(Modifier.height(KhataTokens.SpacingXxs))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = "Verified offline ledger",
                                tint = khataColors.receivable,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(KhataTokens.SpacingXs))
                            Text(
                                text = strings.zeroAdsBanner,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(KhataTokens.ItemSpacing))
                    val upiInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenUpiQr()
                        },
                        interactionSource = upiInteraction,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(KhataTokens.CardBorderWidth, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .heightIn(min = KhataTokens.MinTouchTarget)
                            .pressScale(upiInteraction)
                            .testTag("dashboard_upi_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = KhataTokens.SpacingMd,
                                vertical = KhataTokens.ItemSpacing
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.QrCode2,
                                contentDescription = strings.upiQr,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(KhataTokens.SpacingXs + KhataTokens.SpacingXxs))
                            Text(
                                text = "UPI QR",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // 2. Executive Net Position Hero Card with Gradient Mesh, Animated Count-Up & 7-Day Sparkline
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
                            text = strings.netBalance.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = khataColors.onHeroMuted
                        )
                        StatusPill(
                            text = "${summary.totalActiveCustomers} Cust • ${summary.totalActiveSuppliers} Supp",
                            color = khataColors.onHero,
                            containerColor = khataColors.heroSurfaceOverlay
                        )
                    }
                    Spacer(Modifier.height(KhataTokens.SpacingSm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            AnimatedRupeeText(
                                paise = summary.netPositionPaise,
                                style = KhataNumericTypography.heroAmount,
                                color = khataColors.onHero,
                                showSign = true,
                                animateOnFirstLoad = true
                            )
                            Spacer(Modifier.height(KhataTokens.SpacingXxs))
                            Text(
                                text = when {
                                    summary.netPositionPaise > 0 -> "Net receivable across active accounts"
                                    summary.netPositionPaise < 0 -> "Net payable across active accounts"
                                    else -> "All active accounts are balanced"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = khataColors.onHeroMuted.copy(alpha = 0.90f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(KhataTokens.SpacingMd))
                        Column(horizontalAlignment = Alignment.End) {
                            CashflowSparkline(
                                points = sparklinePoints,
                                lineColor = if (summary.netPositionPaise >= 0L) khataColors.heroPositive else khataColors.heroNegative,
                                modifier = Modifier
                                    .width(94.dp)
                                    .height(42.dp)
                                    .testTag("dashboard_sparkline")
                            )
                            Spacer(Modifier.height(KhataTokens.SpacingXxs))
                            Text(
                                text = "7-Day Flow",
                                style = MaterialTheme.typography.labelSmall,
                                color = khataColors.onHeroMuted.copy(alpha = 0.80f)
                            )
                        }
                    }

                    // Proportional Receivables vs. Payables Bar
                    val totalExposure = summary.totalReceivablesPaise + summary.totalPayablesPaise
                    if (totalExposure > 0L) {
                        val recRatio = (summary.totalReceivablesPaise.toFloat() / totalExposure.toFloat()).coerceIn(0.06f, 0.94f)
                        Spacer(Modifier.height(KhataTokens.CompactCardPadding))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(KhataTokens.PillRadius))
                                .background(khataColors.heroSurfaceOverlay)
                        ) {
                            if (summary.totalReceivablesPaise > 0L) {
                                Box(
                                    modifier = Modifier
                                        .weight(if (summary.totalPayablesPaise > 0L) recRatio else 1f)
                                        .height(5.dp)
                                        .background(khataColors.heroPositive)
                                )
                            }
                            if (summary.totalReceivablesPaise > 0L && summary.totalPayablesPaise > 0L) {
                                Spacer(Modifier.width(KhataTokens.SpacingXxs))
                            }
                            if (summary.totalPayablesPaise > 0L) {
                                Box(
                                    modifier = Modifier
                                        .weight(if (summary.totalReceivablesPaise > 0L) 1f - recRatio else 1f)
                                        .height(5.dp)
                                        .background(khataColors.heroNegative)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(KhataTokens.SpacingLg))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KhataTokens.SpacingMd))
                            .background(khataColors.heroSurfaceOverlay)
                            .padding(horizontal = KhataTokens.CompactCardPadding, vertical = KhataTokens.SpacingMd),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(KhataTokens.SpacingSm))
                                .clickable(onClick = onOpenCustomersTab)
                                .padding(vertical = KhataTokens.SpacingXxs)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.ArrowDownward,
                                    contentDescription = "Total money to receive",
                                    tint = khataColors.heroPositive,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(KhataTokens.SpacingXs))
                                Text(
                                    text = "To Receive",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = khataColors.onHeroMuted
                                )
                            }
                            Spacer(Modifier.height(KhataTokens.SpacingXs))
                            AnimatedRupeeText(
                                paise = summary.totalReceivablesPaise,
                                style = KhataNumericTypography.cardAmount,
                                color = khataColors.heroPositive,
                                animateOnFirstLoad = true
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(KhataTokens.DividerThickness)
                                .height(36.dp)
                                .background(khataColors.heroBorder)
                        )
                        Spacer(Modifier.width(KhataTokens.CompactCardPadding))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(KhataTokens.SpacingSm))
                                .clickable(onClick = onOpenSuppliersTab)
                                .padding(vertical = KhataTokens.SpacingXxs)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.ArrowUpward,
                                    contentDescription = "Total money to pay",
                                    tint = khataColors.heroNegative,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(KhataTokens.SpacingXs))
                                Text(
                                    text = "To Pay",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = khataColors.onHeroMuted
                                )
                            }
                            Spacer(Modifier.height(KhataTokens.SpacingXs))
                            AnimatedRupeeText(
                                paise = summary.totalPayablesPaise,
                                style = KhataNumericTypography.cardAmount,
                                color = khataColors.heroNegative,
                                animateOnFirstLoad = true
                            )
                        }
                    }
                }
            }

            // 3. Quick Actions — Structured 2x2 Action Grid with Haptic Feedback
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredReveal(2),
                    verticalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
                    ) {
                        PrimaryQuickActionTile(
                            icon = Icons.Default.ArrowUpward,
                            title = "Give Credit",
                            subtitle = "Record money given",
                            accentColor = khataColors.payable,
                            containerColor = khataColors.payableContainer,
                            testTag = "quick_give_credit",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onQuickGiveCredit()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryQuickActionTile(
                            icon = Icons.Default.ArrowDownward,
                            title = "Receive Payment",
                            subtitle = "Record money received",
                            accentColor = khataColors.receivable,
                            containerColor = khataColors.receivableContainer,
                            testTag = "quick_receive_payment",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onQuickReceivePayment()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
                    ) {
                        PrimaryQuickActionTile(
                            icon = Icons.Outlined.PersonAdd,
                            title = strings.addCustomer,
                            subtitle = "Create customer ledger",
                            accentColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            testTag = "quick_add_customer",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onQuickAddCustomer()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryQuickActionTile(
                            icon = Icons.Outlined.Storefront,
                            title = strings.addSupplier,
                            subtitle = "Create supplier ledger",
                            accentColor = MaterialTheme.colorScheme.secondary,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            testTag = "quick_add_supplier",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onQuickAddSupplier()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Unified Cashflow Summary (Today's Activity + Monthly Overview)
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredReveal(3)
                        .testTag("dashboard_today_card"),
                    contentPadding = KhataTokens.CardPadding
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenTransactions),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Today's Activity",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StatusPill(
                            text = "${summary.todayTransactionCount} txn${if (summary.todayTransactionCount == 1) "" else "s"} today",
                            color = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                    Spacer(Modifier.height(KhataTokens.CompactCardPadding))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpacingMd)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(KhataTokens.ControlRadius))
                                .background(khataColors.receivableContainer)
                                .clickable(onClick = onOpenTransactions)
                                .padding(horizontal = KhataTokens.SpacingMd, vertical = KhataTokens.ItemSpacing)
                        ) {
                            Text(
                                text = "Received Today",
                                style = MaterialTheme.typography.labelSmall,
                                color = khataColors.receivable
                            )
                            Spacer(Modifier.height(KhataTokens.SpacingXs))
                            AnimatedRupeeText(
                                paise = summary.todayReceivedPaise,
                                style = KhataNumericTypography.cardAmount,
                                color = khataColors.receivable
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(KhataTokens.ControlRadius))
                                .background(khataColors.payableContainer)
                                .clickable(onClick = onOpenTransactions)
                                .padding(horizontal = KhataTokens.SpacingMd, vertical = KhataTokens.ItemSpacing)
                        ) {
                            Text(
                                text = "Paid / Given Today",
                                style = MaterialTheme.typography.labelSmall,
                                color = khataColors.payable
                            )
                            Spacer(Modifier.height(KhataTokens.SpacingXs))
                            AnimatedRupeeText(
                                paise = summary.todayGivenPaise,
                                style = KhataNumericTypography.cardAmount,
                                color = khataColors.payable
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = KhataTokens.CompactCardPadding),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KhataTokens.SpacingSm))
                            .clickable(onClick = onOpenReports)
                            .padding(vertical = KhataTokens.SpacingXxs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "THIS MONTH",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(KhataTokens.SpacingXxs))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpacingXs + KhataTokens.SpacingXxs)
                            ) {
                                Text(
                                    text = "In",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = khataColors.receivable
                                )
                                AnimatedRupeeText(
                                    paise = summary.monthlyReceivedPaise,
                                    style = KhataNumericTypography.rowAmount,
                                    color = khataColors.receivable,
                                    animateOnFirstLoad = true
                                )
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Out",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = khataColors.payable
                                )
                                AnimatedRupeeText(
                                    paise = summary.monthlyGivenPaise,
                                    style = KhataNumericTypography.rowAmount,
                                    color = khataColors.payable,
                                    animateOnFirstLoad = true
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Reports",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = "Open reports",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // 5. Business Tools Strip
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredReveal(4)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)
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
                        label = if (lowStockCount > 0) "${strings.inventory} ($lowStockCount)" else strings.inventory,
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

            // 6. Overdue Payments Alert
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
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(KhataTokens.SpacingSm))
                                        .background(khataColors.warningContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = strings.overduePayments,
                                        tint = khataColors.warning,
                                        modifier = Modifier.size(KhataTokens.IconSm)
                                    )
                                }
                                Spacer(Modifier.width(KhataTokens.ItemSpacing))
                                Text(
                                    text = "${strings.overduePayments} (${summary.overdueTransactions.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Remind",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(KhataTokens.SpacingMd))
                        summary.overdueTransactions.take(3).forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = KhataTokens.ItemSpacing),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = KhataTokens.MinTouchTarget)
                                    .clickable { onOpenParty(item.transaction.partyId) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.partyName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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

            // 7. Outstanding Balances Card
            if (summary.topOutstandingCustomers.isNotEmpty() || summary.topOutstandingSuppliers.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.staggeredReveal(6),
                        verticalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)
                    ) {
                        SectionHeader(
                            title = "Outstanding Balances",
                            actionLabel = "View All",
                            onAction = onOpenCustomersTab
                        )
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .springScrollReveal()
                                .animateContentSize(KhataMotion.contentSizeSpring),
                            contentPadding = KhataTokens.CardPadding
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(KhataTokens.SpacingSm))
                                        .clickable(onClick = onOpenCustomersTab)
                                        .padding(vertical = KhataTokens.SpacingXxs)
                                ) {
                                    Text(
                                        text = "Customer Receivables",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(KhataTokens.SpacingXxs))
                                    AnimatedRupeeText(
                                        paise = summary.customerOutstandingPaise,
                                        style = KhataNumericTypography.rowAmount,
                                        color = khataColors.receivable,
                                        animateOnFirstLoad = true
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(KhataTokens.DividerThickness)
                                        .height(30.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                                Spacer(Modifier.width(KhataTokens.CompactCardPadding))
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(KhataTokens.SpacingSm))
                                        .clickable(onClick = onOpenSuppliersTab)
                                        .padding(vertical = KhataTokens.SpacingXxs)
                                ) {
                                    Text(
                                        text = "Supplier Payables",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(KhataTokens.SpacingXxs))
                                    AnimatedRupeeText(
                                        paise = summary.supplierOutstandingPaise,
                                        style = KhataNumericTypography.rowAmount,
                                        color = khataColors.payable,
                                        animateOnFirstLoad = true
                                    )
                                }
                            }
                            if (summary.topOutstandingCustomers.isNotEmpty()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = KhataTokens.SpacingMd),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                summary.topOutstandingCustomers.take(5).forEachIndexed { idx, p ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = KhataTokens.ItemSpacing),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = KhataTokens.MinTouchTarget)
                                            .clickable { onOpenParty(p.party.id) }
                                            .padding(vertical = KhataTokens.SpacingXxs),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        PartyAvatar(
                                            name = p.party.name,
                                            imagePath = p.party.profileImagePath,
                                            size = KhataTokens.AvatarSm
                                        )
                                        Spacer(Modifier.width(KhataTokens.SpacingMd))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = p.party.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = p.party.phone.ifBlank { p.party.category },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(KhataTokens.SpacingSm))
                                        KhataBalancePill(
                                            amountPaise = abs(p.netBalancePaise),
                                            label = "Due",
                                            accentColor = khataColors.receivable,
                                            containerColor = khataColors.receivableContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 8. Recent Transactions — Unified Banking-Grade Ledger Card
            item {
                Column(
                    modifier = Modifier.staggeredReveal(7),
                    verticalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)
                ) {
                    SectionHeader(
                        title = strings.recentTransactions,
                        actionLabel = if (summary.recentTransactions.isNotEmpty()) "See All" else null,
                        onAction = onOpenTransactions
                    )
                    if (summary.recentTransactions.isEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            EmptyStateView(
                                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                title = "Welcome to Khata Pro",
                                subtitle = "Add your first customer or supplier above, or record a credit or payment entry to begin tracking your ledger.",
                                actionLabel = "Add Customer",
                                onAction = onQuickAddCustomer
                            )
                        }
                    } else {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .springScrollReveal(),
                            contentPadding = 0.dp
                        ) {
                            val recentList = summary.recentTransactions.take(8)
                            recentList.forEachIndexed { idx, item ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = KhataTokens.CardPadding),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                    )
                                }
                                val isGave = item.transaction.type == TransactionType.YOU_GAVE.name
                                val formattedSub = remember(item.transaction.timestamp, item.transaction.paymentMethod) {
                                    "${DateUtils.formatDateTime(item.transaction.timestamp)} • ${PaymentMethod.fromString(item.transaction.paymentMethod).displayName}"
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenTransaction(item.transaction.id) }
                                        .padding(
                                            horizontal = KhataTokens.CardPadding,
                                            vertical = KhataTokens.SpacingMd
                                        )
                                ) {
                                    TransactionRowContent(
                                        partyName = item.partyName,
                                        subtitle = formattedSub,
                                        noteText = item.transaction.note.ifBlank { item.transaction.description }.takeIf { it.isNotBlank() },
                                        referenceText = item.transaction.referenceNumber.takeIf { it.isNotBlank() },
                                        amountPaise = item.transaction.amountPaise,
                                        isGave = isGave,
                                        directionLabel = if (isGave) strings.youGave else strings.youGot
                                    )
                                }
                            }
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
        shape = RoundedCornerShape(KhataTokens.CardRadius),
        color = khataColors.glassSurface,
        border = BorderStroke(KhataTokens.CardBorderWidth, khataColors.glassBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .heightIn(min = KhataTokens.MinTouchTarget)
            .pressScale(interactionSource)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = KhataTokens.SpacingMd, vertical = KhataTokens.SpacingMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(KhataTokens.AvatarSm)
                    .clip(RoundedCornerShape(KhataTokens.IconTileRadius))
                    .background(containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(KhataTokens.ItemSpacing))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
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
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(KhataTokens.ControlRadius),
        color = if (highlight) MaterialTheme.colorScheme.primary else khataColors.glassSurface,
        border = if (highlight) null else BorderStroke(KhataTokens.CardBorderWidth, khataColors.glassBorder),
        tonalElevation = 0.dp,
        modifier = Modifier
            .heightIn(min = KhataTokens.MinTouchTarget)
            .pressScale(interactionSource)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = KhataTokens.CompactCardPadding,
                vertical = KhataTokens.ItemSpacing
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(KhataTokens.IconSm)
            )
            Spacer(Modifier.width(KhataTokens.SpacingSm))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.TransactionWithParty
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.KhataPullToRefreshBox
import com.example.ui.components.KhataSearchField
import com.example.ui.components.KhataStickyDateHeader
import com.example.ui.components.KhataTopAppBar
import com.example.ui.components.LocalBottomBarScrollConnection
import com.example.ui.components.StatusPill
import com.example.ui.components.SummaryMetricStrip
import com.example.ui.components.TransactionRowContent
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataMotion
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.springScrollReveal
import com.example.ui.theme.staggeredReveal
import com.example.util.DateUtils
import com.example.util.MoneyUtils

private enum class TransactionDateFilter(val label: String) {
    ALL("All Time"),
    TODAY("Today"),
    WEEK("7 Days"),
    MONTH("This Month")
}

private const val DAY_MS = 24L * 60L * 60L * 1000L

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionsScreen(
    transactions: List<TransactionWithParty>,
    auditLogs: List<AuditLogEntity>,
    onOpenTransaction: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onAddTransaction: (() -> Unit)? = null,
    onRefresh: () -> Unit = {}
) {
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current
    val bottomBarScrollConnection = LocalBottomBarScrollConnection.current

    var showAuditTrail by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var methodFilter by remember { mutableStateOf<PaymentMethod?>(null) }
    var dateFilter by remember { mutableStateOf(TransactionDateFilter.ALL) }

    val hasActiveFilters = searchQuery.isNotBlank() ||
        typeFilter != null ||
        methodFilter != null ||
        dateFilter != TransactionDateFilter.ALL

    val filtered = remember(transactions, searchQuery, typeFilter, methodFilter, dateFilter) {
        val q = searchQuery.trim().lowercase()
        val now = System.currentTimeMillis()
        val minTime = when (dateFilter) {
            TransactionDateFilter.ALL -> Long.MIN_VALUE
            TransactionDateFilter.TODAY -> DateUtils.startOfTodayMillis(now)
            TransactionDateFilter.WEEK -> DateUtils.startOfWeekMillis(now)
            TransactionDateFilter.MONTH -> DateUtils.startOfMonthMillis(now)
        }
        transactions.filter { item ->
            val t = item.transaction
            val matchesDate = t.timestamp >= minTime
            val matchesType = typeFilter == null || t.type == typeFilter!!.name
            val matchesMethod = methodFilter == null || t.paymentMethod == methodFilter!!.name
            val matchesQuery = q.isEmpty() ||
                item.partyName.lowercase().contains(q) ||
                item.partyPhone.lowercase().contains(q) ||
                t.description.lowercase().contains(q) ||
                t.note.lowercase().contains(q) ||
                t.referenceNumber.lowercase().contains(q) ||
                MoneyUtils.paiseToPlainRupees(t.amountPaise).contains(q) ||
                MoneyUtils.formatRupees(t.amountPaise).lowercase().contains(q)
            matchesDate && matchesType && matchesMethod && matchesQuery
        }
    }

    val groupedByDay = remember(filtered) {
        val todayStart = DateUtils.startOfTodayMillis(System.currentTimeMillis())
        val yesterdayStart = todayStart - DAY_MS
        filtered.groupBy { DateUtils.startOfTodayMillis(it.transaction.timestamp) }
            .entries
            .sortedByDescending { it.key }
            .map { (dayMillis, items) ->
                val label = when (dayMillis) {
                    todayStart -> "Today"
                    yesterdayStart -> "Yesterday"
                    else -> DateUtils.formatShortDate(dayMillis)
                }
                Triple(dayMillis, label, items)
            }
    }

    val totalGave = remember(filtered) {
        filtered.filter { it.transaction.type == TransactionType.YOU_GAVE.name }.sumOf { it.transaction.amountPaise }
    }
    val totalGot = remember(filtered) {
        filtered.filter { it.transaction.type == TransactionType.YOU_GOT.name }.sumOf { it.transaction.amountPaise }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("transactions_screen")
    ) {
        if (onBack != null) {
            KhataTopAppBar(
                title = strings.navTransactions,
                subtitle = "${filtered.size} of ${transactions.size} entries",
                onBack = onBack
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = KhataTokens.ScreenHorizontalPadding)
        ) {
            if (onBack == null) {
                Spacer(Modifier.height(KhataTokens.CompactCardPadding))
                Column(modifier = Modifier.staggeredReveal(0)) {
                    Text(text = strings.navTransactions, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "${filtered.size} of ${transactions.size} entries",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(KhataTokens.SpacingMd))

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredReveal(1)
            ) {
                SegmentedButton(
                    selected = !showAuditTrail,
                    onClick = { showAuditTrail = false },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("Ledger (${transactions.size})") }
                SegmentedButton(
                    selected = showAuditTrail,
                    onClick = { showAuditTrail = true },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("Audit Trail (${auditLogs.size})") }
            }

            Spacer(Modifier.height(KhataTokens.SpacingMd))

            AnimatedContent(
                targetState = showAuditTrail,
                transitionSpec = {
                    fadeIn(tween(180, easing = KhataMotion.EmphasizedDecelerate)) togetherWith
                        fadeOut(tween(120, easing = KhataMotion.StandardEasing))
                },
                label = "transactionsTabContent",
                modifier = Modifier.weight(1f)
            ) { auditMode ->
                if (!auditMode) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        KhataSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = "Search party, phone, amount, note, UTR...",
                            modifier = Modifier
                                .staggeredReveal(2)
                                .testTag("transactions_search_input")
                        )
                        Spacer(Modifier.height(KhataTokens.SpacingSm))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .staggeredReveal(3)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasActiveFilters) {
                                AssistChip(
                                    onClick = {
                                        searchQuery = ""
                                        typeFilter = null
                                        methodFilter = null
                                        dateFilter = TransactionDateFilter.ALL
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear filters",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = { Text("Reset", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                            TransactionDateFilter.entries.forEach { df ->
                                FilterChip(
                                    selected = dateFilter == df,
                                    onClick = { dateFilter = df },
                                    label = { Text(df.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                            FilterChip(
                                selected = typeFilter == TransactionType.YOU_GAVE,
                                onClick = { typeFilter = if (typeFilter == TransactionType.YOU_GAVE) null else TransactionType.YOU_GAVE },
                                label = { Text(strings.youGave, style = MaterialTheme.typography.labelSmall) }
                            )
                            FilterChip(
                                selected = typeFilter == TransactionType.YOU_GOT,
                                onClick = { typeFilter = if (typeFilter == TransactionType.YOU_GOT) null else TransactionType.YOU_GOT },
                                label = { Text(strings.youGot, style = MaterialTheme.typography.labelSmall) }
                            )
                            PaymentMethod.entries.forEach { method ->
                                FilterChip(
                                    selected = methodFilter == method,
                                    onClick = { methodFilter = if (methodFilter == method) null else method },
                                    label = { Text(method.displayName, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Spacer(Modifier.height(KhataTokens.SpacingSm))

                        SummaryMetricStrip(
                            leftLabel = "Filtered Given",
                            leftPaise = totalGave,
                            leftColor = khataColors.payable,
                            rightLabel = "Filtered Received",
                            rightPaise = totalGot,
                            rightColor = khataColors.receivable
                        )

                        Spacer(Modifier.height(KhataTokens.ItemSpacing))

                        KhataPullToRefreshBox(
                            onRefresh = onRefresh,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (filtered.isEmpty()) {
                                EmptyStateView(
                                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                    title = if (hasActiveFilters) "No matching entries" else "No transactions yet",
                                    subtitle = if (hasActiveFilters) "Try clearing your search or filter selections." else strings.noEntriesYet,
                                    actionLabel = when {
                                        hasActiveFilters -> "Clear Filters"
                                        onAddTransaction != null -> strings.addEntry
                                        else -> null
                                    },
                                    onAction = when {
                                        hasActiveFilters -> ({
                                            searchQuery = ""
                                            typeFilter = null
                                            methodFilter = null
                                            dateFilter = TransactionDateFilter.ALL
                                        })
                                        onAddTransaction != null -> onAddTransaction
                                        else -> null
                                    }
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .nestedScroll(bottomBarScrollConnection),
                                    contentPadding = PaddingValues(top = KhataTokens.SpacingXxs, bottom = 104.dp),
                                    verticalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
                                ) {
                                    groupedByDay.forEach { (dayKey, dateLabel, dayItems) ->
                                        stickyHeader(key = "hdr_$dayKey") {
                                            KhataStickyDateHeader(
                                                dateLabel = dateLabel,
                                                countLabel = "${dayItems.size} ${if (dayItems.size == 1) "entry" else "entries"}"
                                            )
                                        }
                                        itemsIndexed(
                                            items = dayItems,
                                            key = { _, item -> item.transaction.id },
                                            contentType = { _, _ -> "txn_row" }
                                        ) { idx, item ->
                                            val txn = item.transaction
                                            val isGave = txn.type == TransactionType.YOU_GAVE.name
                                            val formattedSub = remember(txn.timestamp, txn.paymentMethod) {
                                                "${DateUtils.formatTimeOnly(txn.timestamp)} • ${PaymentMethod.fromString(txn.paymentMethod).displayName}"
                                            }
                                            GlassCard(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .staggeredReveal(idx.coerceAtMost(5))
                                                    .springScrollReveal()
                                                    .animateItem(
                                                        fadeInSpec = tween(220, easing = KhataMotion.EmphasizedDecelerate),
                                                        fadeOutSpec = tween(150),
                                                        placementSpec = KhataMotion.listPlacementSpring
                                                    ),
                                                cornerRadius = KhataTokens.CardRadius,
                                                contentPadding = KhataTokens.CompactCardPadding,
                                                onClick = { onOpenTransaction(txn.id) }
                                            ) {
                                                TransactionRowContent(
                                                    partyName = item.partyName,
                                                    subtitle = formattedSub,
                                                    noteText = when {
                                                        txn.note.isNotBlank() -> txn.note
                                                        txn.description.isNotBlank() -> txn.description
                                                        else -> null
                                                    },
                                                    referenceText = txn.referenceNumber.takeIf { it.isNotBlank() },
                                                    amountPaise = txn.amountPaise,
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
                } else {
                    KhataPullToRefreshBox(
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (auditLogs.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.Outlined.History,
                                title = "Audit trail is empty",
                                subtitle = "Every transaction creation, edit, deletion, restoration, and backup import is automatically recorded here."
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(bottomBarScrollConnection),
                                contentPadding = PaddingValues(top = KhataTokens.SpacingXxs, bottom = 104.dp),
                                verticalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
                            ) {
                                itemsIndexed(
                                    items = auditLogs,
                                    key = { _, log -> log.id },
                                    contentType = { _, _ -> "audit_row" }
                                ) { idx, log ->
                                    val formattedAuditTime = remember(log.timestamp) { DateUtils.formatDateTime(log.timestamp) }
                                    GlassCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .staggeredReveal(idx.coerceAtMost(5))
                                            .springScrollReveal()
                                            .animateItem(
                                                fadeInSpec = tween(220, easing = KhataMotion.EmphasizedDecelerate),
                                                fadeOutSpec = tween(150),
                                                placementSpec = KhataMotion.listPlacementSpring
                                            ),
                                        cornerRadius = KhataTokens.CardRadius,
                                        contentPadding = KhataTokens.CompactCardPadding
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusPill(
                                                text = "${log.entityType} • ${log.action}",
                                                color = MaterialTheme.colorScheme.primary,
                                                containerColor = MaterialTheme.colorScheme.primaryContainer
                                            )
                                            Text(
                                                text = formattedAuditTime,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(KhataTokens.SpacingXs + KhataTokens.SpacingXxs))
                                        Text(
                                            text = log.summary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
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
}

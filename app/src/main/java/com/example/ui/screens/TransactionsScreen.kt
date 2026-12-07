package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.TransactionWithParty
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.ui.components.AnimatedRupeeText
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataMotion
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.staggeredReveal
import com.example.util.DateUtils
import com.example.util.MoneyUtils

private enum class TransactionDateFilter(val label: String) {
    ALL("All Time"),
    TODAY("Today"),
    WEEK("7 Days"),
    MONTH("This Month")
}

@Composable
fun TransactionsScreen(
    transactions: List<TransactionWithParty>,
    auditLogs: List<AuditLogEntity>,
    onOpenTransaction: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current

    var showAuditTrail by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var methodFilter by remember { mutableStateOf<PaymentMethod?>(null) }
    var dateFilter by remember { mutableStateOf(TransactionDateFilter.ALL) }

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
                t.description.lowercase().contains(q) ||
                t.note.lowercase().contains(q) ||
                t.referenceNumber.lowercase().contains(q)
            matchesDate && matchesType && matchesMethod && matchesQuery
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
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredReveal(0),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("transactions_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
            }
            Text(text = strings.navTransactions, style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(10.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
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

        Spacer(Modifier.height(10.dp))

        AnimatedContent(
            targetState = showAuditTrail,
            transitionSpec = {
                fadeIn(tween(220, easing = KhataMotion.EmphasizedDecelerate)) togetherWith
                    fadeOut(tween(140, easing = KhataMotion.StandardEasing))
            },
            label = "transactionsTabContent"
        ) { auditMode ->
            if (!auditMode) {
                Column(modifier = Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search party, payment note, UTR ref...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transactions_search_input")
                    )
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TransactionDateFilter.entries.forEach { df ->
                            FilterChip(
                                selected = dateFilter == df,
                                onClick = { dateFilter = df },
                                label = { Text(df.label) }
                            )
                        }
                        FilterChip(
                            selected = typeFilter == TransactionType.YOU_GAVE,
                            onClick = { typeFilter = if (typeFilter == TransactionType.YOU_GAVE) null else TransactionType.YOU_GAVE },
                            label = { Text(strings.youGave) }
                        )
                        FilterChip(
                            selected = typeFilter == TransactionType.YOU_GOT,
                            onClick = { typeFilter = if (typeFilter == TransactionType.YOU_GOT) null else TransactionType.YOU_GOT },
                            label = { Text(strings.youGot) }
                        )
                        PaymentMethod.entries.forEach { method ->
                            FilterChip(
                                selected = methodFilter == method,
                                onClick = { methodFilter = if (methodFilter == method) null else method },
                                label = { Text(method.displayName) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Filtered Given", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AnimatedRupeeText(totalGave, style = KhataNumericTypography.rowAmount, color = khataColors.payable)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Filtered Received", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AnimatedRupeeText(totalGot, style = KhataNumericTypography.rowAmount, color = khataColors.receivable)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    if (filtered.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                            title = "No matching entries",
                            subtitle = strings.noEntriesYet
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = filtered,
                                key = { it.transaction.id },
                                contentType = { "txn_row" }
                            ) { item ->
                                val txn = item.transaction
                                val isGave = txn.type == TransactionType.YOU_GAVE.name
                                val color = if (isGave) khataColors.payable else khataColors.receivable
                                val container = if (isGave) khataColors.payableContainer else khataColors.receivableContainer
                                val formattedSub = remember(txn.timestamp, txn.paymentMethod) {
                                    "${DateUtils.formatDateTime(txn.timestamp)} • ${PaymentMethod.fromString(txn.paymentMethod).displayName}"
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
                                    onClick = { onOpenTransaction(txn.id) }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(container),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isGave) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                                contentDescription = null,
                                                tint = color,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.partyName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                formattedSub,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                    if (txn.note.isNotBlank()) {
                                        Text(
                                            text = "Note: ${txn.note}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else if (txn.description.isNotBlank()) {
                                        Text(
                                            text = txn.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (txn.referenceNumber.isNotBlank()) {
                                        Text(
                                            text = "Ref: ${txn.referenceNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = MoneyUtils.formatRupees(txn.amountPaise),
                                        style = KhataNumericTypography.rowAmount,
                                        color = color
                                    )
                                    Text(
                                        text = if (isGave) strings.youGave else strings.youGot,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = color
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        } else {
                if (auditLogs.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.History,
                        title = "Audit trail is empty",
                        subtitle = "Every transaction creation, edit, deletion, restoration, and backup import is automatically logged here."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = auditLogs,
                            key = { it.id },
                            contentType = { "audit_row" }
                        ) { log ->
                            val formattedAuditTime = remember(log.timestamp) { DateUtils.formatDateTime(log.timestamp) }
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = tween(200, easing = KhataMotion.EmphasizedDecelerate),
                                        fadeOutSpec = tween(150),
                                        placementSpec = KhataMotion.listPlacementSpring
                                    ),
                                cornerRadius = 14.dp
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
                                Spacer(Modifier.height(6.dp))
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

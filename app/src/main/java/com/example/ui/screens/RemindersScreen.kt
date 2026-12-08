package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.entity.CommunicationLogEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.KhataBalancePill
import com.example.ui.components.KhataPullToRefreshBox
import com.example.ui.components.KhataTopAppBar
import com.example.ui.components.PartyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.showErrorWithRetry
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.springScaleEntrance
import com.example.ui.theme.staggeredReveal
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import com.example.util.DirectSmsResult
import com.example.util.MoneyUtils
import kotlinx.coroutines.launch

private enum class BulkChannel { SMS, WHATSAPP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    parties: List<PartyWithSummary>,
    logs: List<CommunicationLogEntity>,
    settings: AppSettings,
    onRecordCommunication: (CommunicationLogEntity) -> Unit,
    onBack: () -> Unit,
    onEmitMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val dueParties = remember(parties) {
        parties.filter { it.netBalancePaise > 0L }.sortedByDescending { it.netBalancePaise }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val selectedIds = remember { mutableStateListOf<Long>() }
    var customTemplate by remember(settings.customReminderTemplate, settings.language) {
        mutableStateOf(
            settings.customReminderTemplate.ifBlank {
                CommunicationUtils.defaultReminderTemplate(settings.language)
            }
        )
    }

    var bulkQueue by remember { mutableStateOf<List<PartyWithSummary>>(emptyList()) }
    var bulkQueueIndex by remember { mutableIntStateOf(0) }
    var bulkChannel by remember { mutableStateOf(BulkChannel.SMS) }
    var pendingSmsAction by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingSmsAction
        pendingSmsAction = null
        action?.invoke(granted)
    }

    fun sendSmsWithPermission(party: PartyWithSummary, message: String, messageType: String) {
        val dispatch: (Boolean) -> Unit = { granted ->
            val result = if (granted) {
                CommunicationUtils.sendDirectSms(context, party.party.phone, message)
            } else {
                DirectSmsResult.PERMISSION_DENIED
            }
            onRecordCommunication(
                CommunicationLogEntity(
                    partyId = party.party.id,
                    partyName = party.party.name,
                    channel = "SMS_DIRECT",
                    messageType = messageType,
                    recipientPhone = party.party.phone,
                    messagePreview = message,
                    status = if (result == DirectSmsResult.SENT) "SENT_DIRECT_SMS" else result.name
                )
            )
            scope.launch {
                when (result) {
                    DirectSmsResult.SENT -> {
                        val msg = "SMS sent directly to ${party.party.name}"
                        onEmitMessage(msg)
                        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                    }
                    DirectSmsResult.PERMISSION_DENIED -> {
                        snackbarHostState.showErrorWithRetry(
                            message = "Allow SMS permission to send directly",
                            onRetry = { sendSmsWithPermission(party, message, messageType) }
                        )
                    }
                    else -> {
                        snackbarHostState.showErrorWithRetry(
                            message = "Could not send SMS to ${party.party.name}",
                            onRetry = { sendSmsWithPermission(party, message, messageType) }
                        )
                    }
                }
            }
        }
        if (CommunicationUtils.hasSendSmsPermission(context)) {
            dispatch(true)
        } else {
            pendingSmsAction = dispatch
            smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            KhataTopAppBar(
                title = strings.bulkReminders,
                subtitle = "${dueParties.size} accounts with pending balance",
                onBack = onBack,
                backTestTag = "reminders_back_button"
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Due Accounts (${dueParties.size})") },
                    modifier = Modifier.testTag("reminders_due_tab")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Sent History (${logs.size})") },
                    modifier = Modifier.testTag("reminders_history_tab")
                )
            }

            KhataPullToRefreshBox(
                onRefresh = {},
                modifier = Modifier.weight(1f)
            ) {
                if (selectedTab == 0) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(KhataTokens.ScreenHorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(KhataTokens.SpacingMd)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(KhataTokens.CardRadius),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                border = BorderStroke(KhataTokens.CardBorderWidth, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .staggeredReveal(0)
                            ) {
                                Row(
                                    modifier = Modifier.padding(KhataTokens.SpacingMd),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
                                ) {
                                    Icon(
                                        Icons.Outlined.Info,
                                        contentDescription = "Reminder sending notice",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        "SMS reminders send directly in the background without opening Messages. WhatsApp opens each customer's chat pre-filled for 1-tap send.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        item {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .staggeredReveal(1)
                            ) {
                                Text("Reminder Template", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(KhataTokens.SpacingXs + KhataTokens.SpacingXxs))
                                OutlinedTextField(
                                    value = customTemplate,
                                    onValueChange = { customTemplate = it },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                    label = { Text("Message ({customer}, {business}, {amount}, {upi_line})") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("reminder_template_input")
                                )
                                Spacer(Modifier.height(KhataTokens.ItemSpacing))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = selectedIds.size == dueParties.size && dueParties.isNotEmpty(),
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (selectedIds.size == dueParties.size) {
                                                selectedIds.clear()
                                            } else {
                                                selectedIds.clear()
                                                selectedIds.addAll(dueParties.map { it.party.id })
                                            }
                                        },
                                        label = {
                                            Text(
                                                if (selectedIds.size == dueParties.size && dueParties.isNotEmpty()) "Clear Selection"
                                                else "Select All (${dueParties.size})"
                                            )
                                        },
                                        modifier = Modifier.testTag("reminders_select_all_chip")
                                    )
                                    if (selectedIds.isNotEmpty()) {
                                        Text(
                                            "${selectedIds.size} selected",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (selectedIds.isNotEmpty()) {
                                    Spacer(Modifier.height(KhataTokens.ItemSpacing))
                                    Row(horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm), modifier = Modifier.fillMaxWidth()) {
                                        val smsInteraction = remember { MutableInteractionSource() }
                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                bulkQueue = dueParties.filter { it.party.id in selectedIds }
                                                bulkQueueIndex = 0
                                                bulkChannel = BulkChannel.SMS
                                            },
                                            interactionSource = smsInteraction,
                                            shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = KhataTokens.ButtonHeight)
                                                .pressScale(smsInteraction)
                                                .testTag("bulk_sms_start_button")
                                        ) {
                                            Icon(Icons.Outlined.Sms, contentDescription = null, modifier = Modifier.size(KhataTokens.IconSm))
                                            Spacer(Modifier.width(KhataTokens.SpacingXs + KhataTokens.SpacingXxs))
                                            Text("Bulk SMS (${selectedIds.size})")
                                        }
                                        val waInteraction = remember { MutableInteractionSource() }
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                bulkQueue = dueParties.filter { it.party.id in selectedIds }
                                                bulkQueueIndex = 0
                                                bulkChannel = BulkChannel.WHATSAPP
                                            },
                                            interactionSource = waInteraction,
                                            shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = KhataTokens.ButtonHeight)
                                                .pressScale(waInteraction)
                                                .testTag("bulk_whatsapp_start_button")
                                        ) {
                                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(KhataTokens.IconSm))
                                            Spacer(Modifier.width(KhataTokens.SpacingXs + KhataTokens.SpacingXxs))
                                            Text("WhatsApp (${selectedIds.size})")
                                        }
                                    }
                                }
                            }
                        }

                        if (dueParties.isEmpty()) {
                            item {
                                EmptyStateView(
                                    icon = Icons.Outlined.NotificationsActive,
                                    title = "All Accounts Settled",
                                    subtitle = "No customers currently have an outstanding balance to remind.",
                                    actionLabel = "Back to Ledger",
                                    onAction = onBack
                                )
                            }
                        } else {
                            itemsIndexed(dueParties, key = { _, p -> p.party.id }) { idx, summary ->
                                val isChecked = summary.party.id in selectedIds
                                val renderedMessage = CommunicationUtils.renderTemplate(
                                    template = customTemplate,
                                    businessName = settings.businessName,
                                    customerName = summary.party.name,
                                    amountPaise = summary.netBalancePaise,
                                    balancePaise = summary.netBalancePaise,
                                    merchantUpiId = settings.merchantUpiId
                                )
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .staggeredReveal(idx.coerceAtMost(5)),
                                    onClick = {
                                        if (isChecked) selectedIds.remove(summary.party.id)
                                        else selectedIds.add(summary.party.id)
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                if (checked) {
                                                    if (summary.party.id !in selectedIds) selectedIds.add(summary.party.id)
                                                } else {
                                                    selectedIds.remove(summary.party.id)
                                                }
                                            }
                                        )
                                        PartyAvatar(
                                            name = summary.party.name,
                                            imagePath = summary.party.profileImagePath,
                                            size = 40.dp
                                        )
                                        Spacer(Modifier.width(KhataTokens.ItemSpacing))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                summary.party.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                summary.party.phone.ifBlank { "No mobile number" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        KhataBalancePill(
                                            amountPaise = summary.netBalancePaise,
                                            label = "Due",
                                            accentColor = khataColors.receivable,
                                            containerColor = khataColors.receivableContainer
                                        )
                                    }
                                    Spacer(Modifier.height(KhataTokens.ItemSpacing))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val rowSmsInteraction = remember { MutableInteractionSource() }
                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                sendSmsWithPermission(summary, renderedMessage, "REMINDER")
                                            },
                                            interactionSource = rowSmsInteraction,
                                            enabled = summary.party.phone.isNotBlank(),
                                            shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = KhataTokens.ButtonHeight)
                                                .pressScale(rowSmsInteraction)
                                        ) {
                                            Icon(Icons.Outlined.Sms, contentDescription = null, modifier = Modifier.size(KhataTokens.IconSm))
                                            Spacer(Modifier.width(KhataTokens.SpacingXs + KhataTokens.SpacingXxs))
                                            Text(strings.sendSms)
                                        }
                                        val rowWaInteraction = remember { MutableInteractionSource() }
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val status = CommunicationUtils.shareViaWhatsAppOrChooser(
                                                    context,
                                                    summary.party.phone,
                                                    renderedMessage
                                                )
                                                onRecordCommunication(
                                                    CommunicationLogEntity(
                                                        partyId = summary.party.id,
                                                        partyName = summary.party.name,
                                                        channel = "WHATSAPP_SHARE",
                                                        messageType = "REMINDER",
                                                        recipientPhone = summary.party.phone,
                                                        messagePreview = renderedMessage,
                                                        status = status
                                                    )
                                                )
                                            },
                                            interactionSource = rowWaInteraction,
                                            shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = KhataTokens.ButtonHeight)
                                                .pressScale(rowWaInteraction)
                                        ) {
                                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(KhataTokens.IconSm))
                                            Spacer(Modifier.width(KhataTokens.SpacingXs + KhataTokens.SpacingXxs))
                                            Text(strings.shareWhatsApp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (logs.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Outlined.History,
                            title = "No Reminder History Yet",
                            subtitle = "SMS and WhatsApp reminders you send will be logged locally here.",
                            actionLabel = "View Due Accounts",
                            onAction = { selectedTab = 0 }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(KhataTokens.ScreenHorizontalPadding),
                            verticalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
                        ) {
                            itemsIndexed(logs, key = { _, l -> l.id }) { idx, log ->
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .staggeredReveal(idx.coerceAtMost(5))
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(log.partyName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${log.channel} • ${log.messageType} • ${DateUtils.formatDateTime(log.timestamp)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusPill(
                                            text = log.status.replace('_', ' '),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                                        )
                                    }
                                    Spacer(Modifier.height(KhataTokens.SpacingXs + KhataTokens.SpacingXxs))
                                    Text(
                                        log.messagePreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Guided step-by-step bulk reminder dialog
    if (bulkQueue.isNotEmpty() && bulkQueueIndex < bulkQueue.size) {
        val current = bulkQueue[bulkQueueIndex]
        val message = CommunicationUtils.renderTemplate(
            template = customTemplate,
            businessName = settings.businessName,
            customerName = current.party.name,
            amountPaise = current.netBalancePaise,
            balancePaise = current.netBalancePaise,
            merchantUpiId = settings.merchantUpiId
        )
        AlertDialog(
            modifier = Modifier.springScaleEntrance(),
            onDismissRequest = { bulkQueue = emptyList() },
            title = { Text("Reminder ${bulkQueueIndex + 1} of ${bulkQueue.size}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)) {
                    Text(
                        "${current.party.name} • ${MoneyUtils.formatRupees(current.netBalancePaise)}",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        current.party.phone.ifBlank { "No phone number — will open Sharesheet" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(KhataTokens.ControlRadius),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(KhataTokens.ItemSpacing)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (bulkChannel == BulkChannel.SMS && current.party.phone.isNotBlank()) {
                            sendSmsWithPermission(current, message, "BULK_REMINDER")
                        } else {
                            val status = CommunicationUtils.shareViaWhatsAppOrChooser(context, current.party.phone, message)
                            onRecordCommunication(
                                CommunicationLogEntity(
                                    partyId = current.party.id,
                                    partyName = current.party.name,
                                    channel = "WHATSAPP_SHARE",
                                    messageType = "BULK_REMINDER",
                                    recipientPhone = current.party.phone,
                                    messagePreview = message,
                                    status = status
                                )
                            )
                        }
                        if (bulkQueueIndex + 1 < bulkQueue.size) {
                            bulkQueueIndex++
                        } else {
                            bulkQueue = emptyList()
                        }
                    },
                    modifier = Modifier.testTag("bulk_send_next_button")
                ) {
                    Text(
                        if (bulkChannel == BulkChannel.SMS) "Send SMS & Next"
                        else "Open WhatsApp & Next"
                    )
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        if (bulkQueueIndex + 1 < bulkQueue.size) bulkQueueIndex++
                        else bulkQueue = emptyList()
                    }) {
                        Text("Skip")
                    }
                    TextButton(onClick = { bulkQueue = emptyList() }) {
                        Text("Stop")
                    }
                }
            }
        )
    }
}

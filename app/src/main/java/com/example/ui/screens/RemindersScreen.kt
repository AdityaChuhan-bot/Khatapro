package com.example.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.entity.CommunicationLogEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.PartyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import com.example.util.DirectSmsResult
import com.example.util.MoneyUtils

private enum class BulkChannel { SMS, WHATSAPP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    parties: List<PartyWithSummary>,
    logs: List<CommunicationLogEntity>,
    settings: AppSettings,
    onRecordCommunication: (CommunicationLogEntity) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current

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

    // Step-by-step queue for bulk reminders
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
            val toastMsg = when (result) {
                DirectSmsResult.SENT -> "SMS sent directly to ${party.party.name}"
                DirectSmsResult.PERMISSION_DENIED -> "Allow SMS permission to send directly"
                else -> "Could not send SMS to ${party.party.name}"
            }
            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        }
        if (CommunicationUtils.hasSendSmsPermission(context)) {
            dispatch(true)
        } else {
            pendingSmsAction = dispatch
            smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(strings.bulkReminders, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${dueParties.size} accounts with pending balance",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reminders_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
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

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Transparent carrier / user-consent notice
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Info,
                                    contentDescription = null,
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

                    // Editable message template card
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Reminder Template", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = customTemplate,
                                onValueChange = { customTemplate = it },
                                minLines = 2,
                                maxLines = 4,
                                label = { Text("Message ({customer}, {business}, {amount}, {upi_line})") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reminder_template_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = selectedIds.size == dueParties.size && dueParties.isNotEmpty(),
                                    onClick = {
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
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            bulkQueue = dueParties.filter { it.party.id in selectedIds }
                                            bulkQueueIndex = 0
                                            bulkChannel = BulkChannel.SMS
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("bulk_sms_start_button")
                                    ) {
                                        Icon(Icons.Outlined.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Bulk SMS (${selectedIds.size})")
                                    }
                                    Button(
                                        onClick = {
                                            bulkQueue = dueParties.filter { it.party.id in selectedIds }
                                            bulkQueueIndex = 0
                                            bulkChannel = BulkChannel.WHATSAPP
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("bulk_whatsapp_start_button")
                                    ) {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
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
                                subtitle = "No customers currently have an outstanding balance to remind."
                            )
                        }
                    } else {
                        items(dueParties, key = { it.party.id }) { summary ->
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
                                    .clickable {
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
                                    Spacer(Modifier.width(10.dp))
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
                                    Text(
                                        MoneyUtils.formatRupees(summary.netBalancePaise),
                                        style = KhataNumericTypography.rowAmount,
                                        color = khataColors.receivable
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            sendSmsWithPermission(summary, renderedMessage, "REMINDER")
                                        },
                                        enabled = summary.party.phone.isNotBlank(),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.sendSms)
                                    }
                                    Button(
                                        onClick = {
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
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.shareWhatsApp)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Communication History Log Tab
                if (logs.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.History,
                        title = "No Reminder History Yet",
                        subtitle = "SMS and WhatsApp reminders you compose will be logged locally here."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(logs, key = { it.id }) { log ->
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                                Spacer(Modifier.height(6.dp))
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
            onDismissRequest = { bulkQueue = emptyList() },
            title = { Text("Reminder ${bulkQueueIndex + 1} of ${bulkQueue.size}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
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

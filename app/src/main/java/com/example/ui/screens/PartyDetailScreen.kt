package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppSettings
import com.example.data.local.entity.CommunicationLogEntity
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.PartyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.CardImageGenerator
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyDetailScreen(
    partyId: Long,
    viewModel: KhataProViewModel,
    settings: AppSettings,
    onBack: () -> Unit,
    onAddTransaction: (partyId: Long, defaultType: TransactionType) -> Unit,
    onOpenTransaction: (transactionId: Long) -> Unit,
    onOpenUpiCollect: (partyId: Long, amountPaise: Long) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current

    val summary by viewModel.observePartySummary(partyId).collectAsStateWithLifecycle(initialValue = null)
    val ledgerEntries by viewModel.observePartyLedger(partyId).collectAsStateWithLifecycle(initialValue = emptyList())

    val scope = rememberCoroutineScope()
    var menuExpanded by remember { mutableStateOf(false) }
    var showEditPartyDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showReminderPreview by remember { mutableStateOf(false) }
    var showDueDateDialog by remember { mutableStateOf(false) }
    var reminderChannel by remember { mutableStateOf("SMS") }
    var reminderDraft by remember { mutableStateOf("") }

    val party = summary?.party

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("party_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    if (party != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PartyAvatar(
                                name = party.name,
                                imagePath = party.profileImagePath,
                                size = 36.dp,
                                isSupplier = party.type == PartyType.SUPPLIER.name
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(party.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = listOfNotNull(
                                        party.phone.takeIf { it.isNotBlank() },
                                        party.category.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ").ifBlank { party.type },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Text("Account")
                    }
                },
                actions = {
                    if (party != null) {
                        if (party.phone.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    val opened = CommunicationUtils.openDialer(context, party.phone)
                                    if (!opened) viewModel.emitMessage("Could not open dialer")
                                },
                                modifier = Modifier.testTag("party_call_button")
                            ) {
                                Icon(
                                    Icons.Outlined.Call,
                                    contentDescription = "Call ${party.name}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Account options")
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("Edit Profile / Opening Balance") },
                                    onClick = { menuExpanded = false; showEditPartyDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (party.isArchived) "Restore Account" else "Archive Account") },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.setPartyArchived(party.id, !party.isArchived)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Export CSV Ledger") },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.exportCsv(partyId = party.id) { file ->
                                            CommunicationUtils.shareFile(context, file, "text/csv", "Share Ledger CSV")
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete Account", color = MaterialTheme.colorScheme.error) },
                                    onClick = { menuExpanded = false; showDeleteConfirm = true }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (party != null) {
                Surface(
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { onAddTransaction(party.id, TransactionType.YOU_GAVE) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = khataColors.payable,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("party_you_gave_button")
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("${strings.youGave} ₹")
                        }
                        Button(
                            onClick = { onAddTransaction(party.id, TransactionType.YOU_GOT) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = khataColors.receivable,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("party_you_got_button")
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("${strings.youGot} ₹")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (summary == null || party == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Account not found", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        val currentSummary = summary!!
        val netBalance = currentSummary.netBalancePaise

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("party_detail_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Net Balance Hero Card
            item {
                HeroGlassCard {
                    Text(
                        text = when {
                            netBalance > 0L -> strings.youWillGet
                            netBalance < 0L -> strings.youWillGive
                            else -> strings.settled
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = MoneyUtils.formatRupees(abs(netBalance)),
                        style = KhataNumericTypography.heroAmount,
                        color = Color.White
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.11f))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Opening", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                            Text(
                                MoneyUtils.formatRupees(party.openingBalancePaise, showSign = true),
                                style = KhataNumericTypography.badgeAmount,
                                color = Color.White
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Total Gave", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                            Text(
                                MoneyUtils.formatRupees(currentSummary.totalGivenPaise),
                                style = KhataNumericTypography.badgeAmount,
                                color = Color(0xFFFCA5A5)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Total Got", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                            Text(
                                MoneyUtils.formatRupees(currentSummary.totalReceivedPaise),
                                style = KhataNumericTypography.badgeAmount,
                                color = Color(0xFF6EE7B7)
                            )
                        }
                    }
                }
            }

            // Collection Due Date Bar (OKCredit-style payment promise / due reminder bar)
            item {
                val dueMillis = party.nextDueDate
                val todayStart = DateUtils.startOfTodayMillis()
                val daysDiff = dueMillis?.let {
                    ((DateUtils.startOfTodayMillis(it) - todayStart) / 86_400_000L).toInt()
                }
                GlassCard(
                    cornerRadius = 16.dp,
                    onClick = { showDueDateDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_due_date_bar")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Event,
                                contentDescription = "Collection due date",
                                tint = when {
                                    daysDiff != null && daysDiff < 0 && netBalance > 0 -> khataColors.payable
                                    daysDiff != null && daysDiff == 0 -> khataColors.warning
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (dueMillis != null) "Collection Due Date" else "Set Collection Due Date",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = dueMillis?.let { DateUtils.formatShortDate(it) }
                                        ?: "Tap to schedule a payment reminder date",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (daysDiff != null) {
                            val (pillText, pillColor, pillBg) = when {
                                daysDiff < 0 -> Triple("Overdue ${abs(daysDiff)}d", khataColors.payable, khataColors.payableContainer)
                                daysDiff == 0 -> Triple("Due Today", khataColors.warning, khataColors.warningContainer)
                                else -> Triple("In ${daysDiff}d", khataColors.receivable, khataColors.receivableContainer)
                            }
                            StatusPill(text = pillText, color = pillColor, containerColor = pillBg)
                        } else {
                            Text(
                                text = "Set Date",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Communication, Statement & UPI Action Strip
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PartyActionPill(
                        icon = Icons.Outlined.Sms,
                        label = strings.sendSms,
                        onClick = {
                            val tpl = settings.customReminderTemplate.ifBlank {
                                CommunicationUtils.defaultReminderTemplate(settings.language)
                            }
                            reminderDraft = CommunicationUtils.renderTemplate(
                                template = tpl,
                                businessName = settings.businessName,
                                customerName = party.name,
                                amountPaise = abs(netBalance),
                                balancePaise = netBalance,
                                merchantUpiId = settings.merchantUpiId
                            )
                            reminderChannel = "SMS"
                            showReminderPreview = true
                        }
                    )
                    PartyActionPill(
                        icon = Icons.Outlined.Share,
                        label = strings.shareWhatsApp,
                        onClick = {
                            val tpl = settings.customReminderTemplate.ifBlank {
                                CommunicationUtils.defaultReminderTemplate(settings.language)
                            }
                            reminderDraft = CommunicationUtils.renderTemplate(
                                template = tpl,
                                businessName = settings.businessName,
                                customerName = party.name,
                                amountPaise = abs(netBalance),
                                balancePaise = netBalance,
                                merchantUpiId = settings.merchantUpiId
                            )
                            reminderChannel = "WHATSAPP"
                            showReminderPreview = true
                        }
                    )
                    PartyActionPill(
                        icon = Icons.Outlined.PictureAsPdf,
                        label = strings.exportPdf,
                        onClick = {
                            viewModel.generatePartyStatementPdf(party.id) { pdf ->
                                CommunicationUtils.shareFile(
                                    context,
                                    pdf,
                                    "application/pdf",
                                    "Share Account Statement",
                                    "Account statement for ${party.name} from ${settings.businessName}"
                                )
                            }
                        }
                    )
                    PartyActionPill(
                        icon = Icons.Outlined.Print,
                        label = strings.print,
                        onClick = {
                            viewModel.generatePartyStatementPdf(party.id) { pdf ->
                                viewModel.pdfGenerator.printPdfFile(context, pdf, "KhataPro Statement - ${party.name}")
                            }
                        }
                    )
                    PartyActionPill(
                        icon = Icons.Outlined.QrCode2,
                        label = "UPI Collect",
                        onClick = { onOpenUpiCollect(party.id, abs(netBalance)) }
                    )
                    PartyActionPill(
                        icon = Icons.Outlined.CreditCard,
                        label = "Balance Card",
                        onClick = {
                            scope.launch {
                                val file = withContext(Dispatchers.IO) {
                                    CardImageGenerator.saveBalanceDueCardPng(
                                        context = context,
                                        businessName = settings.businessName,
                                        businessPhone = settings.businessPhone,
                                        partyName = party.name,
                                        netBalancePaise = netBalance,
                                        dueDateMillis = party.nextDueDate,
                                        merchantUpiId = settings.merchantUpiId
                                    )
                                }
                                if (file != null) {
                                    val ok = CommunicationUtils.shareFile(
                                        context = context,
                                        file = file,
                                        mimeType = "image/png",
                                        chooserTitle = "Share Payment Balance Card",
                                        caption = "Balance statement from ${settings.businessName} for ${party.name}: ${MoneyUtils.formatRupees(abs(netBalance))}"
                                    )
                                    viewModel.recordCommunication(
                                        CommunicationLogEntity(
                                            partyId = party.id,
                                            partyName = party.name,
                                            channel = "SHARESHEET",
                                            messageType = "BALANCE_CARD",
                                            recipientPhone = party.phone,
                                            messagePreview = "Shared Balance Card PNG (${MoneyUtils.formatRupees(abs(netBalance))})",
                                            status = if (ok) "SHARESHEET_OPENED" else "FAILED"
                                        )
                                    )
                                } else {
                                    viewModel.emitMessage("Could not generate balance card image")
                                }
                            }
                        }
                    )
                }
            }

            if (party.address.isNotBlank()) {
                item {
                    Text(
                        text = "Address: ${party.address}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Ledger Entries Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ledger History (${ledgerEntries.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Tap any entry to edit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (ledgerEntries.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyStateView(
                            icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                            title = "No transactions yet",
                            subtitle = "Use You Gave ₹ or You Got ₹ below to record credit or payment entries."
                        )
                    }
                }
            } else {
                // Display newest first while retaining exact chronological running balance on each entry
                items(ledgerEntries.asReversed(), key = { it.transaction.id }) { entry ->
                    val txn = entry.transaction
                    val isGave = txn.type == TransactionType.YOU_GAVE.name
                    val accent = if (isGave) khataColors.payable else khataColors.receivable
                    val bg = if (isGave) khataColors.payableContainer else khataColors.receivableContainer

                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ledger_entry_${txn.id}"),
                        cornerRadius = 16.dp,
                        onClick = { onOpenTransaction(txn.id) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = DateUtils.formatDateTime(txn.timestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = PaymentMethod.fromString(txn.paymentMethod).displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (!txn.attachmentPath.isNullOrBlank()) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Outlined.AttachFile,
                                            contentDescription = "Receipt attached",
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (txn.description.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(txn.description, style = MaterialTheme.typography.titleSmall)
                                }
                                if (txn.note.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Note: ${txn.note}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                    )
                                }
                                if (txn.referenceNumber.isNotBlank()) {
                                    Text(
                                        text = "Ref: ${txn.referenceNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                txn.dueDate?.let { due ->
                                    Text(
                                        text = "Due: ${DateUtils.formatShortDate(due)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (due < System.currentTimeMillis() && netBalance > 0) khataColors.payable else khataColors.warning
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Surface(color = bg, shape = RoundedCornerShape(10.dp)) {
                                    Text(
                                        text = "${if (isGave) "-" else "+"}${MoneyUtils.formatRupees(txn.amountPaise)}",
                                        style = KhataNumericTypography.rowAmount,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Bal: ${MoneyUtils.formatRupees(abs(entry.runningBalancePaise))}" +
                                        when {
                                            entry.runningBalancePaise > 0 -> " Dr"
                                            entry.runningBalancePaise < 0 -> " Cr"
                                            else -> ""
                                        },
                                    style = KhataNumericTypography.badgeAmount,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditPartyDialog && party != null) {
        PartyEditorDialog(
            initialParty = party,
            onDismiss = { showEditPartyDialog = false },
            onSave = { updated ->
                viewModel.saveParty(updated)
                showEditPartyDialog = false
            }
        )
    }

    if (showDeleteConfirm && party != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${party.name}?") },
            text = { Text("This will permanently remove this account and all associated ledger entries. Consider Archiving instead to preserve history.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteParty(party.id, onDeleted = onBack)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete Permanently") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showReminderPreview && party != null) {
        AlertDialog(
            onDismissRequest = { showReminderPreview = false },
            title = {
                Text(if (reminderChannel == "SMS") "Preview SMS Reminder" else "Preview WhatsApp Message")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (reminderChannel == "SMS") {
                        Text(
                            text = "Opens your device's native SMS app with this message pre-filled. Standard carrier SMS charges may apply when you tap Send.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Opens WhatsApp or Android Sharesheet so you can review and send manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = reminderDraft,
                        onValueChange = { reminderDraft = it },
                        label = { Text("Message") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (party.phone.isBlank() && reminderChannel == "SMS") {
                        Text(
                            text = "No mobile number saved for ${party.name}. Edit profile to add one, or share via WhatsApp/Sharesheet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = reminderDraft.isNotBlank() && (reminderChannel != "SMS" || party.phone.isNotBlank()),
                    onClick = {
                        val status = if (reminderChannel == "SMS") {
                            if (CommunicationUtils.openSmsComposer(context, party.phone, reminderDraft)) {
                                "OPENED_SMS_APP"
                            } else "FAILED"
                        } else {
                            CommunicationUtils.shareViaWhatsAppOrChooser(context, party.phone, reminderDraft)
                        }
                        viewModel.recordCommunication(
                            CommunicationLogEntity(
                                partyId = party.id,
                                partyName = party.name,
                                channel = if (reminderChannel == "SMS") "SMS_INTENT" else "WHATSAPP_SHARE",
                                messageType = "REMINDER",
                                recipientPhone = party.phone,
                                messagePreview = reminderDraft.take(240),
                                status = status
                            )
                        )
                        showReminderPreview = false
                        viewModel.emitMessage(
                            if (status == "FAILED") "No compatible messaging app found"
                            else "Messaging app opened — tap Send to deliver"
                        )
                    }
                ) {
                    Text(if (reminderChannel == "SMS") "Open SMS App" else "Open WhatsApp / Share")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReminderPreview = false }) { Text("Cancel") }
            }
        )
    }

    if (showDueDateDialog && party != null) {
        var draftDueMillis by remember(party.nextDueDate) { mutableStateOf(party.nextDueDate) }
        val todayStart = DateUtils.startOfTodayMillis()
        AlertDialog(
            onDismissRequest = { showDueDateDialog = false },
            title = { Text("Collection Due Date") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Choose a quick preset or pick any date to track expected collection from ${party.name}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Tomorrow" to 1,
                            "+3 Days" to 3,
                            "+7 Days" to 7,
                            "+15 Days" to 15,
                            "+30 Days" to 30
                        ).forEach { (label, daysAhead) ->
                            AssistChip(
                                onClick = {
                                    draftDueMillis = todayStart + daysAhead * 86_400_000L
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    DatePickerField(
                        label = "Selected Due Date",
                        selectedMillis = draftDueMillis,
                        onDateSelected = { draftDueMillis = it },
                        allowClear = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updatePartyNextDueDate(party.id, draftDueMillis)
                        showDueDateDialog = false
                    },
                    modifier = Modifier.testTag("save_due_date_btn")
                ) {
                    Text("Save Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDueDateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PartyActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

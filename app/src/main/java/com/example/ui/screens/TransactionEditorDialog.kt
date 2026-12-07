package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.entity.CommunicationLogEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.repository.SaveTransactionResult
import com.example.ui.components.DatePickerField
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.AttachmentStorage
import com.example.util.CalculatorUtils
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import com.example.util.DirectSmsResult
import com.example.util.MoneyUtils
import java.io.File

private val QUICK_PAYMENT_NOTES = listOf(
    "Cash received at shop",
    "Paid through Google Pay",
    "Part payment",
    "Advance payment",
    "Previous month balance",
    "Goods supplied on credit"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorDialog(
    viewModel: KhataProViewModel,
    activeParties: List<PartyWithSummary>,
    editingTransactionId: Long? = null,
    preselectedPartyId: Long? = null,
    preselectedType: TransactionType = TransactionType.YOU_GAVE,
    onDismiss: () -> Unit,
    onRequestCreateParty: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var existingTxn by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedPartyId by remember { mutableStateOf(preselectedPartyId ?: activeParties.firstOrNull()?.party?.id) }
    var partyDropdownExpanded by remember { mutableStateOf(false) }

    var txnType by remember { mutableStateOf(preselectedType) }
    var amountStr by remember { mutableStateOf("") }
    var timestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var description by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var referenceNumber by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf<Long?>(null) }
    var category by remember { mutableStateOf("") }
    var attachmentPath by remember { mutableStateOf<String?>(null) }
    var sendInstantSms by remember(editingTransactionId, settings.autoSmsOnPaymentEnabled) {
        mutableStateOf(editingTransactionId == null && settings.autoSmsOnPaymentEnabled)
    }
    var sendInstantWhatsApp by remember(editingTransactionId, settings.autoWhatsAppOnPaymentEnabled) {
        mutableStateOf(editingTransactionId == null && settings.autoWhatsAppOnPaymentEnabled)
    }
    var pendingSaveAfterSmsPermission by remember { mutableStateOf<Boolean?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var duplicateWarning by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAuditLogs by remember { mutableStateOf(false) }
    var showCalculatorBar by remember { mutableStateOf(false) }
    val evaluatedCalcValue = remember(amountStr) {
        if (CalculatorUtils.isArithmeticExpression(amountStr)) {
            CalculatorUtils.evaluateExpression(amountStr)
        } else null
    }

    val selectedPartySummary = remember(activeParties, selectedPartyId) {
        activeParties.firstOrNull { it.party.id == selectedPartyId }
    }

    val entityAuditLogs by viewModel
        .observeEntityAuditLogs("TRANSACTION", editingTransactionId ?: -1L)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(editingTransactionId) {
        if (editingTransactionId != null) {
            val loaded = viewModel.repository.getTransactionById(editingTransactionId)
            if (loaded != null) {
                existingTxn = loaded
                selectedPartyId = loaded.partyId
                txnType = runCatching { TransactionType.valueOf(loaded.type) }.getOrDefault(TransactionType.YOU_GAVE)
                amountStr = MoneyUtils.paiseToPlainRupees(loaded.amountPaise)
                timestamp = loaded.timestamp
                description = loaded.description
                note = loaded.note
                paymentMethod = PaymentMethod.fromString(loaded.paymentMethod)
                referenceNumber = loaded.referenceNumber
                dueDate = loaded.dueDate
                category = loaded.category
                attachmentPath = loaded.attachmentPath
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            AttachmentStorage.copyUriToInternalStorage(context, uri, "receipt")?.let {
                attachmentPath = it
            }
        }
    }

    fun executeSave(allowDuplicateOverride: Boolean, attemptDirectSms: Boolean) {
        if (isSaving) return
        val partyId = selectedPartyId
        if (partyId == null) {
            errorMsg = "Please select a customer or supplier first."
            return
        }
        val resolvedAmountStr = if (CalculatorUtils.isArithmeticExpression(amountStr)) {
            val evaluated = CalculatorUtils.evaluateExpression(amountStr)
            if (evaluated != null && evaluated > 0.0) {
                CalculatorUtils.formatResultForInput(evaluated)
            } else {
                errorMsg = "Invalid calculation expression. Please check your formula."
                return
            }
        } else {
            amountStr
        }
        val paise = MoneyUtils.parseRupeesToPaise(resolvedAmountStr)
        if (paise == null || paise <= 0L) {
            errorMsg = "Please enter a valid positive ₹ amount."
            return
        }
        val entity = (existingTxn ?: TransactionEntity(
            partyId = partyId,
            type = txnType.name,
            amountPaise = paise
        )).copy(
            partyId = partyId,
            type = txnType.name,
            amountPaise = paise,
            timestamp = timestamp,
            description = description.trim(),
            note = note.trim(),
            paymentMethod = paymentMethod.name,
            referenceNumber = referenceNumber.trim(),
            dueDate = dueDate,
            category = category.trim(),
            attachmentPath = attachmentPath
        )

        isSaving = true
        viewModel.saveTransaction(entity, allowDuplicateOverride) { result ->
            isSaving = false
            when (result) {
                is SaveTransactionResult.Success -> {
                    duplicateWarning = null
                    val partySummary = selectedPartySummary
                    val party = partySummary?.party
                    val hasPhone = party != null && party.phone.isNotBlank()
                    val shouldSms = attemptDirectSms && sendInstantSms && hasPhone
                    val shouldWhatsApp = sendInstantWhatsApp && party != null

                    if ((shouldSms || shouldWhatsApp) && party != null) {
                        val oldDelta = existingTxn?.let { prev ->
                            if (prev.partyId == party.id) {
                                if (prev.type == TransactionType.YOU_GAVE.name) prev.amountPaise else -prev.amountPaise
                            } else 0L
                        } ?: 0L
                        val newDelta = if (txnType == TransactionType.YOU_GAVE) paise else -paise
                        val updatedBalancePaise = partySummary.netBalancePaise - oldDelta + newDelta

                        val template = if (txnType == TransactionType.YOU_GOT) {
                            settings.customReceiptTemplate.ifBlank {
                                CommunicationUtils.defaultReceiptTemplate(settings.language)
                            }
                        } else {
                            CommunicationUtils.defaultCreditConfirmationTemplate(settings.language)
                        }
                        val renderedMessage = CommunicationUtils.renderTemplate(
                            template = template,
                            businessName = settings.businessName,
                            customerName = party.name,
                            amountPaise = paise,
                            balancePaise = updatedBalancePaise,
                            dateMillis = timestamp,
                            method = paymentMethod.displayName,
                            note = note.ifBlank { description },
                            merchantUpiId = settings.merchantUpiId
                        )
                        val msgType = if (txnType == TransactionType.YOU_GOT) "PAYMENT_RECEIPT" else "CREDIT_CONFIRMATION"

                        var smsResult: DirectSmsResult? = null
                        if (shouldSms) {
                            smsResult = CommunicationUtils.sendDirectSms(context, party.phone, renderedMessage)
                            viewModel.recordCommunication(
                                CommunicationLogEntity(
                                    partyId = party.id,
                                    partyName = party.name,
                                    channel = "SMS_DIRECT",
                                    messageType = msgType,
                                    recipientPhone = party.phone,
                                    messagePreview = renderedMessage,
                                    status = when (smsResult) {
                                        DirectSmsResult.SENT -> "SENT_DIRECT_SMS"
                                        DirectSmsResult.PERMISSION_DENIED -> "SMS_PERMISSION_DENIED"
                                        DirectSmsResult.INVALID_PHONE -> "INVALID_PHONE"
                                        DirectSmsResult.FAILED -> "SMS_SEND_FAILED"
                                    }
                                )
                            )
                        }

                        var waStatus: String? = null
                        if (shouldWhatsApp) {
                            waStatus = CommunicationUtils.shareViaWhatsAppOrChooser(
                                context = context,
                                phone = party.phone,
                                message = renderedMessage,
                                title = "Send Payment Receipt"
                            )
                            viewModel.recordCommunication(
                                CommunicationLogEntity(
                                    partyId = party.id,
                                    partyName = party.name,
                                    channel = "WHATSAPP_SHARE",
                                    messageType = msgType,
                                    recipientPhone = party.phone,
                                    messagePreview = renderedMessage,
                                    status = waStatus
                                )
                            )
                        }

                        val statusSummary = when {
                            smsResult == DirectSmsResult.SENT && waStatus == "WHATSAPP_OPENED" ->
                                "SMS sent directly & WhatsApp opened for ${party.name}"
                            smsResult == DirectSmsResult.SENT ->
                                "SMS sent directly to ${party.name}"
                            smsResult == DirectSmsResult.PERMISSION_DENIED && waStatus == "WHATSAPP_OPENED" ->
                                "WhatsApp opened (grant SMS permission for direct SMS)"
                            smsResult == DirectSmsResult.PERMISSION_DENIED ->
                                "Saved — allow SMS permission in Settings to send directly"
                            smsResult == DirectSmsResult.FAILED ->
                                "Saved — SMS could not be sent (check SIM/network)"
                            waStatus == "WHATSAPP_OPENED" ->
                                "Saved & WhatsApp opened for ${party.name}"
                            else -> null
                        }
                        if (statusSummary != null) {
                            viewModel.emitMessage(statusSummary)
                        }
                    }
                    onDismiss()
                }
                is SaveTransactionResult.DuplicateDetected -> {
                    duplicateWarning = result.message
                }
                is SaveTransactionResult.ValidationError -> {
                    errorMsg = result.message
                }
            }
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingOverride = pendingSaveAfterSmsPermission
        pendingSaveAfterSmsPermission = null
        if (pendingOverride != null) {
            executeSave(allowDuplicateOverride = pendingOverride, attemptDirectSms = granted)
        } else if (!granted) {
            viewModel.emitMessage("SMS permission denied — direct SMS disabled")
        }
    }

    fun submit(allowDuplicateOverride: Boolean) {
        if (selectedPartyId == null) {
            errorMsg = "Please select a customer or supplier first."
            return
        }
        val previewAmountStr = if (CalculatorUtils.isArithmeticExpression(amountStr)) {
            CalculatorUtils.evaluateExpression(amountStr)
                ?.takeIf { it > 0.0 }
                ?.let { CalculatorUtils.formatResultForInput(it) }
        } else {
            amountStr
        }
        val previewPaise = previewAmountStr?.let { MoneyUtils.parseRupeesToPaise(it) }
        if (previewPaise == null || previewPaise <= 0L) {
            errorMsg = "Please enter a valid positive ₹ amount."
            return
        }

        val partyHasPhone = !selectedPartySummary?.party?.phone.isNullOrBlank()
        if (sendInstantSms && partyHasPhone && !CommunicationUtils.hasSendSmsPermission(context)) {
            // Request SEND_SMS once; as soon as user responds, save & send automatically without another screen
            pendingSaveAfterSmsPermission = allowDuplicateOverride
            smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
            return
        }
        executeSave(allowDuplicateOverride = allowDuplicateOverride, attemptDirectSms = true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (editingTransactionId == null) strings.addEntry else "Edit Transaction")
                if (editingTransactionId != null && entityAuditLogs.isNotEmpty()) {
                    TextButton(onClick = { showAuditLogs = !showAuditLogs }) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("History (${entityAuditLogs.size})", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeParties.isEmpty()) {
                    Text(
                        text = "You need at least one customer or supplier before recording a transaction.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(onClick = { onDismiss(); onRequestCreateParty() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Add Customer / Supplier")
                    }
                    return@Column
                }

                if (showAuditLogs && entityAuditLogs.isNotEmpty()) {
                    entityAuditLogs.forEach { log ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(
                                "${log.action} • ${DateUtils.formatDateTime(log.timestamp)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(log.summary, style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                    }
                }

                // Party Dropdown (if not locked or when editing)
                val selectedPartyName = activeParties.firstOrNull { it.party.id == selectedPartyId }?.party?.name ?: "Select Account"
                ExposedDropdownMenuBox(
                    expanded = partyDropdownExpanded,
                    onExpandedChange = { partyDropdownExpanded = !partyDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedPartyName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Customer / Supplier") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyDropdownExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = partyDropdownExpanded,
                        onDismissRequest = { partyDropdownExpanded = false }
                    ) {
                        activeParties.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.party.name} (${p.party.type.lowercase()})") },
                                onClick = {
                                    selectedPartyId = p.party.id
                                    partyDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // YOU GAVE / YOU GOT Selector (context-aware for Customer vs Supplier)
                val isSupplierSelected = selectedPartySummary?.party?.type == "SUPPLIER"
                val gaveLabel = if (isSupplierSelected) "Pay Supplier" else strings.youGave
                val gotLabel = if (isSupplierSelected) "Credit / Bill" else strings.youGot
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = txnType == TransactionType.YOU_GAVE,
                        onClick = { txnType = TransactionType.YOU_GAVE },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = khataColors.payableContainer,
                            activeContentColor = khataColors.payable
                        ),
                        modifier = Modifier.testTag("txn_type_you_gave")
                    ) { Text(gaveLabel) }
                    SegmentedButton(
                        selected = txnType == TransactionType.YOU_GOT,
                        onClick = { txnType = TransactionType.YOU_GOT },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = khataColors.receivableContainer,
                            activeContentColor = khataColors.receivable
                        ),
                        modifier = Modifier.testTag("txn_type_you_got")
                    ) { Text(gotLabel) }
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; errorMsg = null },
                    label = { Text("${strings.amount} * (e.g. 500 or 12*35+80)") },
                    prefix = { Text("₹ ") },
                    trailingIcon = {
                        IconButton(
                            onClick = { showCalculatorBar = !showCalculatorBar },
                            modifier = Modifier.testTag("txn_calculator_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Calculate,
                                contentDescription = "Toggle built-in ledger calculator",
                                tint = if (showCalculatorBar || evaluatedCalcValue != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (showCalculatorBar) KeyboardType.Text else KeyboardType.Decimal
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txn_amount_input")
                )

                if (showCalculatorBar || evaluatedCalcValue != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("txn_calculator_bar")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("+", "-", "×", "÷").forEach { op ->
                                    OutlinedButton(
                                        onClick = {
                                            if (amountStr.isNotEmpty() && amountStr.last() !in setOf('+', '-', '*', '×', '/', '÷')) {
                                                amountStr += op
                                            }
                                        },
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                        modifier = Modifier.weight(1f).height(38.dp)
                                    ) {
                                        Text(op, style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                                Button(
                                    onClick = {
                                        val res = CalculatorUtils.evaluateExpression(amountStr)
                                        if (res != null && res > 0.0) {
                                            amountStr = CalculatorUtils.formatResultForInput(res)
                                        }
                                    },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f).height(38.dp).testTag("txn_calc_equals")
                                ) {
                                    Text("=", style = MaterialTheme.typography.titleMedium)
                                }
                                TextButton(
                                    onClick = { amountStr = "" },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Text("C")
                                }
                            }
                            if (evaluatedCalcValue != null && evaluatedCalcValue > 0.0) {
                                val formattedRes = CalculatorUtils.formatResultForInput(evaluatedCalcValue)
                                val previewPaise = MoneyUtils.parseRupeesToPaise(formattedRes) ?: 0L
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Total: ${MoneyUtils.formatRupees(previewPaise)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    AssistChip(
                                        onClick = {
                                            val formula = amountStr.trim()
                                            amountStr = formattedRes
                                            if (note.isBlank()) {
                                                note = "Calc: $formula = ₹$formattedRes"
                                            } else if (!note.contains(formula)) {
                                                note = "$note (Calc: $formula)"
                                            }
                                        },
                                        label = { Text("Apply + Save Formula", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }

                DatePickerField(
                    label = strings.date,
                    selectedMillis = timestamp,
                    onDateSelected = { it?.let { d -> timestamp = d } }
                )

                Text(strings.paymentMethod, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method },
                            label = { Text(method.displayName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.description) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txn_description_input")
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(strings.paymentNote) },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txn_note_input")
                )

                // Quick Payment Note chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_PAYMENT_NOTES.forEach { quick ->
                        AssistChip(
                            onClick = { note = quick },
                            label = { Text(quick, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = referenceNumber,
                    onValueChange = { referenceNumber = it },
                    label = { Text(strings.referenceNumber) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                DatePickerField(
                    label = strings.dueDate,
                    selectedMillis = dueDate,
                    onDateSelected = { dueDate = it },
                    allowClear = true
                )

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Attachment picker (Zero-Permission Android Photo Picker)
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (attachmentPath != null) "Change Bill / Receipt Photo" else "Attach Bill / Receipt Photo")
                }

                attachmentPath?.let { path ->
                    val file = remember(path) { File(path) }
                    if (file.exists()) {
                        AsyncImage(
                            model = file,
                            contentDescription = "Attached bill receipt",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }

                // Direct SMS & Simultaneous WhatsApp toggles on Save
                val hasPhone = !selectedPartySummary?.party?.phone.isNullOrBlank()
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Sms,
                            contentDescription = null,
                            tint = if (hasPhone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                "Send Direct SMS on Save",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                if (hasPhone) "Sends SMS automatically in background — no messaging app screen"
                                else "Add a mobile number for this account to send SMS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = sendInstantSms && hasPhone,
                        onCheckedChange = { enabled ->
                            sendInstantSms = enabled
                            if (enabled && hasPhone && !CommunicationUtils.hasSendSmsPermission(context)) {
                                smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                            }
                        },
                        enabled = hasPhone,
                        modifier = Modifier.testTag("txn_instant_sms_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Share,
                            contentDescription = null,
                            tint = khataColors.receivable,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                "Send on WhatsApp Simultaneously",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                if (hasPhone) "Opens WhatsApp chat pre-filled at the same time"
                                else "Opens WhatsApp share sheet with receipt text",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = sendInstantWhatsApp,
                        onCheckedChange = { sendInstantWhatsApp = it },
                        modifier = Modifier.testTag("txn_instant_whatsapp_switch")
                    )
                }

                if (editingTransactionId != null) {
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_txn_button")
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Entry")
                    }
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (activeParties.isNotEmpty()) {
                Button(
                    enabled = !isSaving,
                    onClick = { submit(allowDuplicateOverride = false) },
                    modifier = Modifier.testTag("save_txn_confirm_button")
                ) {
                    Text(if (isSaving) "Saving..." else strings.save)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )

    if (showDeleteConfirm && editingTransactionId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Transaction?") },
            text = {
                Text("This will remove the entry and immediately recalculate the account balance. You can still tap Undo in the confirmation banner right after deleting.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteTransactionWithUndo(editingTransactionId)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_txn_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    if (duplicateWarning != null) {
        AlertDialog(
            onDismissRequest = { duplicateWarning = null },
            title = { Text("Possible Duplicate Entry") },
            text = { Text(duplicateWarning!!) },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    onClick = { submit(allowDuplicateOverride = true) }
                ) {
                    Text("Save Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { duplicateWarning = null }) { Text("Cancel") }
            }
        )
    }
}

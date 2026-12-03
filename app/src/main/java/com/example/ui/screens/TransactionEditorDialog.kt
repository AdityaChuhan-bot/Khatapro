package com.example.ui.screens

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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.repository.SaveTransactionResult
import com.example.ui.components.DatePickerField
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.AttachmentStorage
import com.example.util.DateUtils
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
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var duplicateWarning by remember { mutableStateOf<String?>(null) }
    var showAuditLogs by remember { mutableStateOf(false) }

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

    fun submit(allowDuplicateOverride: Boolean) {
        val partyId = selectedPartyId
        if (partyId == null) {
            errorMsg = "Please select a customer or supplier first."
            return
        }
        val paise = MoneyUtils.parseRupeesToPaise(amountStr)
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

        viewModel.saveTransaction(entity, allowDuplicateOverride) { result ->
            when (result) {
                is SaveTransactionResult.Success -> {
                    duplicateWarning = null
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

                // YOU GAVE / YOU GOT Selector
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
                    ) { Text(strings.youGave) }
                    SegmentedButton(
                        selected = txnType == TransactionType.YOU_GOT,
                        onClick = { txnType = TransactionType.YOU_GOT },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = khataColors.receivableContainer,
                            activeContentColor = khataColors.receivable
                        ),
                        modifier = Modifier.testTag("txn_type_you_got")
                    ) { Text(strings.youGot) }
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; errorMsg = null },
                    label = { Text("${strings.amount} *") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txn_amount_input")
                )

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

                if (editingTransactionId != null) {
                    OutlinedButton(
                        onClick = {
                            viewModel.deleteTransactionWithUndo(editingTransactionId)
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_txn_button")
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Entry (Undoable)")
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
                    onClick = { submit(allowDuplicateOverride = false) },
                    modifier = Modifier.testTag("save_txn_confirm_button")
                ) {
                    Text(strings.save)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )

    if (duplicateWarning != null) {
        AlertDialog(
            onDismissRequest = { duplicateWarning = null },
            title = { Text("Possible Duplicate Entry") },
            text = { Text(duplicateWarning!!) },
            confirmButton = {
                Button(onClick = { submit(allowDuplicateOverride = true) }) {
                    Text("Save Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { duplicateWarning = null }) { Text("Cancel") }
            }
        )
    }
}

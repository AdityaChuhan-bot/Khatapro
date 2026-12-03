package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceItemEntity
import com.example.data.local.entity.InvoiceStatus
import com.example.data.local.entity.InvoiceType
import com.example.data.local.entity.ProductEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import com.example.util.MoneyUtils

private data class DraftLineItem(
    val productId: Long? = null,
    val description: String = "",
    val qtyStr: String = "1",
    val priceStr: String = "",
    val taxPercentStr: String = "18"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingScreen(
    viewModel: KhataProViewModel,
    invoices: List<InvoiceEntity>,
    activeParties: List<PartyWithSummary>,
    products: List<ProductEntity>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current

    var showEditor by remember { mutableStateOf(false) }
    var editingInvoiceId by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Bills & Invoices (${invoices.size})") }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingInvoiceId = null; showEditor = true },
                modifier = Modifier.testTag("create_invoice_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create Invoice")
            }
        }
    ) { innerPadding ->
        if (invoices.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.Receipt,
                title = "No bills or invoices yet",
                subtitle = "Create GST or Non-GST Cash and Credit bills. Unpaid credit bills can link directly to your customer's ledger without creating duplicates on edit.",
                actionLabel = "+ Create First Invoice",
                onAction = { editingInvoiceId = null; showEditor = true },
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("billing_screen"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(invoices, key = { it.id }) { inv ->
                    val statusColor = when (inv.status) {
                        InvoiceStatus.PAID.name -> khataColors.receivable
                        InvoiceStatus.PARTIAL.name -> khataColors.warning
                        else -> khataColors.payable
                    }
                    val statusBg = when (inv.status) {
                        InvoiceStatus.PAID.name -> khataColors.receivableContainer
                        InvoiceStatus.PARTIAL.name -> khataColors.warningContainer
                        else -> khataColors.payableContainer
                    }
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        onClick = { editingInvoiceId = inv.id; showEditor = true }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inv.invoiceNumber, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(inv.partyName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${DateUtils.formatShortDate(inv.issueDate)} • ${if (inv.isGst) "GST" else "Non-GST"} • ${inv.invoiceType.replace("_", " ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(MoneyUtils.formatRupees(inv.grandTotalPaise), style = KhataNumericTypography.rowAmount)
                                Spacer(Modifier.height(4.dp))
                                StatusPill(text = inv.status, color = statusColor, containerColor = statusBg)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.generateInvoicePdf(inv.id) { pdf ->
                                        CommunicationUtils.shareFile(context, pdf, "application/pdf", "Share Invoice ${inv.invoiceNumber}")
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share PDF", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.generateInvoicePdf(inv.id) { pdf ->
                                        viewModel.pdfGenerator.printPdfFile(context, pdf, inv.invoiceNumber)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Print", style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { viewModel.deleteInvoice(inv.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete Invoice", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        InvoiceEditorDialog(
            viewModel = viewModel,
            editingInvoiceId = editingInvoiceId,
            activeParties = activeParties,
            products = products,
            onDismiss = { showEditor = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InvoiceEditorDialog(
    viewModel: KhataProViewModel,
    editingInvoiceId: Long?,
    activeParties: List<PartyWithSummary>,
    products: List<ProductEntity>,
    onDismiss: () -> Unit
) {
    var invoiceNumber by remember { mutableStateOf("") }
    var invoiceType by remember { mutableStateOf(InvoiceType.CREDIT_BILL) }
    var isGst by remember { mutableStateOf(false) }
    var selectedPartyId by remember { mutableStateOf(activeParties.firstOrNull()?.party?.id) }
    var customPartyName by remember { mutableStateOf(activeParties.firstOrNull()?.party?.name ?: "Walk-in Customer") }
    var partyExpanded by remember { mutableStateOf(false) }
    var customerGstin by remember { mutableStateOf("") }
    var discountStr by remember { mutableStateOf("") }
    var paidStr by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var linkToLedger by remember { mutableStateOf(true) }
    var existingEntity by remember { mutableStateOf<InvoiceEntity?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val draftItems = remember { mutableStateListOf(DraftLineItem()) }

    LaunchedEffect(editingInvoiceId) {
        if (editingInvoiceId != null) {
            val loaded = viewModel.getInvoiceWithItems(editingInvoiceId)
            if (loaded != null) {
                existingEntity = loaded.invoice
                invoiceNumber = loaded.invoice.invoiceNumber
                invoiceType = runCatching { InvoiceType.valueOf(loaded.invoice.invoiceType) }.getOrDefault(InvoiceType.CREDIT_BILL)
                isGst = loaded.invoice.isGst
                selectedPartyId = loaded.invoice.partyId
                customPartyName = loaded.invoice.partyName
                customerGstin = loaded.invoice.customerGstin
                discountStr = loaded.invoice.discountPaise.takeIf { it > 0L }?.let { MoneyUtils.paiseToPlainRupees(it) } ?: ""
                paidStr = loaded.invoice.paidAmountPaise.takeIf { it > 0L }?.let { MoneyUtils.paiseToPlainRupees(it) } ?: ""
                notes = loaded.invoice.notes
                linkToLedger = loaded.invoice.linkedTransactionId != null
                draftItems.clear()
                loaded.items.forEach { item ->
                    draftItems.add(
                        DraftLineItem(
                            productId = item.productId,
                            description = item.description,
                            qtyStr = MoneyUtils.formatMilliUnits(item.quantityMilliUnits),
                            priceStr = MoneyUtils.paiseToPlainRupees(item.unitPricePaise),
                            taxPercentStr = (item.taxRateBps / 100).toString()
                        )
                    )
                }
            }
        } else {
            invoiceNumber = viewModel.generateNextInvoiceNumber()
        }
    }

    // Live exact paise calculation preview
    val computedSubtotal = draftItems.sumOf { d ->
        val q = MoneyUtils.parseQuantityToMilliUnits(d.qtyStr) ?: 0L
        val p = MoneyUtils.parseRupeesToPaise(d.priceStr) ?: 0L
        MoneyUtils.calculateLineBasePaise(q, p)
    }
    val computedTax = if (isGst) {
        draftItems.sumOf { d ->
            val q = MoneyUtils.parseQuantityToMilliUnits(d.qtyStr) ?: 0L
            val p = MoneyUtils.parseRupeesToPaise(d.priceStr) ?: 0L
            val bps = MoneyUtils.parsePercentToBps(d.taxPercentStr) ?: 0
            MoneyUtils.calculateTaxPaise(MoneyUtils.calculateLineBasePaise(q, p), bps)
        }
    } else 0L
    val discountPaise = MoneyUtils.parseRupeesToPaise(discountStr)?.coerceAtLeast(0L) ?: 0L
    val grandTotal = (computedSubtotal + computedTax - discountPaise).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editingInvoiceId == null) "New Bill / Invoice" else "Edit $invoiceNumber") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = invoiceNumber,
                    onValueChange = { invoiceNumber = it },
                    label = { Text("Invoice Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = invoiceType == InvoiceType.CASH_BILL,
                        onClick = { invoiceType = InvoiceType.CASH_BILL; paidStr = MoneyUtils.paiseToPlainRupees(grandTotal) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Cash Bill") }
                    SegmentedButton(
                        selected = invoiceType == InvoiceType.CREDIT_BILL,
                        onClick = { invoiceType = InvoiceType.CREDIT_BILL },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Credit Bill") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("GST Invoice", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isGst, onCheckedChange = { isGst = it })
                }

                if (activeParties.isNotEmpty()) {
                    ExposedDropdownMenuBox(expanded = partyExpanded, onExpandedChange = { partyExpanded = !partyExpanded }) {
                        OutlinedTextField(
                            value = customPartyName,
                            onValueChange = { customPartyName = it; selectedPartyId = null },
                            label = { Text("Customer / Party") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable)
                        )
                        ExposedDropdownMenu(expanded = partyExpanded, onDismissRequest = { partyExpanded = false }) {
                            activeParties.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.party.name) },
                                    onClick = {
                                        selectedPartyId = p.party.id
                                        customPartyName = p.party.name
                                        partyExpanded = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = customPartyName,
                        onValueChange = { customPartyName = it },
                        label = { Text("Customer Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isGst) {
                    OutlinedTextField(
                        value = customerGstin,
                        onValueChange = { customerGstin = it.uppercase() },
                        label = { Text("Customer GSTIN (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider()
                Text("Line Items", style = MaterialTheme.typography.titleSmall)

                draftItems.forEachIndexed { idx, item ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = item.description,
                                onValueChange = { draftItems[idx] = item.copy(description = it) },
                                label = { Text("Item #${idx + 1} Description") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            if (draftItems.size > 1) {
                                IconButton(onClick = { draftItems.removeAt(idx) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove Item", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = item.qtyStr,
                                onValueChange = { draftItems[idx] = item.copy(qtyStr = it) },
                                label = { Text("Qty") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = item.priceStr,
                                onValueChange = { draftItems[idx] = item.copy(priceStr = it) },
                                label = { Text("Rate ₹") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            if (isGst) {
                                OutlinedTextField(
                                    value = item.taxPercentStr,
                                    onValueChange = { draftItems[idx] = item.copy(taxPercentStr = it) },
                                    label = { Text("GST %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(0.9f)
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { draftItems.add(DraftLineItem()) }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Item")
                    }
                    if (products.isNotEmpty()) {
                        var prodMenu by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(expanded = prodMenu, onExpandedChange = { prodMenu = !prodMenu }) {
                            OutlinedButton(
                                onClick = { prodMenu = true },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            ) { Text("Pick from Stock") }
                            ExposedDropdownMenu(expanded = prodMenu, onDismissRequest = { prodMenu = false }) {
                                products.forEach { prod ->
                                    DropdownMenuItem(
                                        text = { Text("${prod.name} (${MoneyUtils.formatRupees(prod.sellingPricePaise)})") },
                                        onClick = {
                                            draftItems.add(
                                                DraftLineItem(
                                                    productId = prod.id,
                                                    description = prod.name,
                                                    qtyStr = "1",
                                                    priceStr = MoneyUtils.paiseToPlainRupees(prod.sellingPricePaise),
                                                    taxPercentStr = if (isGst) "18" else "0"
                                                )
                                            )
                                            prodMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discountStr,
                        onValueChange = { discountStr = it },
                        label = { Text("Discount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = paidStr,
                        onValueChange = { paidStr = it },
                        label = { Text("Paid Now (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Invoice Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (invoiceType == InvoiceType.CREDIT_BILL && selectedPartyId != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = linkToLedger, onCheckedChange = { linkToLedger = it })
                        Text(
                            "Link unpaid balance to customer ledger (updates cleanly without duplicates on edit)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Text(
                    text = "Grand Total: ${MoneyUtils.formatRupees(grandTotal, showZeroPaise = true)}" +
                        if (isGst) " (incl. GST ${MoneyUtils.formatRupees(computedTax)})" else "",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val builtItems = draftItems.mapNotNull { d ->
                        val desc = d.description.trim()
                        val q = MoneyUtils.parseQuantityToMilliUnits(d.qtyStr)
                        val p = MoneyUtils.parseRupeesToPaise(d.priceStr)
                        if (desc.isEmpty() || q == null || q <= 0L || p == null || p < 0L) null
                        else InvoiceItemEntity(
                            invoiceId = existingEntity?.id ?: 0L,
                            productId = d.productId,
                            description = desc,
                            quantityMilliUnits = q,
                            unitPricePaise = p,
                            taxRateBps = if (isGst) (MoneyUtils.parsePercentToBps(d.taxPercentStr) ?: 0) else 0
                        )
                    }
                    if (builtItems.isEmpty()) {
                        errorMsg = "Add at least one valid item with description, quantity, and rate."
                        return@Button
                    }
                    val paidPaise = if (invoiceType == InvoiceType.CASH_BILL && paidStr.isBlank()) grandTotal
                    else MoneyUtils.parseRupeesToPaise(paidStr)?.coerceAtLeast(0L) ?: 0L

                    val entity = (existingEntity ?: InvoiceEntity(
                        invoiceNumber = invoiceNumber.trim().ifBlank { "INV-0001" },
                        partyId = selectedPartyId,
                        partyName = customPartyName.trim().ifBlank { "Walk-in Customer" }
                    )).copy(
                        invoiceNumber = invoiceNumber.trim().ifBlank { "INV-0001" },
                        partyId = selectedPartyId,
                        partyName = customPartyName.trim().ifBlank { "Walk-in Customer" },
                        invoiceType = invoiceType.name,
                        isGst = isGst,
                        customerGstin = customerGstin.trim(),
                        discountPaise = discountPaise,
                        paidAmountPaise = paidPaise,
                        notes = notes.trim()
                    )
                    viewModel.saveInvoice(entity, builtItems, linkToLedger) { onDismiss() }
                }
            ) { Text("Save Invoice") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

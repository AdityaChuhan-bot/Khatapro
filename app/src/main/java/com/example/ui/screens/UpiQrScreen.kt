package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.repository.SaveTransactionResult
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.CommunicationUtils
import com.example.util.MoneyUtils
import com.example.util.UpiAndQrUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpiQrScreen(
    viewModel: KhataProViewModel,
    settings: AppSettings,
    activeParties: List<PartyWithSummary>,
    initialPartyId: Long? = null,
    initialAmountPaise: Long = 0L,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current

    var upiIdInput by remember(settings.merchantUpiId) { mutableStateOf(settings.merchantUpiId) }
    var selectedPartyId by remember { mutableStateOf(initialPartyId ?: activeParties.firstOrNull()?.party?.id) }
    var partyExpanded by remember { mutableStateOf(false) }
    var amountStr by remember {
        mutableStateOf(if (initialAmountPaise > 0L) MoneyUtils.paiseToPlainRupees(initialAmountPaise) else "")
    }
    var paymentNote by remember { mutableStateOf("Ledger Payment") }
    var utrReference by remember { mutableStateOf("") }

    val selectedParty = activeParties.firstOrNull { it.party.id == selectedPartyId }?.party
    val amountPaise = MoneyUtils.parseRupeesToPaise(amountStr)
    val isValidUpi = UpiAndQrUtils.isValidUpiId(upiIdInput)

    val upiUri = remember(upiIdInput, settings.businessName, amountPaise, paymentNote, utrReference) {
        if (isValidUpi) {
            UpiAndQrUtils.buildUpiUri(
                merchantUpiId = upiIdInput,
                merchantName = settings.businessName,
                amountPaise = amountPaise,
                transactionNote = paymentNote,
                transactionRef = utrReference
            )
        } else ""
    }
    val qrBitmap = remember(upiUri) {
        if (upiUri.isNotBlank()) UpiAndQrUtils.generateQrBitmap(upiUri, 520) else null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("UPI Payment & QR") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("upi_qr_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Merchant UPI ID", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = upiIdInput,
                        onValueChange = { upiIdInput = it },
                        placeholder = { Text("shopname@okaxis") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("upi_id_input")
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = isValidUpi,
                        onClick = {
                            viewModel.updateBusinessProfile(
                                businessName = settings.businessName,
                                ownerName = settings.ownerName,
                                phone = settings.businessPhone,
                                address = settings.businessAddress,
                                gstin = settings.businessGstin,
                                merchantUpiId = upiIdInput
                            )
                        }
                    ) { Text("Save") }
                }
                if (upiIdInput.isNotBlank() && !isValidUpi) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Enter a valid UPI ID format (e.g., merchant@upi, name@okhdfcbank).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Payment Request Details", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))

                if (activeParties.isNotEmpty()) {
                    ExposedDropdownMenuBox(expanded = partyExpanded, onExpandedChange = { partyExpanded = !partyExpanded }) {
                        OutlinedTextField(
                            value = selectedParty?.name ?: "General Merchant QR (Any Customer)",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Customer (Optional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(expanded = partyExpanded, onDismissRequest = { partyExpanded = false }) {
                            activeParties.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.party.name) },
                                    onClick = {
                                        selectedPartyId = p.party.id
                                        if (p.netBalancePaise > 0L) amountStr = MoneyUtils.paiseToPlainRupees(p.netBalancePaise)
                                        partyExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Amount (₹) — leave blank for open QR") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("upi_amount_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = paymentNote, onValueChange = { paymentNote = it }, label = { Text("Payment Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = utrReference, onValueChange = { utrReference = it }, label = { Text("UPI Reference / UTR (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }

            if (qrBitmap != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(settings.businessName.ifBlank { "KhataPro Merchant" }, style = MaterialTheme.typography.titleMedium)
                        Text(upiIdInput.trim(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Box(modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(14.dp)) {
                            Image(bitmap = qrBitmap.asImageBitmap(), contentDescription = "UPI Payment QR Code", modifier = Modifier.size(210.dp))
                        }
                        if (amountPaise != null && amountPaise > 0L) {
                            Spacer(Modifier.height(10.dp))
                            Text("Requesting ${MoneyUtils.formatRupees(amountPaise)}", style = MaterialTheme.typography.titleMedium, color = khataColors.receivable)
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (!UpiAndQrUtils.openUpiApp(context, upiUri)) {
                                        viewModel.emitMessage("No UPI app installed on this device")
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open UPI App")
                            }
                            OutlinedButton(
                                onClick = {
                                    val reqText = buildString {
                                        append("Payment Request from ${settings.businessName}\n")
                                        if (selectedParty != null) append("Customer: ${selectedParty.name}\n")
                                        if (amountPaise != null && amountPaise > 0L) append("Amount: ${MoneyUtils.formatRupees(amountPaise)}\n")
                                        append("UPI ID: ${upiIdInput.trim()}\nUPI Link: $upiUri")
                                    }
                                    CommunicationUtils.shareViaWhatsAppOrChooser(context, selectedParty?.phone, reqText, "Share UPI Request")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share Request")
                            }
                        }
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "KhataPro operates 100% offline and does not connect to bank servers. Once you verify payment in your UPI app or bank SMS, record it to the customer ledger below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    enabled = selectedParty != null && amountPaise != null && amountPaise > 0L,
                    onClick = {
                        val party = selectedParty ?: return@Button
                        val amt = amountPaise ?: return@Button
                        viewModel.saveTransaction(
                            TransactionEntity(
                                partyId = party.id,
                                type = TransactionType.YOU_GOT.name,
                                amountPaise = amt,
                                description = "UPI Payment Received",
                                note = paymentNote.ifBlank { "Paid via UPI" },
                                paymentMethod = PaymentMethod.UPI.name,
                                referenceNumber = utrReference.trim()
                            )
                        ) { res ->
                            if (res is SaveTransactionResult.Success) {
                                viewModel.emitMessage("Recorded ${MoneyUtils.formatRupees(amt)} UPI payment for ${party.name}")
                                onBack()
                            } else if (res is SaveTransactionResult.DuplicateDetected) {
                                viewModel.emitMessage(res.message)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("upi_record_manual_payment")
                ) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Record Verified UPI Payment in Ledger")
                }
            }
        }
    }
}

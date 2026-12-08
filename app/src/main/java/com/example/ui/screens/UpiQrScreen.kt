package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AppSettings
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.entity.CommunicationLogEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.repository.SaveTransactionResult
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.KhataPullToRefreshBox
import com.example.ui.components.KhataTopAppBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.staggeredReveal
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.CommunicationUtils
import com.example.util.MoneyUtils
import com.example.util.UpiAndQrUtils
import java.io.File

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
    val haptic = LocalHapticFeedback.current
    val khataColors = LocalKhataColors.current

    var upiIdInput by remember(settings.merchantUpiId) { mutableStateOf(settings.merchantUpiId) }
    var selectedPartyId by remember { mutableStateOf(initialPartyId ?: activeParties.firstOrNull()?.party?.id) }
    var partyExpanded by remember { mutableStateOf(false) }
    var amountStr by remember {
        mutableStateOf(if (initialAmountPaise > 0L) MoneyUtils.paiseToPlainRupees(initialAmountPaise) else "")
    }
    var paymentNote by remember { mutableStateOf("Ledger Payment") }
    var utrReference by remember { mutableStateOf("") }

    val customQrFile = remember(settings.customQrImagePath) {
        settings.customQrImagePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    }
    var showCustomQrMode by remember(customQrFile != null) { mutableStateOf(customQrFile != null) }

    val qrPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadCustomBusinessQr(uri) { savedPath, detectedUpi, _ ->
                if (!detectedUpi.isNullOrBlank()) {
                    upiIdInput = detectedUpi
                }
                if (savedPath != null) {
                    showCustomQrMode = true
                }
            }
        }
    }

    val selectedPartySummary = activeParties.firstOrNull { it.party.id == selectedPartyId }
    val selectedParty = selectedPartySummary?.party
    val sendInstantSms = settings.autoSmsOnPaymentEnabled
    val sendInstantWhatsApp = settings.autoWhatsAppOnPaymentEnabled
    var isRecordingPayment by remember { mutableStateOf(false) }
    val amountPaise = MoneyUtils.parseRupeesToPaise(amountStr)
    val isAmountInvalid = amountStr.isNotBlank() && (amountPaise == null || amountPaise <= 0L)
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
    val generatedQrBitmap = remember(upiUri) {
        if (upiUri.isNotBlank()) UpiAndQrUtils.generateQrBitmap(upiUri, 520) else null
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            KhataTopAppBar(
                title = "UPI Payment & QR",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        KhataPullToRefreshBox(
            onRefresh = {},
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(KhataTokens.ScreenPadding)
                .testTag("upi_qr_screen"),
            verticalArrangement = Arrangement.spacedBy(KhataTokens.SectionSpacing)
        ) {
            // Upload Business QR Banner with automatic UPI ID extraction
            HeroGlassCard(modifier = Modifier.fillMaxWidth().staggeredReveal(0)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.QrCode2,
                        contentDescription = null,
                        tint = khataColors.onHero,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(KhataTokens.SpaceMd))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Your Business QR Code",
                            style = MaterialTheme.typography.titleMedium,
                            color = khataColors.onHero
                        )
                        Text(
                            "Upload your shop's Paytm, PhonePe, Google Pay, BharatPe, or Bank QR. Khata Pro automatically detects & fills your UPI ID.",
                            style = MaterialTheme.typography.bodySmall,
                            color = khataColors.onHeroMuted
                        )
                    }
                }
                Spacer(Modifier.height(KhataTokens.SpaceMd))
                val uploadInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpaceSm)
                ) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            qrPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        interactionSource = uploadInteraction,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = khataColors.onHero,
                            contentColor = khataColors.heroStart
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(KhataTokens.ButtonHeight)
                            .pressScale(uploadInteraction)
                            .testTag("upload_custom_qr_button")
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(KhataTokens.IconSizeSm))
                        Spacer(Modifier.width(6.dp))
                        Text(if (customQrFile == null) "Upload My QR Code" else "Replace QR Code")
                    }
                    if (customQrFile != null) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.removeCustomBusinessQr()
                                showCustomQrMode = false
                            },
                            shape = RoundedCornerShape(KhataTokens.ControlRadius),
                            border = BorderStroke(1.dp, khataColors.heroBorder),
                            modifier = Modifier
                                .height(KhataTokens.ButtonHeight)
                                .testTag("remove_custom_qr_button")
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Remove Custom QR",
                                tint = khataColors.onHero,
                                modifier = Modifier.size(KhataTokens.IconSizeSm)
                            )
                        }
                    }
                }
            }

            // Merchant UPI ID Card (auto-filled from uploaded QR or editable manually)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Merchant UPI ID", style = MaterialTheme.typography.titleSmall)
                    if (isValidUpi && customQrFile != null) {
                        StatusPill(
                            text = "Linked to QR",
                            color = khataColors.receivable,
                            containerColor = khataColors.receivableContainer
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = upiIdInput,
                        onValueChange = { upiIdInput = it },
                        placeholder = { Text("shopname@okaxis") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upi_id_input")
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

            // Display QR Card (Custom Uploaded Business QR OR Dynamic Exact-Amount QR)
            if (customQrFile != null || generatedQrBitmap != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (customQrFile != null && generatedQrBitmap != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 10.dp)
                            ) {
                                FilterChip(
                                    selected = showCustomQrMode,
                                    onClick = { showCustomQrMode = true },
                                    label = { Text("My Business QR") },
                                    modifier = Modifier.testTag("qr_mode_custom")
                                )
                                FilterChip(
                                    selected = !showCustomQrMode,
                                    onClick = { showCustomQrMode = false },
                                    label = { Text("Amount-Locked QR") },
                                    modifier = Modifier.testTag("qr_mode_dynamic")
                                )
                            }
                        }

                        Text(
                            settings.businessName.ifBlank { "Khata Pro Merchant" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (upiIdInput.isNotBlank()) {
                            Text(
                                upiIdInput.trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(12.dp))

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(KhataTokens.HeroRadius))
                                .background(khataColors.qrBackground)
                                .padding(KhataTokens.SpaceMd)
                        ) {
                            if (showCustomQrMode && customQrFile != null) {
                                AsyncImage(
                                    model = customQrFile,
                                    contentDescription = "Uploaded Business QR Code",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(240.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .testTag("custom_qr_image_view")
                                )
                            } else if (generatedQrBitmap != null) {
                                Image(
                                    bitmap = generatedQrBitmap.asImageBitmap(),
                                    contentDescription = "UPI Payment QR Code",
                                    modifier = Modifier.size(210.dp)
                                )
                            }
                        }

                        if (amountPaise != null && amountPaise > 0L) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Requesting ${MoneyUtils.formatRupees(amountPaise)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = khataColors.receivable
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (upiUri.isNotBlank()) {
                                Button(
                                    onClick = {
                                        if (!UpiAndQrUtils.openUpiApp(context, upiUri)) {
                                            viewModel.emitMessage("No UPI app installed on this device")
                                        }
                                    },
                                    shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open UPI App")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    if (showCustomQrMode && customQrFile != null) {
                                        val caption = buildString {
                                            append("Scan & Pay to ${settings.businessName}")
                                            if (amountPaise != null && amountPaise > 0L) {
                                                append(" — Amount: ${MoneyUtils.formatRupees(amountPaise)}")
                                            }
                                            if (upiIdInput.isNotBlank()) append("\nUPI ID: ${upiIdInput.trim()}")
                                        }
                                        CommunicationUtils.shareFile(
                                            context = context,
                                            file = customQrFile,
                                            mimeType = "image/jpeg",
                                            chooserTitle = "Share Business QR",
                                            caption = caption
                                        )
                                    } else {
                                        val reqText = buildString {
                                            append("Payment Request from ${settings.businessName}\n")
                                            if (selectedParty != null) append("Customer: ${selectedParty.name}\n")
                                            if (amountPaise != null && amountPaise > 0L) append("Amount: ${MoneyUtils.formatRupees(amountPaise)}\n")
                                            append("UPI ID: ${upiIdInput.trim()}\nUPI Link: $upiUri")
                                        }
                                        CommunicationUtils.shareViaWhatsAppOrChooser(
                                            context,
                                            selectedParty?.phone,
                                            reqText,
                                            "Share UPI Request"
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (showCustomQrMode && customQrFile != null) "Share QR" else "Share Request")
                            }
                        }
                    }
                }
            }

            // Payment Request Details
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Payment Request Details", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))

                if (activeParties.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = partyExpanded,
                        onExpandedChange = { partyExpanded = !partyExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedParty?.name ?: "General Merchant QR (Any Customer)",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Customer (Optional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = partyExpanded,
                            onDismissRequest = { partyExpanded = false }
                        ) {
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
                    isError = isAmountInvalid,
                    supportingText = if (isAmountInvalid) {
                        { Text("Enter a valid positive ₹ amount") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upi_amount_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = paymentNote,
                    onValueChange = { paymentNote = it },
                    label = { Text("Payment Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = utrReference,
                    onValueChange = { utrReference = it },
                    label = { Text("UPI Reference / UTR (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Record Verified UPI Payment
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Khata Pro operates 100% offline and does not connect to bank servers. Once you verify payment in your UPI app or bank SMS, record it to the customer ledger below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                val recordInteraction = remember { MutableInteractionSource() }
                Button(
                    enabled = !isRecordingPayment && selectedParty != null && amountPaise != null && amountPaise > 0L,
                    interactionSource = recordInteraction,
                    shape = RoundedCornerShape(KhataTokens.ControlRadius),
                    onClick = {
                        if (isRecordingPayment) return@Button
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val partySummary = selectedPartySummary ?: return@Button
                        val party = partySummary.party
                        val amt = amountPaise ?: return@Button
                        val nowMillis = System.currentTimeMillis()
                        isRecordingPayment = true
                        viewModel.saveTransaction(
                            TransactionEntity(
                                partyId = party.id,
                                type = TransactionType.YOU_GOT.name,
                                amountPaise = amt,
                                timestamp = nowMillis,
                                description = "UPI Payment Received",
                                note = paymentNote.ifBlank { "Paid via UPI" },
                                paymentMethod = PaymentMethod.UPI.name,
                                referenceNumber = utrReference.trim()
                            )
                        ) { res ->
                            isRecordingPayment = false
                            when (res) {
                                is SaveTransactionResult.Success -> {
                                    viewModel.emitMessage("Recorded ${MoneyUtils.formatRupees(amt)} UPI payment for ${party.name}")
                                    val shouldSms = sendInstantSms && party.phone.isNotBlank() && CommunicationUtils.hasSendSmsPermission(context)
                                    val shouldWa = sendInstantWhatsApp
                                    if (shouldSms || shouldWa) {
                                        val updatedBalance = partySummary.netBalancePaise - amt
                                        val template = settings.customReceiptTemplate.ifBlank {
                                            CommunicationUtils.defaultReceiptTemplate(settings.language)
                                        }
                                        val receiptMsg = CommunicationUtils.renderTemplate(
                                            template = template,
                                            businessName = settings.businessName,
                                            customerName = party.name,
                                            amountPaise = amt,
                                            balancePaise = updatedBalance,
                                            dateMillis = nowMillis,
                                            method = PaymentMethod.UPI.displayName,
                                            note = paymentNote.ifBlank { "Paid via UPI" },
                                            merchantUpiId = upiIdInput.trim()
                                        )
                                        if (shouldSms) {
                                            val smsRes = CommunicationUtils.sendDirectSms(context, party.phone, receiptMsg)
                                            viewModel.recordCommunication(
                                                CommunicationLogEntity(
                                                    partyId = party.id,
                                                    partyName = party.name,
                                                    channel = "SMS_DIRECT",
                                                    messageType = "PAYMENT_RECEIPT",
                                                    recipientPhone = party.phone,
                                                    messagePreview = receiptMsg,
                                                    status = smsRes.name
                                                )
                                            )
                                        }
                                        if (shouldWa) {
                                            val waStatus = CommunicationUtils.shareViaWhatsAppOrChooser(
                                                context = context,
                                                phone = party.phone,
                                                message = receiptMsg,
                                                title = "Send Payment Receipt"
                                            )
                                            viewModel.recordCommunication(
                                                CommunicationLogEntity(
                                                    partyId = party.id,
                                                    partyName = party.name,
                                                    channel = "WHATSAPP_SHARE",
                                                    messageType = "PAYMENT_RECEIPT",
                                                    recipientPhone = party.phone,
                                                    messagePreview = receiptMsg,
                                                    status = waStatus
                                                )
                                            )
                                        }
                                    }
                                    onBack()
                                }
                                is SaveTransactionResult.DuplicateDetected -> {
                                    viewModel.emitMessage(res.message)
                                }
                                is SaveTransactionResult.ValidationError -> {
                                    viewModel.emitMessage(res.message)
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(KhataTokens.ButtonHeight)
                        .pressScale(recordInteraction)
                        .testTag("upi_record_manual_payment")
                ) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(KhataTokens.IconSizeSm))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isRecordingPayment) "Recording..." else "Record Verified UPI Payment in Ledger")
                }
            }
        }
        }
    }
}

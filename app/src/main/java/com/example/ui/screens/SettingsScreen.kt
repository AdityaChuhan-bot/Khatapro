package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.ThemeMode
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.KhataPullToRefreshBox
import com.example.ui.components.LocalBottomBarScrollConnection
import com.example.ui.components.SectionHeader
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.springScaleEntrance
import com.example.ui.theme.staggeredReveal
import com.example.util.CommunicationUtils
import com.example.util.ValidationUtils

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateBusinessProfile: (String, String, String, String, String, String) -> Unit,
    onUpdateLanguage: (AppLanguage) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetAutoSmsOnPaymentEnabled: (Boolean) -> Unit,
    onSetAutoWhatsAppOnPaymentEnabled: (Boolean) -> Unit = {},
    onOpenReports: () -> Unit = {},
    onOpenCashbook: () -> Unit = {},
    onOpenAdvancedSettings: () -> Unit = {},
    onEmitMessage: (String) -> Unit,
    onRefresh: () -> Unit = {}
) {
    val context = LocalContext.current
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current
    val haptic = LocalHapticFeedback.current
    val bottomBarScrollConnection = LocalBottomBarScrollConnection.current

    var showProfileDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showDisablePinConfirm by remember { mutableStateOf(false) }

    val biometricAvailable = remember(context) {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSetAutoSmsOnPaymentEnabled(true)
            onEmitMessage("Direct SMS permission granted")
        } else {
            onEmitMessage("Allow SMS permission to send receipts directly without opening Messages")
        }
    }

    KhataPullToRefreshBox(
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(bottomBarScrollConnection)
                .testTag("more_screen"),
            contentPadding = PaddingValues(
                start = KhataTokens.ScreenHorizontalPadding,
                end = KhataTokens.ScreenHorizontalPadding,
                top = KhataTokens.SpacingLg,
                bottom = 104.dp
            ),
            verticalArrangement = Arrangement.spacedBy(KhataTokens.CompactCardPadding)
        ) {
            // Business Profile Hero Banner
            item {
                HeroGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredReveal(0)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.VerifiedUser,
                            contentDescription = "Verified business profile",
                            tint = khataColors.onHero,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(KhataTokens.SpacingMd))
                        Column {
                            Text(
                                settings.businessName.ifBlank { strings.appName },
                                style = MaterialTheme.typography.titleLarge,
                                color = khataColors.onHero
                            )
                            Text(
                                strings.zeroAdsBanner,
                                style = MaterialTheme.typography.bodySmall,
                                color = khataColors.onHeroMuted
                            )
                        }
                    }
                    Spacer(Modifier.height(KhataTokens.SpacingMd))
                    val editInteraction = remember { MutableInteractionSource() }
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showProfileDialog = true
                        },
                        interactionSource = editInteraction,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius),
                        border = BorderStroke(KhataTokens.CardBorderWidth, khataColors.heroBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = KhataTokens.ButtonHeight)
                            .pressScale(editInteraction)
                            .testTag("settings_edit_business_button")
                    ) {
                        Icon(Icons.Outlined.Business, contentDescription = null, tint = khataColors.onHero, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(KhataTokens.SpacingSm))
                        Text("Edit Business Profile & UPI ID", color = khataColors.onHero)
                    }
                }
            }

            // Essential Everyday Tools (Clean 2-card row)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredReveal(1),
                    verticalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
                ) {
                    SectionHeader(title = "Essential Tools")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
                    ) {
                        HubToolCard(
                            icon = Icons.Outlined.Assessment,
                            title = strings.navReports,
                            subtitle = "PDF & summaries",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenReports()
                            },
                            modifier = Modifier.weight(1f).testTag("settings_reports_card")
                        )
                        HubToolCard(
                            icon = Icons.Outlined.AccountBalanceWallet,
                            title = "Cashbook",
                            subtitle = "Daily cash in/out",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenCashbook()
                            },
                            modifier = Modifier.weight(1f).testTag("settings_cashbook_card")
                        )
                    }
                }
            }

            // Dedicated Messaging & Auto-Receipts Settings
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredReveal(2),
                    verticalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)
                ) {
                    SectionHeader(title = "SMS & WhatsApp Receipts")
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Outlined.Sms,
                                    contentDescription = "Auto direct SMS",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(KhataTokens.IconMd)
                                )
                                Spacer(Modifier.width(KhataTokens.ItemSpacing))
                                Column {
                                    Text("Auto Direct SMS on Payment", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Sends receipt SMS directly when you save a payment entry or settlement",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.width(KhataTokens.ItemSpacing))
                            Switch(
                                checked = settings.autoSmsOnPaymentEnabled,
                                onCheckedChange = { enabled ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (enabled && !CommunicationUtils.hasSendSmsPermission(context)) {
                                        smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                                    } else {
                                        onSetAutoSmsOnPaymentEnabled(enabled)
                                    }
                                },
                                modifier = Modifier.testTag("settings_auto_sms_switch")
                            )
                        }
                        Spacer(Modifier.height(KhataTokens.SpacingMd))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(KhataTokens.SpacingMd))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Outlined.Share,
                                    contentDescription = "Auto WhatsApp receipt",
                                    tint = khataColors.receivable,
                                    modifier = Modifier.size(KhataTokens.IconMd)
                                )
                                Spacer(Modifier.width(KhataTokens.ItemSpacing))
                                Column {
                                    Text("Auto WhatsApp on Payment", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Opens WhatsApp straight to the party's chat pre-filled with the receipt",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.width(KhataTokens.ItemSpacing))
                            Switch(
                                checked = settings.autoWhatsAppOnPaymentEnabled,
                                onCheckedChange = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSetAutoWhatsAppOnPaymentEnabled(it)
                                },
                                modifier = Modifier.testTag("settings_auto_whatsapp_switch")
                            )
                        }
                    }
                }
            }

            // Appearance & Language
            item {
                Column(modifier = Modifier.staggeredReveal(3)) {
                    SectionHeader(title = "Language & Appearance")
                    Spacer(Modifier.height(KhataTokens.SpacingSm))
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Language, contentDescription = "App language", tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(KhataTokens.SpacingSm))
                            Text("App Language", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(KhataTokens.SpacingSm))
                        Row(horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = settings.language == lang,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onUpdateLanguage(lang)
                                    },
                                    label = { Text(lang.nativeLabel) },
                                    modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}")
                                )
                            }
                        }
                        Spacer(Modifier.height(KhataTokens.SpacingMd))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(KhataTokens.SpacingMd))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Palette, contentDescription = "Theme mode", tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(KhataTokens.SpacingSm))
                            Text("Theme Mode", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(KhataTokens.SpacingSm))
                        Row(horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)) {
                            ThemeMode.entries.forEach { mode ->
                                val label = when (mode) {
                                    ThemeMode.SYSTEM -> "Follow System"
                                    ThemeMode.LIGHT -> "Light"
                                    ThemeMode.DARK -> "Dark"
                                }
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onUpdateThemeMode(mode)
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Security & Privacy
            item {
                Column(modifier = Modifier.staggeredReveal(4)) {
                    SectionHeader(title = "App Security")
                    Spacer(Modifier.height(KhataTokens.SpacingSm))
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.Lock, contentDescription = "App lock PIN", tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(KhataTokens.ItemSpacing))
                                Column {
                                    Text("App Lock PIN", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        if (settings.isPinEnabled) "Protected with salted PIN"
                                        else "Optional 4–6 digit PIN to lock ledger",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpacingXs + KhataTokens.SpacingXxs)) {
                                if (settings.isPinEnabled) {
                                    TextButton(
                                        onClick = { showDisablePinConfirm = true },
                                        modifier = Modifier.testTag("settings_disable_pin_button")
                                    ) {
                                        Text("Disable")
                                    }
                                }
                                val pinInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = { showPinDialog = true },
                                    interactionSource = pinInteraction,
                                    shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                    modifier = Modifier
                                        .pressScale(pinInteraction)
                                        .testTag("settings_set_pin_button")
                                ) {
                                    Text(if (settings.isPinEnabled) "Change" else "Enable")
                                }
                            }
                        }

                        if (settings.isPinEnabled) {
                            Spacer(Modifier.height(KhataTokens.SpacingMd))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(KhataTokens.SpacingMd))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Outlined.Fingerprint, contentDescription = "Biometric unlock", tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(KhataTokens.ItemSpacing))
                                    Column {
                                        Text("Biometric Unlock", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            if (biometricAvailable) "Unlock using fingerprint or face"
                                            else "No biometrics enrolled on this device",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = settings.biometricEnabled,
                                    onCheckedChange = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSetBiometricEnabled(it)
                                    },
                                    enabled = biometricAvailable,
                                    modifier = Modifier.testTag("settings_biometric_switch")
                                )
                            }
                        }
                    }
                }
            }

            // Advanced Settings Sub-Folder
            item {
                GlassCard(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenAdvancedSettings()
                    },
                    cornerRadius = KhataTokens.CardRadius,
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredReveal(5)
                        .testTag("settings_advanced_folder_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(KhataTokens.IconTileRadius))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "Advanced Settings",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(KhataTokens.IconMd)
                            )
                        }
                        Spacer(Modifier.width(KhataTokens.SpacingMd))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Advanced Settings",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Invoices, Inventory, Reminders, UPI QR, Business Card, Import, Backup & Templates",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open Advanced Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // Business Profile Dialog
    if (showProfileDialog) {
        var bName by remember { mutableStateOf(settings.businessName) }
        var oName by remember { mutableStateOf(settings.ownerName) }
        var phone by remember { mutableStateOf(settings.businessPhone) }
        var address by remember { mutableStateOf(settings.businessAddress) }
        var gstin by remember { mutableStateOf(settings.businessGstin) }
        var upi by remember { mutableStateOf(settings.merchantUpiId) }
        var profileError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            modifier = Modifier.springScaleEntrance(),
            onDismissRequest = { showProfileDialog = false },
            title = { Text("Business Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)) {
                    OutlinedTextField(
                        value = bName,
                        onValueChange = { bName = it; profileError = null },
                        label = { Text("Business Name *") },
                        singleLine = true,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    )
                    OutlinedTextField(
                        value = oName,
                        onValueChange = { oName = it },
                        label = { Text("Owner Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; profileError = null },
                        label = { Text("Phone Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Business Address") },
                        maxLines = 2,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    )
                    OutlinedTextField(
                        value = gstin,
                        onValueChange = { gstin = it.uppercase(); profileError = null },
                        label = { Text("GSTIN (Optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    )
                    OutlinedTextField(
                        value = upi,
                        onValueChange = { upi = it.trim(); profileError = null },
                        label = { Text("Merchant UPI ID (e.g., shop@upi)") },
                        singleLine = true,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    )
                    if (profileError != null) {
                        Text(
                            text = profileError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmedName = bName.trim()
                    if (trimmedName.isBlank()) {
                        profileError = "Business name cannot be empty."
                        return@Button
                    }
                    ValidationUtils.validateOptionalPhone(phone)?.let { profileError = it; return@Button }
                    ValidationUtils.validateOptionalGstin(gstin)?.let { profileError = it; return@Button }
                    ValidationUtils.validateOptionalUpiId(upi)?.let { profileError = it; return@Button }
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onUpdateBusinessProfile(trimmedName, oName.trim(), phone.trim(), address.trim(), gstin.trim().uppercase(), upi.trim())
                    showProfileDialog = false
                }) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showProfileDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showDisablePinConfirm) {
        AlertDialog(
            modifier = Modifier.springScaleEntrance(),
            onDismissRequest = { showDisablePinConfirm = false },
            title = { Text("Disable App Lock PIN?") },
            text = { Text("Anyone with access to this phone will be able to open Khata Pro without entering a PIN.") },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showDisablePinConfirm = false
                        onDisablePin()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Disable PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showDisablePinConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    // Set PIN Dialog
    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            modifier = Modifier.springScaleEntrance(),
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (settings.isPinEnabled) "Change App PIN" else "Enable App Lock PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                        label = { Text("Enter 4–6 digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    )
                    if (error != null) {
                        Text(error!!, color = khataColors.payable, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        pin.length < 4 -> error = "PIN must be at least 4 digits"
                        pin != confirmPin -> error = "PINs do not match"
                        else -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSetPin(pin)
                            showPinDialog = false
                        }
                    }
                }) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun HubToolCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        onClick = onClick,
        cornerRadius = KhataTokens.CardRadius,
        contentPadding = KhataTokens.CompactCardPadding,
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(KhataTokens.AvatarSm)
                    .clip(RoundedCornerShape(KhataTokens.IconTileRadius))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(KhataTokens.IconMd)
                )
            }
            Spacer(Modifier.width(KhataTokens.ItemSpacing))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

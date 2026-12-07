package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableView
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupVerificationResult
import com.example.data.backup.LocalBackupSnapshot
import com.example.data.backup.RestoreResult
import com.example.data.local.AppSettings
import com.example.data.local.ThemeMode
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.staggeredReveal
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(
    settings: AppSettings,
    localBackups: List<LocalBackupSnapshot>,
    onUpdateBusinessProfile: (String, String, String, String, String, String) -> Unit,
    onUpdateLanguage: (AppLanguage) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetAutoBackupEnabled: (Boolean) -> Unit,
    onSetAutoSmsOnPaymentEnabled: (Boolean) -> Unit,
    onSetAutoWhatsAppOnPaymentEnabled: (Boolean) -> Unit = {},
    onUpdateTemplates: (String, String) -> Unit,
    onCreateLocalBackup: (String?, (File) -> Unit) -> Unit,
    onExportBackupToUri: (Uri, String?) -> Unit,
    onVerifyBackupText: (String, String?) -> BackupVerificationResult,
    onRestoreBackupPayload: (String, String?, (RestoreResult) -> Unit) -> Unit,
    onExportCsv: ((File) -> Unit) -> Unit,
    onOpenImportWizard: () -> Unit,
    onOpenReports: () -> Unit = {},
    onOpenTransactions: () -> Unit = {},
    onOpenCashbook: () -> Unit = {},
    onOpenBilling: () -> Unit = {},
    onOpenInventory: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onOpenBusinessCard: () -> Unit = {},
    onOpenUpiQr: () -> Unit = {},
    onEmitMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current
    val scope = rememberCoroutineScope()

    var showProfileDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showCreateBackupDialog by remember { mutableStateOf(false) }

    // Pending external export passphrase
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }

    // Pending restore state
    var pendingRestoreRawText by remember { mutableStateOf<String?>(null) }
    var pendingRestorePassphrase by remember { mutableStateOf("") }
    var pendingRestoreVerification by remember { mutableStateOf<BackupVerificationResult?>(null) }

    val biometricAvailable = remember(context) {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    val exportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportBackupToUri(uri, pendingExportPassphrase)
        }
        pendingExportPassphrase = null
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

    val restoreDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }
                if (text.isNullOrBlank()) {
                    onEmitMessage("Could not read selected backup file")
                } else {
                    pendingRestoreRawText = text
                    pendingRestorePassphrase = ""
                    pendingRestoreVerification = onVerifyBackupText(text, null)
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("more_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Privacy & Zero-Ads Hero Banner
        item {
            HeroGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredReveal(0)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            settings.businessName.ifBlank { strings.appName },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            strings.zeroAdsBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.80f)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { showProfileDialog = true },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_edit_business_button")
                ) {
                    Icon(Icons.Outlined.Business, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Edit Business Profile & UPI ID", color = Color.White)
                }
            }
        }

        // Reports & Business Tools Hub
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredReveal(1),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(title = "Reports & Business Tools")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassCard(
                        onClick = onOpenReports,
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_reports_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Assessment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(strings.navReports, style = MaterialTheme.typography.titleSmall)
                                Text("PDF & summaries", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    GlassCard(
                        onClick = onOpenCashbook,
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_cashbook_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Cashbook", style = MaterialTheme.typography.titleSmall)
                                Text("Daily cash in/out", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassCard(
                        onClick = onOpenBilling,
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_billing_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Receipt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Invoices", style = MaterialTheme.typography.titleSmall)
                                Text("GST & credit bills", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    GlassCard(
                        onClick = onOpenInventory,
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_inventory_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Inventory", style = MaterialTheme.typography.titleSmall)
                                Text("Stock & items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassCard(
                        onClick = onOpenReminders,
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_reminders_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Reminders", style = MaterialTheme.typography.titleSmall)
                                Text("Overdue follow-up", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    GlassCard(
                        onClick = onOpenUpiQr,
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_upi_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("UPI & QR", style = MaterialTheme.typography.titleSmall)
                                Text("Collect payments", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                GlassCard(
                    onClick = onOpenBusinessCard,
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_business_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Digital Business Card", style = MaterialTheme.typography.titleSmall)
                            Text("Share shop details & UPI payment card", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Open", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // OKCredit Migration Shortcut
        item {
            GlassCard(
                onClick = onOpenImportWizard,
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredReveal(2)
                    .testTag("settings_import_okcredit_card")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.importOkCredit, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Import OKCredit PDF statements, ZIP, JSON, CSV, or SQLite backups with duplicate protection",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = "Open",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                }
            }
        }

        // Appearance & Language
        item {
            Column(modifier = Modifier.staggeredReveal(3)) {
                SectionHeader(title = "Language & Appearance")
                Spacer(Modifier.height(8.dp))
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("App Language", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { onUpdateLanguage(lang) },
                            label = { Text(lang.nativeLabel) },
                            modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Theme Mode", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.SYSTEM -> "Follow System"
                            ThemeMode.LIGHT -> "Light"
                            ThemeMode.DARK -> "Dark"
                        }
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateThemeMode(mode) },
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
                SectionHeader(title = "App Security & Privacy")
                Spacer(Modifier.height(8.dp))
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("App Lock PIN", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (settings.isPinEnabled) "Protected with PBKDF2 salted PIN"
                                else "Optional 4–6 digit PIN to lock ledger",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (settings.isPinEnabled) {
                            TextButton(
                                onClick = onDisablePin,
                                modifier = Modifier.testTag("settings_disable_pin_button")
                            ) {
                                Text("Disable")
                            }
                        }
                        OutlinedButton(
                            onClick = { showPinDialog = true },
                            modifier = Modifier.testTag("settings_set_pin_button")
                        ) {
                            Text(if (settings.isPinEnabled) "Change" else "Enable")
                        }
                    }
                }

                if (settings.isPinEnabled) {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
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
                            onCheckedChange = onSetBiometricEnabled,
                            enabled = biometricAvailable,
                            modifier = Modifier.testTag("settings_biometric_switch")
                        )
                    }
                }
            }
            }
        }

        // Backup, Restore & Data Ownership
        item {
            SectionHeader(title = strings.backupRestore)
            Text(
                "100% local ownership • SHA-256 verified • Optional AES-256-GCM encryption",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Automatic Daily Local Backup", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (settings.lastAutoBackupMillis > 0L)
                                "Last auto-backup: ${DateUtils.formatDateTime(settings.lastAutoBackupMillis)}"
                            else "Keeps rolling 7-day local snapshots on device",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoBackupEnabled,
                        onCheckedChange = onSetAutoBackupEnabled,
                        modifier = Modifier.testTag("settings_autobackup_switch")
                    )
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { showCreateBackupDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_create_backup_button")
                    ) {
                        Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Backup Now")
                    }
                    OutlinedButton(
                        onClick = { restoreDocLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_restore_backup_button")
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore File")
                    }
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        onExportCsv { file ->
                            CommunicationUtils.shareFile(context, file, "text/csv", "Export KhataPro Ledger CSV")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_export_csv_button")
                ) {
                    Icon(Icons.Outlined.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export Full Ledger as CSV")
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Local-First Mode: All accounts and entries stay on your phone in encrypted-backup-ready Room storage. Automatic cloud backup and multi-device sync require future backend integration.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Local Backup Snapshots List
        if (localBackups.isNotEmpty()) {
            item {
                Text(
                    "Local Backup Snapshots (${localBackups.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(localBackups.take(8), key = { it.file.absolutePath }) { snap ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(snap.fileName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "${DateUtils.formatDateTime(snap.createdAtMillis)} • ${snap.sizeBytes / 1024} KB" +
                                    if (snap.isEncrypted) " • AES-256 Encrypted" else " • Plain JSON",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    CommunicationUtils.shareFile(
                                        context,
                                        snap.file,
                                        "application/json",
                                        "Share KhataPro Backup"
                                    )
                                }
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = "Share backup")
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        val raw = withContext(Dispatchers.IO) {
                                            runCatching { snap.file.readText() }.getOrNull()
                                        }
                                        if (raw != null) {
                                            pendingRestoreRawText = raw
                                            pendingRestorePassphrase = ""
                                            pendingRestoreVerification = onVerifyBackupText(raw, null)
                                        }
                                    }
                                }
                            ) {
                                Text("Restore")
                            }
                        }
                    }
                }
            }
        }

        // Direct SMS & Simultaneous WhatsApp on Payment Upload
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Direct SMS on Payment Entry", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Sends payment receipt SMS directly in the background without opening the Messages app or showing another confirmation",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = settings.autoSmsOnPaymentEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !CommunicationUtils.hasSendSmsPermission(context)) {
                                smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                            } else {
                                onSetAutoSmsOnPaymentEnabled(enabled)
                            }
                        },
                        modifier = Modifier.testTag("settings_auto_sms_switch")
                    )
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Simultaneous WhatsApp on Payment", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Opens WhatsApp straight to the party's chat pre-filled with the receipt at the same time (requires 1 tap on WhatsApp Send)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = settings.autoWhatsAppOnPaymentEnabled,
                        onCheckedChange = onSetAutoWhatsAppOnPaymentEnabled,
                        modifier = Modifier.testTag("settings_auto_whatsapp_switch")
                    )
                }
            }
        }

        // Message Templates
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showTemplatesDialog = true }
                    .testTag("settings_templates_card")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Message, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Custom SMS & WhatsApp Templates", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Customize payment reminder and receipt messages",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("Edit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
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

        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text("Business Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = bName, onValueChange = { bName = it }, label = { Text("Business Name") }, singleLine = true)
                    OutlinedTextField(value = oName, onValueChange = { oName = it }, label = { Text("Owner Name") }, singleLine = true)
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Business Address") }, maxLines = 2)
                    OutlinedTextField(value = gstin, onValueChange = { gstin = it.uppercase() }, label = { Text("GSTIN (Optional)") }, singleLine = true)
                    OutlinedTextField(value = upi, onValueChange = { upi = it.trim() }, label = { Text("Merchant UPI ID (e.g., shop@upi)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateBusinessProfile(bName.trim(), oName.trim(), phone.trim(), address.trim(), gstin.trim(), upi.trim())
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

    // Set PIN Dialog
    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (settings.isPinEnabled) "Change App PIN" else "Enable App Lock PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                        label = { Text("Enter 4–6 digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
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

    // Create / Export Backup Dialog (Plain or AES-256-GCM Encrypted)
    if (showCreateBackupDialog) {
        var encrypt by remember { mutableStateOf(false) }
        var passphrase by remember { mutableStateOf("") }
        var passError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreateBackupDialog = false },
            title = { Text("Create Full Ledger Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Includes all customers, suppliers, transactions, notes, invoices, inventory, and audit logs with SHA-256 verification.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Encrypt with AES-256-GCM", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = encrypt, onCheckedChange = { encrypt = it })
                    }
                    if (encrypt) {
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it; passError = null },
                            label = { Text("Backup Passphrase (min 6 chars)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (passError != null) {
                            Text(passError!!, color = khataColors.payable, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        if (encrypt && passphrase.length < 6) {
                            passError = "Enter at least 6 characters"
                            return@OutlinedButton
                        }
                        val pass = if (encrypt) passphrase else null
                        showCreateBackupDialog = false
                        onCreateLocalBackup(pass) {}
                    }) {
                        Text("Save Local")
                    }
                    Button(onClick = {
                        if (encrypt && passphrase.length < 6) {
                            passError = "Enter at least 6 characters"
                            return@Button
                        }
                        pendingExportPassphrase = if (encrypt) passphrase else null
                        showCreateBackupDialog = false
                        val ext = if (encrypt) "khatapro.enc.json" else "khatapro.json"
                        exportDocLauncher.launch("KhataPro_Backup_${System.currentTimeMillis()}.$ext")
                    }) {
                        Text("Export File")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateBackupDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    // Verified Restore Confirmation Dialog
    val restoreRaw = pendingRestoreRawText
    val restoreCheck = pendingRestoreVerification
    if (restoreRaw != null && restoreCheck != null) {
        AlertDialog(
            onDismissRequest = {
                pendingRestoreRawText = null
                pendingRestoreVerification = null
            },
            title = { Text("Verify & Restore Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (restoreCheck.isEncrypted && !restoreCheck.isValid) {
                        Text(
                            restoreCheck.errorMessage ?: "This backup is AES-256 encrypted. Enter your passphrase to verify.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = pendingRestorePassphrase,
                            onValueChange = { pendingRestorePassphrase = it },
                            label = { Text("Passphrase") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                pendingRestoreVerification = onVerifyBackupText(restoreRaw, pendingRestorePassphrase)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Verify Passphrase")
                        }
                    } else if (!restoreCheck.isValid) {
                        Text(
                            restoreCheck.errorMessage ?: "Backup verification failed.",
                            color = khataColors.payable,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            "SHA-256 Checksum Verified • Schema v${restoreCheck.schemaVersion}",
                            color = khataColors.receivable,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("Exported: ${DateUtils.formatDateTime(restoreCheck.exportedAtMillis)}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Contains: ${restoreCheck.partyCount} parties, ${restoreCheck.transactionCount} entries, ${restoreCheck.invoiceCount} invoices, ${restoreCheck.productCount} products.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Restoring replaces current local data atomically. If anything fails, your existing data stays intact.",
                            style = MaterialTheme.typography.bodySmall,
                            color = khataColors.warning
                        )
                    }
                }
            },
            confirmButton = {
                if (restoreCheck.isValid) {
                    Button(
                        onClick = {
                            val pass = if (restoreCheck.isEncrypted) pendingRestorePassphrase else null
                            onRestoreBackupPayload(restoreRaw, pass) {
                                pendingRestoreRawText = null
                                pendingRestoreVerification = null
                            }
                        }
                    ) {
                        Text("Confirm Restore")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingRestoreRawText = null
                    pendingRestoreVerification = null
                }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    // Message Templates Dialog
    if (showTemplatesDialog) {
        var remTemplate by remember {
            mutableStateOf(
                settings.customReminderTemplate.ifBlank { CommunicationUtils.defaultReminderTemplate(settings.language) }
            )
        }
        var recTemplate by remember {
            mutableStateOf(
                settings.customReceiptTemplate.ifBlank { CommunicationUtils.defaultReceiptTemplate(settings.language) }
            )
        }
        AlertDialog(
            onDismissRequest = { showTemplatesDialog = false },
            title = { Text("Message Templates") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Placeholders: {customer}, {business}, {amount}, {balance}, {date}, {method}, {note}, {upi_line}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = remTemplate,
                        onValueChange = { remTemplate = it },
                        label = { Text("Payment Reminder Template") },
                        minLines = 3
                    )
                    OutlinedTextField(
                        value = recTemplate,
                        onValueChange = { recTemplate = it },
                        label = { Text("Payment Receipt Template") },
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateTemplates(remTemplate.trim(), recTemplate.trim())
                    showTemplatesDialog = false
                }) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        remTemplate = CommunicationUtils.defaultReminderTemplate(settings.language)
                        recTemplate = CommunicationUtils.defaultReceiptTemplate(settings.language)
                    }) {
                        Text("Reset")
                    }
                    TextButton(onClick = { showTemplatesDialog = false }) { Text(strings.cancel) }
                }
            }
        )
    }
}

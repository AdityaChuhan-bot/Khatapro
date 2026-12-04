package com.example.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.importengine.BackupInspectionReport
import com.example.data.importengine.DuplicatePolicy
import com.example.data.importengine.ImportExecutionSummary
import com.example.data.local.entity.TransactionType
import com.example.ui.components.GlassCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.ui.viewmodel.ImportWizardUiState
import com.example.util.DateUtils
import com.example.util.MoneyUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportWizardScreen(
    state: ImportWizardUiState,
    onInspectUris: (List<Pair<Uri, String>>, Boolean, String?) -> Unit,
    onRemoveFile: (Uri) -> Unit,
    onUpdateDuplicatePolicy: (DuplicatePolicy) -> Unit,
    onConfirmImport: () -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val khataColors = LocalKhataColors.current

    var showConfirmDialog by remember { mutableStateOf(false) }
    var passphraseInput by remember { mutableStateOf("") }
    var previewTab by remember { mutableIntStateOf(0) }
    var appendNextPick by remember { mutableStateOf(false) }

    val multiFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val named = uris.map { uri -> uri to queryDisplayName(context, uri) }
            passphraseInput = ""
            onInspectUris(named, appendNextPick, null)
        }
        appendNextPick = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Import OKCredit & Ledger Data", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Forensic inspection • Verified atomic import",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("import_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.inspectionReport != null || state.executionSummary != null) {
                        IconButton(onClick = onReset, modifier = Modifier.testTag("import_reset_button")) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Start over")
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Step 1: Overview & File Picker
            item {
                HeroGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.CloudDownload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Migrate From OKCredit PDFs or Backups",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                "Select one or multiple PDFs at once (e.g., 2+ OKCredit PDFs), plus ZIP, JSON, CSV, or SQLite. Automatically merges customers across PDFs offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                appendNextPick = false
                                multiFilePickerLauncher.launch(
                                    arrayOf("application/pdf", "application/zip", "application/json", "text/*", "*/*")
                                )
                            },
                            enabled = !state.isInspecting && !state.isImporting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("select_backup_file_button")
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (state.selectedFiles.isEmpty()) "Select PDFs / Backups"
                                else "Replace Files"
                            )
                        }
                        if (state.selectedFiles.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    appendNextPick = true
                                    multiFilePickerLauncher.launch(
                                        arrayOf("application/pdf", "*/*")
                                    )
                                },
                                enabled = !state.isInspecting && !state.isImporting,
                                modifier = Modifier.testTag("add_more_pdfs_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(4.dp))
                                Text("Add PDF", color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            }

            // Show all selected PDF / backup files with quick remove
            if (state.selectedFiles.isNotEmpty() && state.executionSummary == null) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Selected Files (${state.selectedFiles.size})",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(6.dp))
                        state.selectedFiles.forEach { (uri, name) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (name.lowercase().endsWith(".pdf")) Icons.Outlined.PictureAsPdf else Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    name,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveFile(uri) },
                                    enabled = !state.isInspecting && !state.isImporting,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Remove $name", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Progress indicator while inspecting or importing
            if (state.isInspecting || state.isImporting) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                            Column {
                                Text(
                                    if (state.isInspecting) "Inspecting ${state.selectedFileName}..."
                                    else "Importing records in atomic transaction...",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    if (state.isInspecting) "Detecting format, scanning customers, transactions & duplicates."
                                    else "Verifying counts & balances. Automatic rollback if any step fails.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Step 9: Post-import execution summary
            val summary = state.executionSummary
            if (summary != null) {
                item {
                    ImportSummaryCard(
                        summary = summary,
                        onDone = onBack,
                        onImportAnother = onReset
                    )
                }
            }

            // Step 2–6: Inspection Report
            val report = state.inspectionReport
            if (report != null && summary == null) {
                item {
                    InspectionOverviewCard(report = report)
                }

                // Passphrase unlock card if encrypted PDF or KhataPro backup
                if (report.requiresPassphrase && state.selectedFiles.isNotEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Password / Passphrase Required", style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = passphraseInput,
                                onValueChange = { passphraseInput = it },
                                label = { Text("PDF Password or Backup Passphrase") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("import_passphrase_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    onInspectUris(state.selectedFiles, false, passphraseInput)
                                },
                                enabled = passphraseInput.isNotBlank() && !state.isInspecting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("import_decrypt_button")
                            ) {
                                Text("Decrypt & Inspect")
                            }
                        }
                    }
                }

                // Blocking error / honest remediation card (encrypted / proprietary / corrupted)
                if (report.blockingErrorTitle != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = khataColors.payableContainer,
                            border = BorderStroke(1.dp, khataColors.payable.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_blocking_error_card")
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = khataColors.payable)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        report.blockingErrorTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = khataColors.payable
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    report.blockingErrorExplanation.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (report.remediationSteps.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "How to export a readable backup:",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    report.remediationSteps.forEachIndexed { idx, step ->
                                        Text(
                                            "${idx + 1}. $step",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Warnings & Unsupported Fields (never silently discarded!)
                if (report.warnings.isNotEmpty() || report.unsupportedFields.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = khataColors.warningContainer,
                            border = BorderStroke(1.dp, khataColors.warning.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = khataColors.warning)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Warnings & Preserved Extra Fields",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = khataColors.warning
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                report.warnings.forEach { w ->
                                    Text("• $w", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                                }
                                if (report.unsupportedFields.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Unmapped columns preserved in notes/metadata: ${report.unsupportedFields.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                // Step 4: Preview Customers & Transactions
                if (report.canImport) {
                    item {
                        SectionHeader(title = "Preview Extracted Records")
                        Text(
                            "Verify customers, amounts, and duplicates before importing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        TabRow(selectedTabIndex = previewTab) {
                            Tab(
                                selected = previewTab == 0,
                                onClick = { previewTab = 0 },
                                text = { Text("Parties (${report.parties.size})") },
                                modifier = Modifier.testTag("import_preview_parties_tab")
                            )
                            Tab(
                                selected = previewTab == 1,
                                onClick = { previewTab = 1 },
                                text = { Text("Entries (${report.transactions.size})") },
                                modifier = Modifier.testTag("import_preview_txns_tab")
                            )
                        }
                    }

                    if (previewTab == 0) {
                        val previewParties = report.parties.take(25)
                        items(previewParties, key = { it.tempKey }) { p ->
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            buildString {
                                                append(p.type.name)
                                                if (p.phone.isNotBlank()) append(" • ${p.phone}")
                                                if (p.openingBalancePaise != 0L) append(" • Opening: ${MoneyUtils.formatRupees(p.openingBalancePaise)}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (p.extraFields.isNotEmpty()) {
                                            Text(
                                                "Extra: ${p.extraFields.entries.joinToString { "${it.key}=${it.value}" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (p.isDuplicateOfExistingId != null) {
                                        StatusPill(
                                            text = "Duplicate",
                                            color = khataColors.warning,
                                            containerColor = khataColors.warningContainer
                                        )
                                    } else {
                                        StatusPill(
                                            text = "New",
                                            color = khataColors.receivable,
                                            containerColor = khataColors.receivableContainer
                                        )
                                    }
                                }
                            }
                        }
                        if (report.parties.size > 25) {
                            item {
                                Text(
                                    "...and ${report.parties.size - 25} more parties.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val previewTxns = report.transactions.take(30)
                        items(previewTxns.indices.toList()) { idx ->
                            val t = previewTxns[idx]
                            val isGave = t.type == TransactionType.YOU_GAVE
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(t.partyDisplayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${DateUtils.formatShortDate(t.timestamp)} • ${t.paymentMethod.displayName}" +
                                                if (t.description.isNotBlank()) " • ${t.description}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (t.isDuplicateOfExistingId != null) {
                                            Text(
                                                "Duplicate detected: ${t.duplicateReason ?: "Matches existing entry"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = khataColors.warning
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            MoneyUtils.formatRupees(t.amountPaise),
                                            style = KhataNumericTypography.rowAmount,
                                            color = if (isGave) khataColors.payable else khataColors.receivable
                                        )
                                        Text(
                                            if (isGave) "You Gave" else "You Got",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        if (report.transactions.size > 30) {
                            item {
                                Text(
                                    "...and ${report.transactions.size - 30} more transactions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Step 5: Duplicate Handling Policy
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Duplicate Handling Policy", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${report.duplicatePartyCount} duplicate parties • ${report.duplicateTransactionCount} duplicate entries found",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            DuplicatePolicy.entries.forEach { policy ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onUpdateDuplicatePolicy(policy) }
                                        .padding(vertical = 6.dp)
                                        .testTag("duplicate_policy_${policy.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = state.duplicatePolicy == policy,
                                        onClick = { onUpdateDuplicatePolicy(policy) }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(policy.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            policy.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Step 6: Explicit Confirmation CTA
                    item {
                        Button(
                            onClick = { showConfirmDialog = true },
                            enabled = !state.isImporting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("import_proceed_button")
                        ) {
                            Icon(Icons.Outlined.VerifiedUser, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Review & Confirm Import")
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            } else if (report == null && summary == null && !state.isInspecting) {
                // Helpful instructions when no file selected yet
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Supported Formats & Safety Guarantees", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        val bullets = listOf(
                            "OKCredit PDF backups & statements — pick 2 or more PDFs at once (or tap Add PDF) to merge into one unified ledger database",
                            "CSV statements & OKCredit/ledger spreadsheets (customer, phone, credit/debit, dates, notes)",
                            "JSON ledger exports & KhataPro backup files (plain or AES-256-GCM encrypted)",
                            "ZIP archives containing PDF, CSV, JSON, or SQLite files (with Zip-Slip safety checks)",
                            "Unencrypted SQLite (.db / .sqlite) ledger databases",
                            "Atomic import with automatic rollback, duplicate merging, & post-import balance verification"
                        )
                        bullets.forEach { b ->
                            Row(modifier = Modifier.padding(vertical = 4.dp)) {
                                Icon(
                                    Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(b, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDialog && state.inspectionReport != null) {
        val r = state.inspectionReport
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("Confirm Ledger Import?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Source: ${r.fileName} (${r.detectedFormat.label})")
                    Text("Parties to process: ${r.parties.size} (${r.duplicatePartyCount} existing matches)")
                    Text("Transactions to process: ${r.transactions.size} (${r.duplicateTransactionCount} duplicates)")
                    Text("Policy: ${state.duplicatePolicy.title}", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Existing transactions will NOT be overwritten. If any error occurs, the entire import rolls back automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onConfirmImport()
                    },
                    modifier = Modifier.testTag("confirm_import_dialog_button")
                ) {
                    Text("Import Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun InspectionOverviewCard(report: BackupInspectionReport) {
    val khataColors = LocalKhataColors.current
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(report.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${report.detectedFormat.label} • ${formatBytes(report.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(
                text = if (report.canImport) "Ready" else "Action Needed",
                color = if (report.canImport) khataColors.receivable else khataColors.payable,
                containerColor = if (report.canImport) khataColors.receivableContainer else khataColors.payableContainer
            )
        }
        if (report.detectedCategories.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Detected: ${report.detectedCategories.joinToString(" • ")}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (report.parties.isNotEmpty() || report.transactions.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Parties", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${report.parties.size}", style = KhataNumericTypography.cardAmount)
                }
                Column {
                    Text("Entries", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${report.transactions.size}", style = KhataNumericTypography.cardAmount)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Gave / Got", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${MoneyUtils.formatRupees(report.totalImportedGivenPaise)} / ${MoneyUtils.formatRupees(report.totalImportedGotPaise)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportSummaryCard(
    summary: ImportExecutionSummary,
    onDone: () -> Unit,
    onImportAnother: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_summary_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (summary.success) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = if (summary.success) khataColors.receivable else khataColors.payable,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    if (summary.success) "Import Completed & Verified" else "Import Rolled Back",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (summary.success) khataColors.receivable else khataColors.payable
                )
                Text(
                    if (summary.success) "All customer counts and ledger balances verified."
                    else summary.errorMessage ?: "An error occurred; your database was left unchanged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(12.dp))

        if (summary.success) {
            SummaryLine("New Parties Imported", "${summary.partiesImported}")
            SummaryLine("Existing Parties Merged", "${summary.partiesMerged}")
            SummaryLine("Duplicate Parties Skipped", "${summary.partiesSkipped}")
            SummaryLine("Transactions Imported", "${summary.transactionsImported}")
            SummaryLine("Duplicate Transactions Skipped", "${summary.transactionsSkipped}")
            SummaryLine("Verified Total Parties in Ledger", "${summary.verifiedPartyCountInDb}")
            SummaryLine(
                "Balance Integrity Check",
                if (summary.balanceVerified) "Verified Exact (${MoneyUtils.formatRupees(summary.verifiedNetBalanceDeltaPaise)})"
                else "Delta Mismatch"
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onImportAnother,
                modifier = Modifier.weight(1f)
            ) {
                Text("Import Another")
            }
            Button(
                onClick = onDone,
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_done_button")
            ) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "selected_backup"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

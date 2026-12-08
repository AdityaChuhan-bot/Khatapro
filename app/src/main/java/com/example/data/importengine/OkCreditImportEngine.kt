package com.example.data.importengine

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.KhataProDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.util.CryptoUtils
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.abs

enum class DetectedBackupFormat(val label: String) {
    KHATAPRO_JSON("KhataPro Backup (JSON)"),
    KHATAPRO_ENCRYPTED("KhataPro Encrypted Backup (AES-256-GCM)"),
    OKCREDIT_OR_LEDGER_JSON("JSON Ledger / OKCredit Export"),
    OKCREDIT_OR_LEDGER_CSV("CSV Ledger / Statement Export"),
    OKCREDIT_OR_LEDGER_PDF("PDF Ledger / OKCredit Statement"),
    OKCREDIT_OR_LEDGER_SQLITE("SQLite Database (.db / .sqlite)"),
    ZIP_ARCHIVE("ZIP Archive"),
    MULTI_FILE_BATCH("Multiple Backup Files (Merged)"),
    ENCRYPTED_OR_PROPRIETARY("Encrypted / Proprietary Binary"),
    CORRUPTED_OR_UNSUPPORTED("Corrupted or Unsupported Format")
}

enum class DuplicatePolicy(val title: String, val subtitle: String) {
    SKIP_DUPLICATES("Skip Duplicates (Safe Default)", "Preserves all existing records and only imports new entries."),
    KEEP_BOTH("Import as Separate Entries", "Imports all parsed entries without modifying existing records."),
    MERGE_EXISTING("Update / Merge Existing Parties", "Updates matching party metadata while preserving existing transactions.")
}

data class ParsedImportParty(
    val tempKey: String,
    val externalId: String?,
    val name: String,
    val phone: String,
    val type: PartyType,
    val address: String = "",
    val category: String = "Imported",
    val openingBalancePaise: Long = 0L,
    val isDuplicateOfExistingId: Long? = null,
    val duplicateReason: String? = null,
    val extraFields: Map<String, String> = emptyMap()
)

data class ParsedImportTransaction(
    val partyTempKey: String,
    val partyDisplayName: String,
    val externalId: String?,
    val type: TransactionType,
    val amountPaise: Long,
    val timestamp: Long,
    val description: String,
    val note: String,
    val paymentMethod: PaymentMethod,
    val referenceNumber: String = "",
    val dueDate: Long? = null,
    val isDuplicateOfExistingId: Long? = null,
    val duplicateReason: String? = null,
    val extraFields: Map<String, String> = emptyMap()
)

data class BackupInspectionReport(
    val fileName: String,
    val fileSizeBytes: Long,
    val detectedFormat: DetectedBackupFormat,
    val detectedCategories: List<String>,
    val parties: List<ParsedImportParty>,
    val transactions: List<ParsedImportTransaction>,
    val warnings: List<String>,
    val unsupportedFields: List<String>,
    val requiresPassphrase: Boolean = false,
    val blockingErrorTitle: String? = null,
    val blockingErrorExplanation: String? = null,
    val remediationSteps: List<String> = emptyList(),
    val totalImportedGivenPaise: Long = transactions.filter { it.type == TransactionType.YOU_GAVE }.sumOf { it.amountPaise },
    val totalImportedGotPaise: Long = transactions.filter { it.type == TransactionType.YOU_GOT }.sumOf { it.amountPaise }
) {
    val canImport: Boolean get() = blockingErrorTitle == null && (parties.isNotEmpty() || transactions.isNotEmpty())
    val duplicatePartyCount: Int get() = parties.count { it.isDuplicateOfExistingId != null }
    val duplicateTransactionCount: Int get() = transactions.count { it.isDuplicateOfExistingId != null }
}

data class ImportExecutionSummary(
    val success: Boolean,
    val partiesImported: Int,
    val partiesMerged: Int,
    val partiesSkipped: Int,
    val transactionsImported: Int,
    val transactionsSkipped: Int,
    val verifiedPartyCountInDb: Int,
    val verifiedNetBalanceDeltaPaise: Long,
    val expectedNetBalanceDeltaPaise: Long,
    val balanceVerified: Boolean,
    val errorMessage: String? = null
)

/**
 * Forensic OKCredit & multi-format backup inspector and atomic importer.
 * Supports ZIP, JSON, CSV, SQLite, and KhataPro backups.
 * Never silently discards unknown columns/fields and never fabricates records for encrypted/corrupted files.
 */
class OkCreditImportEngine(
    private val context: Context,
    private val db: KhataProDatabase
) {

    suspend fun inspectUri(uri: Uri, displayName: String, passphrase: String? = null): BackupInspectionReport {
        val inspectDir = File(context.cacheDir, "import_inspect").apply { mkdirs() }
        val tempFile = File(inspectDir, "inspect_${System.currentTimeMillis()}.tmp")
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { readBoundedBytes(it, 40 * 1024 * 1024) }
                ?: return corruptedReport(displayName, 0L, "Unable to open selected file stream.")
            tempFile.writeBytes(bytes)
            inspectFile(tempFile, displayName, passphrase)
        } catch (e: Exception) {
            corruptedReport(displayName, 0L, "Failed to read file: ${e.message ?: "Unknown I/O error"}")
        } finally {
            tempFile.delete()
        }
    }

    suspend fun inspectBytes(
        bytes: ByteArray,
        displayName: String,
        passphrase: String? = null
    ): BackupInspectionReport {
        val inspectDir = File(context.cacheDir, "import_inspect").apply { mkdirs() }
        val tempFile = File(inspectDir, "inspect_bytes_${System.currentTimeMillis()}.tmp")
        return try {
            tempFile.writeBytes(bytes)
            inspectFile(tempFile, displayName, passphrase)
        } finally {
            tempFile.delete()
        }
    }

    suspend fun inspectUris(
        items: List<Pair<Uri, String>>,
        passphrase: String? = null
    ): BackupInspectionReport {
        if (items.isEmpty()) {
            return corruptedReport("No files selected", 0L, "Please select at least one backup or PDF file.")
        }
        if (items.size == 1) {
            return inspectUri(items.first().first, items.first().second, passphrase)
        }
        val inspectDir = File(context.cacheDir, "import_batch_${System.currentTimeMillis()}").apply { mkdirs() }
        val stagedFiles = mutableListOf<Pair<File, String>>()
        return try {
            items.forEachIndexed { idx, (uri, displayName) ->
                val safeName = displayName.ifBlank { "file_${idx + 1}" }
                val tempFile = File(inspectDir, "batch_${idx}_${safeName.filter { it.isLetterOrDigit() || it == '.' || it == '_' }}")
                val bytes = context.contentResolver.openInputStream(uri)?.use { readBoundedBytes(it, 40 * 1024 * 1024) }
                if (bytes != null) {
                    tempFile.writeBytes(bytes)
                    stagedFiles.add(tempFile to safeName)
                }
            }
            inspectMultipleFiles(stagedFiles, passphrase)
        } catch (e: Exception) {
            corruptedReport("${items.size} files", 0L, "Failed to read selected files: ${e.message ?: "Unknown I/O error"}")
        } finally {
            inspectDir.deleteRecursively()
        }
    }

    suspend fun inspectMultipleFiles(
        files: List<Pair<File, String>>,
        passphrase: String? = null
    ): BackupInspectionReport {
        if (files.isEmpty()) {
            return corruptedReport("No files selected", 0L, "No readable files were found in your selection.")
        }
        if (files.size == 1) {
            return inspectFile(files.first().first, files.first().second, passphrase)
        }

        val totalSize = files.sumOf { it.first.length() }
        val batchTitle = "${files.size} files (${files.joinToString(", ") { it.second }.take(60)})"
        val mergedCategories = linkedSetOf("${files.size} Files Merged")
        val mergedWarnings = mutableListOf<String>()
        val mergedUnsupported = linkedSetOf<String>()

        // Canonical party merging across all selected PDFs/files
        val canonicalParties = linkedMapOf<String, ParsedImportParty>()
        val allMergedTransactions = mutableListOf<ParsedImportTransaction>()
        // Track max occurrence count per transaction signature across files so legitimate
        // identical same-day rows inside a single PDF are preserved, while overlapping files
        // containing the same rows are cleanly deduplicated.
        val maxCrossFileCounts = hashMapOf<String, Int>()
        var crossFileSkipped = 0
        var requiresAnyPassphrase = false
        var blockingCount = 0
        val blockingDetails = mutableListOf<String>()
        val remediation = linkedSetOf<String>()

        for ((file, name) in files) {
            val sub = inspectFile(file, name, passphrase)
            if (sub.requiresPassphrase) requiresAnyPassphrase = true
            if (sub.blockingErrorTitle != null && sub.parties.isEmpty() && sub.transactions.isEmpty()) {
                blockingCount++
                blockingDetails.add("[$name] ${sub.blockingErrorTitle}: ${sub.blockingErrorExplanation.orEmpty()}")
                remediation.addAll(sub.remediationSteps)
                continue
            }

            mergedCategories.addAll(sub.detectedCategories)
            mergedWarnings.addAll(sub.warnings.map { "[$name] $it" })
            mergedUnsupported.addAll(sub.unsupportedFields.map { "$name: $it" })

            // Map this file's party tempKeys -> unified canonical tempKey
            val localKeyToCanonical = mutableMapOf<String, String>()
            for (party in sub.parties) {
                val cleanPhone = party.phone.filter { it.isDigit() }.takeLast(10)
                val canonicalKey = if (cleanPhone.length == 10) {
                    "batch_${party.type.name.lowercase(Locale.US)}_$cleanPhone"
                } else {
                    "batch_${party.type.name.lowercase(Locale.US)}_${party.name.trim().lowercase(Locale.US)}"
                }
                localKeyToCanonical[party.tempKey] = canonicalKey
                val existing = canonicalParties[canonicalKey]
                if (existing == null) {
                    canonicalParties[canonicalKey] = party.copy(
                        tempKey = canonicalKey,
                        isDuplicateOfExistingId = null,
                        duplicateReason = null
                    )
                } else {
                    canonicalParties[canonicalKey] = existing.copy(
                        phone = existing.phone.ifBlank { party.phone },
                        address = existing.address.ifBlank { party.address },
                        openingBalancePaise = if (existing.openingBalancePaise != 0L) existing.openingBalancePaise else party.openingBalancePaise,
                        extraFields = existing.extraFields + party.extraFields
                    )
                }
            }

            val countInCurrentFile = hashMapOf<String, Int>()
            for (txn in sub.transactions) {
                val canonicalKey = localKeyToCanonical[txn.partyTempKey] ?: txn.partyTempKey
                val canonicalParty = canonicalParties[canonicalKey]
                val dedupeSig = "$canonicalKey|${txn.type.name}|${txn.amountPaise}|${txn.timestamp / 60_000L}|${txn.description.trim().lowercase(Locale.US)}|${txn.referenceNumber.trim().lowercase(Locale.US)}"
                val occurrenceInFile = (countInCurrentFile[dedupeSig] ?: 0) + 1
                countInCurrentFile[dedupeSig] = occurrenceInFile
                val alreadyKeptCount = maxCrossFileCounts[dedupeSig] ?: 0
                if (occurrenceInFile > alreadyKeptCount) {
                    maxCrossFileCounts[dedupeSig] = occurrenceInFile
                    allMergedTransactions.add(
                        txn.copy(
                            partyTempKey = canonicalKey,
                            partyDisplayName = canonicalParty?.name ?: txn.partyDisplayName,
                            isDuplicateOfExistingId = null,
                            duplicateReason = null
                        )
                    )
                } else {
                    crossFileSkipped++
                }
            }
        }

        if (crossFileSkipped > 0) {
            mergedWarnings.add("Merged $crossFileSkipped overlapping duplicate transaction(s) found across the selected files.")
        }
        if (blockingDetails.isNotEmpty() && canonicalParties.isEmpty() && allMergedTransactions.isEmpty()) {
            return BackupInspectionReport(
                fileName = batchTitle,
                fileSizeBytes = totalSize,
                detectedFormat = DetectedBackupFormat.MULTI_FILE_BATCH,
                detectedCategories = emptyList(),
                parties = emptyList(),
                transactions = emptyList(),
                warnings = blockingDetails,
                unsupportedFields = mergedUnsupported.toList(),
                requiresPassphrase = requiresAnyPassphrase,
                blockingErrorTitle = if (requiresAnyPassphrase) "Password Required for One or More Files" else "Could Not Extract Records From Selected Files",
                blockingErrorExplanation = blockingDetails.joinToString("\n"),
                remediationSteps = remediation.toList()
            )
        }
        if (blockingDetails.isNotEmpty()) {
            mergedWarnings.addAll(blockingDetails)
        }

        return attachDuplicateAnalysis(
            fileName = batchTitle,
            fileSizeBytes = totalSize,
            format = DetectedBackupFormat.MULTI_FILE_BATCH,
            categories = mergedCategories.toList(),
            rawParties = canonicalParties.values.toList(),
            rawTransactions = allMergedTransactions.sortedBy { it.timestamp },
            warnings = mergedWarnings,
            unsupportedFields = mergedUnsupported.toList()
        )
    }

    suspend fun inspectFile(
        file: File,
        displayName: String,
        passphrase: String? = null
    ): BackupInspectionReport {
        val size = file.length()
        if (size == 0L) {
            return corruptedReport(displayName, 0L, "The selected file is empty (0 bytes).")
        }

        val header = ByteArray(minOf(32, size.toInt()))
        file.inputStream().use { it.read(header) }

        val lowerName = displayName.lowercase(Locale.US)

        // 0. PDF magic header: "%PDF-" (OKCredit PDF backups / statements)
        val pdfMagic = "%PDF-".toByteArray(Charsets.US_ASCII)
        if ((header.size >= pdfMagic.size && header.sliceArray(0 until pdfMagic.size).contentEquals(pdfMagic)) ||
            lowerName.endsWith(".pdf")
        ) {
            val pdfResult = OkCreditPdfParser.parsePdf(file, displayName, passphrase)
            if (pdfResult.blockingErrorTitle != null) {
                return BackupInspectionReport(
                    fileName = displayName,
                    fileSizeBytes = size,
                    detectedFormat = DetectedBackupFormat.OKCREDIT_OR_LEDGER_PDF,
                    detectedCategories = pdfResult.categories,
                    parties = emptyList(),
                    transactions = emptyList(),
                    warnings = pdfResult.warnings,
                    unsupportedFields = pdfResult.unsupportedFields,
                    requiresPassphrase = pdfResult.requiresPassphrase,
                    blockingErrorTitle = pdfResult.blockingErrorTitle,
                    blockingErrorExplanation = pdfResult.blockingErrorExplanation,
                    remediationSteps = pdfResult.remediationSteps
                )
            }
            return attachDuplicateAnalysis(
                fileName = displayName,
                fileSizeBytes = size,
                format = DetectedBackupFormat.OKCREDIT_OR_LEDGER_PDF,
                categories = pdfResult.categories,
                rawParties = pdfResult.parties,
                rawTransactions = pdfResult.transactions,
                warnings = pdfResult.warnings,
                unsupportedFields = pdfResult.unsupportedFields
            )
        }

        // 1. SQLite magic header: "SQLite format 3\0"
        val sqliteMagic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        if (header.size >= sqliteMagic.size && header.sliceArray(0 until sqliteMagic.size).contentEquals(sqliteMagic)) {
            return inspectSqliteFile(file, displayName, size)
        }

        // 2. ZIP magic header: PK\x03\x04
        if (header.size >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
        ) {
            return inspectZipFile(file, displayName, size, passphrase)
        }

        // 3. Check if text-based (JSON or CSV) vs encrypted/binary
        val rawBytes = file.readBytes()
        if (looksBinaryEncrypted(rawBytes)) {
            val hexPreview = header.take(8).joinToString(" ") { "%02X".format(it) }
            return BackupInspectionReport(
                fileName = displayName,
                fileSizeBytes = size,
                detectedFormat = DetectedBackupFormat.ENCRYPTED_OR_PROPRIETARY,
                detectedCategories = emptyList(),
                parties = emptyList(),
                transactions = emptyList(),
                warnings = listOf("Binary/encrypted signature detected (header bytes: $hexPreview)."),
                unsupportedFields = emptyList(),
                blockingErrorTitle = "Encrypted or Proprietary Backup Format",
                blockingErrorExplanation = "This file appears to be encrypted (e.g., SQLCipher, Android backup .ab, or proprietary OKCredit cloud archive) with header $hexPreview. KhataPro cannot decrypt proprietary third-party files without their decryption key and will never fabricate records.",
                remediationSteps = listOf(
                    "Open OKCredit -> Account / Profile -> Account Statement or Business Report.",
                    "Export your customer/supplier ledger as CSV, Excel (Save as CSV), or unencrypted JSON/ZIP.",
                    "Alternatively, if you have an unencrypted SQLite database (.db), select that file directly.",
                    "Then return here and choose the exported file for verified import."
                )
            )
        }

        val text = String(rawBytes, Charsets.UTF_8).removePrefix("\uFEFF").trim()

        // 4. Encrypted KhataPro envelope
        if (CryptoUtils.isEncryptedEnvelope(text)) {
            if (passphrase.isNullOrBlank()) {
                return BackupInspectionReport(
                    fileName = displayName,
                    fileSizeBytes = size,
                    detectedFormat = DetectedBackupFormat.KHATAPRO_ENCRYPTED,
                    detectedCategories = listOf("Encrypted KhataPro Archive"),
                    parties = emptyList(),
                    transactions = emptyList(),
                    warnings = listOf("Passphrase required to unlock AES-256-GCM backup."),
                    unsupportedFields = emptyList(),
                    requiresPassphrase = true,
                    blockingErrorTitle = "Passphrase Required",
                    blockingErrorExplanation = "Enter your backup passphrase to decrypt and preview this KhataPro backup."
                )
            }
            return try {
                val decrypted = CryptoUtils.decryptBackupPayload(text, passphrase)
                inspectJsonText(decrypted, displayName, size, isKhataProEncrypted = true)
            } catch (e: Exception) {
                BackupInspectionReport(
                    fileName = displayName,
                    fileSizeBytes = size,
                    detectedFormat = DetectedBackupFormat.KHATAPRO_ENCRYPTED,
                    detectedCategories = emptyList(),
                    parties = emptyList(),
                    transactions = emptyList(),
                    warnings = emptyList(),
                    unsupportedFields = emptyList(),
                    requiresPassphrase = true,
                    blockingErrorTitle = "Decryption Failed",
                    blockingErrorExplanation = e.message ?: "Incorrect passphrase or corrupted encrypted payload."
                )
            }
        }

        // 5. JSON file
        if (text.startsWith("{") || text.startsWith("[") || lowerName.endsWith(".json") || lowerName.endsWith(".khatapro")) {
            return inspectJsonText(text, displayName, size, isKhataProEncrypted = false)
        }

        // 6. CSV / TSV file
        if (lowerName.endsWith(".csv") || lowerName.endsWith(".tsv") || lowerName.endsWith(".txt") || text.contains(",")) {
            return inspectCsvText(text, displayName, size)
        }

        return corruptedReport(
            displayName,
            size,
            "Unrecognized file format. Supported formats: ZIP, JSON, CSV, unencrypted SQLite (.db), and KhataPro backups."
        )
    }

    private suspend fun inspectZipFile(
        zipFile: File,
        displayName: String,
        size: Long,
        passphrase: String?
    ): BackupInspectionReport {
        val warnings = mutableListOf<String>()
        val unsupportedFields = mutableSetOf<String>()
        val categories = mutableSetOf<String>()
        val allParties = mutableListOf<ParsedImportParty>()
        val allTransactions = mutableListOf<ParsedImportTransaction>()
        val tempDir = File(context.cacheDir, "zip_extract_${System.currentTimeMillis()}").apply { mkdirs() }
        val canonicalBase = tempDir.canonicalPath + File.separator

        var foundReadable = false
        var encryptedEntriesFound = false

        try {
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                var entryCount = 0
                while (entry != null && entryCount < 100) {
                    entryCount++
                    if (!entry.isDirectory) {
                        val safeName = File(entry.name).name
                        val outFile = File(tempDir, "${entryCount}_$safeName")
                        if (!outFile.canonicalPath.startsWith(canonicalBase)) {
                            warnings.add("Skipped unsafe ZIP path entry: ${entry.name}")
                        } else {
                            val entryBytes = readBoundedBytes(zis, 20 * 1024 * 1024)
                            outFile.writeBytes(entryBytes)
                            val subReport = inspectFile(outFile, safeName, passphrase)
                            if (subReport.detectedFormat == DetectedBackupFormat.ENCRYPTED_OR_PROPRIETARY) {
                                encryptedEntriesFound = true
                                warnings.add("ZIP entry '$safeName' is encrypted or proprietary and could not be decoded.")
                            } else if (subReport.parties.isNotEmpty() || subReport.transactions.isNotEmpty()) {
                                foundReadable = true
                                categories.addAll(subReport.detectedCategories)
                                allParties.addAll(subReport.parties)
                                allTransactions.addAll(subReport.transactions)
                                warnings.addAll(subReport.warnings.map { "[$safeName] $it" })
                                unsupportedFields.addAll(subReport.unsupportedFields.map { "$safeName:$it" })
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (e: Exception) {
            return corruptedReport(displayName, size, "ZIP archive is corrupted or password-protected: ${e.message}")
        } finally {
            tempDir.deleteRecursively()
        }

        if (!foundReadable) {
            return BackupInspectionReport(
                fileName = displayName,
                fileSizeBytes = size,
                detectedFormat = if (encryptedEntriesFound) DetectedBackupFormat.ENCRYPTED_OR_PROPRIETARY else DetectedBackupFormat.ZIP_ARCHIVE,
                detectedCategories = emptyList(),
                parties = emptyList(),
                transactions = emptyList(),
                warnings = warnings,
                unsupportedFields = unsupportedFields.toList(),
                blockingErrorTitle = if (encryptedEntriesFound) "Encrypted Files Inside ZIP Archive" else "No Ledger Records Found in ZIP",
                blockingErrorExplanation = if (encryptedEntriesFound) {
                    "This ZIP contains encrypted or proprietary database files that require OKCredit's private key to decode. KhataPro cannot decrypt third-party encrypted archives."
                } else {
                    "The ZIP archive did not contain recognizable customer or transaction data in JSON, CSV, or SQLite format."
                },
                remediationSteps = listOf(
                    "Export a CSV or unencrypted JSON statement from your existing ledger app.",
                    "Make sure the ZIP is not password-encrypted."
                )
            )
        }

        return attachDuplicateAnalysis(
            fileName = displayName,
            fileSizeBytes = size,
            format = DetectedBackupFormat.ZIP_ARCHIVE,
            categories = categories.toList().ifEmpty { listOf("ZIP Ledger Archive") },
            rawParties = deduplicateParsedParties(allParties),
            rawTransactions = allTransactions,
            warnings = warnings,
            unsupportedFields = unsupportedFields.toList()
        )
    }

    private suspend fun inspectJsonText(
        text: String,
        displayName: String,
        size: Long,
        isKhataProEncrypted: Boolean
    ): BackupInspectionReport {
        val warnings = mutableListOf<String>()
        val unsupportedFields = mutableSetOf<String>()
        val categories = mutableSetOf<String>()
        val parties = mutableListOf<ParsedImportParty>()
        val transactions = mutableListOf<ParsedImportTransaction>()

        val isKhataProNative: Boolean
        try {
            val trimmed = text.trim()
            if (trimmed.startsWith("[")) {
                isKhataProNative = false
                val arr = JSONArray(trimmed)
                parseFlexibleJsonArray(arr, parties, transactions, unsupportedFields, warnings, categories)
            } else {
                val root = JSONObject(trimmed)
                isKhataProNative = root.optString("format") == "khatapro_backup"

                // Extract party arrays
                val partyArrayKeys = listOf("parties", "customers", "suppliers", "contacts", "accounts", "ledgers")
                val txnArrayKeys = listOf("transactions", "txns", "entries", "payments", "credits", "ledger_entries", "records")
                val knownRootKeys = (partyArrayKeys + txnArrayKeys + listOf(
                    "format", "schemaVersion", "exportedAt", "appVersion", "checksum",
                    "metadata", "summary", "business", "audit_logs", "communication_logs",
                    "invoices", "invoice_items", "products", "stock_movements", "data"
                )).toSet()

                val targetObj = if (root.has("data") && root.optJSONObject("data") != null) {
                    root.getJSONObject("data")
                } else {
                    root
                }

                // Check for unknown root fields (never silently drop)
                val rootKeysIter = targetObj.keys()
                while (rootKeysIter.hasNext()) {
                    val k = rootKeysIter.next()
                    if (k !in knownRootKeys) {
                        unsupportedFields.add("root.$k")
                    }
                }

                for (key in partyArrayKeys) {
                    val arr = targetObj.optJSONArray(key) ?: continue
                    val defaultType = if (key == "suppliers") PartyType.SUPPLIER else PartyType.CUSTOMER
                    categories.add(
                        when (key) {
                            "suppliers" -> "Suppliers (${arr.length()})"
                            "customers" -> "Customers (${arr.length()})"
                            else -> "Parties (${arr.length()})"
                        }
                    )
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val parsed = parsePartyJsonObject(obj, defaultType, unsupportedFields, isKhataProNative)
                        if (parsed != null) parties.add(parsed)
                        // Check nested transactions inside a customer object (common in OKCredit exports)
                        val nestedTxns = obj.optJSONArray("transactions") ?: obj.optJSONArray("entries")
                        if (nestedTxns != null && parsed != null) {
                            for (j in 0 until nestedTxns.length()) {
                                val tObj = nestedTxns.optJSONObject(j) ?: continue
                                parseTransactionJsonObject(
                                    tObj,
                                    fallbackPartyKey = parsed.tempKey,
                                    fallbackPartyName = parsed.name,
                                    partiesByKey = parties.associateBy { it.tempKey },
                                    unsupportedFields = unsupportedFields,
                                    isKhataProNative = isKhataProNative
                                )?.let { transactions.add(it) }
                            }
                        }
                    }
                }

                val partyLookup = buildPartyLookup(parties)
                for (key in txnArrayKeys) {
                    val arr = targetObj.optJSONArray(key) ?: continue
                    categories.add("Transactions (${arr.length()})")
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val txn = parseTransactionJsonObject(
                            obj = obj,
                            fallbackPartyKey = null,
                            fallbackPartyName = null,
                            partiesByKey = partyLookup,
                            unsupportedFields = unsupportedFields,
                            isKhataProNative = isKhataProNative
                        )
                        if (txn != null) {
                            // Auto-create missing referenced party if transaction has name only
                            if (parties.none { it.tempKey == txn.partyTempKey }) {
                                val autoParty = ParsedImportParty(
                                    tempKey = txn.partyTempKey,
                                    externalId = null,
                                    name = txn.partyDisplayName,
                                    phone = obj.optString("phone", obj.optString("mobile", "")).trim(),
                                    type = PartyType.CUSTOMER
                                )
                                parties.add(autoParty)
                            }
                            transactions.add(txn)
                        } else {
                            warnings.add("Skipped invalid transaction at $key[$i] (missing valid amount).")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            return corruptedReport(displayName, size, "Invalid JSON syntax: ${e.message}")
        }

        if (parties.isEmpty() && transactions.isEmpty()) {
            return BackupInspectionReport(
                fileName = displayName,
                fileSizeBytes = size,
                detectedFormat = DetectedBackupFormat.OKCREDIT_OR_LEDGER_JSON,
                detectedCategories = emptyList(),
                parties = emptyList(),
                transactions = emptyList(),
                warnings = warnings,
                unsupportedFields = unsupportedFields.toList(),
                blockingErrorTitle = "No Recognizable Ledger Data in JSON",
                blockingErrorExplanation = "The JSON file parsed cleanly, but did not contain customer, supplier, or transaction records matching known ledger keys.",
                remediationSteps = listOf(
                    "Ensure the JSON contains arrays named 'customers', 'suppliers', 'parties', or 'transactions'.",
                    "Alternatively, export your ledger as CSV with columns: Customer Name, Mobile, Type (You Gave/You Got), Amount, Date, Note."
                )
            )
        }

        if (unsupportedFields.isNotEmpty()) {
            warnings.add("${unsupportedFields.size} unrecognized field(s) found. Their values are preserved inside notes/metadata and shown below.")
        }

        val format = when {
            isKhataProEncrypted -> DetectedBackupFormat.KHATAPRO_ENCRYPTED
            isKhataProNative -> DetectedBackupFormat.KHATAPRO_JSON
            else -> DetectedBackupFormat.OKCREDIT_OR_LEDGER_JSON
        }

        return attachDuplicateAnalysis(
            fileName = displayName,
            fileSizeBytes = size,
            format = format,
            categories = categories.toList().ifEmpty { listOf("Ledger JSON") },
            rawParties = deduplicateParsedParties(parties),
            rawTransactions = transactions.sortedBy { it.timestamp },
            warnings = warnings,
            unsupportedFields = unsupportedFields.toList()
        )
    }

    private suspend fun inspectCsvText(
        text: String,
        displayName: String,
        size: Long
    ): BackupInspectionReport {
        val warnings = mutableListOf<String>()
        val unsupportedFields = mutableSetOf<String>()
        val lines = parseCsvRows(text)
        if (lines.size < 2) {
            return corruptedReport(displayName, size, "CSV file must contain a header row and at least one data row.")
        }

        val headers = lines.first().map { it.trim() }
        val lowerHeaders = headers.map { it.lowercase(Locale.US).replace("_", " ").trim() }

        fun findCol(vararg aliases: String): Int {
            for (alias in aliases) {
                val idx = lowerHeaders.indexOfFirst { it == alias || it.contains(alias) }
                if (idx >= 0) return idx
            }
            return -1
        }

        val nameIdx = findCol("customer name", "party name", "supplier name", "name", "customer", "party", "account")
        val phoneIdx = findCol("mobile", "phone", "contact", "number")
        val partyTypeIdx = findCol("party type", "account type", "role")
        val txnTypeIdx = findCol("transaction type", "entry type", "type", "dr/cr", "debit/credit")
        val amountIdx = findCol("amount", "value", "total")
        val debitIdx = findCol("you gave", "debit", "credit given", "gave", "dr")
        val creditIdx = findCol("you got", "credit", "payment", "received", "got", "cr")
        val dateIdx = findCol("date", "timestamp", "time", "created", "bill date")
        val descIdx = findCol("description", "particulars", "details", "item")
        val noteIdx = findCol("note", "notes", "remark", "remarks", "comment")
        val methodIdx = findCol("payment method", "payment mode", "mode", "method")
        val refIdx = findCol("reference", "ref", "utr", "invoice", "bill no")
        val openingIdx = findCol("opening balance", "opening")
        val addressIdx = findCol("address", "city", "location")
        val categoryIdx = findCol("category", "group")

        val mappedIndices = setOf(
            nameIdx, phoneIdx, partyTypeIdx, txnTypeIdx, amountIdx, debitIdx, creditIdx,
            dateIdx, descIdx, noteIdx, methodIdx, refIdx, openingIdx, addressIdx, categoryIdx
        ).filter { it >= 0 }.toSet()

        headers.forEachIndexed { idx, h ->
            if (idx !in mappedIndices && h.isNotBlank()) {
                unsupportedFields.add(h)
            }
        }

        if (nameIdx < 0 && amountIdx < 0 && debitIdx < 0 && creditIdx < 0) {
            return BackupInspectionReport(
                fileName = displayName,
                fileSizeBytes = size,
                detectedFormat = DetectedBackupFormat.OKCREDIT_OR_LEDGER_CSV,
                detectedCategories = emptyList(),
                parties = emptyList(),
                transactions = emptyList(),
                warnings = emptyList(),
                unsupportedFields = unsupportedFields.toList(),
                blockingErrorTitle = "Unrecognized CSV Columns",
                blockingErrorExplanation = "Found columns: ${headers.joinToString(", ")}. Could not identify party name or transaction amount columns.",
                remediationSteps = listOf(
                    "Include column headers such as: Customer Name, Mobile, Type (You Gave / You Got), Amount, Date, Note.",
                    "Separate Debit (You Gave) and Credit (You Got) columns are also supported."
                )
            )
        }

        val partiesMap = linkedMapOf<String, ParsedImportParty>()
        val transactions = mutableListOf<ParsedImportTransaction>()

        for (rowIdx in 1 until lines.size) {
            val row = lines[rowIdx]
            if (row.all { it.isBlank() }) continue

            fun cell(idx: Int): String = if (idx in row.indices) row[idx].trim() else ""

            val name = cell(nameIdx).ifBlank { "Imported Party #$rowIdx" }
            val phone = cell(phoneIdx)
            val partyTypeStr = cell(partyTypeIdx).lowercase(Locale.US)
            val partyType = if (partyTypeStr.contains("supplier") || partyTypeStr.contains("vendor")) {
                PartyType.SUPPLIER
            } else {
                PartyType.CUSTOMER
            }
            val openingPaise = MoneyUtils.parseRupeesToPaise(cell(openingIdx)) ?: 0L
            val tempKey = "${partyType.name}|${name.lowercase(Locale.US)}|${phone.filter { it.isDigit() }}"

            val extraMap = linkedMapOf<String, String>()
            headers.forEachIndexed { i, h ->
                if (i !in mappedIndices && i in row.indices && row[i].isNotBlank()) {
                    extraMap[h] = row[i].trim()
                }
            }

            if (!partiesMap.containsKey(tempKey)) {
                partiesMap[tempKey] = ParsedImportParty(
                    tempKey = tempKey,
                    externalId = null,
                    name = name,
                    phone = phone,
                    type = partyType,
                    address = cell(addressIdx),
                    category = cell(categoryIdx).ifBlank { "Imported" },
                    openingBalancePaise = openingPaise,
                    extraFields = extraMap
                )
            }

            // Determine transaction type & amount
            var txnType: TransactionType? = null
            var amountPaise: Long? = null

            val debitVal = MoneyUtils.parseRupeesToPaise(cell(debitIdx))?.let { abs(it) } ?: 0L
            val creditVal = MoneyUtils.parseRupeesToPaise(cell(creditIdx))?.let { abs(it) } ?: 0L

            if (debitVal > 0L && creditVal == 0L) {
                txnType = TransactionType.YOU_GAVE
                amountPaise = debitVal
            } else if (creditVal > 0L && debitVal == 0L) {
                txnType = TransactionType.YOU_GOT
                amountPaise = creditVal
            } else if (amountIdx >= 0) {
                val rawAmt = MoneyUtils.parseRupeesToPaise(cell(amountIdx))
                if (rawAmt != null && rawAmt != 0L) {
                    val typeStr = cell(txnTypeIdx).lowercase(Locale.US)
                    txnType = inferTransactionType(typeStr, rawAmt)
                    amountPaise = abs(rawAmt)
                }
            }

            if (txnType != null && amountPaise != null && amountPaise > 0L) {
                val parsedDate = DateUtils.parseFlexibleDate(cell(dateIdx))
                if (parsedDate == null && cell(dateIdx).isNotBlank()) {
                    warnings.add("Row ${rowIdx + 1}: Could not parse date '${cell(dateIdx)}'; defaulted to current date.")
                }
                val baseNote = cell(noteIdx)
                val extraSuffix = if (extraMap.isNotEmpty()) {
                    " [Extra: ${extraMap.entries.joinToString("; ") { "${it.key}=${it.value}" }}]"
                } else ""
                transactions.add(
                    ParsedImportTransaction(
                        partyTempKey = tempKey,
                        partyDisplayName = name,
                        externalId = null,
                        type = txnType,
                        amountPaise = amountPaise,
                        timestamp = parsedDate ?: System.currentTimeMillis(),
                        description = cell(descIdx),
                        note = (baseNote + extraSuffix).trim(),
                        paymentMethod = PaymentMethod.fromString(cell(methodIdx)),
                        referenceNumber = cell(refIdx),
                        extraFields = extraMap
                    )
                )
            }
        }

        if (unsupportedFields.isNotEmpty()) {
            warnings.add("Unmapped CSV columns (${unsupportedFields.joinToString(", ")}) were preserved in transaction notes.")
        }

        val categories = buildList {
            val custCount = partiesMap.values.count { it.type == PartyType.CUSTOMER }
            val suppCount = partiesMap.values.count { it.type == PartyType.SUPPLIER }
            if (custCount > 0) add("Customers ($custCount)")
            if (suppCount > 0) add("Suppliers ($suppCount)")
            if (transactions.isNotEmpty()) add("Transactions (${transactions.size})")
        }

        return attachDuplicateAnalysis(
            fileName = displayName,
            fileSizeBytes = size,
            format = DetectedBackupFormat.OKCREDIT_OR_LEDGER_CSV,
            categories = categories,
            rawParties = partiesMap.values.toList(),
            rawTransactions = transactions.sortedBy { it.timestamp },
            warnings = warnings,
            unsupportedFields = unsupportedFields.toList()
        )
    }

    private suspend fun inspectSqliteFile(
        file: File,
        displayName: String,
        size: Long
    ): BackupInspectionReport {
        val warnings = mutableListOf<String>()
        val unsupportedFields = mutableSetOf<String>()
        val categories = mutableListOf<String>()
        val parties = mutableListOf<ParsedImportParty>()
        val transactions = mutableListOf<ParsedImportTransaction>()

        var sqlite: SQLiteDatabase? = null
        try {
            sqlite = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val tables = mutableListOf<String>()
            sqlite.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%'", null).use { c ->
                while (c.moveToNext()) tables.add(c.getString(0))
            }

            if (tables.isEmpty()) {
                return corruptedReport(displayName, size, "SQLite database opened but contains no user tables.")
            }

            val partyTables = tables.filter { t ->
                val l = t.lowercase(Locale.US)
                l.contains("customer") || l.contains("supplier") || l.contains("party") || l.contains("parties") || l.contains("account")
            }
            val txnTables = tables.filter { t ->
                val l = t.lowercase(Locale.US)
                l.contains("transaction") || l.contains("txn") || l.contains("ledger") || l.contains("entry") || l.contains("entries") || l.contains("payment")
            }

            for (t in tables) {
                if (t !in partyTables && t !in txnTables && t != "room_master_table") {
                    unsupportedFields.add("table:$t")
                }
            }

            for (table in partyTables) {
                val defaultType = if (table.lowercase(Locale.US).contains("supplier")) PartyType.SUPPLIER else PartyType.CUSTOMER
                val safeTable = table.replace("\"", "\"\"")
                sqlite.rawQuery("SELECT * FROM \"$safeTable\"", null).use { c ->
                    val cols = c.columnNames.toList()
                    var rowCount = 0
                    while (c.moveToNext()) {
                        rowCount++
                        val map = linkedMapOf<String, String>()
                        cols.forEachIndexed { idx, col ->
                            if (!c.isNull(idx)) map[col] = c.getString(idx) ?: ""
                        }
                        val idVal = findFirstValue(map, "id", "customer_id", "supplier_id", "uid", "_id")
                        val nameVal = findFirstValue(map, "name", "description", "customer_name", "supplier_name", "party_name")
                        if (nameVal.isNullOrBlank()) continue
                        val phoneVal = findFirstValue(map, "mobile", "phone", "phone_number", "contact") ?: ""
                        val addressVal = findFirstValue(map, "address", "location") ?: ""
                        val typeVal = findFirstValue(map, "type", "party_type")
                        val pType = if (typeVal?.lowercase(Locale.US)?.contains("supplier") == true) PartyType.SUPPLIER else defaultType
                        val openingRaw = findFirstValue(map, "opening_balance", "openingBalancePaise", "opening")
                        val openingPaise = parseSmartAmountPaise(openingRaw, table.lowercase(Locale.US).contains("parties")) ?: 0L

                        val tempKey = idVal ?: "${pType.name}|${nameVal.lowercase(Locale.US)}|$phoneVal"
                        parties.add(
                            ParsedImportParty(
                                tempKey = tempKey,
                                externalId = idVal,
                                name = nameVal.trim(),
                                phone = phoneVal.trim(),
                                type = pType,
                                address = addressVal.trim(),
                                openingBalancePaise = openingPaise
                            )
                        )
                    }
                    if (rowCount > 0) categories.add("Table '$table' ($rowCount rows)")
                }
            }

            val partyLookup = buildPartyLookup(parties)

            for (table in txnTables) {
                val safeTable = table.replace("\"", "\"\"")
                sqlite.rawQuery("SELECT * FROM \"$safeTable\"", null).use { c ->
                    val cols = c.columnNames.toList()
                    var rowCount = 0
                    while (c.moveToNext()) {
                        val map = linkedMapOf<String, String>()
                        cols.forEachIndexed { idx, col ->
                            if (!c.isNull(idx)) map[col] = c.getString(idx) ?: ""
                        }
                        val deletedFlag = findFirstValue(map, "isDeleted", "deleted", "is_deleted")
                        if (deletedFlag == "1" || deletedFlag.equals("true", ignoreCase = true)) continue

                        val isPaiseCol = map.keys.any { it.equals("amountPaise", true) || it.equals("amount_v2", true) }
                        val rawAmount = findFirstValue(map, "amountPaise", "amount_v2", "amount", "value")
                        val parsedPaise = parseSmartAmountPaise(rawAmount, isPaiseCol) ?: continue
                        if (parsedPaise == 0L) continue

                        val partyRef = findFirstValue(map, "partyId", "customer_id", "supplier_id", "account_id", "party_id")
                        val partyNameFallback = findFirstValue(map, "party_name", "customer_name")
                        val matchedParty = partyRef?.let { partyLookup[it] }
                            ?: partyNameFallback?.let { pn -> parties.firstOrNull { it.name.equals(pn, true) } }

                        val pKey = matchedParty?.tempKey ?: partyRef ?: partyNameFallback ?: "unknown_party"
                        val pName = matchedParty?.name ?: partyNameFallback ?: "Imported Party #$pKey"
                        if (matchedParty == null && parties.none { it.tempKey == pKey }) {
                            parties.add(ParsedImportParty(tempKey = pKey, externalId = partyRef, name = pName, phone = "", type = PartyType.CUSTOMER))
                        }

                        val rawType = findFirstValue(map, "type", "txn_type", "transaction_type", "payment")
                        val txnType = inferTransactionType(rawType ?: "", parsedPaise)
                        val rawDate = findFirstValue(map, "timestamp", "bill_date", "create_time", "created_at", "date")
                        val ts = DateUtils.parseFlexibleDate(rawDate) ?: System.currentTimeMillis()
                        val desc = findFirstValue(map, "description", "particulars", "title") ?: ""
                        val note = findFirstValue(map, "note", "notes", "remark") ?: ""
                        val method = PaymentMethod.fromString(findFirstValue(map, "paymentMethod", "payment_method", "mode"))
                        val refNo = findFirstValue(map, "referenceNumber", "reference", "utr") ?: ""
                        val extId = findFirstValue(map, "id", "txn_id", "_id")

                        transactions.add(
                            ParsedImportTransaction(
                                partyTempKey = pKey,
                                partyDisplayName = pName,
                                externalId = extId,
                                type = txnType,
                                amountPaise = abs(parsedPaise),
                                timestamp = ts,
                                description = desc,
                                note = note,
                                paymentMethod = method,
                                referenceNumber = refNo
                            )
                        )
                        rowCount++
                    }
                    if (rowCount > 0) categories.add("Table '$table' ($rowCount txns)")
                }
            }
        } catch (e: Exception) {
            return BackupInspectionReport(
                fileName = displayName,
                fileSizeBytes = size,
                detectedFormat = DetectedBackupFormat.ENCRYPTED_OR_PROPRIETARY,
                detectedCategories = emptyList(),
                parties = emptyList(),
                transactions = emptyList(),
                warnings = listOf("SQLite open failed: ${e.message}"),
                unsupportedFields = emptyList(),
                blockingErrorTitle = "Could Not Read SQLite Database",
                blockingErrorExplanation = "The file has a SQLite header or extension but could not be queried (${e.message}). It may be encrypted with SQLCipher or corrupted.",
                remediationSteps = listOf(
                    "If the database is encrypted (SQLCipher), export an unencrypted statement CSV or JSON from the source app.",
                    "Verify the database file is not truncated or corrupted."
                )
            )
        } finally {
            sqlite?.close()
        }

        if (unsupportedFields.isNotEmpty()) {
            warnings.add("Unmapped SQLite tables detected: ${unsupportedFields.joinToString(", ")}.")
        }

        return attachDuplicateAnalysis(
            fileName = displayName,
            fileSizeBytes = size,
            format = DetectedBackupFormat.OKCREDIT_OR_LEDGER_SQLITE,
            categories = categories.ifEmpty { listOf("SQLite Ledger") },
            rawParties = deduplicateParsedParties(parties),
            rawTransactions = transactions.sortedBy { it.timestamp },
            warnings = warnings,
            unsupportedFields = unsupportedFields.toList()
        )
    }

    /**
     * Atomically executes the inspected import into Room with rollback on failure,
     * followed by post-import count & balance verification.
     */
    suspend fun executeImport(
        report: BackupInspectionReport,
        duplicatePolicy: DuplicatePolicy
    ): ImportExecutionSummary {
        if (!report.canImport) {
            return ImportExecutionSummary(
                success = false,
                partiesImported = 0,
                partiesMerged = 0,
                partiesSkipped = 0,
                transactionsImported = 0,
                transactionsSkipped = 0,
                verifiedPartyCountInDb = 0,
                verifiedNetBalanceDeltaPaise = 0L,
                expectedNetBalanceDeltaPaise = 0L,
                balanceVerified = false,
                errorMessage = report.blockingErrorExplanation ?: "Nothing valid to import."
            )
        }

        val beforeParties = db.partyDao().getAllPartiesOnce()
        val beforeTxns = db.transactionDao().getAllTransactionsOnce().filter { !it.isDeleted }
        val beforeNetBalance = computeTotalNetBalancePaise(beforeParties, beforeTxns)

        var partiesImported = 0
        var partiesMerged = 0
        var partiesSkipped = 0
        var transactionsImported = 0
        var transactionsSkipped = 0
        var expectedBalanceDelta = 0L

        return try {
            db.withTransaction {
                val existingParties = db.partyDao().getAllPartiesOnce()
                val existingTxns = db.transactionDao().getAllTransactionsOnce().filter { !it.isDeleted }
                val tempKeyToDbPartyId = mutableMapOf<String, Long>()
                val now = System.currentTimeMillis()

                for (p in report.parties) {
                    val matchedId = p.isDuplicateOfExistingId
                    if (matchedId != null) {
                        when (duplicatePolicy) {
                            DuplicatePolicy.SKIP_DUPLICATES -> {
                                tempKeyToDbPartyId[p.tempKey] = matchedId
                                partiesSkipped++
                            }
                            DuplicatePolicy.MERGE_EXISTING -> {
                                val existing = existingParties.firstOrNull { it.id == matchedId }
                                if (existing != null) {
                                    val merged = existing.copy(
                                        phone = existing.phone.ifBlank { p.phone },
                                        address = existing.address.ifBlank { p.address },
                                        category = if (existing.category == "General") p.category else existing.category,
                                        updatedAt = now
                                    )
                                    db.partyDao().updateParty(merged)
                                    tempKeyToDbPartyId[p.tempKey] = matchedId
                                    partiesMerged++
                                }
                            }
                            DuplicatePolicy.KEEP_BOTH -> {
                                val newId = db.partyDao().insertParty(
                                    PartyEntity(
                                        name = p.name,
                                        phone = p.phone,
                                        type = p.type.name,
                                        address = p.address,
                                        category = p.category,
                                        openingBalancePaise = p.openingBalancePaise,
                                        externalSourceId = p.externalId,
                                        createdAt = now,
                                        updatedAt = now
                                    )
                                )
                                tempKeyToDbPartyId[p.tempKey] = newId
                                partiesImported++
                                expectedBalanceDelta += p.openingBalancePaise
                            }
                        }
                    } else {
                        val newId = db.partyDao().insertParty(
                            PartyEntity(
                                name = p.name,
                                phone = p.phone,
                                type = p.type.name,
                                address = p.address,
                                category = p.category,
                                openingBalancePaise = p.openingBalancePaise,
                                externalSourceId = p.externalId,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                        tempKeyToDbPartyId[p.tempKey] = newId
                        partiesImported++
                        expectedBalanceDelta += p.openingBalancePaise
                    }
                }

                val consumedExistingTxnIds = hashSetOf<Long>()
                for (t in report.transactions) {
                    val dbPartyId = tempKeyToDbPartyId[t.partyTempKey]
                        ?: continue

                    val matchedExisting = findUnconsumedMatchingTransaction(
                        candidate = t,
                        dbPartyId = dbPartyId,
                        existingTxns = existingTxns,
                        consumedIds = consumedExistingTxnIds
                    )
                    val isDup = (t.isDuplicateOfExistingId != null && consumedExistingTxnIds.add(t.isDuplicateOfExistingId)) ||
                        (matchedExisting != null && consumedExistingTxnIds.add(matchedExisting.id))

                    if (isDup && duplicatePolicy != DuplicatePolicy.KEEP_BOTH) {
                        transactionsSkipped++
                        continue
                    }

                    db.transactionDao().insertTransaction(
                        TransactionEntity(
                            partyId = dbPartyId,
                            type = t.type.name,
                            amountPaise = t.amountPaise,
                            timestamp = t.timestamp,
                            description = t.description,
                            note = t.note,
                            paymentMethod = t.paymentMethod.name,
                            referenceNumber = t.referenceNumber,
                            dueDate = t.dueDate,
                            category = "Imported",
                            externalSourceId = t.externalId,
                            isDeleted = false,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    transactionsImported++
                    expectedBalanceDelta += if (t.type == TransactionType.YOU_GAVE) t.amountPaise else -t.amountPaise
                }

                db.auditLogDao().insertLog(
                    AuditLogEntity(
                        entityType = "IMPORT",
                        entityId = 0L,
                        action = "IMPORT",
                        summary = "Imported '${report.fileName}' (${report.detectedFormat.label}): +$partiesImported parties, +$transactionsImported transactions"
                    )
                )
            }

            // Post-import verification against database truth
            val afterParties = db.partyDao().getAllPartiesOnce()
            val afterTxns = db.transactionDao().getAllTransactionsOnce().filter { !it.isDeleted }
            val afterNetBalance = computeTotalNetBalancePaise(afterParties, afterTxns)
            val actualDelta = afterNetBalance - beforeNetBalance

            ImportExecutionSummary(
                success = true,
                partiesImported = partiesImported,
                partiesMerged = partiesMerged,
                partiesSkipped = partiesSkipped,
                transactionsImported = transactionsImported,
                transactionsSkipped = transactionsSkipped,
                verifiedPartyCountInDb = afterParties.size,
                verifiedNetBalanceDeltaPaise = actualDelta,
                expectedNetBalanceDeltaPaise = expectedBalanceDelta,
                balanceVerified = (actualDelta == expectedBalanceDelta)
            )
        } catch (e: Exception) {
            ImportExecutionSummary(
                success = false,
                partiesImported = 0,
                partiesMerged = 0,
                partiesSkipped = 0,
                transactionsImported = 0,
                transactionsSkipped = 0,
                verifiedPartyCountInDb = beforeParties.size,
                verifiedNetBalanceDeltaPaise = 0L,
                expectedNetBalanceDeltaPaise = 0L,
                balanceVerified = false,
                errorMessage = "Import rolled back due to error: ${e.message ?: "Unknown database error"}"
            )
        }
    }

    // -------------------------------------------------------------------------
    // INTERNAL PARSING & DUPLICATE MATCHING HELPERS
    // -------------------------------------------------------------------------

    private suspend fun attachDuplicateAnalysis(
        fileName: String,
        fileSizeBytes: Long,
        format: DetectedBackupFormat,
        categories: List<String>,
        rawParties: List<ParsedImportParty>,
        rawTransactions: List<ParsedImportTransaction>,
        warnings: List<String>,
        unsupportedFields: List<String>
    ): BackupInspectionReport {
        val existingParties = db.partyDao().getAllPartiesOnce()
        val existingTxns = db.transactionDao().getAllTransactionsOnce().filter { !it.isDeleted }

        val tempKeyToMatchedExistingPartyId = mutableMapOf<String, Long>()
        val analyzedParties = rawParties.map { p ->
            val cleanPhone = p.phone.filter { it.isDigit() }.takeLast(10)
            val match = existingParties.firstOrNull { ex ->
                (!p.externalId.isNullOrBlank() && ex.externalSourceId == p.externalId) ||
                    (cleanPhone.length == 10 && ex.phone.filter { it.isDigit() }.takeLast(10) == cleanPhone && ex.type == p.type.name) ||
                    (ex.name.equals(p.name, ignoreCase = true) && ex.type == p.type.name)
            }
            if (match != null) {
                tempKeyToMatchedExistingPartyId[p.tempKey] = match.id
                val reason = when {
                    !p.externalId.isNullOrBlank() && match.externalSourceId == p.externalId -> "Matching Source ID"
                    cleanPhone.length == 10 && match.phone.filter { it.isDigit() }.takeLast(10) == cleanPhone -> "Matching mobile number"
                    else -> "Matching name (${match.name})"
                }
                p.copy(isDuplicateOfExistingId = match.id, duplicateReason = reason)
            } else {
                p
            }
        }

        val consumedExistingTxnIds = hashSetOf<Long>()
        val analyzedTxns = rawTransactions.map { t ->
            val matchedPartyId = tempKeyToMatchedExistingPartyId[t.partyTempKey]
            val matchTxn = if (matchedPartyId != null || !t.externalId.isNullOrBlank()) {
                findUnconsumedMatchingTransaction(
                    candidate = t,
                    dbPartyId = matchedPartyId,
                    existingTxns = existingTxns,
                    consumedIds = consumedExistingTxnIds
                )
            } else {
                null
            }
            if (matchTxn != null) {
                consumedExistingTxnIds.add(matchTxn.id)
                t.copy(
                    isDuplicateOfExistingId = matchTxn.id,
                    duplicateReason = "Same party, type, amount, note & date"
                )
            } else {
                t
            }
        }

        val finalWarnings = warnings.toMutableList()
        val dupParties = analyzedParties.count { it.isDuplicateOfExistingId != null }
        val dupTxns = analyzedTxns.count { it.isDuplicateOfExistingId != null }
        if (dupParties > 0 || dupTxns > 0) {
            finalWarnings.add("Duplicate detection: $dupParties party match(es) and $dupTxns transaction match(es) already exist in your ledger.")
        }

        return BackupInspectionReport(
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            detectedFormat = format,
            detectedCategories = categories,
            parties = analyzedParties,
            transactions = analyzedTxns,
            warnings = finalWarnings,
            unsupportedFields = unsupportedFields
        )
    }

    private fun findUnconsumedMatchingTransaction(
        candidate: ParsedImportTransaction,
        dbPartyId: Long?,
        existingTxns: List<TransactionEntity>,
        consumedIds: Set<Long>
    ): TransactionEntity? {
        if (!candidate.externalId.isNullOrBlank()) {
            existingTxns.firstOrNull { ex ->
                ex.id !in consumedIds && ex.externalSourceId == candidate.externalId
            }?.let { return it }
        }
        if (dbPartyId == null) return null

        val candDesc = candidate.description.trim().lowercase(Locale.US)
        val candRef = candidate.referenceNumber.trim().lowercase(Locale.US)
        val sameSlotCandidates = existingTxns.filter { ex ->
            ex.id !in consumedIds &&
                ex.partyId == dbPartyId &&
                ex.type == candidate.type.name &&
                ex.amountPaise == candidate.amountPaise &&
                abs(ex.timestamp - candidate.timestamp) <= 60_000L
        }
        if (sameSlotCandidates.isEmpty()) return null

        // Priority 1: Exact match on both description and referenceNumber
        sameSlotCandidates.firstOrNull { ex ->
            ex.description.trim().lowercase(Locale.US) == candDesc &&
                ex.referenceNumber.trim().lowercase(Locale.US) == candRef
        }?.let { return it }

        // Priority 2: Match on description alone
        if (candDesc.isNotEmpty()) {
            sameSlotCandidates.firstOrNull { ex ->
                ex.description.trim().lowercase(Locale.US) == candDesc
            }?.let { return it }
        }

        // Priority 3: Fallback only if either side has a generic/blank description
        val genericLabels = setOf("", "credit (pdf import)", "payment (pdf import)")
        return sameSlotCandidates.firstOrNull { ex ->
            val exDesc = ex.description.trim().lowercase(Locale.US)
            exDesc in genericLabels || candDesc in genericLabels
        }
    }

    private fun parseFlexibleJsonArray(
        arr: JSONArray,
        parties: MutableList<ParsedImportParty>,
        transactions: MutableList<ParsedImportTransaction>,
        unsupportedFields: MutableSet<String>,
        warnings: MutableList<String>,
        categories: MutableSet<String>
    ) {
        if (arr.length() == 0) return
        val first = arr.optJSONObject(0) ?: return
        val looksLikeTxn = first.has("amount") || first.has("amountPaise") || first.has("debit") || first.has("credit")
        if (looksLikeTxn) {
            categories.add("Transactions (${arr.length()})")
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val partyName = obj.optString("customer_name", obj.optString("party_name", obj.optString("name", "Imported Party"))).trim()
                val pKey = "auto_${partyName.lowercase(Locale.US)}"
                if (parties.none { it.tempKey == pKey }) {
                    parties.add(
                        ParsedImportParty(
                            tempKey = pKey,
                            externalId = null,
                            name = partyName,
                            phone = obj.optString("mobile", obj.optString("phone", "")).trim(),
                            type = PartyType.CUSTOMER
                        )
                    )
                }
                parseTransactionJsonObject(obj, pKey, partyName, buildPartyLookup(parties), unsupportedFields, false)
                    ?.let { transactions.add(it) }
                    ?: warnings.add("Skipped array item #$i without a valid amount.")
            }
        } else {
            categories.add("Parties (${arr.length()})")
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parsePartyJsonObject(obj, PartyType.CUSTOMER, unsupportedFields, false)?.let { parties.add(it) }
            }
        }
    }

    private fun parsePartyJsonObject(
        obj: JSONObject,
        defaultType: PartyType,
        unsupportedFields: MutableSet<String>,
        isKhataProNative: Boolean
    ): ParsedImportParty? {
        val knownKeys = setOf(
            "id", "externalSourceId", "customer_id", "supplier_id", "uid",
            "name", "customer_name", "supplier_name", "party_name", "description",
            "phone", "mobile", "phone_number", "contact",
            "type", "party_type", "role", "address", "category",
            "openingBalancePaise", "opening_balance", "openingBalance", "balance",
            "isArchived", "profileImagePath", "createdAt", "updatedAt",
            "transactions", "entries"
        )
        val extra = linkedMapOf<String, String>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            if (k !in knownKeys) {
                unsupportedFields.add("party.$k")
                extra[k] = obj.optString(k, "")
            }
        }

        val name = listOf("name", "customer_name", "supplier_name", "party_name", "description")
            .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() } }
            ?: return null
        val extId = listOf("id", "externalSourceId", "customer_id", "supplier_id", "uid")
            .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" } }
        val phone = listOf("phone", "mobile", "phone_number", "contact")
            .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() } } ?: ""
        val typeStr = obj.optString("type", obj.optString("party_type", "")).lowercase(Locale.US)
        val type = when {
            typeStr.contains("supplier") || typeStr.contains("vendor") -> PartyType.SUPPLIER
            typeStr.contains("customer") -> PartyType.CUSTOMER
            else -> defaultType
        }
        val openingPaise = when {
            obj.has("openingBalancePaise") -> obj.optLong("openingBalancePaise", 0L)
            obj.has("opening_balance") -> parseSmartAmountPaise(obj.optString("opening_balance"), isKhataProNative) ?: 0L
            obj.has("openingBalance") -> parseSmartAmountPaise(obj.optString("openingBalance"), isKhataProNative) ?: 0L
            else -> 0L
        }
        val tempKey = extId ?: "${type.name}|${name.lowercase(Locale.US)}|${phone.filter { it.isDigit() }}"
        return ParsedImportParty(
            tempKey = tempKey,
            externalId = extId,
            name = name,
            phone = phone,
            type = type,
            address = obj.optString("address", "").trim(),
            category = obj.optString("category", "Imported").trim().ifBlank { "Imported" },
            openingBalancePaise = openingPaise,
            extraFields = extra
        )
    }

    private fun parseTransactionJsonObject(
        obj: JSONObject,
        fallbackPartyKey: String?,
        fallbackPartyName: String?,
        partiesByKey: Map<String, ParsedImportParty>,
        unsupportedFields: MutableSet<String>,
        isKhataProNative: Boolean
    ): ParsedImportTransaction? {
        val knownKeys = setOf(
            "id", "externalSourceId", "txn_id", "partyId", "party_id", "customer_id", "supplier_id",
            "partyName", "party_name", "customer_name", "name", "phone", "mobile",
            "type", "txn_type", "transaction_type", "payment",
            "amountPaise", "amount_v2", "amount", "debit", "credit", "you_gave", "you_got",
            "timestamp", "date", "bill_date", "create_time", "created_at", "createdAt", "updatedAt",
            "description", "particulars", "note", "notes", "remark",
            "paymentMethod", "payment_method", "mode", "referenceNumber", "reference", "utr",
            "dueDate", "due_date", "category", "linkedInvoiceId", "attachmentPath", "isDeleted", "deletedAt"
        )
        if (obj.optBoolean("isDeleted", false)) return null

        val extra = linkedMapOf<String, String>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            if (k !in knownKeys) {
                unsupportedFields.add("transaction.$k")
                extra[k] = obj.optString(k, "")
            }
        }

        val amountPaise: Long = when {
            obj.has("amountPaise") -> obj.optLong("amountPaise", 0L)
            obj.has("amount_v2") -> obj.optLong("amount_v2", 0L)
            obj.has("amount") -> parseSmartAmountPaise(obj.optString("amount"), isKhataProNative) ?: 0L
            obj.has("debit") && (parseSmartAmountPaise(obj.optString("debit"), false) ?: 0L) > 0L ->
                parseSmartAmountPaise(obj.optString("debit"), false) ?: 0L
            obj.has("credit") && (parseSmartAmountPaise(obj.optString("credit"), false) ?: 0L) > 0L ->
                parseSmartAmountPaise(obj.optString("credit"), false) ?: 0L
            else -> 0L
        }
        if (amountPaise == 0L) return null

        val typeStr = when {
            obj.has("type") -> obj.optString("type")
            obj.has("txn_type") -> obj.optString("txn_type")
            obj.has("transaction_type") -> obj.optString("transaction_type")
            obj.has("payment") -> if (obj.optBoolean("payment", false) || obj.optInt("payment", 0) == 1) "PAYMENT" else "CREDIT"
            obj.has("debit") && (parseSmartAmountPaise(obj.optString("debit"), false) ?: 0L) > 0L -> "YOU_GAVE"
            obj.has("credit") && (parseSmartAmountPaise(obj.optString("credit"), false) ?: 0L) > 0L -> "YOU_GOT"
            else -> ""
        }
        val txnType = inferTransactionType(typeStr, amountPaise)

        val partyRef = listOf("partyId", "party_id", "customer_id", "supplier_id")
            .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" } }
            ?: fallbackPartyKey
        val matched = partyRef?.let { partiesByKey[it] }
        val partyName = matched?.name
            ?: fallbackPartyName
            ?: listOf("partyName", "party_name", "customer_name", "name")
                .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() } }
            ?: "Imported Party"
        val partyKey = matched?.tempKey ?: partyRef ?: "auto_${partyName.lowercase(Locale.US)}"

        val rawDate = listOf("timestamp", "bill_date", "date", "create_time", "created_at")
            .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" } }
        val timestamp = DateUtils.parseFlexibleDate(rawDate) ?: System.currentTimeMillis()
        val dueDate = listOf("dueDate", "due_date")
            .firstNotNullOfOrNull { k -> DateUtils.parseFlexibleDate(obj.optString(k, "")) }

        val baseNote = listOf("note", "notes", "remark")
            .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() } } ?: ""
        val extraSuffix = if (extra.isNotEmpty()) {
            " [Extra: ${extra.entries.joinToString("; ") { "${it.key}=${it.value}" }}]"
        } else ""

        val extId = listOf("id", "externalSourceId", "txn_id")
            .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" } }

        return ParsedImportTransaction(
            partyTempKey = partyKey,
            partyDisplayName = partyName,
            externalId = extId,
            type = txnType,
            amountPaise = abs(amountPaise),
            timestamp = timestamp,
            description = obj.optString("description", obj.optString("particulars", "")).trim(),
            note = (baseNote + extraSuffix).trim(),
            paymentMethod = PaymentMethod.fromString(
                obj.optString("paymentMethod", obj.optString("payment_method", obj.optString("mode", "CASH")))
            ),
            referenceNumber = obj.optString("referenceNumber", obj.optString("reference", obj.optString("utr", ""))).trim(),
            dueDate = dueDate,
            extraFields = extra
        )
    }

    private fun inferTransactionType(typeStr: String, signedAmount: Long): TransactionType {
        val lower = typeStr.trim().lowercase(Locale.US)
        return when {
            lower == "you_gave" || lower == "gave" || lower.contains("you gave") ||
                lower == "debit" || lower == "dr" || lower == "credit_given" ||
                lower == "udhaar" || lower == "udhar" || lower == "credit" || lower == "0" ->
                TransactionType.YOU_GAVE
            lower == "you_got" || lower == "got" || lower.contains("you got") ||
                lower.contains("payment") || lower.contains("received") ||
                lower == "cr" || lower == "jama" || lower == "1" ->
                TransactionType.YOU_GOT
            signedAmount < 0L -> TransactionType.YOU_GOT
            else -> TransactionType.YOU_GAVE
        }
    }

    private fun parseSmartAmountPaise(raw: String?, isPaiseUnit: Boolean): Long? {
        if (raw.isNullOrBlank()) return null
        if (isPaiseUnit) {
            raw.trim().toLongOrNull()?.let { return it }
        }
        return MoneyUtils.parseRupeesToPaise(raw)
    }

    private fun findFirstValue(map: Map<String, String>, vararg keys: String): String? {
        for (k in keys) {
            map.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value
                ?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return null
    }

    private fun buildPartyLookup(parties: List<ParsedImportParty>): Map<String, ParsedImportParty> {
        val map = mutableMapOf<String, ParsedImportParty>()
        for (p in parties) {
            map[p.tempKey] = p
            if (!p.externalId.isNullOrBlank()) map[p.externalId] = p
        }
        return map
    }

    private fun deduplicateParsedParties(list: List<ParsedImportParty>): List<ParsedImportParty> {
        val map = linkedMapOf<String, ParsedImportParty>()
        for (p in list) {
            map.putIfAbsent(p.tempKey, p)
        }
        return map.values.toList()
    }

    private fun computeTotalNetBalancePaise(
        parties: List<PartyEntity>,
        activeTxns: List<TransactionEntity>
    ): Long {
        val openingSum = parties.sumOf { it.openingBalancePaise }
        val txnSum = activeTxns.sumOf { txn ->
            if (txn.type == TransactionType.YOU_GAVE.name) txn.amountPaise else -txn.amountPaise
        }
        return openingSum + txnSum
    }

    private fun looksBinaryEncrypted(bytes: ByteArray): Boolean {
        val sampleSize = minOf(bytes.size, 512)
        if (sampleSize == 0) return false
        var nonPrintable = 0
        for (i in 0 until sampleSize) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return true
            if (b < 0x09 || (b in 0x0E..0x1F)) nonPrintable++
        }
        return (nonPrintable.toFloat() / sampleSize) > 0.15f
    }

    private fun parseCsvRows(text: String): List<List<String>> {
        val delimiter = detectDelimiter(text.lineSequence().firstOrNull() ?: "")
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    currentRow.add(cell.toString())
                    cell.setLength(0)
                }
                (c == '\n' || c == '\r') && !inQuotes -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    currentRow.add(cell.toString())
                    cell.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }

    private fun detectDelimiter(firstLine: String): Char {
        val commas = firstLine.count { it == ',' }
        val semicolons = firstLine.count { it == ';' }
        val tabs = firstLine.count { it == '\t' }
        return when {
            tabs > commas && tabs >= semicolons -> '\t'
            semicolons > commas -> ';'
            else -> ','
        }
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw IllegalStateException("File exceeds maximum supported size (${maxBytes / (1024 * 1024)} MB).")
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun corruptedReport(displayName: String, size: Long, reason: String) = BackupInspectionReport(
        fileName = displayName,
        fileSizeBytes = size,
        detectedFormat = DetectedBackupFormat.CORRUPTED_OR_UNSUPPORTED,
        detectedCategories = emptyList(),
        parties = emptyList(),
        transactions = emptyList(),
        warnings = listOf(reason),
        unsupportedFields = emptyList(),
        blockingErrorTitle = "Unable to Import File",
        blockingErrorExplanation = reason,
        remediationSteps = listOf(
            "Verify the file is a valid JSON, CSV, ZIP, or unencrypted SQLite (.db) backup.",
            "Export a fresh CSV or JSON statement from your existing ledger app and try again."
        )
    )
}

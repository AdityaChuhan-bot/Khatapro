package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.KhataProDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CashbookEntryEntity
import com.example.data.local.entity.CashbookType
import com.example.data.local.entity.CommunicationLogEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceItemEntity
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.util.CryptoUtils
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LocalBackupSnapshot(
    val file: File,
    val fileName: String,
    val createdAtMillis: Long,
    val sizeBytes: Long,
    val isEncrypted: Boolean
)

data class BackupVerificationResult(
    val isValid: Boolean,
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val partyCount: Int,
    val transactionCount: Int,
    val invoiceCount: Int,
    val productCount: Int,
    val checksumMatched: Boolean,
    val isEncrypted: Boolean,
    val errorMessage: String? = null
)

data class RestoreResult(
    val success: Boolean,
    val partiesRestored: Int,
    val transactionsRestored: Int,
    val invoicesRestored: Int,
    val productsRestored: Int,
    val message: String
)

class BackupRestoreEngine(
    private val context: Context,
    private val db: KhataProDatabase
) {

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
        private const val AUTO_BACKUP_DIR = "auto_backups"
        private const val MANUAL_BACKUP_DIR = "backups"
        private const val MAX_AUTO_BACKUPS = 7
    }

    suspend fun buildFullBackupJson(): String {
        val parties = db.partyDao().getAllPartiesOnce()
        val transactions = db.transactionDao().getAllTransactionsOnce()
        val auditLogs = db.auditLogDao().getAllLogsOnce()
        val commLogs = db.communicationLogDao().getAllLogsOnce()
        val invoices = db.invoiceDao().getAllInvoicesOnce()
        val invoiceItems = db.invoiceDao().getAllInvoiceItemsOnce()
        val products = db.inventoryDao().getAllProductsOnce()
        val movements = db.inventoryDao().getAllMovementsOnce()
        val cashbookEntries = db.cashbookDao().getAllEntriesOnce()

        val dataObj = JSONObject().apply {
            put("parties", JSONArray().apply {
                parties.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("name", p.name); put("phone", p.phone)
                        put("type", p.type); put("address", p.address); put("category", p.category)
                        put("profileImagePath", p.profileImagePath ?: JSONObject.NULL)
                        put("openingBalancePaise", p.openingBalancePaise)
                        put("isArchived", p.isArchived)
                        put("externalSourceId", p.externalSourceId ?: JSONObject.NULL)
                        put("nextDueDate", p.nextDueDate ?: JSONObject.NULL)
                        put("createdAt", p.createdAt); put("updatedAt", p.updatedAt)
                    })
                }
            })
            put("transactions", JSONArray().apply {
                transactions.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id); put("partyId", t.partyId); put("type", t.type)
                        put("amountPaise", t.amountPaise); put("timestamp", t.timestamp)
                        put("description", t.description); put("note", t.note)
                        put("paymentMethod", t.paymentMethod); put("referenceNumber", t.referenceNumber)
                        put("attachmentPath", t.attachmentPath ?: JSONObject.NULL)
                        put("dueDate", t.dueDate ?: JSONObject.NULL)
                        put("category", t.category)
                        put("linkedInvoiceId", t.linkedInvoiceId ?: JSONObject.NULL)
                        put("externalSourceId", t.externalSourceId ?: JSONObject.NULL)
                        put("isDeleted", t.isDeleted); put("deletedAt", t.deletedAt ?: JSONObject.NULL)
                        put("createdAt", t.createdAt); put("updatedAt", t.updatedAt)
                    })
                }
            })
            put("audit_logs", JSONArray().apply {
                auditLogs.forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id); put("entityType", a.entityType); put("entityId", a.entityId)
                        put("action", a.action); put("summary", a.summary)
                        put("previousSnapshotJson", a.previousSnapshotJson)
                        put("newSnapshotJson", a.newSnapshotJson); put("timestamp", a.timestamp)
                    })
                }
            })
            put("communication_logs", JSONArray().apply {
                commLogs.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id); put("partyId", c.partyId); put("partyName", c.partyName)
                        put("channel", c.channel); put("messageType", c.messageType)
                        put("recipientPhone", c.recipientPhone); put("messagePreview", c.messagePreview)
                        put("status", c.status); put("timestamp", c.timestamp)
                    })
                }
            })
            put("invoices", JSONArray().apply {
                invoices.forEach { inv ->
                    put(JSONObject().apply {
                        put("id", inv.id); put("invoiceNumber", inv.invoiceNumber)
                        put("partyId", inv.partyId ?: JSONObject.NULL); put("partyName", inv.partyName)
                        put("invoiceType", inv.invoiceType); put("isGst", inv.isGst)
                        put("customerGstin", inv.customerGstin)
                        put("subtotalPaise", inv.subtotalPaise); put("discountPaise", inv.discountPaise)
                        put("taxPaise", inv.taxPaise); put("grandTotalPaise", inv.grandTotalPaise)
                        put("paidAmountPaise", inv.paidAmountPaise); put("status", inv.status)
                        put("notes", inv.notes); put("issueDate", inv.issueDate)
                        put("dueDate", inv.dueDate ?: JSONObject.NULL)
                        put("linkedTransactionId", inv.linkedTransactionId ?: JSONObject.NULL)
                        put("createdAt", inv.createdAt); put("updatedAt", inv.updatedAt)
                    })
                }
            })
            put("invoice_items", JSONArray().apply {
                invoiceItems.forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id); put("invoiceId", item.invoiceId)
                        put("productId", item.productId ?: JSONObject.NULL)
                        put("description", item.description)
                        put("quantityMilliUnits", item.quantityMilliUnits)
                        put("unitPricePaise", item.unitPricePaise)
                        put("taxRateBps", item.taxRateBps); put("lineTotalPaise", item.lineTotalPaise)
                    })
                }
            })
            put("products", JSONArray().apply {
                products.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id); put("name", p.name); put("sku", p.sku); put("unit", p.unit)
                        put("purchasePricePaise", p.purchasePricePaise)
                        put("sellingPricePaise", p.sellingPricePaise)
                        put("availableQtyMilliUnits", p.availableQtyMilliUnits)
                        put("lowStockThresholdMilliUnits", p.lowStockThresholdMilliUnits)
                        put("createdAt", p.createdAt); put("updatedAt", p.updatedAt)
                    })
                }
            })
            put("stock_movements", JSONArray().apply {
                movements.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id); put("productId", m.productId)
                        put("movementType", m.movementType); put("deltaMilliUnits", m.deltaMilliUnits)
                        put("unitPricePaise", m.unitPricePaise); put("note", m.note)
                        put("linkedInvoiceId", m.linkedInvoiceId ?: JSONObject.NULL)
                        put("timestamp", m.timestamp)
                    })
                }
            })
            put("cashbook_entries", JSONArray().apply {
                cashbookEntries.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id); put("type", c.type); put("amountPaise", c.amountPaise)
                        put("category", c.category); put("paymentMethod", c.paymentMethod)
                        put("description", c.description); put("timestamp", c.timestamp)
                        put("isDeleted", c.isDeleted); put("createdAt", c.createdAt); put("updatedAt", c.updatedAt)
                    })
                }
            })
        }

        val checksum = CryptoUtils.sha256Hex(dataObj.toString())
        return JSONObject().apply {
            put("format", "khatapro_backup")
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("appVersion", "1.0.0")
            put("checksum", checksum)
            put("data", dataObj)
        }.toString(2)
    }

    suspend fun createBackupPayload(passphrase: String? = null): String {
        val json = buildFullBackupJson()
        return if (!passphrase.isNullOrBlank()) CryptoUtils.encryptBackupPayload(json, passphrase) else json
    }

    suspend fun writeBackupToUri(uri: Uri, passphrase: String? = null): Boolean {
        return try {
            val payload = createBackupPayload(passphrase)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun createLocalBackupFile(isAuto: Boolean = false, passphrase: String? = null): File {
        val dir = File(context.filesDir, if (isAuto) AUTO_BACKUP_DIR else MANUAL_BACKUP_DIR).apply { mkdirs() }
        val ext = if (!passphrase.isNullOrBlank()) "khatapro.enc" else "khatapro.json"
        val prefix = if (isAuto) "auto_backup" else "khatapro_backup"
        val file = File(dir, "${prefix}_${DateUtils.formatFileTimestamp()}.$ext")
        file.writeText(createBackupPayload(passphrase), Charsets.UTF_8)
        if (isAuto) {
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX_AUTO_BACKUPS)?.forEach { it.delete() }
        }
        return file
    }

    fun listLocalBackups(): List<LocalBackupSnapshot> {
        return listOf(File(context.filesDir, MANUAL_BACKUP_DIR), File(context.filesDir, AUTO_BACKUP_DIR))
            .flatMap { it.listFiles()?.toList().orEmpty() }
            .filter { it.isFile && (it.name.endsWith(".json") || it.name.endsWith(".enc")) }
            .sortedByDescending { it.lastModified() }
            .map { f ->
                LocalBackupSnapshot(f, f.name, f.lastModified(), f.length(), f.name.endsWith(".enc"))
            }
    }

    fun verifyBackupPayload(rawText: String, passphrase: String? = null): BackupVerificationResult {
        val encrypted = CryptoUtils.isEncryptedEnvelope(rawText)
        val plainJson = if (encrypted) {
            if (passphrase.isNullOrBlank()) {
                return BackupVerificationResult(false, 0, 0L, 0, 0, 0, 0, false, true, "Passphrase required to verify encrypted backup.")
            }
            try {
                CryptoUtils.decryptBackupPayload(rawText, passphrase)
            } catch (e: Exception) {
                return BackupVerificationResult(false, 0, 0L, 0, 0, 0, 0, false, true, e.message ?: "Decryption failed.")
            }
        } else rawText

        return try {
            val root = JSONObject(plainJson)
            if (root.optString("format") != "khatapro_backup") {
                return BackupVerificationResult(false, 0, 0L, 0, 0, 0, 0, false, encrypted, "File is not a KhataPro backup archive.")
            }
            val version = root.optInt("schemaVersion", 0)
            val exportedAt = root.optLong("exportedAt", 0L)
            val expectedChecksum = root.optString("checksum", "")
            val dataObj = root.getJSONObject("data")
            val actualChecksum = CryptoUtils.sha256Hex(dataObj.toString())
            val checksumOk = expectedChecksum.isBlank() || expectedChecksum.equals(actualChecksum, ignoreCase = true)

            BackupVerificationResult(
                isValid = checksumOk && version in 1..CURRENT_SCHEMA_VERSION,
                schemaVersion = version,
                exportedAtMillis = exportedAt,
                partyCount = dataObj.optJSONArray("parties")?.length() ?: 0,
                transactionCount = dataObj.optJSONArray("transactions")?.length() ?: 0,
                invoiceCount = dataObj.optJSONArray("invoices")?.length() ?: 0,
                productCount = dataObj.optJSONArray("products")?.length() ?: 0,
                checksumMatched = checksumOk,
                isEncrypted = encrypted,
                errorMessage = when {
                    !checksumOk -> "Backup integrity check failed (SHA-256 mismatch). File may be corrupted."
                    version > CURRENT_SCHEMA_VERSION -> "Backup requires a newer app version (schema v$version)."
                    else -> null
                }
            )
        } catch (e: Exception) {
            BackupVerificationResult(false, 0, 0L, 0, 0, 0, 0, false, encrypted, "Corrupted backup JSON: ${e.message}")
        }
    }

    suspend fun restoreFromPayload(rawText: String, passphrase: String? = null): RestoreResult {
        val verification = verifyBackupPayload(rawText, passphrase)
        if (!verification.isValid) {
            return RestoreResult(false, 0, 0, 0, 0, verification.errorMessage ?: "Backup verification failed.")
        }
        val plainJson = if (verification.isEncrypted) CryptoUtils.decryptBackupPayload(rawText, passphrase!!) else rawText

        return try {
            val dataObj = JSONObject(plainJson).getJSONObject("data")
            var pCount = 0; var tCount = 0; var iCount = 0; var prCount = 0

            db.withTransaction {
                db.transactionDao().deleteAllTransactions()
                db.invoiceDao().deleteAllInvoices()
                db.inventoryDao().deleteAllMovements()
                db.inventoryDao().deleteAllProducts()
                db.communicationLogDao().deleteAllLogs()
                db.auditLogDao().deleteAllLogs()
                db.cashbookDao().deleteAllEntries()
                db.partyDao().deleteAllParties()

                dataObj.optJSONArray("parties")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.partyDao().insertParty(
                            PartyEntity(
                                id = o.getLong("id"), name = o.getString("name"),
                                phone = o.optString("phone", ""), type = o.optString("type", "CUSTOMER"),
                                address = o.optString("address", ""), category = o.optString("category", "General"),
                                profileImagePath = o.optNullableString("profileImagePath"),
                                openingBalancePaise = o.optLong("openingBalancePaise", 0L),
                                isArchived = o.optBoolean("isArchived", false),
                                externalSourceId = o.optNullableString("externalSourceId"),
                                nextDueDate = o.optNullableLong("nextDueDate"),
                                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                        pCount++
                    }
                }

                dataObj.optJSONArray("transactions")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.transactionDao().insertTransaction(
                            TransactionEntity(
                                id = o.getLong("id"), partyId = o.getLong("partyId"),
                                type = o.getString("type"), amountPaise = o.getLong("amountPaise"),
                                timestamp = o.getLong("timestamp"), description = o.optString("description", ""),
                                note = o.optString("note", ""), paymentMethod = o.optString("paymentMethod", "CASH"),
                                referenceNumber = o.optString("referenceNumber", ""),
                                attachmentPath = o.optNullableString("attachmentPath"),
                                dueDate = o.optNullableLong("dueDate"), category = o.optString("category", ""),
                                linkedInvoiceId = o.optNullableLong("linkedInvoiceId"),
                                externalSourceId = o.optNullableString("externalSourceId"),
                                isDeleted = o.optBoolean("isDeleted", false),
                                deletedAt = o.optNullableLong("deletedAt"),
                                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                        tCount++
                    }
                }

                dataObj.optJSONArray("products")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.inventoryDao().insertProduct(
                            ProductEntity(
                                id = o.getLong("id"), name = o.getString("name"),
                                sku = o.optString("sku", ""), unit = o.optString("unit", "pcs"),
                                purchasePricePaise = o.optLong("purchasePricePaise", 0L),
                                sellingPricePaise = o.optLong("sellingPricePaise", 0L),
                                availableQtyMilliUnits = o.optLong("availableQtyMilliUnits", 0L),
                                lowStockThresholdMilliUnits = o.optLong("lowStockThresholdMilliUnits", 5000L),
                                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                        prCount++
                    }
                }

                dataObj.optJSONArray("stock_movements")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.inventoryDao().insertMovement(
                            StockMovementEntity(
                                id = o.getLong("id"), productId = o.getLong("productId"),
                                movementType = o.getString("movementType"),
                                deltaMilliUnits = o.getLong("deltaMilliUnits"),
                                unitPricePaise = o.optLong("unitPricePaise", 0L),
                                note = o.optString("note", ""),
                                linkedInvoiceId = o.optNullableLong("linkedInvoiceId"),
                                timestamp = o.optLong("timestamp", System.currentTimeMillis())
                            )
                        )
                    }
                }

                dataObj.optJSONArray("invoices")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.invoiceDao().insertInvoice(
                            InvoiceEntity(
                                id = o.getLong("id"), invoiceNumber = o.getString("invoiceNumber"),
                                partyId = o.optNullableLong("partyId"), partyName = o.getString("partyName"),
                                invoiceType = o.optString("invoiceType", "CREDIT_BILL"),
                                isGst = o.optBoolean("isGst", false),
                                customerGstin = o.optString("customerGstin", ""),
                                subtotalPaise = o.optLong("subtotalPaise", 0L),
                                discountPaise = o.optLong("discountPaise", 0L),
                                taxPaise = o.optLong("taxPaise", 0L),
                                grandTotalPaise = o.optLong("grandTotalPaise", 0L),
                                paidAmountPaise = o.optLong("paidAmountPaise", 0L),
                                status = o.optString("status", "UNPAID"),
                                notes = o.optString("notes", ""),
                                issueDate = o.optLong("issueDate", System.currentTimeMillis()),
                                dueDate = o.optNullableLong("dueDate"),
                                linkedTransactionId = o.optNullableLong("linkedTransactionId"),
                                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                        iCount++
                    }
                }

                dataObj.optJSONArray("invoice_items")?.let { arr ->
                    val list = mutableListOf<InvoiceItemEntity>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        list.add(
                            InvoiceItemEntity(
                                id = o.getLong("id"), invoiceId = o.getLong("invoiceId"),
                                productId = o.optNullableLong("productId"),
                                description = o.getString("description"),
                                quantityMilliUnits = o.optLong("quantityMilliUnits", 1000L),
                                unitPricePaise = o.optLong("unitPricePaise", 0L),
                                taxRateBps = o.optInt("taxRateBps", 0),
                                lineTotalPaise = o.optLong("lineTotalPaise", 0L)
                            )
                        )
                    }
                    if (list.isNotEmpty()) db.invoiceDao().insertItems(list)
                }

                dataObj.optJSONArray("communication_logs")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.communicationLogDao().insertLog(
                            CommunicationLogEntity(
                                id = o.getLong("id"), partyId = o.getLong("partyId"),
                                partyName = o.optString("partyName", ""), channel = o.optString("channel", ""),
                                messageType = o.optString("messageType", ""),
                                recipientPhone = o.optString("recipientPhone", ""),
                                messagePreview = o.optString("messagePreview", ""),
                                status = o.optString("status", ""),
                                timestamp = o.optLong("timestamp", System.currentTimeMillis())
                            )
                        )
                    }
                }

                dataObj.optJSONArray("audit_logs")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.auditLogDao().insertLog(
                            AuditLogEntity(
                                id = o.getLong("id"), entityType = o.optString("entityType", ""),
                                entityId = o.optLong("entityId", 0L), action = o.optString("action", ""),
                                summary = o.optString("summary", ""),
                                previousSnapshotJson = o.optString("previousSnapshotJson", ""),
                                newSnapshotJson = o.optString("newSnapshotJson", ""),
                                timestamp = o.optLong("timestamp", System.currentTimeMillis())
                            )
                        )
                    }
                }

                dataObj.optJSONArray("cashbook_entries")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.cashbookDao().insertEntry(
                            CashbookEntryEntity(
                                id = o.getLong("id"),
                                type = o.optString("type", CashbookType.CASH_IN.name),
                                amountPaise = o.optLong("amountPaise", 0L),
                                category = o.optString("category", "Cash Sale"),
                                paymentMethod = o.optString("paymentMethod", "CASH"),
                                description = o.optString("description", ""),
                                timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                                isDeleted = o.optBoolean("isDeleted", false),
                                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                    }
                }

                db.auditLogDao().insertLog(
                    AuditLogEntity(
                        entityType = "BACKUP", entityId = 0L, action = "BACKUP_RESTORE",
                        summary = "Restored verified backup: $pCount parties, $tCount txns, $iCount invoices, $prCount products"
                    )
                )
            }

            RestoreResult(true, pCount, tCount, iCount, prCount, "Backup verified and restored successfully.")
        } catch (e: Exception) {
            RestoreResult(false, 0, 0, 0, 0, "Restore rolled back due to error: ${e.message}")
        }
    }

    suspend fun exportLedgerToCsvFile(
        fromMillis: Long? = null,
        toMillis: Long? = null,
        partyIdFilter: Long? = null
    ): File {
        val parties = db.partyDao().getAllPartiesOnce().associateBy { it.id }
        val txns = db.transactionDao().getAllTransactionsOnce()
            .filter { !it.isDeleted }
            .filter { partyIdFilter == null || it.partyId == partyIdFilter }
            .filter { (fromMillis == null || it.timestamp >= fromMillis) && (toMillis == null || it.timestamp <= toMillis) }
            .sortedBy { it.timestamp }

        val sb = StringBuilder()
        sb.appendLine("Date,Customer Name,Mobile,Party Type,Transaction Type,You Gave (INR),You Got (INR),Payment Method,Reference,Description,Note")
        for (t in txns) {
            val party = parties[t.partyId]
            val gave = if (t.type == TransactionType.YOU_GAVE.name) MoneyUtils.paiseToPlainRupees(t.amountPaise) else ""
            val got = if (t.type == TransactionType.YOU_GOT.name) MoneyUtils.paiseToPlainRupees(t.amountPaise) else ""
            sb.appendLine(
                listOf(
                    DateUtils.formatDateTime(t.timestamp),
                    party?.name ?: "Party #${t.partyId}",
                    party?.phone ?: "",
                    party?.type ?: "CUSTOMER",
                    if (t.type == TransactionType.YOU_GAVE.name) "You Gave" else "You Got",
                    gave, got, t.paymentMethod, t.referenceNumber, t.description, t.note
                ).joinToString(",") { csvEscape(it) }
            )
        }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "KhataPro_Ledger_${DateUtils.formatFileTimestamp()}.csv")
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    suspend fun exportCashbookToCsvFile(
        fromMillis: Long? = null,
        toMillis: Long? = null
    ): File {
        val entries = db.cashbookDao().getAllEntriesOnce()
            .filter { !it.isDeleted }
            .filter { (fromMillis == null || it.timestamp >= fromMillis) && (toMillis == null || it.timestamp <= toMillis) }
            .sortedBy { it.timestamp }

        val sb = StringBuilder()
        sb.appendLine("Date,Type,Cash In (INR),Cash Out (INR),Category,Payment Mode,Description")
        for (e in entries) {
            val cashIn = if (e.type == CashbookType.CASH_IN.name) MoneyUtils.paiseToPlainRupees(e.amountPaise) else ""
            val cashOut = if (e.type == CashbookType.CASH_OUT.name) MoneyUtils.paiseToPlainRupees(e.amountPaise) else ""
            sb.appendLine(
                listOf(
                    DateUtils.formatDateTime(e.timestamp),
                    if (e.type == CashbookType.CASH_IN.name) "Cash In" else "Cash Out",
                    cashIn,
                    cashOut,
                    e.category,
                    e.paymentMethod,
                    e.description
                ).joinToString(",") { csvEscape(it) }
            )
        }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "KhataPro_Cashbook_${DateUtils.formatFileTimestamp()}.csv")
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(",") || clean.contains("\"")) "\"${clean.replace("\"", "\"\"")}\"" else clean
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)
}

package com.example

import android.app.Application
import com.example.data.backup.BackupRestoreEngine
import com.example.data.importengine.OkCreditImportEngine
import com.example.data.local.KhataProDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.pdf.PdfReportGenerator
import com.example.data.repository.LedgerRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class KhataProApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: KhataProDatabase by lazy { KhataProDatabase.getInstance(this) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val ledgerRepository: LedgerRepository by lazy { LedgerRepository(database) }
    val importEngine: OkCreditImportEngine by lazy { OkCreditImportEngine(this, database) }
    val backupEngine: BackupRestoreEngine by lazy { BackupRestoreEngine(this, database) }
    val pdfGenerator: PdfReportGenerator by lazy { PdfReportGenerator(this) }

    override fun onCreate() {
        super.onCreate()
        runCatching { PDFBoxResourceLoader.init(applicationContext) }
        scheduleAutoBackupCheck()
    }

    /**
     * Checks once on launch whether automatic daily local backup is due (every 24h)
     * and creates a rolling versioned local snapshot silently on IO dispatcher.
     */
    private fun scheduleAutoBackupCheck() {
        appScope.launch {
            runCatching {
                val settings = settingsDataStore.settingsFlow.first()
                if (!settings.autoBackupEnabled) return@launch
                val now = System.currentTimeMillis()
                val oneDayMillis = 24L * 60L * 60L * 1000L
                val hasParties = database.partyDao().getAllPartiesOnce().isNotEmpty()
                if (hasParties && (now - settings.lastAutoBackupMillis) >= oneDayMillis) {
                    backupEngine.createLocalBackupFile(isAuto = true)
                    settingsDataStore.recordAutoBackupTimestamp(now)
                }
            }
        }
    }
}

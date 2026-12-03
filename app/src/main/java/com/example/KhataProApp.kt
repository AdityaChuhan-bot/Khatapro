package com.example

import android.app.Application
import com.example.data.backup.BackupRestoreEngine
import com.example.data.importengine.OkCreditImportEngine
import com.example.data.local.KhataProDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.pdf.PdfReportGenerator
import com.example.data.repository.LedgerRepository

class KhataProApp : Application() {
    val database by lazy { KhataProDatabase.getInstance(this) }
    val ledger by lazy { LedgerRepository(database) }
    val settings by lazy { SettingsDataStore(this) }
    val backup by lazy { BackupRestoreEngine(this, database) }
    val importer by lazy { OkCreditImportEngine(this, database) }
    val pdfReports by lazy { PdfReportGenerator(this) }
}

package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

data class AppSettings(
    val businessName: String = "My Business",
    val ownerName: String = "",
    val businessPhone: String = "",
    val businessAddress: String = "",
    val businessGstin: String = "",
    val merchantUpiId: String = "",
    val customQrImagePath: String = "",
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pinHash: String = "",
    val pinSalt: String = "",
    val biometricEnabled: Boolean = false,
    val autoBackupEnabled: Boolean = true,
    val lastAutoBackupMillis: Long = 0L,
    val autoSmsOnPaymentEnabled: Boolean = true,
    val autoWhatsAppOnPaymentEnabled: Boolean = true,
    val customReminderTemplate: String = "",
    val customReceiptTemplate: String = ""
) {
    val isPinEnabled: Boolean get() = pinHash.isNotBlank() && pinSalt.isNotBlank()
}

private val Context.khataProDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "khatapro_settings"
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val BUSINESS_NAME = stringPreferencesKey("business_name")
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val BUSINESS_PHONE = stringPreferencesKey("business_phone")
        val BUSINESS_ADDRESS = stringPreferencesKey("business_address")
        val BUSINESS_GSTIN = stringPreferencesKey("business_gstin")
        val MERCHANT_UPI_ID = stringPreferencesKey("merchant_upi_id")
        val CUSTOM_QR_IMAGE_PATH = stringPreferencesKey("custom_qr_image_path")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val LAST_AUTO_BACKUP = longPreferencesKey("last_auto_backup")
        val AUTO_SMS_ON_PAYMENT = booleanPreferencesKey("auto_sms_on_payment")
        val AUTO_WHATSAPP_ON_PAYMENT = booleanPreferencesKey("auto_whatsapp_on_payment")
        val CUSTOM_REMINDER_TEMPLATE = stringPreferencesKey("custom_reminder_template")
        val CUSTOM_RECEIPT_TEMPLATE = stringPreferencesKey("custom_receipt_template")
    }

    val settingsFlow: Flow<AppSettings> = context.khataProDataStore.data.map { prefs ->
        AppSettings(
            businessName = prefs[Keys.BUSINESS_NAME] ?: "My Business",
            ownerName = prefs[Keys.OWNER_NAME] ?: "",
            businessPhone = prefs[Keys.BUSINESS_PHONE] ?: "",
            businessAddress = prefs[Keys.BUSINESS_ADDRESS] ?: "",
            businessGstin = prefs[Keys.BUSINESS_GSTIN] ?: "",
            merchantUpiId = prefs[Keys.MERCHANT_UPI_ID] ?: "",
            customQrImagePath = prefs[Keys.CUSTOM_QR_IMAGE_PATH] ?: "",
            language = prefs[Keys.LANGUAGE]?.let {
                runCatching { AppLanguage.valueOf(it) }.getOrNull()
            } ?: AppLanguage.ENGLISH,
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: "",
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
            lastAutoBackupMillis = prefs[Keys.LAST_AUTO_BACKUP] ?: 0L,
            autoSmsOnPaymentEnabled = prefs[Keys.AUTO_SMS_ON_PAYMENT] ?: true,
            autoWhatsAppOnPaymentEnabled = prefs[Keys.AUTO_WHATSAPP_ON_PAYMENT] ?: true,
            customReminderTemplate = prefs[Keys.CUSTOM_REMINDER_TEMPLATE] ?: "",
            customReceiptTemplate = prefs[Keys.CUSTOM_RECEIPT_TEMPLATE] ?: ""
        )
    }

    suspend fun updateBusinessProfile(
        businessName: String,
        ownerName: String,
        phone: String,
        address: String,
        gstin: String,
        merchantUpiId: String
    ) {
        context.khataProDataStore.edit { prefs ->
            prefs[Keys.BUSINESS_NAME] = businessName.trim().ifBlank { "My Business" }
            prefs[Keys.OWNER_NAME] = ownerName.trim()
            prefs[Keys.BUSINESS_PHONE] = phone.trim()
            prefs[Keys.BUSINESS_ADDRESS] = address.trim()
            prefs[Keys.BUSINESS_GSTIN] = gstin.trim().uppercase()
            prefs[Keys.MERCHANT_UPI_ID] = merchantUpiId.trim()
        }
    }

    suspend fun updateMerchantUpiId(upiId: String) {
        context.khataProDataStore.edit { it[Keys.MERCHANT_UPI_ID] = upiId.trim() }
    }

    suspend fun updateCustomQrAndUpi(
        qrImagePath: String,
        detectedUpiId: String? = null,
        detectedMerchantName: String? = null
    ) {
        context.khataProDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_QR_IMAGE_PATH] = qrImagePath
            if (!detectedUpiId.isNullOrBlank()) {
                prefs[Keys.MERCHANT_UPI_ID] = detectedUpiId.trim()
            }
            val currentName = prefs[Keys.BUSINESS_NAME] ?: "My Business"
            if (!detectedMerchantName.isNullOrBlank() && (currentName.isBlank() || currentName == "My Business")) {
                prefs[Keys.BUSINESS_NAME] = detectedMerchantName.trim()
            }
        }
    }

    suspend fun clearCustomQrImage() {
        context.khataProDataStore.edit { it.remove(Keys.CUSTOM_QR_IMAGE_PATH) }
    }

    suspend fun updateLanguage(language: AppLanguage) {
        context.khataProDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun updateThemeMode(themeMode: ThemeMode) {
        context.khataProDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setPinHash(hash: String, salt: String) {
        context.khataProDataStore.edit { prefs ->
            prefs[Keys.PIN_HASH] = hash
            prefs[Keys.PIN_SALT] = salt
        }
    }

    suspend fun clearPin() {
        context.khataProDataStore.edit { prefs ->
            prefs.remove(Keys.PIN_HASH)
            prefs.remove(Keys.PIN_SALT)
            prefs[Keys.BIOMETRIC_ENABLED] = false
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.khataProDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.khataProDataStore.edit { it[Keys.AUTO_BACKUP_ENABLED] = enabled }
    }

    suspend fun setAutoSmsOnPaymentEnabled(enabled: Boolean) {
        context.khataProDataStore.edit { it[Keys.AUTO_SMS_ON_PAYMENT] = enabled }
    }

    suspend fun setAutoWhatsAppOnPaymentEnabled(enabled: Boolean) {
        context.khataProDataStore.edit { it[Keys.AUTO_WHATSAPP_ON_PAYMENT] = enabled }
    }

    suspend fun recordAutoBackupTimestamp(millis: Long) {
        context.khataProDataStore.edit { it[Keys.LAST_AUTO_BACKUP] = millis }
    }

    suspend fun updateMessageTemplates(reminder: String, receipt: String) {
        context.khataProDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_REMINDER_TEMPLATE] = reminder.trim()
            prefs[Keys.CUSTOM_RECEIPT_TEMPLATE] = receipt.trim()
        }
    }
}

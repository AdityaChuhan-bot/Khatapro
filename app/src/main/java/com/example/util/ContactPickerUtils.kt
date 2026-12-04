package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract

data class PickedContact(
    val name: String,
    val phone: String
)

/**
 * Zero-permission Android system contact picker utility.
 * Uses Intent.ACTION_PICK on Phone.CONTENT_TYPE which grants a temporary read grant
 * for the single selected contact URI without requesting READ_CONTACTS permission.
 */
object ContactPickerUtils {

    fun buildPickPhoneContactIntent(): Intent {
        return Intent(Intent.ACTION_PICK).apply {
            type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
        }
    }

    fun extractContactFromUri(context: Context, contactUri: Uri): PickedContact? {
        return try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val rawName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val rawNumber = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    val cleanedPhone = cleanPickedPhone(rawNumber)
                    if (rawName.isNotBlank() || cleanedPhone.isNotBlank()) {
                        return PickedContact(
                            name = rawName.ifBlank { cleanedPhone },
                            phone = cleanedPhone
                        )
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun cleanPickedPhone(raw: String): String {
        val compact = raw.filter { it.isDigit() || it == '+' }
        return when {
            compact.startsWith("+91") && compact.length == 13 -> compact.substring(3)
            compact.startsWith("91") && compact.length == 12 -> compact.substring(2)
            compact.startsWith("0") && compact.length == 11 -> compact.substring(1)
            else -> compact
        }
    }
}

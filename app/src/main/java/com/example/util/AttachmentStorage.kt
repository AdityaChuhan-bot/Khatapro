package com.example.util

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * Copies zero-permission Photo Picker selections into app-private internal storage
 * with path confinement so images persist reliably across app restarts.
 */
object AttachmentStorage {

    private const val ATTACHMENTS_DIR = "attachments"

    fun copyUriToInternalStorage(context: Context, sourceUri: Uri, prefix: String = "img"): String? {
        return try {
            val dir = File(context.filesDir, ATTACHMENTS_DIR).apply { mkdirs() }
            val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "img" }
            val fileName = "${safePrefix}_${UUID.randomUUID()}.jpg"
            val destFile = File(dir, fileName)
            // Verify path confinement strictly inside attachments directory
            val canonicalDir = dir.canonicalPath + File.separator
            if (!destFile.canonicalPath.startsWith(canonicalDir)) return null

            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            destFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}

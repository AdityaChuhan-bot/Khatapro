package com.example.util

import android.util.Base64
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic utilities for local PIN verification, backup integrity checksums,
 * and AES-256-GCM authenticated backup encryption.
 */
object CryptoUtils {

    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    const val ENCRYPTED_ENVELOPE_MAGIC = "KHATAPRO_ENC_V1"

    private val secureRandom = SecureRandom()

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Generates a random salt and PBKDF2-HMAC-SHA256 hash for an app PIN.
     * Returns Pair(hashBase64, saltBase64).
     */
    fun hashPin(pin: String): Pair<String, String> {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val derived = deriveKey(pin.toCharArray(), salt)
        return encodeB64(derived) to encodeB64(salt)
    }

    /**
     * Constant-time PIN verification against stored PBKDF2 hash and salt.
     */
    fun verifyPin(pin: String, storedHashBase64: String, storedSaltBase64: String): Boolean {
        if (storedHashBase64.isBlank() || storedSaltBase64.isBlank()) return false
        return try {
            val salt = decodeB64(storedSaltBase64)
            val expected = decodeB64(storedHashBase64)
            val actual = deriveKey(pin.toCharArray(), salt)
            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Encrypts plaintext backup JSON into a versioned AES-256-GCM JSON envelope.
     */
    fun encryptBackupPayload(plainJson: String, passphrase: String): String {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters." }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val keyBytes = deriveKey(passphrase.toCharArray(), salt)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherText = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val envelope = JSONObject().apply {
            put("magic", ENCRYPTED_ENVELOPE_MAGIC)
            put("kdf", "PBKDF2WithHmacSHA256")
            put("iterations", PBKDF2_ITERATIONS)
            put("cipher", "AES/GCM/NoPadding")
            put("salt", encodeB64(salt))
            put("iv", encodeB64(iv))
            put("ciphertext", encodeB64(cipherText))
        }
        return envelope.toString(2)
    }

    /**
     * Decrypts a KHATAPRO_ENC_V1 encrypted JSON envelope using the user's passphrase.
     * Throws SecurityException if passphrase is wrong or ciphertext is tampered.
     */
    fun decryptBackupPayload(envelopeJson: String, passphrase: String): String {
        val obj = JSONObject(envelopeJson)
        val magic = obj.optString("magic", "")
        if (magic != ENCRYPTED_ENVELOPE_MAGIC) {
            throw IllegalArgumentException("Not a valid KhataPro encrypted backup envelope.")
        }
        val iterations = obj.optInt("iterations", PBKDF2_ITERATIONS).coerceIn(10_000, 500_000)
        val salt = decodeB64(obj.getString("salt"))
        val iv = decodeB64(obj.getString("iv"))
        val cipherText = decodeB64(obj.getString("ciphertext"))
        val keyBytes = deriveKey(passphrase.toCharArray(), salt, iterations)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (e: Exception) {
            throw SecurityException("Incorrect backup passphrase or corrupted encrypted file.", e)
        }
    }

    fun isEncryptedEnvelope(text: String): Boolean {
        val trimmed = text.trimStart()
        if (!trimmed.startsWith("{")) return false
        return try {
            JSONObject(trimmed).optString("magic") == ENCRYPTED_ENVELOPE_MAGIC
        } catch (_: Exception) {
            false
        }
    }

    private fun deriveKey(
        chars: CharArray,
        salt: ByteArray,
        iterations: Int = PBKDF2_ITERATIONS
    ): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encodeB64(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decodeB64(str: String): ByteArray =
        Base64.decode(str, Base64.NO_WRAP)
}

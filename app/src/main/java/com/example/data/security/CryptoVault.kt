package com.example.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val ciphertext: String,
    val iv: String
)

object CryptoVault {
    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val TAG_LENGTH_BIT = 128
    private const val IV_LENGTH_BYTE = 12
    private const val ITERATIONS = 10000
    private const val KEY_LENGTH = 256
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "silent_browser_vault_aes256_v2"
    private const val PREFIX_KEYSTORE_V2 = "v2:"
    private const val PREFIX_EPHEMERAL_JVM = "jvm:"

    private val legacySalt = "SILENT_BROWSER_VAULT_SALT_SECURE_AES256".toByteArray(Charsets.UTF_8)
    private val legacySeed = "SILENT_CYBER_MASTER_KEY_V1_2026".toCharArray()

    private val secureRandom = SecureRandom()

    @Volatile
    private var jvmEphemeralKey: SecretKey? = null

    private fun getOrCreateKeyStoreKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)
            val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_LENGTH)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (_: Throwable) {
            null
        }
    }

    private fun getOrCreateJvmFallbackKey(): SecretKey {
        jvmEphemeralKey?.let { return it }
        synchronized(this) {
            jvmEphemeralKey?.let { return it }
            val keyBytes = ByteArray(32)
            secureRandom.nextBytes(keyBytes)
            return SecretKeySpec(keyBytes, "AES").also { jvmEphemeralKey = it }
        }
    }

    private fun getLegacySecretKey(): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(legacySeed, legacySalt, ITERATIONS, KEY_LENGTH)
        val tmp = factory.generateSecret(spec)
        return SecretKeySpec(tmp.encoded, "AES")
    }

    private fun encodeBase64(bytes: ByteArray): String {
        return try {
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Throwable) {
            encodeBase64Pure(bytes)
        }
    }

    private fun decodeBase64(encoded: String): ByteArray {
        return try {
            Base64.decode(encoded, Base64.NO_WRAP)
        } catch (_: Throwable) {
            decodeBase64Pure(encoded)
        }
    }

    private fun encodeBase64Pure(input: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val b1 = if (i + 1 < input.size) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < input.size) input[i + 2].toInt() and 0xFF else 0
            out.append(alphabet[b0 ushr 2])
            out.append(alphabet[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            out.append(if (i + 1 < input.size) alphabet[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
            out.append(if (i + 2 < input.size) alphabet[b2 and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    private fun decodeBase64Pure(input: String): ByteArray {
        val clean = input.trim().replace("\r", "").replace("\n", "")
        if (clean.isEmpty()) return ByteArray(0)
        val out = java.io.ByteArrayOutputStream((clean.length * 3) / 4)
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            if (ch == '=') break
            val value = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '+' -> 62
                '/' -> 63
                else -> continue
            }
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer ushr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    fun encrypt(plaintext: String): EncryptedPayload {
        if (plaintext.isEmpty()) return EncryptedPayload("", "")
        val keystoreKey = getOrCreateKeyStoreKey()
        val (key, prefix) = if (keystoreKey != null) {
            keystoreKey to PREFIX_KEYSTORE_V2
        } else {
            getOrCreateJvmFallbackKey() to PREFIX_EPHEMERAL_JVM
        }

        val cipher = Cipher.getInstance(ALGORITHM)
        val encodedIv: String
        if (keystoreKey != null) {
            // AndroidKeyStore requires Cipher to generate randomized IV when randomizedEncryptionRequired = true
            cipher.init(Cipher.ENCRYPT_MODE, key)
            encodedIv = encodeBase64(cipher.iv)
        } else {
            val iv = ByteArray(IV_LENGTH_BYTE)
            secureRandom.nextBytes(iv)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BIT, iv))
            encodedIv = encodeBase64(iv)
        }

        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ciphertext = prefix + encodeBase64(ciphertext),
            iv = encodedIv
        )
    }

    fun decrypt(ciphertextBase64: String, ivBase64: String): String {
        if (ciphertextBase64.isEmpty() || ivBase64.isEmpty()) return ""
        return try {
            val (key, rawCiphertext) = when {
                ciphertextBase64.startsWith(PREFIX_KEYSTORE_V2) -> {
                    val ksKey = getOrCreateKeyStoreKey() ?: return ""
                    ksKey to ciphertextBase64.removePrefix(PREFIX_KEYSTORE_V2)
                }
                ciphertextBase64.startsWith(PREFIX_EPHEMERAL_JVM) -> {
                    getOrCreateJvmFallbackKey() to ciphertextBase64.removePrefix(PREFIX_EPHEMERAL_JVM)
                }
                else -> {
                    getLegacySecretKey() to ciphertextBase64
                }
            }

            val ciphertext = decodeBase64(rawCiphertext)
            val iv = decodeBase64(ivBase64)

            val cipher = Cipher.getInstance(ALGORITHM)
            val spec = GCMParameterSpec(TAG_LENGTH_BIT, iv)
            cipher.init(Cipher.DECRYPT_MODE, key, spec)

            val decrypted = cipher.doFinal(ciphertext)
            String(decrypted, Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun generateStrongPassword(
        length: Int = 16,
        includeUppercase: Boolean = true,
        includeLowercase: Boolean = true,
        includeDigits: Boolean = true,
        includeSymbols: Boolean = true
    ): String {
        val upper = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        val lower = "abcdefghijklmnopqrstuvwxyz"
        val digits = "0123456789"
        val symbols = "!@#$%^&*()_+-=[]{}|;:,.<>?"

        val charPool = StringBuilder()
        if (includeUppercase) charPool.append(upper)
        if (includeLowercase) charPool.append(lower)
        if (includeDigits) charPool.append(digits)
        if (includeSymbols) charPool.append(symbols)

        if (charPool.isEmpty()) charPool.append(lower)

        val result = StringBuilder(length)
        for (i in 0 until length) {
            val randomIndex = secureRandom.nextInt(charPool.length)
            result.append(charPool[randomIndex])
        }
        return result.toString()
    }

    fun calculateEntropyScore(password: String): Int {
        if (password.isEmpty()) return 0
        var score = 0
        if (password.length >= 8) score += 20
        if (password.length >= 14) score += 25
        if (password.length >= 18) score += 15
        if (password.any { it.isUpperCase() }) score += 10
        if (password.any { it.isLowerCase() }) score += 10
        if (password.any { it.isDigit() }) score += 10
        if (password.any { !it.isLetterOrDigit() }) score += 10
        return score.coerceIn(0, 100)
    }

    fun clearEphemeralSession() {
        synchronized(this) {
            jvmEphemeralKey = null
        }
    }
}

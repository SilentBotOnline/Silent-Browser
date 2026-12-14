package com.example.data.security

import com.example.data.model.Bookmark
import com.example.data.model.BrowserTab
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLDecoder
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class QrSyncRelayState {
    LOCAL_ONLY,
    RELAY_UPLOADING,
    RELAY_ACTIVE,
    RELAY_UNAVAILABLE
}

data class QrSyncPrivacySettings(
    val engineMode: String,
    val searchEngineId: String,
    val adblockEnabled: Boolean,
    val fingerprintShieldEnabled: Boolean,
    val httpsEverywhereEnabled: Boolean,
    val javascriptEnabled: Boolean,
    val thirdPartyCookiesBlocked: Boolean,
    val doNotTrackEnabled: Boolean,
    val antiScamProtectionEnabled: Boolean,
    val shieldedIpEnabled: Boolean,
    val activeRelayLocation: String,
    val cleanStealthMode: Boolean,
    val suggestionsEnabled: Boolean,
    val alwaysIncognito: Boolean,
    val autoPurgeOnTabClosure: Boolean,
    val selectedUserAgent: String
)

data class QrSyncBookmarkItem(
    val title: String,
    val url: String,
    val folder: String,
    val category: String,
    val isPinned: Boolean
)

data class QrSyncTabItem(
    val title: String,
    val url: String,
    val isPinned: Boolean = false
)

data class QrSyncPayload(
    val version: Int = 1,
    val sessionId: String,
    val origin: String = "android",
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val bookmarksIncluded: Boolean,
    val settingsIncluded: Boolean,
    val tabsIncluded: Boolean = false,
    val bookmarks: List<QrSyncBookmarkItem> = emptyList(),
    val privacySettings: QrSyncPrivacySettings? = null,
    val openTabs: List<QrSyncTabItem> = emptyList()
)

data class QrSyncSession(
    val sessionId: String,
    val qrPayload: String,
    val pairingCode: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val bookmarkCount: Int,
    val totalAvailableBookmarks: Int,
    val wasTruncatedForQrCapacity: Boolean,
    val includesBookmarks: Boolean,
    val includesSettings: Boolean,
    val payloadBytes: Int,
    val tabCount: Int = 0,
    val totalAvailableTabs: Int = 0,
    val includesTabs: Boolean = false,
    val expiresAtSec: Long = expiresAtMs / 1000L,
    val saltBase64Url: String = "",
    val ivBase64Url: String = "",
    val ciphertextBase64Url: String = "",
    val relayState: QrSyncRelayState = QrSyncRelayState.LOCAL_ONLY
)

data class QrSyncUriParseResult(
    val sessionId: String,
    val expSec: Long?,
    val saltB64: String?,
    val ivB64: String?,
    val ctB64: String?,
    val isRelayOnly: Boolean
)

/**
 * Ephemeral AES-256-GCM + PBKDF2-HMAC-SHA256 QR transfer bundle generator and verifier.
 * - Uses fresh SecureRandom salt, IV, session ID, and single-session pairing code on every run.
 * - Never embeds the decryption secret inside the QR payload or relay metadata.
 * - Pure-Kotlin RFC 4648 Base64URL implementation ensures Android API 23+ and JVM test compatibility.
 */
object QrSyncManager {

    const val DEFAULT_TTL_SECONDS = 300
    private const val MAX_QR_URI_LENGTH = 1850
    private const val PBKDF2_ITERATIONS = 100_000
    private const val AES_KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val SALT_BYTES = 16
    private const val SESSION_ID_BYTES = 8
    private const val PAIRING_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val BASE64_URL_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private val secureRandom = SecureRandom()

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val payloadAdapter by lazy {
        moshi.adapter(QrSyncPayload::class.java)
    }

    fun filterSyncableTabs(tabs: List<BrowserTab>): List<BrowserTab> {
        return tabs
            .asSequence()
            .filter { !it.isIncognito && !it.isHome }
            .filter { tab ->
                val url = tab.url.trim()
                url.isNotBlank() &&
                    !url.equals("about:blank", ignoreCase = true) &&
                    !url.startsWith("silent://", ignoreCase = true) &&
                    (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true))
            }
            .distinctBy { it.url.trim() }
            .take(25)
            .toList()
    }

    fun generateEncryptedSyncSession(
        bookmarks: List<Bookmark>,
        privacySettings: QrSyncPrivacySettings,
        openTabs: List<BrowserTab> = emptyList(),
        includeBookmarks: Boolean = true,
        includeSettings: Boolean = true,
        includeTabs: Boolean = false,
        ttlSeconds: Int = DEFAULT_TTL_SECONDS,
        nowMs: Long = System.currentTimeMillis()
    ): QrSyncSession {
        require(includeBookmarks || includeSettings || includeTabs) {
            "Select at least bookmarks, privacy settings, or open tabs to sync."
        }
        val safeTtl = ttlSeconds.coerceIn(30, 900)
        val createdAtMs = nowMs
        val expiresAtSec = (createdAtMs / 1000L) + safeTtl.toLong()
        val expiresAtMs = expiresAtSec * 1000L

        val sessionIdBytes = ByteArray(SESSION_ID_BYTES).also { secureRandom.nextBytes(it) }
        val sessionId = base64UrlEncode(sessionIdBytes)

        val pairingCode = generatePairingCode()
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val secretKey = deriveAesKey(pairingCode, salt, sessionId, expiresAtSec)

        val candidateBookmarks = if (includeBookmarks) {
            bookmarks
                .sortedWith(compareByDescending<Bookmark> { it.isPinned }.thenByDescending { it.visitCount })
                .map {
                    QrSyncBookmarkItem(
                        title = it.title.take(80),
                        url = it.url.take(256),
                        folder = it.folder.take(40),
                        category = it.category.take(40),
                        isPinned = it.isPinned
                    )
                }
        } else {
            emptyList()
        }

        val syncableTabs = if (includeTabs) filterSyncableTabs(openTabs) else emptyList()
        val candidateTabs = syncableTabs.map { tab ->
            QrSyncTabItem(
                title = tab.title.ifBlank { tab.url }.take(80),
                url = tab.url.trim().take(256),
                isPinned = false
            )
        }

        // Fit maximum bookmarks and open tabs cleanly inside scannable QR density cap
        var includedBookmarkCount = candidateBookmarks.size
        var includedTabCount = candidateTabs.size
        var encodedUri: String
        var ciphertextB64: String
        var wasTruncated = false

        try {
            while (true) {
                val bookmarkSubset = if (includedBookmarkCount < candidateBookmarks.size) {
                    candidateBookmarks.take(includedBookmarkCount)
                } else {
                    candidateBookmarks
                }
                val tabSubset = if (includedTabCount < candidateTabs.size) {
                    candidateTabs.take(includedTabCount)
                } else {
                    candidateTabs
                }
                val payload = QrSyncPayload(
                    version = 1,
                    sessionId = sessionId,
                    createdAtMs = createdAtMs,
                    expiresAtMs = expiresAtMs,
                    bookmarksIncluded = includeBookmarks,
                    settingsIncluded = includeSettings,
                    tabsIncluded = includeTabs,
                    bookmarks = bookmarkSubset,
                    privacySettings = if (includeSettings) privacySettings else null,
                    openTabs = tabSubset
                )
                val encryptedResult = encryptPayloadToUri(
                    payload = payload,
                    secretKey = secretKey,
                    salt = salt,
                    iv = iv,
                    sessionId = sessionId,
                    expiresAtSec = expiresAtSec
                )
                encodedUri = encryptedResult.first
                ciphertextB64 = encryptedResult.second
                if (encodedUri.length <= MAX_QR_URI_LENGTH || (includedBookmarkCount == 0 && includedTabCount == 0)) {
                    break
                }
                wasTruncated = true
                if (includedBookmarkCount > 0) {
                    includedBookmarkCount = if (includedBookmarkCount > 12) (includedBookmarkCount * 2) / 3 else includedBookmarkCount - 1
                } else if (includedTabCount > 0) {
                    includedTabCount = if (includedTabCount > 6) (includedTabCount * 2) / 3 else includedTabCount - 1
                }
            }
        } finally {
            runCatching { secretKey.encoded?.let { wipeBytes(it) } }
        }

        return QrSyncSession(
            sessionId = sessionId,
            qrPayload = encodedUri,
            pairingCode = pairingCode,
            createdAtMs = createdAtMs,
            expiresAtMs = expiresAtMs,
            bookmarkCount = includedBookmarkCount,
            totalAvailableBookmarks = bookmarks.size,
            wasTruncatedForQrCapacity = wasTruncated,
            includesBookmarks = includeBookmarks,
            includesSettings = includeSettings,
            payloadBytes = encodedUri.toByteArray(Charsets.UTF_8).size,
            tabCount = includedTabCount,
            totalAvailableTabs = syncableTabs.size,
            includesTabs = includeTabs,
            expiresAtSec = expiresAtSec,
            saltBase64Url = base64UrlEncode(salt),
            ivBase64Url = base64UrlEncode(iv),
            ciphertextBase64Url = ciphertextB64,
            relayState = QrSyncRelayState.LOCAL_ONLY
        )
    }

    fun decryptSyncSession(
        qrPayload: String,
        pairingCode: String,
        nowMs: Long = System.currentTimeMillis()
    ): QrSyncPayload {
        val params = parseSyncUri(qrPayload)
        val version = params["v"] ?: throw IllegalArgumentException("Missing QR sync version.")
        require(version == "1") { "Unsupported QR sync protocol version: $version" }

        val sessionId = (params["id"] ?: params["sid"])?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Missing session identifier.")
        val expSec = params["exp"]?.toLongOrNull()
            ?: throw IllegalArgumentException("Missing expiration timestamp.")
        val saltB64 = params["salt"]
            ?: throw IllegalArgumentException("Missing salt parameter.")
        val ivB64 = params["iv"]
            ?: throw IllegalArgumentException("Missing initialization vector.")
        val ctB64 = params["ct"]
            ?: throw IllegalArgumentException("Missing encrypted payload.")

        return decryptEncryptedEnvelope(
            sessionId = sessionId,
            expSec = expSec,
            saltB64 = saltB64,
            ivB64 = ivB64,
            ctB64 = ctB64,
            pairingCode = pairingCode,
            nowMs = nowMs
        )
    }

    fun decryptEncryptedEnvelope(
        sessionId: String,
        expSec: Long,
        saltB64: String,
        ivB64: String,
        ctB64: String,
        pairingCode: String,
        nowMs: Long = System.currentTimeMillis()
    ): QrSyncPayload {
        require(sessionId.isNotBlank()) { "Missing session identifier." }

        val nowSec = nowMs / 1000L
        if (nowSec > expSec) {
            throw IllegalStateException("Temporary QR sync session has expired. Generate a fresh code.")
        }

        val salt = base64UrlDecode(saltB64)
        val iv = base64UrlDecode(ivB64)
        val ciphertext = base64UrlDecode(ctB64)
        if (iv.size != GCM_IV_BYTES || salt.size < 8) {
            throw IllegalArgumentException("Malformed cryptographic envelope parameters.")
        }

        val normalizedCode = normalizePairingCode(pairingCode)
        val secretKey = deriveAesKey(normalizedCode, salt, sessionId, expSec)

        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildAad(sessionId, expSec))

            val decryptedBytes = try {
                cipher.doFinal(ciphertext)
            } catch (ex: GeneralSecurityException) {
                throw GeneralSecurityException("Invalid pairing code or corrupted QR payload.", ex)
            }

            val jsonBytes = if (isGzip(decryptedBytes)) {
                gunzip(decryptedBytes).also { wipeBytes(decryptedBytes) }
            } else {
                decryptedBytes
            }
            val json = try {
                jsonBytes.toString(Charsets.UTF_8)
            } finally {
                wipeBytes(jsonBytes)
            }
            payloadAdapter.fromJson(json)
                ?: throw IllegalStateException("Failed to decode decrypted QR sync payload.")
        } finally {
            runCatching { secretKey.encoded?.let { wipeBytes(it) } }
        }
    }

    fun parseSyncUriMetadata(rawInput: String): QrSyncUriParseResult {
        val trimmed = rawInput.trim()
        require(trimmed.isNotEmpty()) { "Enter or scan a Silent Browser sync QR or session ID." }

        if (!trimmed.contains("://") && !trimmed.contains("?")) {
            // Bare session ID for relay lookup
            return QrSyncUriParseResult(
                sessionId = trimmed,
                expSec = null,
                saltB64 = null,
                ivB64 = null,
                ctB64 = null,
                isRelayOnly = true
            )
        }

        val params = parseSyncUri(trimmed)
        val version = params["v"] ?: "1"
        require(version == "1") { "Unsupported QR sync protocol version: $version" }

        val sessionId = (params["id"] ?: params["sid"])?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Missing session identifier in QR URI.")
        val expSec = params["exp"]?.toLongOrNull()
        val saltB64 = params["salt"]
        val ivB64 = params["iv"]
        val ctB64 = params["ct"]
        val isRelayOnly = ctB64.isNullOrBlank() || saltB64.isNullOrBlank() || ivB64.isNullOrBlank()

        return QrSyncUriParseResult(
            sessionId = sessionId,
            expSec = expSec,
            saltB64 = saltB64,
            ivB64 = ivB64,
            ctB64 = ctB64,
            isRelayOnly = isRelayOnly
        )
    }

    fun generateQrMatrix(content: String): Array<BooleanArray> {
        require(content.isNotBlank()) { "QR content cannot be blank." }
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        return Array(bitMatrix.height) { y ->
            BooleanArray(bitMatrix.width) { x ->
                bitMatrix.get(x, y)
            }
        }
    }

    fun formatPairingCodeInput(raw: String): String {
        val cleaned = raw.uppercase()
            .filter { it in 'A'..'Z' || it in '0'..'9' }
            .take(12)
        return buildString {
            cleaned.forEachIndexed { index, ch ->
                if (index > 0 && index % 4 == 0) append('-')
                append(ch)
            }
        }
    }

    internal fun wipeKeyMaterial(chars: CharArray) {
        chars.fill('\u0000')
    }

    internal fun wipeBytes(bytes: ByteArray) {
        bytes.fill(0)
    }

    private fun encryptPayloadToUri(
        payload: QrSyncPayload,
        secretKey: SecretKeySpec,
        salt: ByteArray,
        iv: ByteArray,
        sessionId: String,
        expiresAtSec: Long
    ): Pair<String, String> {
        val json = payloadAdapter.toJson(payload)
        val rawBytes = json.toByteArray(Charsets.UTF_8)
        val compressed = gzip(rawBytes)
        wipeBytes(rawBytes)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(buildAad(sessionId, expiresAtSec))
        val ciphertext = try {
            cipher.doFinal(compressed)
        } finally {
            wipeBytes(compressed)
        }
        val ctB64 = base64UrlEncode(ciphertext)

        val uri = buildString {
            append("silentbrowser://sync?v=1")
            append("&id=").append(sessionId)
            append("&exp=").append(expiresAtSec)
            append("&salt=").append(base64UrlEncode(salt))
            append("&iv=").append(base64UrlEncode(iv))
            append("&ct=").append(ctB64)
        }
        return uri to ctB64
    }

    private fun deriveAesKey(
        pairingCode: String,
        salt: ByteArray,
        sessionId: String,
        expiresAtSec: Long
    ): SecretKeySpec {
        val normalized = normalizePairingCode(pairingCode)
        val keyMaterial = "$normalized|$sessionId|$expiresAtSec".toCharArray()
        val spec = PBEKeySpec(keyMaterial, salt, PBKDF2_ITERATIONS, AES_KEY_BITS)
        var keyBytes: ByteArray? = null
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
            wipeKeyMaterial(keyMaterial)
            keyBytes?.let { wipeBytes(it) }
        }
    }

    private fun buildAad(sessionId: String, expiresAtSec: Long): ByteArray {
        return "SB_SYNC_V1|$sessionId|$expiresAtSec".toByteArray(Charsets.UTF_8)
    }

    private fun generatePairingCode(): String {
        val raw = CharArray(12) {
            PAIRING_ALPHABET[secureRandom.nextInt(PAIRING_ALPHABET.length)]
        }
        return try {
            "${raw.concatToString(0, 4)}-${raw.concatToString(4, 8)}-${raw.concatToString(8, 12)}"
        } finally {
            wipeKeyMaterial(raw)
        }
    }

    private fun normalizePairingCode(code: String): String {
        return code.trim().uppercase().replace("-", "").replace(" ", "")
    }

    private fun parseSyncUri(uri: String): Map<String, String> {
        val query = when {
            uri.startsWith("silentbrowser://sync?") -> uri.substring("silentbrowser://sync?".length)
            uri.startsWith("https://browser.silentbot.online/") && uri.contains("?") -> {
                URI(uri).rawQuery ?: throw IllegalArgumentException("Missing QR sync query parameters.")
            }
            else -> throw IllegalArgumentException("Unrecognized Silent Browser QR sync URI.")
        }
        val result = linkedMapOf<String, String>()
        query.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                result[key] = value
            }
        }
        return result
    }

    private fun isGzip(bytes: ByteArray): Boolean {
        return bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
    }

    private fun gzip(input: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(input) }
        return bos.toByteArray()
    }

    private fun gunzip(input: ByteArray): ByteArray {
        GZIPInputStream(ByteArrayInputStream(input)).use { gis ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(1024)
            while (true) {
                val read = gis.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    internal fun base64UrlEncode(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val sb = StringBuilder((data.size * 4 + 2) / 3)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0

            sb.append(BASE64_URL_ALPHABET[(b0 ushr 2) and 0x3F])
            sb.append(BASE64_URL_ALPHABET[((b0 shl 4) or (b1 ushr 4)) and 0x3F])
            if (hasB1) {
                sb.append(BASE64_URL_ALPHABET[((b1 shl 2) or (b2 ushr 6)) and 0x3F])
            }
            if (hasB2) {
                sb.append(BASE64_URL_ALPHABET[b2 and 0x3F])
            }
            i += 3
        }
        return sb.toString()
    }

    internal fun base64UrlDecode(encoded: String): ByteArray {
        if (encoded.isEmpty()) return ByteArray(0)
        val clean = encoded.trimEnd('=')
        val out = ByteArrayOutputStream((clean.length * 3) / 4 + 2)
        var buffer = 0
        var bitsCollected = 0
        for (ch in clean) {
            val value = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '-', '+' -> 62
                '_', '/' -> 63
                else -> throw IllegalArgumentException("Invalid Base64URL character.")
            }
            buffer = (buffer shl 6) or value
            bitsCollected += 6
            if (bitsCollected >= 8) {
                bitsCollected -= 8
                out.write((buffer ushr bitsCollected) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}

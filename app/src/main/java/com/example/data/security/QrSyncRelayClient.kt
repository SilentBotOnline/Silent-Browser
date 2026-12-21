package com.example.data.security

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class QrSyncRelayEnvelope(
    val sessionId: String,
    val expSec: Long,
    val saltB64: String,
    val ivB64: String,
    val ctB64: String
)

/**
 * Zero-knowledge ephemeral relay client for encrypted QR Sync bundles.
 * Uploads and retrieves ONLY encrypted ciphertext, salt, IV, and session metadata;
 * pairing codes and plaintext payloads never leave the device.
 */
object QrSyncRelayClient {

    private const val RELAY_ENDPOINT = "https://browser.silentbot.online/api/sync.php"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    fun pushSession(session: QrSyncSession, ttlSeconds: Int): Result<Unit> {
        return runCatching {
            val bodyJson = JSONObject().apply {
                put("action", "push")
                put("sid", session.sessionId)
                put("session_id", session.sessionId)
                put("exp", session.expiresAtSec)
                put("ttl", ttlSeconds.coerceIn(30, 900))
                put("salt", session.saltBase64Url)
                put("iv", session.ivBase64Url)
                put("ciphertext", session.ciphertextBase64Url)
                put("ct", session.ciphertextBase64Url)
                put("origin", "android")
            }

            val request = Request.Builder()
                .url(RELAY_ENDPOINT)
                .header("Accept", "application/json")
                .header("User-Agent", "SilentBrowser-Android/25")
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Relay rejected encrypted session (HTTP ${response.code}).")
                }
                val raw = response.body?.string().orEmpty()
                if (raw.isNotBlank()) {
                    val parsed = JSONObject(raw)
                    if (parsed.has("ok") && !parsed.optBoolean("ok", true)) {
                        throw IllegalStateException(parsed.optString("error", "Relay push failed."))
                    }
                }
            }
        }
    }

    fun pullSession(sessionId: String): Result<QrSyncRelayEnvelope> {
        return runCatching {
            val cleanId = sessionId.trim()
            val bodyJson = JSONObject().apply {
                put("action", "pull")
                put("sid", cleanId)
                put("session_id", cleanId)
            }
            val request = Request.Builder()
                .url(RELAY_ENDPOINT)
                .header("Accept", "application/json")
                .header("User-Agent", "SilentBrowser-Android/25")
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Relay session unavailable or already burned (HTTP ${response.code})."
                    throw IllegalStateException(msg)
                }
                val json = JSONObject(raw)
                if (!json.optBoolean("ok", true)) {
                    throw IllegalStateException(json.optString("error", "Relay session already burned or expired."))
                }
                val data = json.optJSONObject("session") ?: json
                QrSyncRelayEnvelope(
                    sessionId = data.optString("sid", data.optString("session_id", cleanId)).ifBlank { cleanId },
                    expSec = data.optLong("exp", 0L),
                    saltB64 = data.optString("salt", ""),
                    ivB64 = data.optString("iv", ""),
                    ctB64 = data.optString("ciphertext", data.optString("ct", "")).ifBlank { data.optString("ct", "") }
                ).also { env ->
                    require(env.expSec > 0L && env.saltB64.isNotBlank() && env.ivB64.isNotBlank() && env.ctB64.isNotBlank()) {
                        "Incomplete encrypted relay envelope received."
                    }
                }
            }
        }
    }

    fun burnSession(sessionId: String): Result<Unit> {
        return runCatching {
            val safeId = URLEncoder.encode(sessionId.trim(), "UTF-8")
            val request = Request.Builder()
                .url("$RELAY_ENDPOINT?action=burn&sid=$safeId")
                .header("Accept", "application/json")
                .header("User-Agent", "SilentBrowser-Android/25")
                .delete()
                .build()

            client.newCall(request).execute().use { /* Burn best-effort */ }
        }
    }

    fun checkRelayStatus(): Result<Boolean> {
        return runCatching {
            val request = Request.Builder()
                .url("$RELAY_ENDPOINT?action=status")
                .header("Accept", "application/json")
                .header("User-Agent", "SilentBrowser-Android/25")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val raw = response.body?.string().orEmpty()
                JSONObject(raw).optBoolean("ok", false)
            }
        }
    }
}

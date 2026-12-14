package com.example.data.network

import android.content.Context
import com.example.data.security.PermissionOnboardingManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

data class ApiResponse(
    val ok: Boolean,
    val httpCode: Int,
    val body: String = "",
    val json: JSONObject? = null,
    val message: String? = null,
    val usedOfflineFallback: Boolean = false
)

/**
 * Production HTTP/JSON client targeting https://browser.silentbot.online/api.php
 * with automatic exponential-backoff retries, ProxyRoutingManager integration,
 * and network availability pre-checks.
 */
object ApiClient {

    const val DEFAULT_API_ENDPOINT = "https://browser.silentbot.online/api.php"
    private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()

    private fun buildClient(connectTimeoutSec: Long = 10L, readTimeoutSec: Long = 15L): OkHttpClient {
        return ProxyRoutingManager.getClient(
            connectTimeoutSec = connectTimeoutSec,
            readTimeoutSec = readTimeoutSec
        )
    }

    fun buildActionUrl(endpoint: String = DEFAULT_API_ENDPOINT, action: String, queryParams: Map<String, String> = emptyMap()): String {
        val base = endpoint.trim().ifBlank { DEFAULT_API_ENDPOINT }
            .let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
        val separator = if (base.contains("?")) "&" else "?"
        val encodedParams = buildString {
            append("action=").append(java.net.URLEncoder.encode(action, "UTF-8"))
            queryParams.forEach { (k, v) ->
                append("&")
                append(java.net.URLEncoder.encode(k, "UTF-8"))
                append("=")
                append(java.net.URLEncoder.encode(v, "UTF-8"))
            }
        }
        return "$base$separator$encodedParams"
    }

    suspend fun getAction(
        action: String,
        endpoint: String = DEFAULT_API_ENDPOINT,
        bearerToken: String = "",
        queryParams: Map<String, String> = emptyMap(),
        context: Context? = null,
        maxRetries: Int = 2
    ): ApiResponse = executeWithRetry(
        method = "GET",
        action = action,
        endpoint = endpoint,
        bearerToken = bearerToken,
        queryParams = queryParams,
        payload = null,
        context = context,
        maxRetries = maxRetries
    )

    suspend fun postAction(
        action: String,
        payload: JSONObject,
        endpoint: String = DEFAULT_API_ENDPOINT,
        bearerToken: String = "",
        context: Context? = null,
        maxRetries: Int = 1
    ): ApiResponse = executeWithRetry(
        method = "POST",
        action = action,
        endpoint = endpoint,
        bearerToken = bearerToken,
        queryParams = emptyMap(),
        payload = payload,
        context = context,
        maxRetries = maxRetries
    )

    suspend fun checkHealth(
        endpoint: String = DEFAULT_API_ENDPOINT,
        context: Context? = null
    ): ApiResponse = getAction(action = "health", endpoint = endpoint, context = context, maxRetries = 1)

    suspend fun fetchStatus(
        endpoint: String = DEFAULT_API_ENDPOINT,
        context: Context? = null
    ): ApiResponse = getAction(action = "status", endpoint = endpoint, context = context, maxRetries = 1)

    suspend fun fetchReleases(
        channel: String = "stable",
        endpoint: String = DEFAULT_API_ENDPOINT,
        context: Context? = null
    ): ApiResponse = getAction(
        action = "releases",
        endpoint = endpoint,
        queryParams = mapOf("channel" to channel),
        context = context,
        maxRetries = 1
    )

    suspend fun fetchRelays(
        endpoint: String = DEFAULT_API_ENDPOINT,
        context: Context? = null
    ): ApiResponse = getAction(action = "relays", endpoint = endpoint, context = context, maxRetries = 1)

    private suspend fun executeWithRetry(
        method: String,
        action: String,
        endpoint: String,
        bearerToken: String,
        queryParams: Map<String, String>,
        payload: JSONObject?,
        context: Context?,
        maxRetries: Int
    ): ApiResponse = withContext(Dispatchers.IO) {
        if (context != null && !PermissionOnboardingManager.hasNetworkConnectivity(context)) {
            return@withContext ApiResponse(
                ok = false,
                httpCode = 0,
                message = "Offline: Local device storage active.",
                usedOfflineFallback = true
            )
        }

        val targetUrl = buildActionUrl(endpoint, action, queryParams)
        val client = buildClient()
        var lastException: Exception? = null

        for (attempt in 0..maxRetries.coerceAtLeast(0)) {
            try {
                val reqBuilder = Request.Builder()
                    .url(targetUrl)
                    .header("User-Agent", "SilentBrowser-Android/1.0.0")
                    .header("X-Silent-Client", "Android-Native-Production")
                if (bearerToken.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer $bearerToken")
                }
                if (method.equals("POST", ignoreCase = true)) {
                    val bodyStr = payload?.toString() ?: "{}"
                    reqBuilder.post(bodyStr.toRequestBody(JSON_MEDIA_TYPE))
                } else {
                    reqBuilder.get()
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val parsedJson = runCatching { JSONObject(raw) }.getOrNull()
                    val msg = parsedJson?.optString("message")?.takeIf { it.isNotBlank() }
                        ?: parsedJson?.optString("error")?.takeIf { it.isNotBlank() }
                    val isOk = resp.isSuccessful && (parsedJson == null || parsedJson.optBoolean("ok", true))

                    if (resp.code in 500..599 && attempt < maxRetries) {
                        throw IOException("Transient HTTP ${resp.code}")
                    }
                    return@withContext ApiResponse(
                        ok = isOk,
                        httpCode = resp.code,
                        body = raw,
                        json = parsedJson,
                        message = msg ?: if (!isOk) "Request failed (HTTP ${resp.code})" else null,
                        usedOfflineFallback = false
                    )
                }
            } catch (e: Exception) {
                lastException = e
                if (attempt < maxRetries) {
                    delay(250L * (attempt + 1))
                }
            }
        }

        ApiResponse(
            ok = false,
            httpCode = 0,
            message = "Network unavailable (${lastException?.localizedMessage ?: "timeout"}); using local fallback.",
            usedOfflineFallback = true
        )
    }
}

package com.example.data.network

import android.content.SharedPreferences
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.data.security.CryptoVault
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

enum class ProxyMode(val id: String, val label: String) {
    DIRECT("direct", "Direct (No Proxy)"),
    SYSTEM("system", "System Proxy"),
    HTTP("http", "HTTP Proxy"),
    HTTPS("https", "HTTPS Proxy"),
    SOCKS5("socks5", "SOCKS5 Proxy");

    companion object {
        fun fromId(raw: String?): ProxyMode {
            return entries.find { it.id.equals(raw?.trim(), ignoreCase = true) } ?: DIRECT
        }
    }
}

data class ProxySettings(
    val mode: ProxyMode = ProxyMode.DIRECT,
    val host: String = "",
    val port: Int = 8080,
    val username: String = "",
    val password: String = "",
    val bypassList: String = "localhost,127.0.0.1,<local>"
) {
    fun hasValidEndpoint(): Boolean = host.isNotBlank() && port in 1..65535

    val isProxyEnabled: Boolean
        get() = mode != ProxyMode.DIRECT && mode != ProxyMode.SYSTEM && hasValidEndpoint()

    fun endpointLabel(): String {
        return when {
            mode == ProxyMode.SYSTEM -> "System Default Route"
            !isProxyEnabled -> "Direct Route"
            else -> "${mode.id.uppercase()}://${host}:${port}"
        }
    }
}

data class LiveNetworkCheckResult(
    val reachable: Boolean,
    val publicIp: String,
    val tlsProtocol: String,
    val dntHeader: String,
    val secGpcHeader: String,
    val proxyActive: Boolean,
    val proxyMode: ProxyMode,
    val proxyEndpoint: String,
    val latencyMs: Long,
    val country: String? = null,
    val city: String? = null,
    val isp: String? = null,
    val source: String = "",
    val checkedAtUtc: String = "",
    val errorMessage: String? = null
)

object ProxyRoutingManager {

    private const val PREF_PROXY_MODE = "proxy_mode"
    private const val PREF_PROXY_HOST = "proxy_host"
    private const val PREF_PROXY_PORT = "proxy_port"
    private const val PREF_PROXY_USER = "proxy_username"
    private const val PREF_PROXY_PASS_CT = "proxy_password_ct"
    private const val PREF_PROXY_PASS_IV = "proxy_password_iv"
    private const val PREF_PROXY_BYPASS = "proxy_bypass"

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val mapAdapter by lazy {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        moshi.adapter<Map<String, Any?>>(type)
    }

    @Volatile
    var currentSettings: ProxySettings = ProxySettings()
        private set

    @Volatile
    private var cachedClientKey: String = ""

    @Volatile
    private var cachedClient: OkHttpClient = buildClientForSettings(ProxySettings(), 6, 8)

    fun normalizeHost(rawHost: String): String {
        val cleaned = rawHost.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("socks5://")
            .removePrefix("socks://")
            .substringBefore("/")
            .substringBefore("?")
            .trim()
        return if (cleaned.count { it == ':' } == 1) {
            cleaned.substringBefore(":").trim()
        } else {
            cleaned
        }
    }

    fun normalizePort(rawPort: Int, mode: ProxyMode): Int {
        val fallback = if (mode == ProxyMode.SOCKS5) 1080 else 8080
        return if (rawPort in 1..65535) rawPort else fallback
    }

    fun parseBypassRules(rawBypass: String): List<String> {
        return rawBypass.split(",", ";", "\n", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun sanitizeSettings(raw: ProxySettings): ProxySettings {
        val host = normalizeHost(raw.host)
        val port = normalizePort(raw.port, raw.mode)
        val bypass = parseBypassRules(raw.bypassList).joinToString(", ").ifBlank { "localhost, 127.0.0.1" }
        return ProxySettings(
            mode = raw.mode,
            host = host,
            port = port,
            username = raw.username.trim(),
            password = raw.password,
            bypassList = bypass
        )
    }

    fun loadFromPrefs(prefs: SharedPreferences): ProxySettings {
        val mode = ProxyMode.fromId(prefs.getString(PREF_PROXY_MODE, ProxyMode.DIRECT.id))
        val host = prefs.getString(PREF_PROXY_HOST, "") ?: ""
        val port = prefs.getInt(PREF_PROXY_PORT, if (mode == ProxyMode.SOCKS5) 1080 else 8080)
        val user = prefs.getString(PREF_PROXY_USER, "") ?: ""
        val passCt = prefs.getString(PREF_PROXY_PASS_CT, "") ?: ""
        val passIv = prefs.getString(PREF_PROXY_PASS_IV, "") ?: ""
        val decryptedPass = if (passCt.isNotBlank() && passIv.isNotBlank()) {
            CryptoVault.decrypt(passCt, passIv)
        } else {
            ""
        }
        val bypass = prefs.getString(PREF_PROXY_BYPASS, "localhost, 127.0.0.1") ?: "localhost, 127.0.0.1"
        val loaded = sanitizeSettings(
            ProxySettings(
                mode = mode,
                host = host,
                port = port,
                username = user,
                password = decryptedPass,
                bypassList = bypass
            )
        )
        applySettingsInMemory(loaded)
        return loaded
    }

    fun saveAndApply(prefs: SharedPreferences, settings: ProxySettings): Pair<ProxySettings, String> {
        val clean = sanitizeSettings(settings)
        val encryptedPass = if (clean.password.isNotEmpty()) {
            CryptoVault.encrypt(clean.password)
        } else {
            null
        }
        prefs.edit()
            .putString(PREF_PROXY_MODE, clean.mode.id)
            .putString(PREF_PROXY_HOST, clean.host)
            .putInt(PREF_PROXY_PORT, clean.port)
            .putString(PREF_PROXY_USER, clean.username)
            .putString(PREF_PROXY_PASS_CT, encryptedPass?.ciphertext ?: "")
            .putString(PREF_PROXY_PASS_IV, encryptedPass?.iv ?: "")
            .putString(PREF_PROXY_BYPASS, clean.bypassList)
            .apply()

        applySettingsInMemory(clean)
        val (_, webViewNote) = applyWebViewProxyOverride(clean)
        return clean to webViewNote
    }

    internal fun applySettingsInMemory(settings: ProxySettings) {
        val clean = sanitizeSettings(settings)
        currentSettings = clean
        updateGlobalSocksAuthenticator(clean)
        cachedClientKey = ""
    }

    private fun updateGlobalSocksAuthenticator(settings: ProxySettings) {
        try {
            if (settings.isProxyEnabled && settings.mode == ProxyMode.SOCKS5 && settings.username.isNotBlank()) {
                val user = settings.username
                val passChars = settings.password.toCharArray()
                java.net.Authenticator.setDefault(object : java.net.Authenticator() {
                    override fun getPasswordAuthentication(): PasswordAuthentication? {
                        return if (requestorType == RequestorType.PROXY) {
                            PasswordAuthentication(user, passChars)
                        } else {
                            null
                        }
                    }
                })
            } else {
                java.net.Authenticator.setDefault(null)
            }
        } catch (_: Throwable) {
            // Ignore in restricted test sandboxes
        }
    }

    fun getClient(connectTimeoutSec: Long = 6, readTimeoutSec: Long = 8): OkHttpClient {
        val active = currentSettings
        val key = "${active.mode.id}|${active.host}|${active.port}|${active.username}|${active.password.hashCode()}|$connectTimeoutSec|$readTimeoutSec"
        if (key == cachedClientKey) {
            return cachedClient
        }
        val built = buildClientForSettings(active, connectTimeoutSec, readTimeoutSec)
        cachedClientKey = key
        cachedClient = built
        return built
    }

    fun buildClientForSettings(
        settings: ProxySettings,
        connectTimeoutSec: Long = 6,
        readTimeoutSec: Long = 8
    ): OkHttpClient {
        val clean = sanitizeSettings(settings)
        val builder = OkHttpClient.Builder()
            .addInterceptor(NetworkRequestInterceptor)
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)

        when (clean.mode) {
            ProxyMode.DIRECT -> {
                builder.proxy(Proxy.NO_PROXY)
            }
            ProxyMode.SYSTEM -> {
                // Uses JVM/system default ProxySelector
            }
            ProxyMode.HTTP, ProxyMode.HTTPS -> {
                if (clean.hasValidEndpoint()) {
                    builder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(clean.host, clean.port)))
                    if (clean.username.isNotBlank()) {
                        val cred = Credentials.basic(clean.username, clean.password)
                        builder.proxyAuthenticator(Authenticator { _, response ->
                            if (response.request.header("Proxy-Authorization") != null) {
                                null
                            } else {
                                response.request.newBuilder()
                                    .header("Proxy-Authorization", cred)
                                    .build()
                            }
                        })
                    }
                }
            }
            ProxyMode.SOCKS5 -> {
                if (clean.hasValidEndpoint()) {
                    builder.proxy(Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved(clean.host, clean.port)))
                }
            }
        }
        return builder.build()
    }

    fun applyWebViewProxyOverride(settings: ProxySettings = currentSettings): Pair<Boolean, String> {
        val clean = sanitizeSettings(settings)
        return try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                return false to if (clean.isProxyEnabled) {
                    "Applied to OkHttp API traffic; WebView PROXY_OVERRIDE unavailable on this runtime."
                } else {
                    clean.endpointLabel()
                }
            }
            val directExecutor = Executor { runnable -> runnable.run() }
            val controller = ProxyController.getInstance()
            if (clean.mode == ProxyMode.DIRECT || clean.mode == ProxyMode.SYSTEM) {
                controller.clearProxyOverride(directExecutor) {}
                return true to "${clean.endpointLabel()} restored across WebView & OkHttp."
            }
            if (!clean.hasValidEndpoint()) {
                return false to "Enter a valid proxy host and port (1-65535)."
            }

            val proxyRule = when (clean.mode) {
                ProxyMode.HTTP -> "http://${clean.host}:${clean.port}"
                ProxyMode.HTTPS -> "https://${clean.host}:${clean.port}"
                ProxyMode.SOCKS5 -> "socks5://${clean.host}:${clean.port}"
                ProxyMode.DIRECT, ProxyMode.SYSTEM -> ""
            }
            val configBuilder = ProxyConfig.Builder()
                .addProxyRule(proxyRule, ProxyConfig.MATCH_ALL_SCHEMES)
            parseBypassRules(clean.bypassList).forEach { rule ->
                configBuilder.addBypassRule(rule)
            }
            if (
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q &&
                WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE_REVERSE_BYPASS)
            ) {
                configBuilder.setReverseBypassEnabled(false)
            }
            controller.setProxyOverride(configBuilder.build(), directExecutor) {}
            true to "Active ${clean.mode.label} (${clean.host}:${clean.port}) enforced across WebView & OkHttp."
        } catch (t: Throwable) {
            false to "Proxy routing partial (${t.localizedMessage ?: "WebView override unsupported"})."
        }
    }

    suspend fun testIpAndProxyConnection(
        endpointBaseUrl: String = "https://browser.silentbot.online/api.php",
        settings: ProxySettings = currentSettings
    ): LiveNetworkCheckResult = withContext(Dispatchers.IO) {
        val clean = sanitizeSettings(settings)
        val probeClient = buildClientForSettings(clean, connectTimeoutSec = 8, readTimeoutSec = 10)
        val targetBase = endpointBaseUrl.trim().ifBlank { "https://browser.silentbot.online/api.php" }
        val checkUrl = if (targetBase.contains("?")) "$targetBase&action=network_check" else "$targetBase?action=network_check"

        val startMs = System.currentTimeMillis()
        var portalBody: String? = null
        try {
            val req = Request.Builder()
                .url(checkUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "SilentBrowser-Android/4.0")
                .build()

            probeClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    portalBody = resp.body?.string()?.takeIf { it.isNotBlank() }
                }
            }
        } catch (_: Throwable) {
            // Fall through to live public IP endpoints below
        }

        var fallbackIp: String? = null
        var country: String? = null
        var city: String? = null
        var isp: String? = null
        var source = if (portalBody != null) "browser.silentbot.online" else ""

        val egressEndpoints = listOf(
            "https://ipwho.is/" to "ipwho.is",
            "https://ipapi.co/json/" to "ipapi.co",
            "https://api.ipify.org?format=json" to "ipify.org"
        )

        for ((geoUrl, geoSource) in egressEndpoints) {
            try {
                val geoReq = Request.Builder()
                    .url(geoUrl)
                    .header("Accept", "application/json")
                    .build()
                probeClient.newCall(geoReq).execute().use { geoResp ->
                    if (geoResp.isSuccessful) {
                        val geoBody = geoResp.body?.string().orEmpty()
                        val geoMap = mapAdapter.fromJson(geoBody)
                        if (geoMap != null && (geoMap["success"] as? Boolean) != false) {
                            val parsedIp = (geoMap["ip"] as? String)?.trim()?.takeIf { it.isNotBlank() }
                            if (parsedIp != null) {
                                fallbackIp = parsedIp
                                country = ((geoMap["country_name"] as? String)
                                    ?: (geoMap["country"] as? String))
                                    ?.trim()
                                    ?.takeIf { it.isNotBlank() }
                                city = (geoMap["city"] as? String)?.trim()?.takeIf { it.isNotBlank() }
                                val connMap = geoMap["connection"] as? Map<*, *>
                                isp = ((connMap?.get("isp") as? String)
                                    ?: (connMap?.get("org") as? String)
                                    ?: (geoMap["org"] as? String))
                                    ?.trim()
                                    ?.takeIf { it.isNotBlank() }
                                if (source.isBlank()) {
                                    source = geoSource
                                }
                                break
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                // Try next live endpoint
            }
        }

        val latency = System.currentTimeMillis() - startMs
        if (portalBody != null) {
            return@withContext parseNetworkCheckJson(
                bodyString = portalBody!!,
                settings = clean,
                latencyMs = latency,
                country = country,
                city = city,
                isp = isp,
                source = source
            )
        }

        if (fallbackIp != null) {
            return@withContext LiveNetworkCheckResult(
                reachable = true,
                publicIp = fallbackIp!!,
                tlsProtocol = "TLS / HTTPS Active",
                dntHeader = if (NetworkRequestInterceptor.isDntEnabled) "1" else "0",
                secGpcHeader = if (NetworkRequestInterceptor.isDntEnabled) "1" else "0",
                proxyActive = clean.isProxyEnabled,
                proxyMode = clean.mode,
                proxyEndpoint = clean.endpointLabel(),
                latencyMs = latency,
                country = country,
                city = city,
                isp = isp,
                source = source,
                checkedAtUtc = "",
                errorMessage = null
            )
        }

        LiveNetworkCheckResult(
            reachable = false,
            publicIp = "Unreachable",
            tlsProtocol = "None",
            dntHeader = if (NetworkRequestInterceptor.isDntEnabled) "1 (local)" else "0",
            secGpcHeader = if (NetworkRequestInterceptor.isDntEnabled) "1 (local)" else "0",
            proxyActive = clean.isProxyEnabled,
            proxyMode = clean.mode,
            proxyEndpoint = clean.endpointLabel(),
            latencyMs = latency,
            source = "none",
            errorMessage = "Failed to verify egress IP through active proxy/network."
        )
    }

    internal fun parseNetworkCheckJson(
        bodyString: String,
        settings: ProxySettings,
        latencyMs: Long,
        country: String? = null,
        isp: String? = null,
        city: String? = null,
        source: String = "browser.silentbot.online"
    ): LiveNetworkCheckResult {
        val json = mapAdapter.fromJson(bodyString) ?: emptyMap()
        fun str(key: String, map: Map<*, *> = json): String =
            (map[key] as? String)?.trim()?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()

        val ip = str("detected_ip")
            .ifBlank { str("client_ip") }
            .ifBlank { str("ip").ifBlank { "Unknown" } }
        val tls = when (val tlsActive = json["tls_active"] as? Boolean) {
            true -> "TLS / HTTPS Active"
            false -> "HTTP Plaintext"
            null -> str("tls").ifBlank { "TLS" }
        }
        val utc = str("server_time_utc")
        val headersMap = json["headers"] as? Map<*, *> ?: emptyMap<String, Any?>()
        val rawDnt = str("dnt", headersMap)
            .ifBlank { str("DNT", headersMap) }
            .ifBlank { str("dnt") }
        val dnt = when {
            rawDnt.isNotBlank() -> rawDnt
            json["dnt_header"] is Boolean -> if (json["dnt_header"] == true) "1" else "0"
            else -> "unset"
        }
        val rawGpc = str("sec_gpc", headersMap)
            .ifBlank { str("Sec-GPC", headersMap) }
            .ifBlank { str("sec_gpc") }
        val gpc = when {
            rawGpc.isNotBlank() -> rawGpc
            json["gpc_header"] is Boolean -> if (json["gpc_header"] == true) "1" else "0"
            else -> "unset"
        }

        return LiveNetworkCheckResult(
            reachable = true,
            publicIp = ip,
            tlsProtocol = tls,
            dntHeader = dnt,
            secGpcHeader = gpc,
            proxyActive = settings.isProxyEnabled,
            proxyMode = settings.mode,
            proxyEndpoint = settings.endpointLabel(),
            latencyMs = latencyMs,
            country = country,
            city = city,
            isp = isp,
            source = source,
            checkedAtUtc = utc,
            errorMessage = null
        )
    }
}

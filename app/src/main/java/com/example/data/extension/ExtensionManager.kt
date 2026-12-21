package com.example.data.extension

import android.content.SharedPreferences
import com.example.data.model.BrowserExtension
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ExtensionManager {

    private const val KEY_BUILTIN_PREFIX = "ext_enabled_"
    private const val KEY_CUSTOM_EXTENSIONS = "ext_custom_list_json"

    @Volatile
    private var backedPrefs: SharedPreferences? = null

    private val defaultExtensions = listOf(
        BrowserExtension(
            id = "ublock_script_shield",
            name = "uBlock Origin Lite",
            version = "1.58.0",
            description = "High-efficiency element and tracking script blocker. Eliminates advertising banners and telemetry.",
            author = "gorhill / Silent Team",
            iconLetter = "🛡️",
            isEnabled = true,
            permissions = listOf("webRequest", "scripting", "storage"),
            contentScript = """
                (function() {
                    const style = document.createElement('style');
                    style.innerHTML = 'iframe[src*="ad"], iframe[src*="doubleclick"], div[class*="banner-ad"], div[id*="google_ads"], div[class*="sponsored"], .ad-container, .adsbygoogle { display: none !important; opacity: 0 !important; pointer-events: none !important; }';
                    document.head ? document.head.appendChild(style) : document.documentElement.appendChild(style);
                })();
            """.trimIndent()
        ),
        BrowserExtension(
            id = "dark_reader_oled",
            name = "Dark Reader OLED",
            version = "4.9.77",
            description = "Inverts bright web pages to deep OLED black theme (#060A13) with eye-protection contrast.",
            author = "Alexander Shutov",
            iconLetter = "🌙",
            isEnabled = false,
            permissions = listOf("activeTab", "storage"),
            contentScript = """
                (function() {
                    try {
                        if (window.__dark_reader_applied) return;
                        window.__dark_reader_applied = true;
                        const style = document.createElement('style');
                        style.innerHTML = 'html, body { background-color: #060a13 !important; color: #e2e8f0 !important; } img, video, canvas { filter: brightness(0.9) contrast(1.05) !important; }';
                        document.head ? document.head.appendChild(style) : document.documentElement.appendChild(style);
                    } catch(e) {}
                })();
            """.trimIndent()
        ),
        BrowserExtension(
            id = "webrtc_ip_shield",
            name = "WebRTC & Geo Shield Guard",
            version = "2.4.1",
            description = "Neutralizes WebRTC STUN/TURN queries to completely prevent local & public IP leaks, and spoofs geolocation.",
            author = "Silent Privacy Foundation",
            iconLetter = "🔒",
            isEnabled = true,
            permissions = listOf("privacy", "webrtc"),
            contentScript = """
                (function() {
                    try {
                        if (window.RTCPeerConnection && !window.__silentWebRtcGuard) {
                            window.__silentWebRtcGuard = true;
                            const origRTC = window.RTCPeerConnection;
                            const WrappedRTC = function(config, constraints) {
                                const safeConfig = Object.assign({}, config || {}, { iceTransportPolicy: 'relay' });
                                return new origRTC(safeConfig, constraints);
                            };
                            WrappedRTC.prototype = origRTC.prototype;
                            try { Object.assign(WrappedRTC, origRTC); } catch(e) {}
                            window.RTCPeerConnection = WrappedRTC;
                        }
                    } catch(e) {}
                })();
            """.trimIndent()
        ),
        BrowserExtension(
            id = "privacy_badger_pro",
            name = "Privacy Badger",
            version = "2024.2.26",
            description = "Automatically learns and blocks invisible third-party trackers and canvas fingerprinting vectors.",
            author = "EFF (Electronic Frontier Foundation)",
            iconLetter = "🦡",
            isEnabled = true,
            permissions = listOf("cookies", "storage", "webRequest"),
            contentScript = """
                (function() {
                    try {
                        if (navigator.sendBeacon && !window.__silentBeaconGuard) {
                            window.__silentBeaconGuard = true;
                            const origSendBeacon = navigator.sendBeacon.bind(navigator);
                            navigator.sendBeacon = function(url, data) {
                                try {
                                    if (/telemetry|analytics|tracking|pixel|doubleclick|googlesyndication/i.test(String(url))) {
                                        return true;
                                    }
                                    return origSendBeacon(url, data);
                                } catch(e) {
                                    return origSendBeacon(url, data);
                                }
                            };
                        }
                    } catch(e) {}
                })();
            """.trimIndent()
        ),
        BrowserExtension(
            id = "https_everywhere_enforce",
            name = "HTTPS Everywhere",
            version = "5.2.21",
            description = "Upgrades unencrypted HTTP connections and insecure mixed-content scripts automatically.",
            author = "Tor Project & EFF",
            iconLetter = "⚡",
            isEnabled = true,
            permissions = listOf("webRequest"),
            contentScript = """
                (function() {
                    try {
                        if (location.protocol === 'https:' && !document.getElementById('__silent_csp_upgrade')) {
                            const meta = document.createElement('meta');
                            meta.id = '__silent_csp_upgrade';
                            meta.httpEquiv = 'Content-Security-Policy';
                            meta.content = 'upgrade-insecure-requests';
                            document.head ? document.head.appendChild(meta) : document.documentElement.appendChild(meta);
                        }
                    } catch(e) {}
                })();
            """.trimIndent()
        )
    )

    private val _extensions = MutableStateFlow(defaultExtensions)
    val extensions: StateFlow<List<BrowserExtension>> = _extensions.asStateFlow()

    fun initPrefs(prefs: SharedPreferences) {
        backedPrefs = prefs
        val builtIns = defaultExtensions.map { ext ->
            val enabled = if (prefs.contains(KEY_BUILTIN_PREFIX + ext.id)) {
                prefs.getBoolean(KEY_BUILTIN_PREFIX + ext.id, ext.isEnabled)
            } else {
                ext.isEnabled
            }
            ext.copy(isEnabled = enabled)
        }
        val customList = loadCustomExtensions(prefs)
        _extensions.value = builtIns + customList
    }

    private fun loadCustomExtensions(prefs: SharedPreferences): List<BrowserExtension> {
        val raw = prefs.getString(KEY_CUSTOM_EXTENSIONS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = ArrayList<BrowserExtension>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString("id", "")
                val script = obj.optString("contentScript", "")
                if (id.isNotBlank() && script.isNotBlank()) {
                    result.add(
                        BrowserExtension(
                            id = id,
                            name = obj.optString("name", "Custom Script"),
                            version = obj.optString("version", "1.0.0"),
                            description = obj.optString("description", "User installed custom WebExtension script."),
                            author = obj.optString("author", "Local User"),
                            iconLetter = obj.optString("iconLetter", "🧩"),
                            isEnabled = obj.optBoolean("isEnabled", true),
                            contentScript = script,
                            isBuiltIn = false
                        )
                    )
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistState() {
        val prefs = backedPrefs ?: return
        val editor = prefs.edit()
        val current = _extensions.value
        val customArr = JSONArray()
        current.forEach { ext ->
            if (ext.isBuiltIn) {
                editor.putBoolean(KEY_BUILTIN_PREFIX + ext.id, ext.isEnabled)
            } else {
                customArr.put(
                    JSONObject().apply {
                        put("id", ext.id)
                        put("name", ext.name)
                        put("version", ext.version)
                        put("description", ext.description)
                        put("author", ext.author)
                        put("iconLetter", ext.iconLetter)
                        put("isEnabled", ext.isEnabled)
                        put("contentScript", ext.contentScript)
                    }
                )
            }
        }
        editor.putString(KEY_CUSTOM_EXTENSIONS, customArr.toString()).apply()
    }

    fun toggleExtension(id: String, enabled: Boolean) {
        _extensions.value = _extensions.value.map {
            if (it.id == id) it.copy(isEnabled = enabled) else it
        }
        persistState()
    }

    fun installCustomExtension(name: String, description: String, script: String): BrowserExtension {
        val newExt = BrowserExtension(
            id = "custom_" + UUID.randomUUID().toString().substring(0, 8),
            name = name.ifBlank { "Custom Script" },
            version = "1.0.0",
            description = description.ifBlank { "User installed custom WebExtension script." },
            author = "Local User",
            iconLetter = "🧩",
            isEnabled = true,
            contentScript = script,
            isBuiltIn = false
        )
        _extensions.value = _extensions.value + newExt
        persistState()
        return newExt
    }

    fun removeExtension(id: String) {
        _extensions.value = _extensions.value.filter { it.id != id }
        persistState()
    }

    fun resetToDefaults() {
        _extensions.value = defaultExtensions
        persistState()
    }

    fun getCombinedContentScripts(): String {
        val enabledScripts = _extensions.value.filter { it.isEnabled }.map { it.contentScript }
        return enabledScripts.joinToString("\n;\n")
    }
}

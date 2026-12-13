package com.example.model

data class BrowserIdentityState(
    val activeProfileId: SpoofProfileId = SpoofProfileId.DEFAULT_ANDROID,
    val rotationMode: RotationMode = RotationMode.SENSOR_AUTO,
    val lockRotationOnApply: Boolean = false,
    val storagePath: String = "",
    val customUserAgent: String = ""
)

enum class SpoofProfileId(val storageKey: String) {
    TOR_BROWSER_SPOOFED("tor_browser_spoofed"),
    DESKTOP_LINUX("desktop_linux"),
    DESKTOP_WINDOWS("desktop_windows"),
    DESKTOP_MACOS("desktop_macos"),
    IPHONE_SAFARI("iphone_safari"),
    ANDROID_GALAXY("android_galaxy"),
    DEFAULT_ANDROID("default_android"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): SpoofProfileId =
            entries.firstOrNull { it.storageKey == key } ?: DEFAULT_ANDROID

        fun fromTitle(title: String?): SpoofProfileId = when (title?.trim()) {
            "Tor Browser (Spoofed)" -> TOR_BROWSER_SPOOFED
            "Desktop Linux" -> DESKTOP_LINUX
            "Desktop Windows" -> DESKTOP_WINDOWS
            "Desktop macOS" -> DESKTOP_MACOS
            "iPhone Safari" -> IPHONE_SAFARI
            "Android Galaxy S24" -> ANDROID_GALAXY
            "Default Android" -> DEFAULT_ANDROID
            "Custom User-Agent" -> CUSTOM
            else -> entries.firstOrNull { it.storageKey.equals(title?.trim(), ignoreCase = true) }
                ?: DEFAULT_ANDROID
        }
    }
}

enum class RotationMode(val storageKey: String, val label: String) {
    SENSOR_AUTO("sensor_auto", "Global Rotate"),
    PORTRAIT_LOCK("portrait_lock", "Portrait"),
    LANDSCAPE_LOCK("landscape_lock", "Landscape"),
    FOLLOW_PROFILE("follow_profile", "Profile")
}

data class SpoofProfileConfig(
    val id: SpoofProfileId,
    val title: String,
    val subtitle: String,
    val userAgent: String,
    val preferredRotation: RotationMode,
    val isTorSpoof: Boolean = false
)

object SpoofProfileCatalog {
    const val DEFAULT_ANDROID_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    const val IPHONE_SAFARI_USER_AGENT =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"

    const val DESKTOP_SAFARI_USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15"

    const val DEFAULT_CUSTOM_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    val profiles: List<SpoofProfileConfig> = listOf(
        SpoofProfileConfig(
            id = SpoofProfileId.DEFAULT_ANDROID,
            title = "Default Android",
            subtitle = "Default Android 15 (Pixel 9 Pro) Chrome 131 Mobile identity",
            userAgent = DEFAULT_ANDROID_USER_AGENT,
            preferredRotation = RotationMode.SENSOR_AUTO
        ),
        SpoofProfileConfig(
            id = SpoofProfileId.ANDROID_GALAXY,
            title = "Android Galaxy S24",
            subtitle = "Android 14 Samsung S24 Ultra Chrome 130 Mobile identity",
            userAgent = "Mozilla/5.0 (Linux; Android 14; SM-S928U) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36",
            preferredRotation = RotationMode.SENSOR_AUTO
        ),
        SpoofProfileConfig(
            id = SpoofProfileId.IPHONE_SAFARI,
            title = "iPhone Safari",
            subtitle = "Apple iOS 18.1 Safari Engine, Bottom Capsule Bar, Reader Mode & ITP",
            userAgent = IPHONE_SAFARI_USER_AGENT,
            preferredRotation = RotationMode.PORTRAIT_LOCK
        ),
        SpoofProfileConfig(
            id = SpoofProfileId.DESKTOP_WINDOWS,
            title = "Desktop Windows",
            subtitle = "Windows 11 Workstation · Chrome 131 Desktop",
            userAgent = DEFAULT_CUSTOM_USER_AGENT,
            preferredRotation = RotationMode.LANDSCAPE_LOCK
        ),
        SpoofProfileConfig(
            id = SpoofProfileId.DESKTOP_MACOS,
            title = "Desktop macOS",
            subtitle = "macOS Sequoia · Apple Silicon Safari 18.1",
            userAgent = DESKTOP_SAFARI_USER_AGENT,
            preferredRotation = RotationMode.LANDSCAPE_LOCK
        ),
        SpoofProfileConfig(
            id = SpoofProfileId.DESKTOP_LINUX,
            title = "Desktop Linux",
            subtitle = "Appears as Ubuntu Desktop Firefox 120.0",
            userAgent = "Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0",
            preferredRotation = RotationMode.LANDSCAPE_LOCK
        ),
        SpoofProfileConfig(
            id = SpoofProfileId.TOR_BROWSER_SPOOFED,
            title = "Tor Browser (Spoofed)",
            subtitle = "Disguises browser as Tor Browser Bundle (Windows / Firefox ESR)",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0",
            preferredRotation = RotationMode.PORTRAIT_LOCK,
            isTorSpoof = true
        ),
        SpoofProfileConfig(
            id = SpoofProfileId.CUSTOM,
            title = "Custom User-Agent",
            subtitle = "Supply a custom HTTP User-Agent string",
            userAgent = DEFAULT_CUSTOM_USER_AGENT,
            preferredRotation = RotationMode.SENSOR_AUTO
        )
    )

    fun byId(id: SpoofProfileId): SpoofProfileConfig =
        profiles.firstOrNull { it.id == id } ?: profiles.first { it.id == SpoofProfileId.DEFAULT_ANDROID }
}

object SafariEngineScripts {
    fun buildSafariShimScript(isDesktopMode: Boolean = false): String {
        val platformVal = if (isDesktopMode) "MacIntel" else "iPhone"
        val touchPoints = if (isDesktopMode) 0 else 5
        val uaVal = if (isDesktopMode) {
            SpoofProfileCatalog.DESKTOP_SAFARI_USER_AGENT
        } else {
            SpoofProfileCatalog.IPHONE_SAFARI_USER_AGENT
        }
        return """
            (function() {
                try {
                    const defineProp = function(obj, prop, getterFn) {
                        try {
                            Object.defineProperty(obj, prop, {
                                get: getterFn,
                                configurable: true
                            });
                        } catch (e) {}
                    };
                    defineProp(navigator, 'platform', function() { return '$platformVal'; });
                    defineProp(navigator, 'vendor', function() { return 'Apple Computer, Inc.'; });
                    defineProp(navigator, 'maxTouchPoints', function() { return $touchPoints; });
                    defineProp(navigator, 'userAgentData', function() { return undefined; });
                    defineProp(navigator, 'userAgent', function() { return '$uaVal'; });
                    defineProp(navigator, 'appVersion', function() { return '${uaVal.removePrefix("Mozilla/")}'; });
                    defineProp(navigator, 'standalone', function() { return false; });
                    if (!window.safari) {
                        try {
                            Object.defineProperty(window, 'safari', {
                                value: { pushNotification: { permission: function() { return 'default'; } } },
                                configurable: true
                            });
                        } catch (e) { window.safari = { pushNotification: {} }; }
                    }
                    ${if (!isDesktopMode) "if (!('ontouchstart' in window)) { try { window.ontouchstart = null; } catch(e) {} }" else ""}
                } catch (err) {}
            })();
        """.trimIndent()
    }

    fun buildReaderModeScript(
        enable: Boolean,
        fontSizePx: Int = 18,
        themeKey: String = "light"
    ): String {
        if (!enable) {
            return """
                (function() {
                    try {
                        var el = document.getElementById('__silent_safari_reader_overlay');
                        if (el) el.remove();
                        if (document.documentElement) document.documentElement.style.overflow = '';
                    } catch (e) {}
                })();
            """.trimIndent()
        }
        val (bgHex, fgHex, mutedHex, borderHex) = when (themeKey.lowercase()) {
            "sepia" -> listOf("#FBF0D9", "#3B2F23", "#6E5A47", "#E2D1B3")
            "dark" -> listOf("#121214", "#EDEDEF", "#A1A1AA", "#2C2C30")
            else -> listOf("#FFFFFF", "#171717", "#52525B", "#E4E4E7")
        }
        val safeFontSize = fontSizePx.coerceIn(14, 28)
        return """
            (function() {
                try {
                    var existing = document.getElementById('__silent_safari_reader_overlay');
                    if (existing) {
                        existing.style.background = '$bgHex';
                        existing.style.color = '$fgHex';
                        var bodyNode = existing.querySelector('#__silent_safari_reader_body');
                        if (bodyNode) bodyNode.style.fontSize = '${safeFontSize}px';
                        return;
                    }
                    var root = document.querySelector('article') ||
                        document.querySelector('[role="main"]') ||
                        document.querySelector('main') ||
                        document.body;
                    var titleText = (document.querySelector('h1') && document.querySelector('h1').innerText) || document.title || 'Reader View';
                    var blocks = [];
                    if (root) {
                        var nodes = root.querySelectorAll('h1, h2, h3, p, blockquote, li');
                        for (var i = 0; i < nodes.length && blocks.length < 180; i++) {
                            var txt = (nodes[i].innerText || '').trim();
                            if (txt.length > 24 || nodes[i].tagName.indexOf('H') === 0) {
                                var tag = nodes[i].tagName.toLowerCase();
                                var node = document.createElement(tag === 'li' ? 'p' : tag);
                                node.textContent = txt;
                                node.style.margin = '0 0 14px 0';
                                if (tag === 'h1' || tag === 'h2' || tag === 'h3') {
                                    node.style.fontWeight = '700';
                                    node.style.lineHeight = '1.3';
                                    node.style.marginTop = '20px';
                                }
                                blocks.push(node);
                            }
                        }
                    }
                    var overlay = document.createElement('div');
                    overlay.id = '__silent_safari_reader_overlay';
                    overlay.style.cssText = 'position:fixed;inset:0;z-index:2147483647;overflow-y:auto;padding:24px 18px 96px 18px;background:$bgHex;color:$fgHex;font-family:-apple-system,BlinkMacSystemFont,Georgia,serif;';
                    var container = document.createElement('div');
                    container.style.cssText = 'max-width:680px;margin:0 auto;';
                    var badge = document.createElement('div');
                    badge.textContent = 'SAFARI READER VIEW · ' + (location.hostname || 'PAGE').toUpperCase();
                    badge.style.cssText = 'font-family:-apple-system,sans-serif;font-size:11px;font-weight:700;letter-spacing:0.06em;color:$mutedHex;margin-bottom:10px;';
                    var heading = document.createElement('h1');
                    heading.textContent = titleText;
                    heading.style.cssText = 'font-size:26px;line-height:1.25;font-weight:800;margin:0 0 16px 0;padding-bottom:12px;border-bottom:1px solid $borderHex;';
                    var body = document.createElement('div');
                    body.id = '__silent_safari_reader_body';
                    body.style.cssText = 'font-size:${safeFontSize}px;line-height:1.68;';
                    if (blocks.length === 0) {
                        var fallbackP = document.createElement('p');
                        fallbackP.textContent = (document.body && document.body.innerText ? document.body.innerText.slice(0, 6000) : 'No extractable article body detected on this page.');
                        body.appendChild(fallbackP);
                    } else {
                        blocks.forEach(function(b) { body.appendChild(b); });
                    }
                    container.appendChild(badge);
                    container.appendChild(heading);
                    container.appendChild(body);
                    overlay.appendChild(container);
                    document.body.appendChild(overlay);
                } catch (e) {}
            })();
        """.trimIndent()
    }
}

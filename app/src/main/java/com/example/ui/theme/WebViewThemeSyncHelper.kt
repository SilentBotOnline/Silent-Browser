package com.example.ui.theme

import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

enum class SilentThemeMode(
    val key: String,
    val isDark: Boolean,
    val surfaceHex: String,
    val surfaceColorInt: Int
) {
    WHITE("white", false, "#FFFFFF", 0xFFFFFFFF.toInt()),
    BLACK("black", true, "#000000", 0xFF000000.toInt()),
    MIDNIGHT("midnight", true, "#0B1120", 0xFF0B1120.toInt());

    companion object {
        fun fromKey(key: String?): SilentThemeMode = when (key?.trim()?.lowercase()) {
            "white", "light" -> WHITE
            "black", "dark", "obsidian_mint" -> BLACK
            "midnight", "quantum_violet" -> MIDNIGHT
            else -> entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: MIDNIGHT
        }

        fun fromPreset(preset: AppThemePreset): SilentThemeMode = when (preset.mode) {
            BrowserThemeMode.WHITE -> WHITE
            BrowserThemeMode.BLACK -> BLACK
            BrowserThemeMode.MIDNIGHT -> MIDNIGHT
        }
    }
}

object WebViewThemeSyncHelper {

    /**
     * Applies native surface color, AndroidX WebView darkening, and CSS color-scheme
     * so every search page and website matches the user's selected theme without white flashes.
     */
    fun applyTheme(webView: WebView, theme: SilentThemeMode) {
        try {
            // 1. Prevent initial white flash before first paint
            webView.setBackgroundColor(theme.surfaceColorInt)

            val settings = webView.settings

            // 2. Modern AndroidX Algorithmic Darkening (Android 10+ / WebView 105+)
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, theme.isDark)
            }

            // 3. Legacy Force Dark fallback for older WebView runtimes
            @Suppress("DEPRECATION")
            if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                WebSettingsCompat.setForceDark(
                    settings,
                    if (theme.isDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
                )
            }

            // 4. Synchronize active DOM color-scheme immediately
            injectColorSchemeCss(webView, theme)
        } catch (_: Throwable) {
            // Ignore if WebView renderer is tearing down or being replaced
        }
    }

    /**
     * Call inside WebViewClient.onPageCommitVisible() and onPageFinished()
     * to align native form controls, scrollbars, and unstyled pages with the active theme.
     */
    fun injectColorSchemeCss(webView: WebView, theme: SilentThemeMode) {
        val scheme = if (theme.isDark) "dark" else "light"
        val fallbackBg = theme.surfaceHex
        val fallbackText = if (theme.isDark) "#F8FAFC" else "#0F172A"

        val js = """
            (function() {
                try {
                    document.documentElement.style.colorScheme = '$scheme';
                    var styleId = 'silent-browser-theme-sync';
                    var styleEl = document.getElementById(styleId);
                    if (!styleEl) {
                        styleEl = document.createElement('style');
                        styleEl.id = styleId;
                        (document.head || document.documentElement).appendChild(styleEl);
                    }
                    styleEl.textContent = ':root { color-scheme: $scheme; }';
                    if (document.body) {
                        var computedBg = window.getComputedStyle(document.body).backgroundColor;
                        if (!computedBg || computedBg === 'rgba(0, 0, 0, 0)' || computedBg === 'transparent') {
                            document.body.style.backgroundColor = '$fallbackBg';
                            document.body.style.color = '$fallbackText';
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()

        try {
            webView.evaluateJavascript(js, null)
        } catch (_: Throwable) {
            // Ignore if WebView renderer has exited or been destroyed
        }
    }
}

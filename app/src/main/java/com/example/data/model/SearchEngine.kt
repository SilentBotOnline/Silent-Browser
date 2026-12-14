package com.example.data.model

data class SilentSearchRoute(
    val targetUrl: String,
    val resolvedEngine: SearchEngine,
    val routedViaSilentSearch: Boolean,
    val isDirectUrl: Boolean = false
)

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val queryUrl: String,
    val iconLetter: String,
    val brandColorHex: Long,
    val isStealthPrivate: Boolean = false
) {
    SILENT(
        id = "silent",
        displayName = "Silent Browser",
        queryUrl = "https://duckduckgo.com/?q=%s&kae=d&kp=-1",
        iconLetter = "⚡",
        brandColorHex = 0xFF0284C7,
        isStealthPrivate = true
    ),
    DUCKDUCKGO(
        id = "duckduckgo",
        displayName = "DuckDuckGo",
        queryUrl = "https://duckduckgo.com/?q=%s",
        iconLetter = "🦆",
        brandColorHex = 0xFFDE5833
    ),
    BRAVE(
        id = "brave",
        displayName = "Brave Search",
        queryUrl = "https://search.brave.com/search?q=%s",
        iconLetter = "🦁",
        brandColorHex = 0xFFFF5500
    ),
    STARTPAGE(
        id = "startpage",
        displayName = "Startpage",
        queryUrl = "https://www.startpage.com/sp/search?query=%s",
        iconLetter = "SP",
        brandColorHex = 0xFF0052CC
    ),
    GOOGLE(
        id = "google",
        displayName = "Google",
        queryUrl = "https://www.google.com/search?q=%s",
        iconLetter = "G",
        brandColorHex = 0xFF4285F4
    ),
    YAHOO(
        id = "yahoo",
        displayName = "Yahoo Search",
        queryUrl = "https://search.yahoo.com/search?p=%s",
        iconLetter = "Y!",
        brandColorHex = 0xFF720E9E
    ),
    BING(
        id = "bing",
        displayName = "Microsoft Edge",
        queryUrl = "https://www.bing.com/search?q=%s&form=EDGE",
        iconLetter = "B",
        brandColorHex = 0xFF008373
    ),
    ECOSIA(
        id = "ecosia",
        displayName = "Ecosia",
        queryUrl = "https://www.ecosia.org/search?q=%s",
        iconLetter = "🌱",
        brandColorHex = 0xFF00A389
    ),
    QWANT(
        id = "qwant",
        displayName = "Qwant",
        queryUrl = "https://www.qwant.com/?q=%s",
        iconLetter = "Q",
        brandColorHex = 0xFF1B96FF
    );

    val shortLabel: String
        get() = displayName.substringBefore(" ")

    fun buildSearchUrl(rawQuery: String): String {
        val encoded = try {
            java.net.URLEncoder.encode(rawQuery.trim(), "UTF-8")
        } catch (_: Exception) {
            rawQuery.trim().replace(" ", "+")
        }
        return queryUrl.replace("%s", encoded)
    }
}

private fun compileKeywordPattern(keywords: List<String>): Regex {
    val body = keywords.joinToString("|") { Regex.escape(it) }
    return Regex("""(?:^|[^a-z0-9])(?:$body)(?:$|[^a-z0-9])""", RegexOption.IGNORE_CASE)
}

private val DEV_KEYWORDS_REGEX = compileKeywordPattern(
    listOf(
        "github", "kotlin", "android", "gradle", "php", "mysql",
        "javascript", "typescript", "python", "rust", "docker", "linux",
        "api", "json", "regex", "error", "exception", "stacktrace", "npm", "ssh"
    )
)

private val PRIVACY_KEYWORDS_REGEX = compileKeywordPattern(
    listOf(
        "privacy", "security", "encryption", "vpn", "tor", "pgp",
        "2fa", "password", "breach", "malware", "zero-day", "legal", "medical", "health"
    )
)

private val REALTIME_KEYWORDS_REGEX = compileKeywordPattern(
    listOf(
        "near me", "weather", "forecast", "map", "directions",
        "flight", "hotel", "price", "buy", "score", "live", "stock", "news today"
    )
)

private val MEDIA_KEYWORDS_REGEX = compileKeywordPattern(
    listOf(
        "image", "images", "wallpaper", "4k", "png", "svg",
        "icon", "logo", "photo", "video", "gif"
    )
)

private val ECO_KEYWORDS_REGEX = compileKeywordPattern(
    listOf(
        "climate", "solar", "renewable", "carbon", "sustainability",
        "eco", "forest", "wildlife"
    )
)

private val INDIE_KEYWORDS_REGEX = compileKeywordPattern(
    listOf(
        "indie web", "rss", "federated", "mastodon", "self-hosted", "decentralized"
    )
)

/**
 * Deterministic <1ms on-device keyword intent router for Silent Search.
 * Selects the optimal search engine among all 8 underlying engines based on query intent
 * or normalizes direct URLs/domains.
 */
fun resolveSilentSearchRoute(rawQuery: String): SilentSearchRoute {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) {
        return SilentSearchRoute(
            targetUrl = "about:blank",
            resolvedEngine = SearchEngine.SILENT,
            routedViaSilentSearch = false,
            isDirectUrl = true
        )
    }

    val isDirect = trimmed.startsWith("about:", ignoreCase = true) ||
        trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true) ||
        SearchEngineRegistry.isLocalHostOrIp(trimmed) ||
        SearchEngineRegistry.looksLikeDomain(trimmed)

    if (isDirect) {
        val normalized = when {
            trimmed.startsWith("about:", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> {
                if (!SearchEngineRegistry.isLocalHostOrIp(trimmed.substring(7))) {
                    "https://" + trimmed.substring(7)
                } else {
                    trimmed
                }
            }
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            SearchEngineRegistry.isLocalHostOrIp(trimmed) -> "http://$trimmed"
            else -> "https://$trimmed"
        }
        return SilentSearchRoute(
            targetUrl = normalized,
            resolvedEngine = SearchEngine.SILENT,
            routedViaSilentSearch = false,
            isDirectUrl = true
        )
    }

    val routedEngine = when {
        DEV_KEYWORDS_REGEX.containsMatchIn(trimmed) -> SearchEngine.BRAVE
        PRIVACY_KEYWORDS_REGEX.containsMatchIn(trimmed) -> SearchEngine.STARTPAGE
        REALTIME_KEYWORDS_REGEX.containsMatchIn(trimmed) -> SearchEngine.GOOGLE
        MEDIA_KEYWORDS_REGEX.containsMatchIn(trimmed) -> SearchEngine.BING
        ECO_KEYWORDS_REGEX.containsMatchIn(trimmed) -> SearchEngine.ECOSIA
        INDIE_KEYWORDS_REGEX.containsMatchIn(trimmed) -> SearchEngine.QWANT
        else -> SearchEngine.DUCKDUCKGO
    }

    val encoded = try {
        java.net.URLEncoder.encode(trimmed, "UTF-8")
    } catch (_: Exception) {
        trimmed.replace(" ", "+")
    }

    val targetUrl = if (routedEngine == SearchEngine.DUCKDUCKGO) {
        "https://duckduckgo.com/?q=$encoded&kae=d&kp=-1"
    } else {
        routedEngine.queryUrl.replace("%s", encoded)
    }

    return SilentSearchRoute(
        targetUrl = targetUrl,
        resolvedEngine = routedEngine,
        routedViaSilentSearch = true,
        isDirectUrl = false
    )
}

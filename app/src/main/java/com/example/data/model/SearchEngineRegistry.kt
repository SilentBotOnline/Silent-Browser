package com.example.data.model

/**
 * Central search engine registry and Omnibox URL/query resolver.
 */
object SearchEngineRegistry {

    val supportedEngines: List<SearchEngine> = SearchEngine.entries

    fun findById(id: String?): SearchEngine {
        val normalized = id?.trim()?.lowercase()
        if (normalized == "silent" || normalized == "silent_multi" || normalized == "silent_stealth") {
            return SearchEngine.SILENT
        }
        if (normalized == "edge" || normalized == "bing") {
            return SearchEngine.BING
        }
        return supportedEngines.firstOrNull { it.id.equals(normalized, ignoreCase = true) }
            ?: SearchEngine.SILENT
    }

    fun isLocalHostOrIp(input: String): Boolean {
        val trimmed = input.trim()
        return trimmed.startsWith("localhost", ignoreCase = true) ||
            trimmed.startsWith("127.0.0.1") ||
            Regex("""^\d{1,3}(\.\d{1,3}){3}(:\d+)?(/.*)?$""").matches(trimmed)
    }

    fun looksLikeDomain(input: String): Boolean {
        val trimmed = input.trim()
        return !trimmed.contains(" ") &&
            Regex("""^[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+([:/?#].*)?$""").matches(trimmed)
    }

    /**
     * Resolves search query or URL according to standard multi-engine routing.
     * When engineId == "silent", uses the <1ms keyword intent router across all 8 engines.
     */
    fun resolveSearchInput(rawInput: String, engineId: String = "silent"): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "about:blank"
        val engine = findById(engineId)
        if (engine == SearchEngine.SILENT) {
            return resolveSilentSearchRoute(trimmed).targetUrl
        }

        return when {
            trimmed.startsWith("about:", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> {
                if (!isLocalHostOrIp(trimmed.substring(7))) {
                    "https://" + trimmed.substring(7)
                } else {
                    trimmed
                }
            }
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            isLocalHostOrIp(trimmed) -> "http://$trimmed"
            looksLikeDomain(trimmed) -> "https://$trimmed"
            else -> engine.buildSearchUrl(trimmed)
        }
    }

    fun resolveOmniboxInput(
        rawInput: String,
        activeEngine: SearchEngine,
        httpsEverywhereEnabled: Boolean,
        allowedHttpHosts: Set<String> = emptySet()
    ): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "about:blank"

        val hostCandidate = trimmed
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringBefore(":")
            .lowercase()
        val bypassHttps = hostCandidate.isNotEmpty() && hostCandidate in allowedHttpHosts

        return when {
            trimmed.startsWith("about:", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> {
                if (httpsEverywhereEnabled && !bypassHttps && !isLocalHostOrIp(trimmed.substring(7))) {
                    "https://" + trimmed.substring(7)
                } else {
                    trimmed
                }
            }
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            isLocalHostOrIp(trimmed) -> "http://$trimmed"
            looksLikeDomain(trimmed) -> {
                if (httpsEverywhereEnabled && !bypassHttps) "https://$trimmed" else "http://$trimmed"
            }
            activeEngine == SearchEngine.SILENT -> resolveSilentSearchRoute(trimmed).targetUrl
            else -> activeEngine.buildSearchUrl(trimmed)
        }
    }
}

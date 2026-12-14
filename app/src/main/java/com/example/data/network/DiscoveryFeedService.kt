package com.example.data.network

import com.example.data.privacy.PrivacyEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

enum class DiscoveryCategory(val label: String) {
    ALL("All"),
    TECH_NEWS("Latest News"),
    GITHUB_VIRAL("Trending GitHub"),
    WEB_HIGHLIGHTS("Web Highlights")
}

data class DiscoveryFeedItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val source: String,
    val metricBadge: String,
    val category: DiscoveryCategory,
    val imageUrl: String? = null
)

enum class BackendFeedSection(val key: String, val title: String) {
    NEWS("news", "Latest Tech News"),
    GITHUB("github", "Trending GitHub"),
    HIGHLIGHTS("highlights", "Web Highlights");

    fun toDiscoveryCategory(): DiscoveryCategory = when (this) {
        NEWS -> DiscoveryCategory.TECH_NEWS
        GITHUB -> DiscoveryCategory.GITHUB_VIRAL
        HIGHLIGHTS -> DiscoveryCategory.WEB_HIGHLIGHTS
    }
}

data class PaginatedFeedPage(
    val section: BackendFeedSection,
    val page: Int,
    val perPage: Int,
    val totalItems: Int,
    val totalPages: Int,
    val hasMore: Boolean,
    val items: List<DiscoveryFeedItem>,
    val isLive: Boolean,
    val updatedUtc: String? = null,
    val errorMessage: String? = null,
    val filteredThreatsCount: Int = 0
)

data class DiscoveryFeedResult(
    val items: List<DiscoveryFeedItem>,
    val filteredThreatsCount: Int,
    val errorMessage: String? = null,
    val isFallback: Boolean = false
)

object DiscoveryFeedService {

    const val DEFAULT_BACKEND_FEED_URL = "https://browser.silentbot.online/api.php"

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val mapAdapter by lazy {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        moshi.adapter<Map<String, Any?>>(type)
    }

    private val listAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, Any::class.java)
        moshi.adapter<List<Any?>>(type)
    }

    private val client: OkHttpClient
        get() = ProxyRoutingManager.getClient(connectTimeoutSec = 5, readTimeoutSec = 7)

    internal fun buildFeedEndpointUrl(
        endpointBase: String = DEFAULT_BACKEND_FEED_URL,
        sectionKey: String = "all",
        page: Int = 1,
        perPage: Int = 6,
        forceRefresh: Boolean = false
    ): String {
        val trimmed = endpointBase.trim()
        val base = if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            trimmed
        } else {
            DEFAULT_BACKEND_FEED_URL
        }
        val separator = if (base.contains("?")) "&" else "?"
        val safePage = page.coerceAtLeast(1)
        val safePerPage = perPage.coerceIn(1, 24)
        val refreshFlag = if (forceRefresh) 1 else 0
        return "${base}${separator}action=feed&section=$sectionKey&page=$safePage&per_page=$safePerPage&refresh=$refreshFlag"
    }

    suspend fun fetchBackendFeedPage(
        section: BackendFeedSection,
        page: Int = 1,
        perPage: Int = 6,
        forceRefresh: Boolean = false,
        endpointBase: String = DEFAULT_BACKEND_FEED_URL,
        enforceHttps: Boolean = true,
        enforceAntiScam: Boolean = true
    ): PaginatedFeedPage = withContext(Dispatchers.IO) {
        val safePage = page.coerceAtLeast(1)
        val safePerPage = perPage.coerceIn(1, 24)
        val url = buildFeedEndpointUrl(
            endpointBase = endpointBase,
            sectionKey = section.key,
            page = safePage,
            perPage = safePerPage,
            forceRefresh = forceRefresh
        )

        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "SilentBrowser-Android/0.8.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()?.trim().orEmpty()
                    if (body.startsWith("{")) {
                        val parsed = parsePaginatedBackendFeedJson(
                            jsonString = body,
                            section = section,
                            enforceHttps = enforceHttps,
                            enforceAntiScam = enforceAntiScam
                        )
                        if (parsed != null && parsed.items.isNotEmpty()) {
                            return@withContext parsed
                        }
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Fall through cleanly to upstream/directory fallback with zero UI error banner
        }

        return@withContext fetchSectionUpstreamFallback(
            section = section,
            page = safePage,
            perPage = safePerPage,
            enforceHttps = enforceHttps,
            enforceAntiScam = enforceAntiScam
        )
    }

    private suspend fun fetchSectionUpstreamFallback(
        section: BackendFeedSection,
        page: Int,
        perPage: Int,
        enforceHttps: Boolean,
        enforceAntiScam: Boolean
    ): PaginatedFeedPage = coroutineScope {
        val rawUpstream = try {
            when (section) {
                BackendFeedSection.NEWS -> {
                    val devToDeferred = async { fetchDevToDailyTechNews() }
                    val hnDeferred = async { fetchHackerNewsStories() }
                    val devTo = devToDeferred.await()
                    val hn = hnDeferred.await()
                    val merged = mutableListOf<DiscoveryFeedItem>()
                    val max = maxOf(devTo.size, hn.size)
                    for (i in 0 until max) {
                        if (i < devTo.size) merged.add(devTo[i])
                        if (i < hn.size) merged.add(hn[i])
                    }
                    merged
                }
                BackendFeedSection.GITHUB -> fetchTrendingGitHubRepos()
                BackendFeedSection.HIGHLIGHTS -> fetchPrivacyWebHighlights()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }

        val usedDirectoryFallback = rawUpstream.isEmpty()
        val effectiveRaw = if (rawUpstream.isNotEmpty()) {
            rawUpstream
        } else {
            fallbackDirectoryResult(
                enforceHttps = enforceHttps,
                enforceAntiScam = enforceAntiScam
            ).items.filter { it.category == section.toDiscoveryCategory() }
        }

        val filtered = filterFeedItems(
            rawItems = effectiveRaw,
            enforceHttps = enforceHttps,
            enforceAntiScam = enforceAntiScam
        )
        val total = filtered.items.size
        val totalPages = if (total == 0) 1 else ((total + perPage - 1) / perPage)
        val clampedPage = page.coerceIn(1, totalPages)
        val fromIndex = ((clampedPage - 1) * perPage).coerceAtMost(total)
        val toIndex = (fromIndex + perPage).coerceAtMost(total)
        val slice = filtered.items.subList(fromIndex, toIndex)

        PaginatedFeedPage(
            section = section,
            page = clampedPage,
            perPage = perPage,
            totalItems = total,
            totalPages = totalPages,
            hasMore = clampedPage < totalPages,
            items = slice,
            isLive = !usedDirectoryFallback,
            errorMessage = null,
            filteredThreatsCount = filtered.filteredThreatsCount
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun mapBackendItems(
        rawArray: List<*>,
        defaultSection: BackendFeedSection
    ): List<DiscoveryFeedItem> {
        return rawArray.mapIndexedNotNull { idx, entry ->
            val obj = entry as? Map<String, Any?> ?: return@mapIndexedNotNull null
            val title = (obj["title"] as? String)?.trim().orEmpty()
            val url = (obj["url"] as? String)?.trim().orEmpty()
            if (title.isEmpty() || url.isEmpty()) return@mapIndexedNotNull null

            val catRaw = ((obj["category"] as? String) ?: (obj["section"] as? String)).orEmpty().lowercase()
            val resolvedCategory = when {
                catRaw.contains("github") -> DiscoveryCategory.GITHUB_VIRAL
                catRaw.contains("highlight") || catRaw.contains("web") -> DiscoveryCategory.WEB_HIGHLIGHTS
                catRaw.contains("news") || catRaw.contains("tech") -> DiscoveryCategory.TECH_NEWS
                else -> defaultSection.toDiscoveryCategory()
            }
            val subtitle = ((obj["summary"] as? String) ?: (obj["subtitle"] as? String))?.trim()
                ?.takeIf { it.isNotBlank() && it != "null" }
                ?: "Verified live portal item"
            val source = (obj["source"] as? String)?.trim()?.takeIf { it.isNotBlank() } ?: defaultSection.title
            val badge = ((obj["badge"] as? String) ?: (obj["metricBadge"] as? String))?.trim()
                ?.takeIf { it.isNotBlank() } ?: "LIVE"
            val image = ((obj["image"] as? String) ?: (obj["image_url"] as? String))?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            val id = (obj["id"] as? String)?.trim()?.takeIf { it.isNotBlank() } ?: "${defaultSection.key}_$idx"

            DiscoveryFeedItem(
                id = id,
                title = title,
                subtitle = subtitle,
                url = url,
                source = source,
                metricBadge = badge,
                category = resolvedCategory,
                imageUrl = image
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    internal fun parsePaginatedBackendFeedJson(
        jsonString: String,
        section: BackendFeedSection,
        enforceHttps: Boolean = true,
        enforceAntiScam: Boolean = true
    ): PaginatedFeedPage? {
        return try {
            val trimmed = jsonString.trim()
            if (!trimmed.startsWith("{")) return null
            val root = mapAdapter.fromJson(trimmed) ?: return null
            if (root["ok"] == false) return null
            val rawArray = root["items"] as? List<*> ?: return null
            val mapped = mapBackendItems(rawArray, section)

            val filtered = filterFeedItems(
                rawItems = mapped,
                enforceHttps = enforceHttps,
                enforceAntiScam = enforceAntiScam
            )
            val respPage = (root["page"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
            val respPerPage = (root["per_page"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 6
            val respTotal = (root["total_items"] as? Number)?.toInt()?.coerceAtLeast(filtered.items.size) ?: filtered.items.size
            val respTotalPages = (root["total_pages"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
            val respHasMore = (root["has_more"] as? Boolean) ?: (respPage < respTotalPages)
            val statusStr = (root["status"] as? String)?.trim().orEmpty()
            val updatedUtc = (root["updated_utc"] as? String)?.trim()
                ?: (root["generated_at"] as? String)?.trim()

            PaginatedFeedPage(
                section = section,
                page = respPage,
                perPage = respPerPage,
                totalItems = respTotal,
                totalPages = respTotalPages,
                hasMore = respHasMore,
                items = filtered.items,
                isLive = statusStr.equals("live", ignoreCase = true) || filtered.items.isNotEmpty(),
                updatedUtc = updatedUtc,
                errorMessage = null,
                filteredThreatsCount = filtered.filteredThreatsCount
            )
        } catch (_: Throwable) {
            null
        }
    }

    @Suppress("UNCHECKED_CAST")
    internal fun parseAllSectionsBackendFeedJson(
        jsonString: String,
        enforceHttps: Boolean = true,
        enforceAntiScam: Boolean = true
    ): DiscoveryFeedResult? {
        return try {
            val trimmed = jsonString.trim()
            if (!trimmed.startsWith("{")) return null
            val root = mapAdapter.fromJson(trimmed) ?: return null
            if (root["ok"] == false) return null
            val sectionsObj = root["sections"] as? Map<String, Any?> ?: return null

            val combined = mutableListOf<DiscoveryFeedItem>()
            BackendFeedSection.entries.forEach { section ->
                val secMap = sectionsObj[section.key] as? Map<String, Any?> ?: return@forEach
                val rawItems = secMap["items"] as? List<*> ?: return@forEach
                combined.addAll(mapBackendItems(rawItems, section))
            }
            if (combined.isEmpty()) return null

            filterFeedItems(
                rawItems = combined,
                enforceHttps = enforceHttps,
                enforceAntiScam = enforceAntiScam
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun fetchDiscoveryFeed(
        enforceHttps: Boolean = true,
        enforceAntiScam: Boolean = true,
        endpointBase: String = DEFAULT_BACKEND_FEED_URL,
        forceRefresh: Boolean = false
    ): DiscoveryFeedResult = withContext(Dispatchers.IO) {
        val backendUrl = buildFeedEndpointUrl(
            endpointBase = endpointBase,
            sectionKey = "all",
            page = 1,
            perPage = 8,
            forceRefresh = forceRefresh
        )
        try {
            val request = Request.Builder()
                .url(backendUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "SilentBrowser-Android/0.8.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()?.trim().orEmpty()
                    val parsed = parseAllSectionsBackendFeedJson(
                        jsonString = body,
                        enforceHttps = enforceHttps,
                        enforceAntiScam = enforceAntiScam
                    )
                    if (parsed != null && parsed.items.isNotEmpty()) {
                        return@withContext parsed
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Fall through silently to upstream/directory fallback
        }

        try {
            coroutineScope {
                val githubViralDeferred = async { fetchTrendingGitHubRepos() }
                val dailyNewsDeferred = async { fetchDevToDailyTechNews() }
                val hackerNewsDeferred = async { fetchHackerNewsStories() }
                val webHighlightsDeferred = async { fetchPrivacyWebHighlights() }

                val githubItems = githubViralDeferred.await()
                val devToItems = dailyNewsDeferred.await()
                val hnItems = hackerNewsDeferred.await()
                val webItems = webHighlightsDeferred.await()

                val newsItems = mutableListOf<DiscoveryFeedItem>()
                val newsMax = maxOf(devToItems.size, hnItems.size)
                for (i in 0 until newsMax) {
                    if (i < devToItems.size) newsItems.add(devToItems[i])
                    if (i < hnItems.size) newsItems.add(hnItems[i])
                }

                val combined = mutableListOf<DiscoveryFeedItem>()
                val maxSize = maxOf(githubItems.size, newsItems.size, webItems.size)
                for (i in 0 until maxSize) {
                    if (i < newsItems.size) combined.add(newsItems[i])
                    if (i < githubItems.size) combined.add(githubItems[i])
                    if (i < webItems.size) combined.add(webItems[i])
                }

                if (combined.isEmpty()) {
                    return@coroutineScope fallbackDirectoryResult(
                        enforceHttps = enforceHttps,
                        enforceAntiScam = enforceAntiScam,
                        notice = null
                    )
                }

                filterFeedItems(
                    rawItems = combined,
                    enforceHttps = enforceHttps,
                    enforceAntiScam = enforceAntiScam
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            fallbackDirectoryResult(
                enforceHttps = enforceHttps,
                enforceAntiScam = enforceAntiScam,
                notice = null
            )
        }
    }

    internal fun fallbackDirectoryResult(
        enforceHttps: Boolean = true,
        enforceAntiScam: Boolean = true,
        notice: String? = "Showing verified privacy & security directory."
    ): DiscoveryFeedResult {
        val fallbackRaw = listOf(
            DiscoveryFeedItem(
                id = "fallback_hn_front",
                title = "Hacker News: Security & Systems Engineering Discussions",
                subtitle = "news.ycombinator.com · Live tech & security frontpage",
                url = "https://news.ycombinator.com",
                source = "Hacker News",
                metricBadge = "LIVE INDEX",
                category = DiscoveryCategory.TECH_NEWS
            ),
            DiscoveryFeedItem(
                id = "fallback_gh_tor",
                title = "torproject/tor",
                subtitle = "Anonymizing overlay network and onion routing core repository",
                url = "https://github.com/torproject/tor",
                source = "GitHub Viral",
                metricBadge = "9.6K ★ · C",
                category = DiscoveryCategory.GITHUB_VIRAL
            ),
            DiscoveryFeedItem(
                id = "fallback_web_privacyguides",
                title = "Privacy Guides: Open-Source Privacy & Security Tools",
                subtitle = "privacyguides.org · Community-vetted browsers, VPNs, and encryption tools",
                url = "https://www.privacyguides.org",
                source = "Privacy Web",
                metricBadge = "VERIFIED",
                category = DiscoveryCategory.WEB_HIGHLIGHTS
            ),
            DiscoveryFeedItem(
                id = "fallback_gh_privacy_topic",
                title = "GitHub Trending: Open-Source Privacy Repositories",
                subtitle = "github.com/topics/privacy · Tracked open-source encryption & anti-tracking projects",
                url = "https://github.com/topics/privacy",
                source = "GitHub Viral",
                metricBadge = "OPEN SOURCE",
                category = DiscoveryCategory.GITHUB_VIRAL
            ),
            DiscoveryFeedItem(
                id = "fallback_web_eff",
                title = "Electronic Frontier Foundation: Surveillance Self-Defense",
                subtitle = "eff.org · Guides for defending against tracking, phishing, and bots",
                url = "https://www.eff.org",
                source = "Privacy Web",
                metricBadge = "DNT: 1",
                category = DiscoveryCategory.WEB_HIGHLIGHTS
            )
        )
        val filtered = filterFeedItems(
            rawItems = fallbackRaw,
            enforceHttps = enforceHttps,
            enforceAntiScam = enforceAntiScam
        )
        return filtered.copy(
            errorMessage = notice,
            isFallback = true
        )
    }

    internal fun filterFeedItems(
        rawItems: List<DiscoveryFeedItem>,
        enforceHttps: Boolean,
        enforceAntiScam: Boolean
    ): DiscoveryFeedResult {
        var blockedCount = 0
        val sanitized = mutableListOf<DiscoveryFeedItem>()
        val seenUrls = mutableSetOf<String>()
        val seenIds = mutableSetOf<String>()

        for (item in rawItems) {
            val trimmedUrl = item.url.trim()
            if (trimmedUrl.isEmpty()) continue

            if (enforceAntiScam && PrivacyEngine.isScamOrBotThreat(trimmedUrl)) {
                blockedCount++
                continue
            }

            val upgradedUrl = if (enforceHttps && trimmedUrl.startsWith("http://", ignoreCase = true)) {
                "https://" + trimmedUrl.removePrefix("http://").removePrefix("HTTP://")
            } else {
                trimmedUrl
            }

            val upgradedImage = item.imageUrl?.trim()?.takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true) &&
                    !(enforceAntiScam && PrivacyEngine.isScamOrBotThreat(it))
            }?.let { rawImg ->
                if (enforceHttps && rawImg.startsWith("http://", ignoreCase = true)) {
                    "https://" + rawImg.removePrefix("http://").removePrefix("HTTP://")
                } else {
                    rawImg
                }
            }

            if (seenUrls.add(upgradedUrl)) {
                val uniqueId = if (seenIds.add(item.id)) item.id else "${item.category.name}_${item.id}"
                sanitized.add(item.copy(id = uniqueId, url = upgradedUrl, imageUrl = upgradedImage))
            }
        }

        return DiscoveryFeedResult(
            items = sanitized,
            filteredThreatsCount = blockedCount,
            errorMessage = null,
            isFallback = false
        )
    }

    private fun recentIsoDateDaysAgo(days: Int): String {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        cal.add(java.util.Calendar.DAY_OF_YEAR, -days)
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return fmt.format(cal.time)
    }

    private fun fetchTrendingGitHubRepos(): List<DiscoveryFeedItem> {
        val recentDate = recentIsoDateDaysAgo(7)
        val primaryQuery = "pushed:>=$recentDate+stars:>500"
        return queryGitHubSearch(
            "https://api.github.com/search/repositories?q=$primaryQuery&sort=stars&order=desc&per_page=8",
            DiscoveryCategory.GITHUB_VIRAL,
            "GitHub Trending"
        ).ifEmpty {
            queryGitHubSearch(
                "https://api.github.com/search/repositories?q=stars:>3000&sort=updated&order=desc&per_page=8",
                DiscoveryCategory.GITHUB_VIRAL,
                "GitHub Trending"
            )
        }
    }

    private fun queryGitHubSearch(
        endpointUrl: String,
        category: DiscoveryCategory,
        sourceTag: String
    ): List<DiscoveryFeedItem> {
        return try {
            val request = Request.Builder()
                .url(endpointUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "SilentBrowser-Android/0.8.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string() ?: return emptyList()
                parseGitHubSearchJson(body, category, sourceTag)
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun fetchPrivacyWebHighlights(): List<DiscoveryFeedItem> {
        return queryGitHubSearch(
            "https://api.github.com/search/repositories?q=topic:privacy+stars:>400&sort=updated&order=desc&per_page=8",
            DiscoveryCategory.WEB_HIGHLIGHTS,
            "Privacy Web"
        )
    }

    private fun fetchDevToDailyTechNews(): List<DiscoveryFeedItem> {
        return try {
            val request = Request.Builder()
                .url("https://dev.to/api/articles?top=1&per_page=8")
                .header("Accept", "application/json")
                .header("User-Agent", "SilentBrowser-Android/0.8.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string() ?: return emptyList()
                parseDevToArticlesJson(body)
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun fetchHackerNewsStories(): List<DiscoveryFeedItem> = coroutineScope {
        try {
            val topIdsRequest = Request.Builder()
                .url("https://hacker-news.firebaseio.com/v0/topstories.json")
                .header("User-Agent", "SilentBrowser-Android/0.8.0")
                .build()

            val topIds = client.newCall(topIdsRequest).execute().use { response ->
                if (!response.isSuccessful) return@coroutineScope emptyList()
                val body = response.body?.string() ?: return@coroutineScope emptyList()
                val parsed = listAdapter.fromJson(body).orEmpty()
                parsed.take(8).mapNotNull { (it as? Number)?.toLong() }
            }

            topIds.map { id ->
                async(Dispatchers.IO) {
                    try {
                        val itemRequest = Request.Builder()
                            .url("https://hacker-news.firebaseio.com/v0/item/$id.json")
                            .header("User-Agent", "SilentBrowser-Android/0.8.0")
                            .build()
                        client.newCall(itemRequest).execute().use { resp ->
                            if (!resp.isSuccessful) return@async null
                            val itemBody = resp.body?.string() ?: return@async null
                            parseHackerNewsItemJson(itemBody, id)
                        }
                    } catch (_: Throwable) {
                        null
                    }
                }
            }.awaitAll().filterNotNull()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        }
    }

    @Suppress("UNCHECKED_CAST")
    internal fun parseGitHubSearchJson(
        jsonString: String,
        category: DiscoveryCategory,
        sourceTag: String
    ): List<DiscoveryFeedItem> {
        return try {
            val root = mapAdapter.fromJson(jsonString) ?: return emptyList()
            val itemsArray = root["items"] as? List<*> ?: return emptyList()
            val results = mutableListOf<DiscoveryFeedItem>()
            for (i in itemsArray.indices) {
                val obj = itemsArray[i] as? Map<String, Any?> ?: continue
                val fullName = (obj["full_name"] as? String)?.trim().orEmpty()
                val htmlUrl = (obj["html_url"] as? String)?.trim().orEmpty()
                if (fullName.isEmpty() || htmlUrl.isEmpty()) continue

                val desc = (obj["description"] as? String)?.trim()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                    ?: "Open-source repository on GitHub"
                val stars = (obj["stargazers_count"] as? Number)?.toInt() ?: 0
                val language = (obj["language"] as? String)?.trim()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                val starsFormatted = if (stars >= 1000) {
                    String.format(java.util.Locale.US, "%.1fK ★", stars / 1000.0)
                } else {
                    "$stars ★"
                }
                val badge = if (language != null) "$starsFormatted · $language" else starsFormatted
                val ownerMap = obj["owner"] as? Map<String, Any?>
                val ownerAvatar = (ownerMap?.get("avatar_url") as? String)?.trim()
                    ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                val ogPreview = ownerAvatar ?: "https://opengraph.githubassets.com/1/$fullName"
                val repoId = (obj["id"] as? Number)?.toLong() ?: i.toLong()

                results.add(
                    DiscoveryFeedItem(
                        id = "gh_$repoId",
                        title = fullName,
                        subtitle = desc,
                        url = htmlUrl,
                        source = sourceTag,
                        metricBadge = badge,
                        category = category,
                        imageUrl = ogPreview
                    )
                )
            }
            results
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Suppress("UNCHECKED_CAST")
    internal fun parseDevToArticlesJson(jsonString: String): List<DiscoveryFeedItem> {
        return try {
            val arr = listAdapter.fromJson(jsonString) ?: return emptyList()
            val results = mutableListOf<DiscoveryFeedItem>()
            for (i in arr.indices) {
                val obj = arr[i] as? Map<String, Any?> ?: continue
                val title = (obj["title"] as? String)?.trim().orEmpty()
                val url = (obj["url"] as? String)?.trim().orEmpty()
                if (title.isEmpty() || url.isEmpty()) continue
                val reactions = (obj["positive_reactions_count"] as? Number)?.toInt() ?: 0
                val comments = (obj["comments_count"] as? Number)?.toInt() ?: 0
                val userMap = obj["user"] as? Map<String, Any?>
                val author = (userMap?.get("name") as? String)?.trim()
                    ?.takeIf { it.isNotBlank() } ?: "DEV Daily"
                val cover = (obj["cover_image"] as? String)?.trim()?.takeIf {
                    it.startsWith("http://") || it.startsWith("https://")
                } ?: (obj["social_image"] as? String)?.trim()?.takeIf {
                    it.startsWith("http://") || it.startsWith("https://")
                } ?: (userMap?.get("profile_image_90") as? String)?.trim()?.takeIf {
                    it.startsWith("http://") || it.startsWith("https://")
                }
                val articleId = (obj["id"] as? Number)?.toLong() ?: i.toLong()

                results.add(
                    DiscoveryFeedItem(
                        id = "devto_$articleId",
                        title = title,
                        subtitle = "$author · $comments comments",
                        url = url,
                        source = "Daily Tech News",
                        metricBadge = "$reactions ♥",
                        category = DiscoveryCategory.TECH_NEWS,
                        imageUrl = cover
                    )
                )
            }
            results
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseHackerNewsItemJson(jsonString: String, fallbackId: Long): DiscoveryFeedItem? {
        return try {
            val obj = mapAdapter.fromJson(jsonString) ?: return null
            val title = (obj["title"] as? String)?.trim().orEmpty()
            if (title.isEmpty()) return null
            val rawUrl = (obj["url"] as? String)?.trim().orEmpty()
            val finalUrl = if (rawUrl.isNotEmpty() && rawUrl != "null") {
                rawUrl
            } else {
                "https://news.ycombinator.com/item?id=$fallbackId"
            }
            val score = (obj["score"] as? Number)?.toInt() ?: 0
            val comments = (obj["descendants"] as? Number)?.toInt() ?: 0
            val host = try {
                java.net.URI(finalUrl).host?.removePrefix("www.") ?: "news.ycombinator.com"
            } catch (_: Exception) {
                "news.ycombinator.com"
            }

            DiscoveryFeedItem(
                id = "hn_$fallbackId",
                title = title,
                subtitle = "$host · $comments discussions",
                url = finalUrl,
                source = "Hacker News",
                metricBadge = "$score pts",
                category = DiscoveryCategory.TECH_NEWS
            )
        } catch (_: Exception) {
            null
        }
    }
}

package com.example

import com.example.data.local.BrowserPreferencesDataStore
import com.example.data.network.BackendFeedSection
import com.example.data.network.DevOpsService
import com.example.data.network.DiscoveryCategory
import com.example.data.network.DiscoveryFeedItem
import com.example.data.network.DiscoveryFeedService
import com.example.data.network.NetworkRequestInterceptor
import com.example.data.network.ProxyMode
import com.example.data.network.ProxyRoutingManager
import com.example.data.network.ProxySettings
import com.example.data.model.AccountAuthUiState
import com.example.data.model.AppUpdateManager
import com.example.data.model.AppUpdateStatus
import com.example.data.model.AppUpdateUiState
import com.example.data.model.AuthSheetMode
import com.example.data.model.Bookmark
import com.example.data.model.ConflictTimestampRelation
import com.example.data.model.EngineMode
import com.example.data.model.RoadmapMilestoneStatus
import com.example.data.model.SearchEngine
import com.example.data.model.SearchEngineRegistry
import com.example.data.model.SyncConflictItem
import com.example.data.model.SyncConflictResolution
import com.example.data.model.SyncConflictResolver
import com.example.data.model.SyncedSystemSettings
import com.example.data.model.UpdateChannel
import com.example.data.model.UserProfileState
import com.example.data.network.ApiClient
import com.example.data.privacy.PrivacyEngine
import com.example.data.privacy.RequestBlockCategory
import com.example.data.security.BiometricVaultAuthenticator
import com.example.data.security.CryptoVault
import com.example.data.security.PanicSensorDetector
import com.example.data.security.QrSyncManager
import com.example.data.security.QrSyncPrivacySettings
import com.example.model.RotationMode
import com.example.model.SpoofProfileCatalog
import com.example.model.SpoofProfileId
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.BrowserThemeMode
import com.example.ui.theme.SilentColors
import com.example.ui.theme.SilentThemeMode
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetSocketAddress
import java.net.Proxy
import java.security.GeneralSecurityException

class PrivacySecurityUnitTest {

    @Test
    fun dntInterceptor_appendsHeadersWhenEnabled() {
        NetworkRequestInterceptor.resetCounter()
        NetworkRequestInterceptor.isDntEnabled = true

        var capturedDnt: String? = null
        var capturedGpc: String? = null

        val client = OkHttpClient.Builder()
            .addInterceptor(NetworkRequestInterceptor)
            .addInterceptor { chain ->
                val req = chain.request()
                capturedDnt = req.header("DNT")
                capturedGpc = req.header("Sec-GPC")
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody())
                    .build()
            }
            .build()

        val request = Request.Builder().url("https://silentbot.online/").build()
        client.newCall(request).execute().close()

        assertEquals("1", capturedDnt)
        assertEquals("1", capturedGpc)
        assertEquals(1, NetworkRequestInterceptor.interceptedDntCount.value)
    }

    @Test
    fun dntInterceptor_omitsHeadersWhenDisabled() {
        NetworkRequestInterceptor.isDntEnabled = false
        assertTrue(NetworkRequestInterceptor.buildPrivacyHeaders().isEmpty())
        NetworkRequestInterceptor.isDntEnabled = true
    }

    @Test
    fun privacyEngine_blocksTrackersAndScamThreats() {
        assertTrue(PrivacyEngine.isBlocked("https://www.google-analytics.com/collect"))
        assertTrue(PrivacyEngine.isBlocked("https://pixel.facebook.com/tr"))
        assertFalse(PrivacyEngine.isBlocked("https://silentbot.online/silentbrowser"))

        assertTrue(PrivacyEngine.isScamOrBotThreat("https://paypal-verify.example.com/login"))
        assertTrue(PrivacyEngine.isScamOrBotThreat("https://xn--pple-43d.com/auth"))
        assertTrue(PrivacyEngine.isScamOrBotThreat("https://coinhive.com/lib/miner.js"))
        assertFalse(PrivacyEngine.isScamOrBotThreat("https://duckduckgo.com/?q=privacy"))
    }

    @Test
    fun discoveryFeed_filtersScamUrlsAndUpgradesHttps() {
        val raw = listOf(
            DiscoveryFeedItem(
                id = "1",
                title = "torproject/tor",
                subtitle = "Privacy onion router",
                url = "http://github.com/torproject/tor",
                source = "GitHub Viral",
                metricBadge = "9.5k ★",
                category = DiscoveryCategory.GITHUB_VIRAL
            ),
            DiscoveryFeedItem(
                id = "2",
                title = "Phishing Scam Link",
                subtitle = "Verify account now",
                url = "https://paypal-verify.example.com/login",
                source = "Hacker News",
                metricBadge = "1 pts",
                category = DiscoveryCategory.TECH_NEWS
            )
        )

        val result = DiscoveryFeedService.filterFeedItems(
            rawItems = raw,
            enforceHttps = true,
            enforceAntiScam = true
        )

        assertEquals(1, result.filteredThreatsCount)
        assertEquals(1, result.items.size)
        assertEquals("https://github.com/torproject/tor", result.items.first().url)

        val devToSample = """
            [
              {
                "id": 42,
                "title": "Privacy Engineering Notes",
                "url": "https://dev.to/silent/privacy-notes",
                "positive_reactions_count": 88,
                "comments_count": 12,
                "cover_image": "http://media2.dev.to/cover.png",
                "user": { "name": "Security Researcher" }
              }
            ]
        """.trimIndent()
        val parsedDevTo = DiscoveryFeedService.parseDevToArticlesJson(devToSample)
        assertEquals(1, parsedDevTo.size)
        val filteredDevTo = DiscoveryFeedService.filterFeedItems(parsedDevTo, enforceHttps = true, enforceAntiScam = true)
        assertEquals("https://media2.dev.to/cover.png", filteredDevTo.items.first().imageUrl)

        val ghSample = """
            {
              "items": [
                {
                  "id": 99,
                  "full_name": "privacy/shield",
                  "html_url": "https://github.com/privacy/shield",
                  "description": "Local filter engine",
                  "stargazers_count": 4200,
                  "language": "Kotlin",
                  "owner": { "avatar_url": "https://avatars.githubusercontent.com/u/1?v=4" }
                }
              ]
            }
        """.trimIndent()
        val parsedGh = DiscoveryFeedService.parseGitHubSearchJson(ghSample, DiscoveryCategory.GITHUB_VIRAL, "GitHub Trending")
        assertEquals("https://avatars.githubusercontent.com/u/1?v=4", parsedGh.first().imageUrl)
    }

    @Test
    fun discoveryFeed_fallbackDirectoryReturnsSafeVerifiedItems() {
        val fallback = DiscoveryFeedService.fallbackDirectoryResult(
            enforceHttps = true,
            enforceAntiScam = true
        )

        assertTrue(fallback.isFallback)
        assertTrue(fallback.items.isNotEmpty())
        assertTrue(fallback.items.all { it.url.startsWith("https://") })
        assertTrue(fallback.items.any { it.category == DiscoveryCategory.TECH_NEWS })
        assertTrue(fallback.items.any { it.category == DiscoveryCategory.GITHUB_VIRAL })
        assertTrue(fallback.items.any { it.category == DiscoveryCategory.WEB_HIGHLIGHTS })
    }

    @Test
    fun devOpsService_portalAndEnvConfigAreSafe() {
        assertEquals("https://browser.silentbot.online/", DevOpsService.PRIMARY_WEB_PORTAL_URL)
        assertEquals("https://silentbrowser.silentbot.online/", DevOpsService.MIRROR_PORTAL_URL)
        assertEquals("https://silentbot.online/silentbrowser", DevOpsService.OFFICIAL_PORTAL_URL)
        assertEquals("srv1169.hstgr.io", DevOpsService.DEFAULT_DB_HOST)
        assertEquals(3306, DevOpsService.DEFAULT_DB_PORT)
        assertEquals("u562139744_silentbrowser", DevOpsService.DEFAULT_DB_NAME)

        val phpApi = DevOpsService.generatePhpApiScript()
        assertTrue(phpApi.contains("getenv('SILENT_DB_PASS')"))
        assertTrue(phpApi.contains("https://browser.silentbot.online/"))
        assertTrue(phpApi.contains("silent_browser_relay_nodes"))
        assertTrue(phpApi.contains("silent_browser_portal_sections"))
        assertTrue(phpApi.contains("'version' => '1.0.0'"))
        assertTrue(phpApi.contains("'version_code' => 3"))
        assertTrue(phpApi.contains("'future_update'"))
        assertFalse(phpApi.contains("@Silentbrowser@2026@"))

        val sqlSchema = DevOpsService.generateSqlScript()
        listOf(
            "silent_browser_sync",
            "silent_browser_bookmarks",
            "silent_browser_settings_profiles",
            "silent_browser_qr_handoff",
            "silent_browser_relay_nodes",
            "silent_browser_releases",
            "silent_browser_portal_sections",
            "silent_browser_audit_logs"
        ).forEach { table ->
            assertTrue("Missing SQL table $table", sqlSchema.contains(table))
        }

        val openSearch = DevOpsService.generateOpenSearchXml()
        assertTrue(openSearch.contains("https://browser.silentbot.online/search.php"))
    }

    @Test
    fun cryptoVault_generatesStrongPasswordsWithHighEntropy() {
        val pw1 = CryptoVault.generateStrongPassword(length = 20)
        val pw2 = CryptoVault.generateStrongPassword(length = 20)

        assertEquals(20, pw1.length)
        assertNotEquals(pw1, pw2)
        assertTrue(CryptoVault.calculateEntropyScore(pw1) >= 70)
    }

    private fun samplePrivacySettings(): QrSyncPrivacySettings {
        return QrSyncPrivacySettings(
            engineMode = "MULTI_ENGINE",
            searchEngineId = "silent_stealth",
            adblockEnabled = true,
            fingerprintShieldEnabled = true,
            httpsEverywhereEnabled = true,
            javascriptEnabled = false,
            thirdPartyCookiesBlocked = true,
            doNotTrackEnabled = true,
            antiScamProtectionEnabled = true,
            shieldedIpEnabled = true,
            activeRelayLocation = "Zurich, Switzerland",
            cleanStealthMode = true,
            suggestionsEnabled = false,
            alwaysIncognito = true,
            autoPurgeOnTabClosure = true,
            selectedUserAgent = "Tor Browser (Spoofed)"
        )
    }

    @Test
    fun qrSync_encryptsAndDecryptsBookmarksAndPrivacySettings() {
        val nowMs = 1_750_000_000_000L
        val bookmarks = listOf(
            Bookmark(
                id = 1,
                title = "Silent Portal",
                url = "https://browser.silentbot.online/",
                folder = "Favorites",
                category = "Portal",
                visitCount = 12,
                isPinned = true
            ),
            Bookmark(
                id = 2,
                title = "Tor Project",
                url = "https://www.torproject.org/",
                folder = "Privacy & Tor",
                category = "Privacy",
                visitCount = 5,
                isPinned = false
            )
        )
        val settings = samplePrivacySettings()

        val session = QrSyncManager.generateEncryptedSyncSession(
            bookmarks = bookmarks,
            privacySettings = settings,
            includeBookmarks = true,
            includeSettings = true,
            ttlSeconds = 300,
            nowMs = nowMs
        )

        assertTrue(session.qrPayload.startsWith("silentbrowser://sync?v=1"))
        assertFalse(session.qrPayload.contains("browser.silentbot.online"))
        assertFalse(session.qrPayload.contains("Zurich"))
        assertFalse(session.qrPayload.contains(session.pairingCode.replace("-", "")))

        val decrypted = QrSyncManager.decryptSyncSession(
            qrPayload = session.qrPayload,
            pairingCode = session.pairingCode,
            nowMs = nowMs + 60_000L
        )

        assertEquals(session.sessionId, decrypted.sessionId)
        assertEquals(2, decrypted.bookmarks.size)
        assertEquals("https://browser.silentbot.online/", decrypted.bookmarks.first().url)
        assertTrue(decrypted.bookmarks.first().isPinned)
        assertNotNull(decrypted.privacySettings)
        assertEquals(settings, decrypted.privacySettings)
    }

    @Test
    fun qrSync_rejectsWrongPairingCodeAndTamperedPayload() {
        val nowMs = 1_750_000_000_000L
        val session = QrSyncManager.generateEncryptedSyncSession(
            bookmarks = listOf(Bookmark(title = "Docs", url = "https://silentbot.online/silentbrowser")),
            privacySettings = samplePrivacySettings(),
            ttlSeconds = 300,
            nowMs = nowMs
        )

        try {
            QrSyncManager.decryptSyncSession(
                qrPayload = session.qrPayload,
                pairingCode = "WRONG-CODE-9999",
                nowMs = nowMs + 5_000L
            )
            fail("Expected wrong pairing code to fail AES-GCM verification")
        } catch (_: GeneralSecurityException) {
            // Expected
        }

        val tamperedUri = session.qrPayload.replace("&exp=", "&exp=9")
        try {
            QrSyncManager.decryptSyncSession(
                qrPayload = tamperedUri,
                pairingCode = session.pairingCode,
                nowMs = nowMs + 5_000L
            )
            fail("Expected tampered expiration parameter to fail AAD authentication")
        } catch (_: GeneralSecurityException) {
            // Expected
        }
    }

    @Test
    fun qrSync_rejectsExpiredSessionAndGeneratesValidMatrix() {
        val nowMs = 1_750_000_000_000L
        val session = QrSyncManager.generateEncryptedSyncSession(
            bookmarks = emptyList(),
            privacySettings = samplePrivacySettings(),
            includeBookmarks = false,
            includeSettings = true,
            ttlSeconds = 120,
            nowMs = nowMs
        )

        try {
            QrSyncManager.decryptSyncSession(
                qrPayload = session.qrPayload,
                pairingCode = session.pairingCode,
                nowMs = nowMs + 125_000L
            )
            fail("Expected expired QR session to be rejected")
        } catch (_: IllegalStateException) {
            // Expected
        }

        val matrix = QrSyncManager.generateQrMatrix(session.qrPayload)
        assertTrue(matrix.size >= 21)
        assertEquals(matrix.size, matrix[0].size)
        assertTrue(matrix.any { row -> row.any { it } })
    }

    @Test
    fun qrSync_capsLargeBookmarkListForReliableQrDensity() {
        val nowMs = 1_750_000_000_000L
        val largeList = (1..120).map { idx ->
            Bookmark(
                id = idx.toLong(),
                title = "Bookmark Entry Number $idx - Privacy Directory",
                url = "https://example$idx.silentbot.online/research/item/$idx?ref=privacy",
                folder = "Research",
                category = "Web",
                visitCount = idx,
                isPinned = idx == 120
            )
        }

        val session = QrSyncManager.generateEncryptedSyncSession(
            bookmarks = largeList,
            privacySettings = samplePrivacySettings(),
            ttlSeconds = 300,
            nowMs = nowMs
        )

        assertTrue(session.wasTruncatedForQrCapacity)
        assertTrue(session.qrPayload.length <= 1850)
        assertTrue(session.bookmarkCount in 1 until 120)

        val decrypted = QrSyncManager.decryptSyncSession(
            qrPayload = session.qrPayload,
            pairingCode = session.pairingCode,
            nowMs = nowMs + 1_000L
        )
        assertTrue(decrypted.bookmarks.first().isPinned)
        assertEquals(session.bookmarkCount, decrypted.bookmarks.size)
    }

    @Test
    fun themeAndBranding_whiteThemeTokensAndCleanLabelsMatchSpec() {
        val white = SilentColors.WhiteExtended
        assertFalse(white.isDark)
        assertEquals(Color(0xFFF8FAFC), white.screenBackground)
        assertEquals(Color(0xFFF8FAFC), SilentColors.WhiteBg)
        assertEquals(Color(0xFFFFFFFF), SilentColors.WhiteSurface)
        assertEquals(Color(0xFF0F172A), SilentColors.WhiteTextPrimary)
        assertEquals(Color(0xFF475569), SilentColors.WhiteTextSecondary)
        assertEquals(Color(0xFF0284C7), SilentColors.WhiteBrandPrimary)
        assertEquals(Color(0xFF0EA5E9), SilentColors.WhiteBrandSecondary)
        assertEquals(Color(0xFFE2E8F0), SilentColors.WhiteBorder)

        assertEquals(BrowserThemeMode.WHITE, AppThemePreset.WHITE.mode)
        assertEquals("Midnight Slate", AppThemePreset.MIDNIGHT.title)
        assertEquals("Classic Light", AppThemePreset.WHITE.title)
        assertEquals("Classic Obsidian", AppThemePreset.BLACK.title)
        assertFalse(EngineMode.entries.any { it.title.contains("QUANTUM 2.0", ignoreCase = true) })
        assertFalse(EngineMode.entries.any { it.subtitle.contains("QUANTUM 2.0", ignoreCase = true) })
    }

    @Test
    fun authInputValidation_enforcesEmailPasswordAndConfirmRules() {
        assertNull(
            SyncConflictResolver.validateAuthInput(
                AccountAuthUiState(
                    mode = AuthSheetMode.SIGN_IN,
                    email = "privacy@silentbot.online",
                    password = "strongpass"
                )
            )
        )
        assertNotNull(
            SyncConflictResolver.validateAuthInput(
                AccountAuthUiState(mode = AuthSheetMode.SIGN_IN, email = "bad-email", password = "strongpass")
            )
        )
        assertNotNull(
            SyncConflictResolver.validateAuthInput(
                AccountAuthUiState(mode = AuthSheetMode.SIGN_IN, email = "privacy@silentbot.online", password = "123")
            )
        )
        assertNotNull(
            SyncConflictResolver.validateAuthInput(
                AccountAuthUiState(
                    mode = AuthSheetMode.CREATE_ACCOUNT,
                    email = "privacy@silentbot.online",
                    password = "strongpass",
                    confirmPassword = "different"
                )
            )
        )
        assertNotNull(
            SyncConflictResolver.validateAuthInput(
                AccountAuthUiState(
                    mode = AuthSheetMode.CREATE_ACCOUNT,
                    email = "privacy@silentbot.online",
                    password = "strongpass",
                    confirmPassword = "strongpass",
                    termsAccepted = false
                )
            )
        )
        assertNull(
            SyncConflictResolver.validateAuthInput(
                AccountAuthUiState(
                    mode = AuthSheetMode.CREATE_ACCOUNT,
                    email = "privacy@silentbot.online",
                    password = "strongpass",
                    confirmPassword = "strongpass",
                    termsAccepted = true
                )
            )
        )
    }

    @Test
    fun syncConflictResolution_prioritizesMobileLocalStorageAndSupportsAllModes() {
        assertTrue(SyncConflictResolver.shouldPrioritizeLocalAutomatic(localTimestamp = 2000L, remoteTimestamp = 2000L))
        assertTrue(SyncConflictResolver.shouldPrioritizeLocalAutomatic(localTimestamp = 3000L, remoteTimestamp = 2000L))
        assertFalse(SyncConflictResolver.shouldPrioritizeLocalAutomatic(localTimestamp = 1000L, remoteTimestamp = 2000L))

        val conflict = SyncConflictItem(
            id = "bookmark:https://browser.silentbot.online/",
            itemType = "bookmark",
            url = "https://browser.silentbot.online/",
            localTitle = "Mobile Local Portal",
            localTimestamp = 5_000L,
            localFolder = "Pinned",
            localCategory = "Portal",
            localIsPinned = true,
            localVisitCount = 9,
            remoteTitle = "Desktop Remote Portal",
            remoteTimestamp = 5_000L,
            remoteFolder = "General",
            remoteCategory = "Web",
            remoteIsPinned = false,
            remoteVisitCount = 12
        )

        val keepLocal = SyncConflictResolver.resolveConflict(conflict, SyncConflictResolution.KEEP_LOCAL, nowMs = 6_000L)
        assertTrue(keepLocal.prioritizedLocal)
        assertEquals("Mobile Local Portal", keepLocal.winnerTitle)
        assertEquals("Pinned", keepLocal.winnerFolder)
        assertEquals(12, keepLocal.winnerVisitCount)
        assertEquals(6_000L, keepLocal.resolvedTimestamp)

        val useRemote = SyncConflictResolver.resolveConflict(conflict, SyncConflictResolution.USE_REMOTE, nowMs = 6_000L)
        assertFalse(useRemote.prioritizedLocal)
        assertEquals("Desktop Remote Portal", useRemote.winnerTitle)
        assertEquals("General", useRemote.winnerFolder)

        val merged = SyncConflictResolver.resolveConflict(conflict, SyncConflictResolution.MERGE, nowMs = 6_000L)
        assertTrue(merged.prioritizedLocal)
        assertTrue(merged.winnerTitle.startsWith("Mobile Local Portal"))
        assertTrue(merged.winnerIsPinned)
        assertEquals(12, merged.winnerVisitCount)
    }

    @Test
    fun activeBrowsingUrlCheck_controlsAutoHideBottomBarState() {
        assertFalse(SyncConflictResolver.isBrowsingUrlActive(""))
        assertFalse(SyncConflictResolver.isBrowsingUrlActive("   "))
        assertFalse(SyncConflictResolver.isBrowsingUrlActive("about:blank"))
        assertTrue(SyncConflictResolver.isBrowsingUrlActive("https://browser.silentbot.online/"))
    }

    @Test
    fun syncConflictClassification_identifiesTimestampMismatchesAccurately() {
        assertEquals(
            ConflictTimestampRelation.LOCAL_NEWER,
            SyncConflictResolver.classifyTimestampMismatch(localTimestamp = 8000L, remoteTimestamp = 5000L)
        )
        assertEquals(
            ConflictTimestampRelation.REMOTE_NEWER,
            SyncConflictResolver.classifyTimestampMismatch(localTimestamp = 4000L, remoteTimestamp = 5000L)
        )
        assertEquals(
            ConflictTimestampRelation.EQUAL_TIE,
            SyncConflictResolver.classifyTimestampMismatch(localTimestamp = 5000L, remoteTimestamp = 5000L)
        )
        assertTrue(
            SyncConflictResolver.hasConflictMismatch(
                localTitle = "Local Note",
                localFolder = "Favorites",
                localTimestamp = 5000L,
                remoteTitle = "Remote Note",
                remoteFolder = "Favorites",
                remoteTimestamp = 4500L
            )
        )
        assertFalse(
            SyncConflictResolver.hasConflictMismatch(
                localTitle = "Same Title",
                localFolder = "Favorites",
                localTimestamp = 5000L,
                remoteTitle = "Same Title",
                remoteFolder = "Favorites",
                remoteTimestamp = 5000L
            )
        )
        assertEquals("Local +1m 5s", SyncConflictResolver.formatTimestampDelta(localTimestamp = 65_000L, remoteTimestamp = 0L))
        assertEquals("Remote +45s", SyncConflictResolver.formatTimestampDelta(localTimestamp = 0L, remoteTimestamp = 45_000L))
        assertEquals("0s delta", SyncConflictResolver.formatTimestampDelta(localTimestamp = 5_000L, remoteTimestamp = 5_000L))
    }

    @Test
    fun appUpdateManager_comparesSemanticVersionsAndDetectsNewerBuilds() {
        assertTrue(AppUpdateManager.compareVersions("v1.1.0", "1.0.0") > 0)
        assertTrue(AppUpdateManager.compareVersions("1.0.1", "1.0.0") > 0)
        assertTrue(AppUpdateManager.compareVersions("2.0.0", "v1.9.9") > 0)
        assertTrue(AppUpdateManager.compareVersions("0.1-prod", "1.0.0") < 0)
        assertEquals(0, AppUpdateManager.compareVersions("v1.0.0", "1.0.0"))
        assertTrue(AppUpdateManager.compareVersions("1.1.0-beta", "1.1.0") < 0)

        assertTrue(
            AppUpdateManager.isUpdateNewer(
                currentVersionName = "1.0.0",
                currentVersionCode = 3,
                remoteVersionName = "1.0.0",
                remoteVersionCode = 4
            )
        )
        assertTrue(
            AppUpdateManager.isUpdateNewer(
                currentVersionName = "1.0.0",
                currentVersionCode = 3,
                remoteVersionName = "1.1.0",
                remoteVersionCode = 3
            )
        )
        assertFalse(
            AppUpdateManager.isUpdateNewer(
                currentVersionName = "1.0.0",
                currentVersionCode = 3,
                remoteVersionName = "1.0.0",
                remoteVersionCode = 3
            )
        )
    }

    @Test
    fun appUpdateManager_handlesOfflineFallbackAndFutureRoadmapMilestones() {
        val stableOffline = AppUpdateManager.parseReleaseCatalog(
            rawJson = null,
            currentVersionName = "1.0.0",
            currentVersionCode = 3,
            channel = UpdateChannel.STABLE
        )
        assertEquals(AppUpdateStatus.CHECK_FAILED, stableOffline.status)
        assertEquals("1.0.0", stableOffline.latestVersionName)
        assertEquals(3, stableOffline.latestVersionCode)
        assertTrue(stableOffline.roadmap.any { it.status == RoadmapMilestoneStatus.SHIPPED })
        assertTrue(stableOffline.roadmap.any { it.status == RoadmapMilestoneStatus.IN_PROGRESS })
        assertTrue(stableOffline.roadmap.any { it.status == RoadmapMilestoneStatus.UPCOMING })
        assertTrue(stableOffline.platformArtifacts.any { it.platformKey == "android" })

        val betaOffline = AppUpdateManager.parseReleaseCatalog(
            rawJson = "",
            currentVersionName = "1.0.0",
            currentVersionCode = 3,
            channel = UpdateChannel.BETA
        )
        assertEquals(AppUpdateStatus.FUTURE_PREVIEW, betaOffline.status)
        assertTrue(betaOffline.futureUpdate.versionTag.startsWith("v1."))

        val uiStateUpdatable = AppUpdateUiState(
            currentVersionName = "1.0.0",
            currentVersionCode = 3,
            latestVersionName = "1.1.0",
            latestVersionCode = 4,
            status = AppUpdateStatus.UP_TO_DATE
        )
        assertTrue(uiStateUpdatable.isUpdateAvailable)
    }

    @Test
    fun privacyEngine_evaluateRequestAndCustomRulesWorkAccurately() {
        val adDecision = PrivacyEngine.evaluateRequest("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js")
        assertTrue(adDecision.blocked)
        assertEquals(RequestBlockCategory.AD_NETWORK, adDecision.category)

        val trackerDecision = PrivacyEngine.evaluateRequest("https://www.google-analytics.com/g/collect?v=2")
        assertTrue(trackerDecision.blocked)
        assertEquals(RequestBlockCategory.ANALYTICS_TRACKER, trackerDecision.category)

        val minerDecision = PrivacyEngine.evaluateRequest("https://coinhive.com/lib/coinhive.min.js")
        assertTrue(minerDecision.blocked)
        assertEquals(RequestBlockCategory.CRYPTOMINER_BOT, minerDecision.category)

        val adPathDecision = PrivacyEngine.evaluateRequest("https://news.example.com/prebid/auction.js")
        assertTrue(adPathDecision.blocked)
        assertEquals(RequestBlockCategory.AD_NETWORK, adPathDecision.category)
        assertEquals("path:/prebid", adPathDecision.matchedRule)

        val customBlockDecision = PrivacyEngine.evaluateRequest(
            url = "https://metrics.partner.example.org/beacon",
            blockedOverrides = setOf("partner.example.org"),
            allowedOverrides = emptySet()
        )
        assertTrue(customBlockDecision.blocked)
        assertEquals(RequestBlockCategory.CUSTOM_RULE, customBlockDecision.category)

        val allowOverrideDecision = PrivacyEngine.evaluateRequest(
            url = "https://www.google-analytics.com/collect",
            blockedOverrides = emptySet(),
            allowedOverrides = setOf("google-analytics.com")
        )
        assertFalse(allowOverrideDecision.blocked)
        assertEquals(RequestBlockCategory.ALLOWED, allowOverrideDecision.category)
        assertEquals("allow:google-analytics.com", allowOverrideDecision.matchedRule)

        // Scam shield remains enforced even if user accidentally allowlists domain
        val scamStillBlocked = PrivacyEngine.evaluateRequest(
            url = "https://paypal-verify.example.com/signin",
            allowedOverrides = setOf("example.com")
        )
        assertTrue(scamStillBlocked.blocked)
        assertEquals(RequestBlockCategory.SCAM_PHISHING, scamStillBlocked.category)

        assertEquals("ads.example.com", PrivacyEngine.normalizeDomainInput("https://*.ads.example.com/banner?id=1"))
        assertNull(PrivacyEngine.normalizeDomainInput("not a domain"))
    }

    @Test
    fun browserPreferencesDataStore_resolvesWhiteBlackMidnightAndLegacyThemes() {
        assertEquals(AppThemePreset.WHITE, BrowserPreferencesDataStore.resolveThemePreset("white"))
        assertEquals(AppThemePreset.BLACK, BrowserPreferencesDataStore.resolveThemePreset("black"))
        assertEquals(AppThemePreset.MIDNIGHT, BrowserPreferencesDataStore.resolveThemePreset("midnight"))
        assertEquals(AppThemePreset.MIDNIGHT, BrowserPreferencesDataStore.resolveThemePreset("cyber_midnight"))
        assertEquals(AppThemePreset.WHITE, BrowserPreferencesDataStore.resolveThemePreset(null))
        assertEquals(AppThemePreset.WHITE, BrowserPreferencesDataStore.resolveThemePreset("unknown_theme"))
    }

    @Test
    fun biometricVaultAuthenticator_mapsBiometricEnabledKeyAndEnforcesLockPolicy() {
        assertEquals("biometric_enabled", BrowserPreferencesDataStore.BIOMETRIC_ENABLED_KEY.name)

        // Vault must stay locked when biometric_enabled is true and vault is not yet unlocked
        assertTrue(BiometricVaultAuthenticator.shouldRequireVaultLock(biometricEnabled = true, isVaultUnlocked = false))

        // Vault unlocks after BiometricPrompt authentication succeeds
        assertFalse(BiometricVaultAuthenticator.shouldRequireVaultLock(biometricEnabled = true, isVaultUnlocked = true))

        // Vault does not require lock when biometric_enabled is disabled
        assertFalse(BiometricVaultAuthenticator.shouldRequireVaultLock(biometricEnabled = false, isVaultUnlocked = false))
        assertFalse(BiometricVaultAuthenticator.shouldRequireVaultLock(biometricEnabled = false, isVaultUnlocked = true))
    }

    @Test
    fun discoveryFeedService_parsesPaginatedBackendJsonAndFiltersScams() {
        val sampleJson = """
            {
              "status": "live",
              "section": "github",
              "page": 2,
              "per_page": 6,
              "total_items": 18,
              "total_pages": 3,
              "has_more": true,
              "updated_utc": "2026-11-26T20:00:00Z",
              "items": [
                {
                  "id": "gh-101",
                  "title": "torproject/arti",
                  "summary": "Tor implementation in Rust",
                  "url": "http://github.com/torproject/arti",
                  "source": "GitHub Trending",
                  "badge": "4.2k stars",
                  "section": "github",
                  "image": "http://avatars.githubusercontent.com/u/100?v=4"
                },
                {
                  "id": "scam-1",
                  "title": "Fake Verify",
                  "summary": "Malicious item",
                  "url": "https://paypal-verify.example.com/auth",
                  "source": "Untrusted",
                  "badge": "1 pts",
                  "section": "github"
                }
              ]
            }
        """.trimIndent()

        val parsed = DiscoveryFeedService.parsePaginatedBackendFeedJson(
            jsonString = sampleJson,
            section = BackendFeedSection.GITHUB,
            enforceHttps = true,
            enforceAntiScam = true
        )

        assertNotNull(parsed)
        assertEquals(BackendFeedSection.GITHUB, parsed!!.section)
        assertEquals(2, parsed.page)
        assertEquals(6, parsed.perPage)
        assertEquals(18, parsed.totalItems)
        assertEquals(3, parsed.totalPages)
        assertTrue(parsed.hasMore)
        assertTrue(parsed.isLive)
        assertEquals(1, parsed.filteredThreatsCount)
        assertEquals(1, parsed.items.size)
        assertEquals("https://github.com/torproject/arti", parsed.items.first().url)
        assertEquals("https://avatars.githubusercontent.com/u/100?v=4", parsed.items.first().imageUrl)
        assertEquals(DiscoveryCategory.GITHUB_VIRAL, parsed.items.first().category)
    }

    @Test
    fun proxyRoutingManager_normalizesInputsAndBuildsHttpAndSocksClients() {
        assertEquals(ProxyMode.DIRECT, ProxyMode.fromId("unknown"))
        assertEquals(ProxyMode.SYSTEM, ProxyMode.fromId("system"))
        assertEquals(ProxyMode.HTTP, ProxyMode.fromId("HTTP"))
        assertEquals(ProxyMode.HTTPS, ProxyMode.fromId("https"))
        assertEquals(ProxyMode.SOCKS5, ProxyMode.fromId("socks5"))

        assertEquals("proxy.silentbot.online", ProxyRoutingManager.normalizeHost("https://proxy.silentbot.online:8080/path"))
        assertEquals("10.0.0.5", ProxyRoutingManager.normalizeHost("socks5://10.0.0.5:1080"))
        assertEquals(8080, ProxyRoutingManager.normalizePort(0, ProxyMode.HTTP))
        assertEquals(1080, ProxyRoutingManager.normalizePort(99999, ProxyMode.SOCKS5))
        assertEquals(3128, ProxyRoutingManager.normalizePort(3128, ProxyMode.HTTPS))
        assertEquals(
            listOf("localhost", "127.0.0.1", "*.internal"),
            ProxyRoutingManager.parseBypassRules("localhost; 127.0.0.1, *.internal localhost")
        )

        val directClient = ProxyRoutingManager.buildClientForSettings(ProxySettings(mode = ProxyMode.DIRECT))
        assertEquals(Proxy.NO_PROXY, directClient.proxy)

        val systemClient = ProxyRoutingManager.buildClientForSettings(ProxySettings(mode = ProxyMode.SYSTEM))
        assertNull(systemClient.proxy)

        val httpClient = ProxyRoutingManager.buildClientForSettings(
            ProxySettings(mode = ProxyMode.HTTP, host = "127.0.0.1", port = 8888, username = "alice", password = "secret")
        )
        assertNotNull(httpClient.proxy)
        assertEquals(Proxy.Type.HTTP, httpClient.proxy!!.type())
        val httpAddr = httpClient.proxy!!.address() as InetSocketAddress
        assertEquals("127.0.0.1", httpAddr.hostString)
        assertEquals(8888, httpAddr.port)

        val httpsClient = ProxyRoutingManager.buildClientForSettings(
            ProxySettings(mode = ProxyMode.HTTPS, host = "127.0.0.2", port = 8443, username = "bob", password = "secret")
        )
        assertNotNull(httpsClient.proxy)
        assertEquals(Proxy.Type.HTTP, httpsClient.proxy!!.type())

        val socksClient = ProxyRoutingManager.buildClientForSettings(
            ProxySettings(mode = ProxyMode.SOCKS5, host = "10.8.0.1", port = 1080)
        )
        assertNotNull(socksClient.proxy)
        assertEquals(Proxy.Type.SOCKS, socksClient.proxy!!.type())
        val socksAddr = socksClient.proxy!!.address() as InetSocketAddress
        assertEquals("10.8.0.1", socksAddr.hostString)
        assertEquals(1080, socksAddr.port)

        val liveApiSample = """
            {
              "ok": true,
              "status": "ok",
              "detected_ip": "198.51.100.42",
              "tls_active": true,
              "dnt_header": true,
              "gpc_header": true,
              "headers": {
                "dnt": "1",
                "sec_gpc": "1"
              },
              "server_time_utc": "2026-11-27 00:45:00 UTC"
            }
        """.trimIndent()
        val parsedDiag = ProxyRoutingManager.parseNetworkCheckJson(
            bodyString = liveApiSample,
            settings = ProxySettings(mode = ProxyMode.SOCKS5, host = "10.8.0.1", port = 1080),
            latencyMs = 42L,
            country = "Switzerland",
            isp = "Privacy Relay",
            city = "Zurich",
            source = "silentbrowser.silentbot.online"
        )
        assertTrue(parsedDiag.reachable)
        assertEquals("198.51.100.42", parsedDiag.publicIp)
        assertEquals("TLS / HTTPS Active", parsedDiag.tlsProtocol)
        assertEquals("1", parsedDiag.dntHeader)
        assertEquals("1", parsedDiag.secGpcHeader)
        assertEquals("SOCKS5://10.8.0.1:1080", parsedDiag.proxyEndpoint)
        assertEquals("Switzerland", parsedDiag.country)
        assertEquals("Zurich", parsedDiag.city)
        assertEquals("silentbrowser.silentbot.online", parsedDiag.source)
    }

    @Test
    fun accountProfileAndPasswordValidation_enforcesProductionRules() {
        assertNotNull(SyncConflictResolver.validateProfileDisplayName("   "))
        assertNotNull(SyncConflictResolver.validateProfileDisplayName("a".repeat(121)))
        assertNull(SyncConflictResolver.validateProfileDisplayName("Alice Cipher"))

        assertNotNull(SyncConflictResolver.validatePasswordChange("", "newpass123", "newpass123"))
        assertNotNull(SyncConflictResolver.validatePasswordChange("oldpass123", "short", "short"))
        assertNotNull(SyncConflictResolver.validatePasswordChange("oldpass123", "newpass123", "mismatch123"))
        assertNotNull(SyncConflictResolver.validatePasswordChange("samepass123", "samepass123", "samepass123"))
        assertNull(SyncConflictResolver.validatePasswordChange("oldpass123", "newStrongPass#2026", "newStrongPass#2026"))

        val defaultSettings = SyncedSystemSettings()
        assertEquals("white", defaultSettings.themeId)
        assertEquals("silent", defaultSettings.searchEngineId)
        assertTrue(defaultSettings.adblockEnabled)
        assertTrue(defaultSettings.dntEnabled)
        assertTrue(defaultSettings.gpcEnabled)
        assertTrue(defaultSettings.biometricEnabled)
        assertTrue(defaultSettings.webrtcLeakGuard)
        assertFalse(defaultSettings.alwaysIncognito)

        val defaultProfile = UserProfileState()
        assertEquals("0.8.0", defaultProfile.appVersion)
        assertTrue(defaultProfile.securityAlertsEnabled)
        assertTrue(defaultProfile.biometricEnabled)
        assertFalse(defaultProfile.twoFactorEnabled)
    }

    @Test
    fun discoveryFeedService_targetsApiFeedEndpointAndHandlesErrorsCleanly() {
        val defaultFeedUrl = DiscoveryFeedService.buildFeedEndpointUrl(
            endpointBase = "",
            sectionKey = "news",
            page = 1,
            perPage = 6,
            forceRefresh = false
        )
        assertEquals(
            "https://browser.silentbot.online/api.php?action=feed&section=news&page=1&per_page=6&refresh=0",
            defaultFeedUrl
        )

        val allFeedUrl = DiscoveryFeedService.buildFeedEndpointUrl(
            endpointBase = DiscoveryFeedService.DEFAULT_BACKEND_FEED_URL,
            sectionKey = "all",
            page = 1,
            perPage = 8,
            forceRefresh = true
        )
        assertEquals(
            "https://browser.silentbot.online/api.php?action=feed&section=all&page=1&per_page=8&refresh=1",
            allFeedUrl
        )

        // Malformed HTML or error JSON payloads return null cleanly without throwing
        assertNull(
            DiscoveryFeedService.parsePaginatedBackendFeedJson(
                jsonString = "<html><body>502 Bad Gateway</body></html>",
                section = BackendFeedSection.NEWS
            )
        )
        assertNull(
            DiscoveryFeedService.parsePaginatedBackendFeedJson(
                jsonString = """{"ok": false, "error": "Upstream timeout"}""",
                section = BackendFeedSection.NEWS
            )
        )
        assertNull(
            DiscoveryFeedService.parseAllSectionsBackendFeedJson(
                jsonString = """{"ok": false, "error": "Invalid section"}"""
            )
        )

        val allSectionsSample = """
            {
              "ok": true,
              "status": "live",
              "generated_at": "2026-11-30T12:00:00Z",
              "sections": {
                "news": {
                  "items": [
                    {
                      "id": "n-1",
                      "title": "Silent Privacy Release",
                      "summary": "Zero telemetry browser update",
                      "url": "http://news.ycombinator.com/item?id=1",
                      "source": "Hacker News",
                      "badge": "120 pts"
                    }
                  ]
                },
                "github": {
                  "items": [
                    {
                      "id": "g-1",
                      "title": "torproject/arti",
                      "summary": "Rust Tor client",
                      "url": "https://github.com/torproject/arti",
                      "source": "GitHub Trending",
                      "badge": "5.1k stars"
                    }
                  ]
                },
                "highlights": {
                  "items": [
                    {
                      "id": "h-bad",
                      "title": "Suspicious Auth",
                      "summary": "Phishing test",
                      "url": "https://paypal-verify.example.com/login",
                      "source": "Untrusted",
                      "badge": "RISK"
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val parsedAll = DiscoveryFeedService.parseAllSectionsBackendFeedJson(
            jsonString = allSectionsSample,
            enforceHttps = true,
            enforceAntiScam = true
        )
        assertNotNull(parsedAll)
        assertEquals(2, parsedAll!!.items.size)
        assertEquals(1, parsedAll.filteredThreatsCount)
        assertNull(parsedAll.errorMessage)
        assertEquals("https://news.ycombinator.com/item?id=1", parsedAll.items.first().url)
    }

    @Test
    fun spoofProfileCatalog_resolvesKeysTitlesAndPreferredRotations() {
        assertEquals(SpoofProfileId.TOR_BROWSER_SPOOFED, SpoofProfileId.fromKey("tor_browser_spoofed"))
        assertEquals(SpoofProfileId.DESKTOP_LINUX, SpoofProfileId.fromKey("desktop_linux"))
        assertEquals(SpoofProfileId.IPHONE_SAFARI, SpoofProfileId.fromKey("iphone_safari"))
        assertEquals(SpoofProfileId.DEFAULT_ANDROID, SpoofProfileId.fromKey("unknown_key"))

        assertEquals(SpoofProfileId.TOR_BROWSER_SPOOFED, SpoofProfileId.fromTitle("Tor Browser (Spoofed)"))
        assertEquals(SpoofProfileId.DESKTOP_LINUX, SpoofProfileId.fromTitle("Desktop Linux"))
        assertEquals(SpoofProfileId.IPHONE_SAFARI, SpoofProfileId.fromTitle("iPhone Safari"))
        assertEquals(SpoofProfileId.DEFAULT_ANDROID, SpoofProfileId.fromTitle("Default Android"))

        val desktop = SpoofProfileCatalog.byId(SpoofProfileId.DESKTOP_LINUX)
        assertEquals(RotationMode.LANDSCAPE_LOCK, desktop.preferredRotation)
        assertTrue(desktop.userAgent.contains("Linux x86_64"))

        val tor = SpoofProfileCatalog.byId(SpoofProfileId.TOR_BROWSER_SPOOFED)
        assertTrue(tor.isTorSpoof)
        assertEquals(RotationMode.PORTRAIT_LOCK, tor.preferredRotation)
    }

    @Test
    fun silentThemeMode_mapsThemesAndPresetsAccurately() {
        assertEquals(SilentThemeMode.WHITE, SilentThemeMode.fromKey("white"))
        assertEquals(SilentThemeMode.BLACK, SilentThemeMode.fromKey("black"))
        assertEquals(SilentThemeMode.MIDNIGHT, SilentThemeMode.fromKey("midnight"))
        assertEquals(SilentThemeMode.MIDNIGHT, SilentThemeMode.fromKey(null))
        assertEquals(SilentThemeMode.BLACK, SilentThemeMode.fromKey("obsidian_mint"))
        assertEquals(SilentThemeMode.MIDNIGHT, SilentThemeMode.fromKey("quantum_violet"))

        assertFalse(SilentThemeMode.WHITE.isDark)
        assertTrue(SilentThemeMode.BLACK.isDark)
        assertTrue(SilentThemeMode.MIDNIGHT.isDark)

        assertEquals(SilentThemeMode.WHITE, SilentThemeMode.fromPreset(AppThemePreset.WHITE))
        assertEquals(SilentThemeMode.BLACK, SilentThemeMode.fromPreset(AppThemePreset.BLACK))
        assertEquals(SilentThemeMode.MIDNIGHT, SilentThemeMode.fromPreset(AppThemePreset.MIDNIGHT))
    }

    @Test
    fun spoofProfileCatalog_supportsCustomProfileAndDefaultFallback() {
        assertEquals(SpoofProfileId.CUSTOM, SpoofProfileId.fromKey("custom"))
        assertEquals(SpoofProfileId.CUSTOM, SpoofProfileId.fromTitle("Custom User-Agent"))
        assertEquals(SpoofProfileId.DEFAULT_ANDROID, SpoofProfileCatalog.profiles.first().id)

        val custom = SpoofProfileCatalog.byId(SpoofProfileId.CUSTOM)
        assertEquals("Custom User-Agent", custom.title)
        assertEquals(SpoofProfileCatalog.DEFAULT_CUSTOM_USER_AGENT, custom.userAgent)

        val mobileShim = com.example.model.SafariEngineScripts.buildSafariShimScript(isDesktopMode = false)
        assertTrue(mobileShim.contains("'iPhone'"))
        assertTrue(mobileShim.contains("Apple Computer, Inc."))
        assertTrue(mobileShim.contains("return 5"))

        val desktopShim = com.example.model.SafariEngineScripts.buildSafariShimScript(isDesktopMode = true)
        assertTrue(desktopShim.contains("'MacIntel'"))
        assertTrue(desktopShim.contains("return 0"))
        assertTrue(desktopShim.contains("Macintosh"))

        val readerOn = com.example.model.SafariEngineScripts.buildReaderModeScript(enable = true, fontSizePx = 20, themeKey = "sepia")
        assertTrue(readerOn.contains("__silent_safari_reader_overlay"))
        assertTrue(readerOn.contains("20px"))
        assertTrue(readerOn.contains("#FBF0D9"))
    }

    @Test
    fun panicSensorDetector_triggersOnCoveredTransitionAfterUncoveredBaseline() {
        var nowMs = 10_000L
        val detector = PanicSensorDetector(
            maxProximityRangeCm = 5.0f,
            faceDownHoldMs = 250L,
            cooldownMs = 2_000L,
            clockMs = { nowMs }
        )

        // Initial covered reading without prior uncovered observation must not misfire
        assertFalse(detector.onProximityReading(0.0f))

        // Uncovered baseline observed -> covered transition triggers
        assertFalse(detector.onProximityReading(5.0f))
        assertTrue(detector.onProximityReading(0.0f))

        // Immediate repeat within cooldown is suppressed even after uncovering
        nowMs += 500L
        assertFalse(detector.onProximityReading(5.0f))
        assertFalse(detector.onProximityReading(0.0f))

        // Once cooldown elapses and device was uncovered, next cover triggers again
        nowMs += 2_000L
        assertFalse(detector.onProximityReading(5.0f))
        assertTrue(detector.onProximityReading(0.5f))
    }

    @Test
    fun panicSensorDetector_triggersOnSustainedFaceDownAndIgnoresBriefTilt() {
        var nowMs = 20_000L
        val detector = PanicSensorDetector(
            maxProximityRangeCm = 5.0f,
            faceDownHoldMs = 250L,
            cooldownMs = 2_000L,
            clockMs = { nowMs }
        )

        // Initial face-down before upright/angled baseline must not trigger
        assertFalse(detector.onAccelerometerReading(0.0f, 0.0f, -9.8f))

        // Upright baseline established
        assertFalse(detector.onAccelerometerReading(0.0f, 0.0f, 9.8f))

        // Brief tilt < 250ms then back upright must not trigger
        nowMs += 100L
        assertFalse(detector.onAccelerometerReading(0.2f, -0.3f, -9.5f))
        nowMs += 150L
        assertFalse(detector.onAccelerometerReading(0.0f, 0.0f, 9.6f))

        // Sustained face-down >= 250ms triggers panic
        nowMs += 100L
        assertFalse(detector.onAccelerometerReading(0.1f, 0.1f, -9.6f))
        nowMs += 120L
        assertFalse(detector.onAccelerometerReading(0.2f, 0.0f, -9.7f))
        nowMs += 140L
        assertTrue(detector.onAccelerometerReading(0.0f, -0.1f, -9.8f))

        // Cooldown suppresses immediate re-trigger even after returning upright
        nowMs += 300L
        assertFalse(detector.onAccelerometerReading(0.0f, 0.0f, 9.8f))
        nowMs += 300L
        assertFalse(detector.onAccelerometerReading(0.0f, 0.0f, -9.8f))
    }

    @Test
    fun searchEngineRegistry_supportsAllEnginesAndResolvesOmniboxQueries() {
        assertTrue(SearchEngineRegistry.supportedEngines.size >= 9)
        assertEquals(SearchEngine.SILENT, SearchEngineRegistry.findById("silent"))
        assertEquals(SearchEngine.SILENT, SearchEngineRegistry.findById("silent_stealth"))
        assertEquals(SearchEngine.GOOGLE, SearchEngineRegistry.findById("google"))
        assertEquals(SearchEngine.BRAVE, SearchEngineRegistry.findById("brave"))
        assertEquals(SearchEngine.DUCKDUCKGO, SearchEngineRegistry.findById("duckduckgo"))
        assertEquals(SearchEngine.SILENT, SearchEngineRegistry.findById("non_existent"))

        assertEquals(
            "https://www.google.com/search?q=c%2B%2B+%26+privacy",
            SearchEngineRegistry.resolveOmniboxInput("c++ & privacy", SearchEngine.GOOGLE, true)
        )
        assertEquals(
            "https://search.brave.com/search?q=kotlin+coroutine+error",
            SearchEngineRegistry.resolveOmniboxInput("kotlin coroutine error", SearchEngine.SILENT, true)
        )
        assertEquals(
            "http://localhost:3000/status",
            SearchEngineRegistry.resolveOmniboxInput("localhost:3000/status", SearchEngine.SILENT, true)
        )
        assertEquals(
            "https://silentbot.online",
            SearchEngineRegistry.resolveOmniboxInput("silentbot.online", SearchEngine.SILENT, true)
        )
        assertEquals(
            "http://legacy.internal.test/app",
            SearchEngineRegistry.resolveOmniboxInput(
                rawInput = "http://legacy.internal.test/app",
                activeEngine = SearchEngine.SILENT,
                httpsEverywhereEnabled = true,
                allowedHttpHosts = setOf("legacy.internal.test")
            )
        )
    }

    @Test
    fun apiClient_buildsCanonicalActionUrlsForBackendEndpoints() {
        assertEquals(
            "https://browser.silentbot.online/api.php?action=health",
            ApiClient.buildActionUrl(action = "health")
        )
        assertEquals(
            "https://browser.silentbot.online/api.php?action=releases&channel=beta",
            ApiClient.buildActionUrl(action = "releases", queryParams = mapOf("channel" to "beta"))
        )
        listOf("status", "relays", "register", "login", "verify_2fa", "sync_push", "sync_pull").forEach { action ->
            assertEquals(
                "https://browser.silentbot.online/api.php?action=$action",
                ApiClient.buildActionUrl(action = action)
            )
        }
    }

    @Test
    fun optInNewsFeedDefaults_areHiddenAndSanitizeRefreshAndStartupModes() {
        val syncedDefaults = SyncedSystemSettings()
        assertFalse(syncedDefaults.newsFeedEnabled)
        assertEquals(0L, syncedDefaults.newsFeedUpdatedAt)
        assertEquals(5, syncedDefaults.newsFeedRefreshMinutes)
        assertEquals("home", syncedDefaults.startupBehavior)

        assertEquals(0, BrowserPreferencesDataStore.normalizeRefreshMinutes(0))
        assertEquals(5, BrowserPreferencesDataStore.normalizeRefreshMinutes(5))
        assertEquals(15, BrowserPreferencesDataStore.normalizeRefreshMinutes(15))
        assertEquals(30, BrowserPreferencesDataStore.normalizeRefreshMinutes(30))
        assertEquals(60, BrowserPreferencesDataStore.normalizeRefreshMinutes(60))
        assertEquals(5, BrowserPreferencesDataStore.normalizeRefreshMinutes(42))
        assertEquals(5, BrowserPreferencesDataStore.normalizeRefreshMinutes(-1))

        assertEquals("home", BrowserPreferencesDataStore.normalizeStartupBehavior("home"))
        assertEquals("restore_home", BrowserPreferencesDataStore.normalizeStartupBehavior("restore_home"))
        assertEquals("incognito", BrowserPreferencesDataStore.normalizeStartupBehavior("INCOGNITO"))
        assertEquals("home", BrowserPreferencesDataStore.normalizeStartupBehavior("unknown_mode"))
        assertEquals("home", BrowserPreferencesDataStore.normalizeStartupBehavior(null))
    }

    @Test
    fun syncedSystemSettings_retainsExplicitOptInNewsFeedTimestampAndBehavior() {
        val enabled = SyncedSystemSettings(
            themeId = "black",
            newsFeedEnabled = true,
            newsFeedUpdatedAt = 1_765_000_123_000L,
            newsFeedRefreshMinutes = 30,
            startupBehavior = "restore_home"
        )
        assertTrue(enabled.newsFeedEnabled)
        assertEquals(1_765_000_123_000L, enabled.newsFeedUpdatedAt)
        assertEquals(30, enabled.newsFeedRefreshMinutes)
        assertEquals("restore_home", enabled.startupBehavior)
        assertEquals(AppThemePreset.BLACK, BrowserPreferencesDataStore.resolveThemePreset(enabled.themeId))
    }

    @Test
    fun startBrowsingWhiteDefaults_andSilentMultiEngineTokensMatchDesignSpec() {
        val defaults = SyncedSystemSettings()
        assertEquals("white", defaults.themeId)
        assertFalse(defaults.showHomePanicWipe)
        assertFalse(defaults.showHomeHistory)
        assertFalse(defaults.newsFeedEnabled)
        assertFalse(defaults.showSecondaryToolbar)

        assertEquals(SearchEngine.SILENT, SearchEngineRegistry.findById("silent_multi"))
        assertEquals("Silent Browser", SearchEngine.SILENT.displayName)
        assertEquals(Color(0xFFF8FAFC), SilentColors.WhiteBg)
        assertEquals(Color(0xFF0284C7), SilentColors.WhiteBrandPrimary)
    }

    @Test
    fun searchEngine_shortLabelsNineEngineUrlsAndSystemPermissionState_matchSpec() {
        assertEquals(9, SearchEngine.entries.size)
        assertEquals("Silent", SearchEngine.SILENT.shortLabel)
        assertEquals("DuckDuckGo", SearchEngine.DUCKDUCKGO.shortLabel)
        assertEquals("Brave", SearchEngine.BRAVE.shortLabel)
        assertEquals("Startpage", SearchEngine.STARTPAGE.shortLabel)
        assertEquals("Google", SearchEngine.GOOGLE.shortLabel)
        assertEquals("Yahoo", SearchEngine.YAHOO.shortLabel)
        assertEquals("Microsoft", SearchEngine.BING.shortLabel)
        assertEquals("Ecosia", SearchEngine.ECOSIA.shortLabel)
        assertEquals("Qwant", SearchEngine.QWANT.shortLabel)

        assertEquals("Silent Browser", SearchEngine.SILENT.displayName)
        assertEquals("Brave Search", SearchEngine.BRAVE.displayName)
        assertEquals("Yahoo Search", SearchEngine.YAHOO.displayName)
        assertEquals("Microsoft Edge", SearchEngine.BING.displayName)

        SearchEngine.entries.forEach { engine ->
            val url = engine.buildSearchUrl("privacy browser")
            assertTrue("Expected HTTPS endpoint for ${engine.id}", url.startsWith("https://"))
            assertTrue("Expected encoded query in $url", url.contains("privacy+browser"))
        }

        val permissionState = com.example.data.security.SystemPermissionState()
        assertFalse(permissionState.isDefaultBrowser)
        assertFalse(permissionState.areNotificationsEnabled)
    }

    @Test
    fun downloadManagerEngine_resolvesNamesCategoriesAndApkMimeSafely() {
        val rfcName = com.example.data.download.DownloadManagerEngine.resolveDownloadFileName(
            url = "https://releases.silentbot.online/download?id=42",
            contentDisposition = "attachment; filename*=UTF-8''Silent%20Release%20v2.pdf",
            mimeType = "application/pdf"
        )
        assertEquals("Silent_Release_v2.pdf", rfcName)

        val apkName = com.example.data.download.DownloadManagerEngine.resolveDownloadFileName(
            url = "https://releases.silentbot.online/app-build",
            contentDisposition = null,
            mimeType = com.example.data.download.ApkInstallerHelper.APK_MIME_TYPE
        )
        assertTrue(apkName.endsWith(".apk"))

        assertEquals(
            com.example.data.model.DownloadCategory.APKS,
            com.example.data.download.DownloadManagerEngine.classifyDownloadCategory("silent.apk", null)
        )
        assertEquals(
            com.example.data.model.DownloadCategory.VIDEOS,
            com.example.data.download.DownloadManagerEngine.classifyDownloadCategory("clip.mp4", "video/mp4")
        )
        assertEquals(
            com.example.data.model.DownloadCategory.FILES,
            com.example.data.download.DownloadManagerEngine.classifyDownloadCategory("notes.txt", "text/plain")
        )
    }

    @Test
    fun mediaSnifferBridge_andApkInstallerHelper_detectStreamsAndVerifyMetadata() {
        assertTrue(com.example.data.download.MediaSnifferBridge.isDetectableMediaUrl("https://cdn.example.com/video/stream.m3u8"))
        assertTrue(com.example.data.download.MediaSnifferBridge.isDetectableMediaUrl("https://cdn.example.com/movie.mp4?token=123"))
        assertTrue(com.example.data.download.MediaSnifferBridge.isDetectableMediaUrl("https://cdn.example.com/clip.webm"))
        assertFalse(com.example.data.download.MediaSnifferBridge.isDetectableMediaUrl("https://cdn.example.com/index.html", "text/html"))

        val apkItem = com.example.data.model.DownloadItem(
            fileName = "silent-release.apk",
            url = "https://browser.silentbot.online/releases/silent-release.apk",
            downloadPath = "/tmp",
            totalBytes = 10_485_760L,
            downloadedBytes = 10_485_760L,
            status = com.example.data.model.DownloadStatus.COMPLETED,
            mimeType = com.example.data.download.ApkInstallerHelper.APK_MIME_TYPE,
            sha256Hex = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            sourceDomain = "browser.silentbot.online"
        )
        assertTrue(apkItem.isApkPackage)
        val meta = com.example.data.download.ApkInstallerHelper.buildPackageMetadata(apkItem)
        assertEquals("01234567…89abcdef", meta.sha256Preview)
        assertEquals("10.00 MB", meta.formattedSize)
        assertEquals("browser.silentbot.online", meta.sourceDomain)
        assertTrue(meta.safetyNote.contains("SHA-256"))
    }

    @Test
    fun multiQualityVideoDownloader_buildsOptionsConvertsFileNameAndParsesHlsVariants() {
        val streams = listOf(
            com.example.data.download.DetectedMediaStream(
                id = "s1080",
                url = "https://cdn.example.com/clip_1080p.mp4",
                title = "Feature Trailer",
                mimeType = "video/mp4",
                resolutionLabel = "1080p",
                sizeBytes = 50L * 1024L * 1024L
            ),
            com.example.data.download.DetectedMediaStream(
                id = "s480",
                url = "https://cdn.example.com/clip_480p.mp4",
                title = "Feature Trailer",
                mimeType = "video/mp4",
                resolutionLabel = "480p",
                sizeBytes = 14L * 1024L * 1024L
            )
        )

        assertEquals("1080p", com.example.data.download.MediaSnifferBridge.highestResolutionLabel(streams))

        val multiOptions = com.example.data.download.MediaSnifferBridge.buildQualityOptionsForStreams(
            pageStreams = streams,
            primaryUrl = "https://cdn.example.com/clip_1080p.mp4",
            primaryMime = "video/mp4",
            primarySizeBytes = 50L * 1024L * 1024L,
            primaryResolutionLabel = "1080p"
        )
        assertEquals(4, multiOptions.size)
        assertTrue(multiOptions.first { it.tier == com.example.data.download.VideoQualityTier.Q1080P }.isAvailable)
        assertFalse(multiOptions.first { it.tier == com.example.data.download.VideoQualityTier.Q720P }.isAvailable)
        assertTrue(multiOptions.first { it.tier == com.example.data.download.VideoQualityTier.Q480P }.isAvailable)
        assertTrue(multiOptions.first { it.tier == com.example.data.download.VideoQualityTier.AUDIO_ONLY }.isAvailable)

        assertEquals(
            "feature_audio.m4a",
            com.example.data.download.MediaSnifferBridge.applyQualityToFileName(
                "feature_1080p.mp4",
                com.example.data.download.VideoQualityTier.AUDIO_ONLY
            )
        )
        assertEquals(
            "feature_720p.mp4",
            com.example.data.download.MediaSnifferBridge.applyQualityToFileName(
                "feature_audio.m4a",
                com.example.data.download.VideoQualityTier.Q720P
            )
        )

        val hlsPlaylist = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=3500000,RESOLUTION=1920x1080
            variants/high.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=1280x720
            variants/mid.m3u8
        """.trimIndent()
        val parsedHls = com.example.data.download.MediaSnifferBridge.parseHlsMasterVariants(
            "https://cdn.example.com/master.m3u8",
            hlsPlaylist
        )
        assertEquals(2, parsedHls.size)
        assertEquals("https://cdn.example.com/variants/high.m3u8", parsedHls[0].url)
        assertEquals("1080p", parsedHls[0].resolutionLabel)
        assertEquals("720p", parsedHls[1].resolutionLabel)

        assertEquals(
            com.example.data.download.DownloadPreferencesStore.QUALITY_ASK,
            com.example.data.download.DownloadPreferencesStore.normalizeVideoQuality("unknown")
        )
        assertEquals(
            com.example.data.download.DownloadPreferencesStore.QUALITY_AUDIO_ONLY,
            com.example.data.download.DownloadPreferencesStore.normalizeVideoQuality("audio only")
        )

        val audioItem = com.example.data.model.DownloadItem(
            fileName = "soundtrack_audio.m4a",
            url = "https://cdn.example.com/clip_1080p.mp4",
            downloadPath = "/tmp",
            totalBytes = 4_000_000L,
            downloadedBytes = 4_000_000L,
            status = com.example.data.model.DownloadStatus.COMPLETED,
            mimeType = "audio/mp4",
            formatTag = "M4A Audio"
        )
        assertTrue(audioItem.isAudioMedia)
        assertEquals(com.example.data.model.DownloadCategory.FILES, audioItem.category)
        assertEquals("M4A Audio", audioItem.resolvedFormatBadge)
    }

    @Test
    fun apkInstallerHelper_enforcesPlayCreatorProgramComplianceAndRejectsInAppApkInstall() {
        val policySummary = com.example.data.download.ApkInstallerHelper.getCreatorProgramPolicySummary()
        assertTrue(policySummary.contains("Play Creator Program Compliant"))
        assertFalse(policySummary.contains("REQUEST_INSTALL_PACKAGES"))

        assertTrue(
            com.example.data.download.ApkInstallerHelper.isApkFile(
                "silent-release.apk",
                null
            )
        )
        assertFalse(
            com.example.data.download.ApkInstallerHelper.isApkFile(
                "notes.txt",
                "text/plain"
            )
        )
    }
}

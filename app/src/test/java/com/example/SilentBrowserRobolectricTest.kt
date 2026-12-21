package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.http.SslError
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.aistudio.silentbrowser.xkpztv.R
import com.example.data.extension.ExtensionManager
import com.example.data.local.AppDatabase
import com.example.data.local.BrowserPreferencesDataStore
import com.example.data.model.BrowserTab
import com.example.data.model.EngineMode
import com.example.data.model.HistoryItem
import com.example.data.model.SearchEngine
import com.example.data.model.SyncConflictItem
import com.example.data.model.SyncConflictResolution
import com.example.data.network.NetworkRequestInterceptor
import com.example.data.network.SearchSuggestionService
import com.example.data.security.CryptoVault
import com.example.data.security.PermissionOnboardingManager
import com.example.data.security.ProximityPanicSensorController
import com.example.model.RotationMode
import com.example.model.SafariEngineScripts
import com.example.model.SpoofProfileCatalog
import com.example.model.SpoofProfileId
import com.example.rotation.RotationAndSpoofController
import com.example.ui.components.DownloadConfirmationBottomSheet
import com.example.ui.components.Omnibox
import com.example.ui.components.PermissionGateDialog
import com.example.ui.components.SyncConflictResolutionModal
import com.example.ui.components.WebViewNavigationHelper
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.ScreenDestination
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSensor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SilentBrowserRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appMetadata_matchesResources() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Silent Browser", context.getString(R.string.app_name))
        assertEquals("browser.silentbot.online", context.getString(R.string.publish_domain))
    }

    @Test
    fun webViewNavigationHelper_handlesIntentFallbackAndHttpsUpgrades() {
        assertEquals(
            "https://example.org/path",
            WebViewNavigationHelper.normalizeTargetUrl("http://example.org/path", httpsEverywhereEnabled = true)
        )
        assertEquals(
            "http://example.org/path",
            WebViewNavigationHelper.normalizeTargetUrl(
                "http://example.org/path",
                httpsEverywhereEnabled = true,
                bypassHttpsUpgrade = true
            )
        )

        val intentUri =
            "intent://open/page#Intent;scheme=customapp;package=com.unknown.app;S.browser_fallback_url=https%3A%2F%2Fexample.com%2Ffallback;end"
        val parsed = WebViewNavigationHelper.buildExternalSchemeIntent(intentUri)
        assertNotNull(parsed)
        assertNull(parsed?.component)
        assertNull(parsed?.selector)
        assertTrue(parsed?.categories?.contains(Intent.CATEGORY_BROWSABLE) == true)
        assertEquals(
            "https://example.com/fallback",
            WebViewNavigationHelper.extractFallbackHttpUrl(parsed)
        )

        val telIntent = WebViewNavigationHelper.buildExternalSchemeIntent("tel:+15304816886")
        assertNotNull(telIntent)
        assertNull(WebViewNavigationHelper.extractFallbackHttpUrl(telIntent))
        assertEquals(
            "Certificate has expired",
            WebViewNavigationHelper.describeSslError(SslError.SSL_EXPIRED)
        )
    }

    @Test
    fun searchEngine_encodesQueriesWithSpacesAndSpecialCharacters() {
        val url = SearchEngine.SILENT.buildSearchUrl("c++ privacy & security 2026")
        assertTrue(url.startsWith("https://duckduckgo.com/?q="))
        assertTrue(url.contains("c%2B%2B+privacy+%26+security+2026"))
        assertFalse(url.contains(" "))
    }

    @Test
    fun searchSuggestionService_blocksHistoryAndWebCallsInIncognito() = runBlocking {
        val bookmarks = listOf(
            com.example.data.model.Bookmark(
                id = 1L,
                title = "Silent Portal",
                url = "https://browser.silentbot.online/",
                folder = "Favorites"
            )
        )
        val history = listOf(
            com.example.data.model.HistoryItem(
                id = 2L,
                title = "Silent History Secret",
                url = "https://example.org/secret"
            )
        )

        val suggestions = SearchSuggestionService.getMultiEngineSuggestions(
            query = "Silent",
            activeEngine = SearchEngine.SILENT,
            bookmarks = bookmarks,
            history = history,
            includeWebEngines = true,
            isIncognito = true
        )

        assertTrue(suggestions.any { it.type == com.example.data.network.SuggestionType.BOOKMARK })
        assertFalse(suggestions.any { it.type == com.example.data.network.SuggestionType.HISTORY })
        assertFalse(suggestions.any { it.type == com.example.data.network.SuggestionType.QUERY })
    }

    @Test
    fun cryptoVault_roundTripsSecretsSafely() {
        val secret = "T0p\$ecret!Pass#2026"
        val encrypted = CryptoVault.encrypt(secret)
        assertTrue(encrypted.ciphertext.isNotBlank())
        assertTrue(encrypted.iv.isNotBlank())
        assertNotEquals(secret, encrypted.ciphertext)
        assertEquals(secret, CryptoVault.decrypt(encrypted.ciphertext, encrypted.iv))
        assertEquals("", CryptoVault.decrypt("", ""))
    }

    @Test
    fun browserViewModel_normalizesSearchVsUrlsAndIsolatesTabs() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)

        vm.openUrl("localhost:8080/health")
        assertEquals("http://localhost:8080/health", vm.activeTab?.url)

        vm.openUrl("what is silent browser")
        assertTrue(vm.activeTab?.url?.startsWith("https://duckduckgo.com/?q=what+is+silent+browser") == true)

        val firstTabId = vm.activeTab!!.id
        vm.createNewTab(initialUrl = "https://example.org", isIncognito = true)
        val incognitoTab = vm.activeTab!!
        assertNotEquals(firstTabId, incognitoTab.id)
        assertTrue(incognitoTab.isIncognito)
        assertEquals("https://example.org", incognitoTab.url)

        vm.closeTab(incognitoTab.id)
        assertEquals(firstTabId, vm.activeTab?.id)
    }

    @Test
    fun syncConflictResolutionModal_invokesAllThreeStrategies() {
        val sampleConflict = SyncConflictItem(
            id = "conflict_1",
            itemType = "bookmark",
            url = "https://browser.silentbot.online/",
            localTitle = "Silent Browser Local",
            remoteTitle = "Silent Browser Remote",
            localFolder = "Security",
            remoteFolder = "Tools",
            localCategory = "Privacy",
            remoteCategory = "General",
            localIsPinned = true,
            remoteIsPinned = false,
            localVisitCount = 9,
            remoteVisitCount = 4,
            localTimestamp = 2000L,
            remoteTimestamp = 1500L
        )
        var picked: SyncConflictResolution? = null

        composeRule.setContent {
            MyApplicationTheme {
                SyncConflictResolutionModal(
                    conflict = sampleConflict,
                    onResolve = { picked = it },
                    onDismiss = {},
                    remainingCount = 2
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sync_resolution_keep_local_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(SyncConflictResolution.KEEP_LOCAL, picked)

        composeRule.onNodeWithTag("sync_resolution_use_remote_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(SyncConflictResolution.USE_REMOTE, picked)

        composeRule.onNodeWithTag("sync_resolution_merge_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(SyncConflictResolution.MERGE, picked)
    }

    @Test
    fun webViewNavigationHelper_rejectsUnsafeFileAndJavascriptExternalIntents() {
        assertNull(WebViewNavigationHelper.buildExternalSchemeIntent("file:///etc/hosts"))
        assertNull(WebViewNavigationHelper.buildExternalSchemeIntent("content://com.android.contacts/data/1"))
        assertNull(WebViewNavigationHelper.buildExternalSchemeIntent("javascript:alert(1)"))
    }

    @Test
    fun browserViewModel_perHostHttpExceptionAndEngineModeAndCustomUaPersist() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)

        vm.toggleHttpsEverywhere(true)
        vm.openUrl("http://legacy.internal.example/page")
        assertEquals("https://legacy.internal.example/page", vm.activeTab?.url)

        vm.allowHttpHost("https://legacy.internal.example/page")
        vm.openUrl("http://legacy.internal.example/page")
        assertEquals("http://legacy.internal.example/page", vm.activeTab?.url)

        // Non-exempt host still upgrades to HTTPS
        vm.openUrl("http://other.example.org/test")
        assertEquals("https://other.example.org/test", vm.activeTab?.url)

        // EngineMode actively enforces runtime posture
        vm.toggleDoNotTrack(false)
        vm.toggleShieldedIp(false)
        vm.setEngineMode(EngineMode.TAILS_AMNESIC)
        assertTrue(vm.doNotTrackEnabled.value)
        assertTrue(vm.shieldedIpEnabled.value)
        assertTrue(vm.autoPurgeOnTabClosure.value)
        assertTrue(vm.activeTab?.isIncognito == true)

        // Custom UA persists across calls
        val customUa = "SilentAuditAgent/11.0 (Android)"
        vm.setCustomUserAgent(customUa)
        assertEquals(SpoofProfileId.CUSTOM, vm.identityState.value.activeProfileId)
        assertEquals(customUa, vm.getUserAgentString())
    }

    @Test
    fun extensionManager_persistsTogglesAndCustomScriptsInPreferences() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("ext_persist_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        ExtensionManager.resetToDefaults()
        ExtensionManager.initPrefs(prefs)
        ExtensionManager.toggleExtension("dark_reader_oled", true)
        val installed = ExtensionManager.installCustomExtension(
            name = "Audit Script",
            description = "Test injection",
            script = "console.log('silent_audit');"
        )

        // Re-initialize from prefs to confirm durability
        ExtensionManager.initPrefs(prefs)
        val restored = ExtensionManager.extensions.value
        assertTrue(restored.first { it.id == "dark_reader_oled" }.isEnabled)
        assertTrue(restored.any { it.id == installed.id && it.name == "Audit Script" })
        assertTrue(ExtensionManager.getCombinedContentScripts().contains("silent_audit"))

        ExtensionManager.removeExtension(installed.id)
        ExtensionManager.resetToDefaults()
        prefs.edit().clear().commit()
    }

    @Test
    fun browserViewModel_closeAllTabsPreservesHistoryWhilePanicPurgeWipesAll() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dao = AppDatabase.getInstance(app).historyDao()
        dao.clearAllHistory()
        dao.insertHistory(HistoryItem(title = "Saved Page", url = "https://silentbot.online/docs"))

        val vm = BrowserViewModel(app)
        vm.createNewTab(initialUrl = "https://example.org", isIncognito = false)
        vm.createNewTab(initialUrl = "https://private.example.org", isIncognito = true)
        assertTrue(vm.tabs.value.size >= 3)

        vm.closeAllTabs()
        assertEquals(1, vm.tabs.value.size)
        assertEquals("about:blank", vm.activeTab?.url)
        // History must still be present after non-destructive closeAllTabs
        assertEquals(1, dao.getAllHistoryOnce().size)

        vm.allowHttpHost("legacy.example.com")
        vm.panicPurge()
        kotlinx.coroutines.delay(150)
        assertTrue(vm.allowedHttpHosts.value.isEmpty())
        assertTrue(vm.downloads.value.isEmpty())
        assertFalse(vm.isLoggedIn.value)
        assertEquals(0, dao.getAllHistoryOnce().size)
    }

    @Test
    fun omnibox_rendersStopButtonWhileLoadingAndReloadWhenIdle() {
        var stopClicks = 0
        var reloadClicks = 0
        val loadingTab = BrowserTab(title = "Loading", url = "https://example.org", isLoading = true, progress = 45)
        val idleTab = loadingTab.copy(isLoading = false, progress = 100)
        val tabState = androidx.compose.runtime.mutableStateOf(loadingTab)

        composeRule.setContent {
            MyApplicationTheme {
                Omnibox(
                    activeTab = tabState.value,
                    openTabsCount = 1,
                    currentSearchEngine = SearchEngine.SILENT,
                    suggestions = emptyList(),
                    isFetchingSuggestions = false,
                    onSearchEngineSelected = {},
                    onUrlSubmit = {},
                    onSearchWithEngine = { _, _ -> },
                    onQueryChanged = {},
                    onClearSuggestions = {},
                    onReload = { reloadClicks++ },
                    onStopLoading = { stopClicks++ },
                    onOpenDashboard = {},
                    onOpenTabsOverview = {},
                    onOpenMenu = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("omnibox_stop_button").performClick()
        assertEquals(1, stopClicks)
        assertEquals(0, reloadClicks)

        tabState.value = idleTab
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("omnibox_reload_button").performClick()
        assertEquals(1, reloadClicks)
    }

    private fun createSensorEvent(sensor: Sensor, values: FloatArray): SensorEvent {
        val constructor = SensorEvent::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType)
        constructor.isAccessible = true
        val event = constructor.newInstance(values.size)
        val sensorField = SensorEvent::class.java.getDeclaredField("sensor")
        sensorField.isAccessible = true
        sensorField.set(event, sensor)
        System.arraycopy(values, 0, event.values, 0, values.size)
        return event
    }

    @Test
    fun proximityPanicSensorController_triggersPanicWipeOnCoveredOrFaceDownAndUnregistersOnStop() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val shadowSensorManager = Shadows.shadowOf(sensorManager)

        val proximitySensor = ShadowSensor.newInstance(Sensor.TYPE_PROXIMITY)
        val accelerometerSensor = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
        shadowSensorManager.addSensor(proximitySensor)
        shadowSensorManager.addSensor(accelerometerSensor)

        val dao = AppDatabase.getInstance(app).historyDao()
        dao.clearAllHistory()
        dao.insertHistory(HistoryItem(title = "Sensitive Entry", url = "https://vault.example.org"))

        val vm = BrowserViewModel(app)
        vm.createNewTab(initialUrl = "https://vault.example.org", isIncognito = false)
        vm.allowHttpHost("http-only.example.org")
        assertTrue(vm.allowedHttpHosts.value.isNotEmpty())

        var nowMs = 50_000L
        var triggerCount = 0
        val controller = ProximityPanicSensorController(
            context = app,
            onPanicTriggered = {
                triggerCount++
                vm.triggerPanicWipe()
            },
            clockMs = { nowMs }
        )

        assertTrue(controller.hasAnyPanicSensor)
        assertTrue(controller.start())
        assertTrue(shadowSensorManager.hasListener(controller.sensorListener, proximitySensor))
        assertTrue(shadowSensorManager.hasListener(controller.sensorListener, accelerometerSensor))

        // 1. Covered gesture triggers triggerPanicWipe()
        controller.sensorListener.onSensorChanged(createSensorEvent(proximitySensor, floatArrayOf(5.0f)))
        controller.sensorListener.onSensorChanged(createSensorEvent(proximitySensor, floatArrayOf(0.0f)))
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        kotlinx.coroutines.delay(150)

        assertEquals(1, triggerCount)
        assertTrue(vm.allowedHttpHosts.value.isEmpty())
        assertEquals(0, dao.getAllHistoryOnce().size)

        // 2. After cooldown, sustained face-down accelerometer orientation triggers triggerPanicWipe()
        nowMs += 2_500L
        vm.allowHttpHost("reseeded.example.org")
        controller.sensorListener.onSensorChanged(createSensorEvent(accelerometerSensor, floatArrayOf(0.0f, 0.0f, 9.8f)))
        controller.sensorListener.onSensorChanged(createSensorEvent(accelerometerSensor, floatArrayOf(0.1f, -0.1f, -9.6f)))
        nowMs += 300L
        controller.sensorListener.onSensorChanged(createSensorEvent(accelerometerSensor, floatArrayOf(0.0f, 0.0f, -9.8f)))
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        kotlinx.coroutines.delay(150)

        assertEquals(2, triggerCount)
        assertTrue(vm.allowedHttpHosts.value.isEmpty())

        // 3. stop() unregisters listeners cleanly
        controller.stop()
        assertFalse(shadowSensorManager.hasListener(controller.sensorListener))
    }

    @Test
    fun permissionOnboardingManager_andDataStorePersistOnboardingState() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(PermissionOnboardingManager.isNotificationPermissionRequired())
        assertNotNull(PermissionOnboardingManager.createRequestDefaultBrowserIntent(context))
        val snapshot = PermissionOnboardingManager.snapshot(context)
        assertTrue(snapshot.notificationRequired)

        BrowserPreferencesDataStore.saveOnboardingCompleted(context, true)
        val stored = BrowserPreferencesDataStore.observeSettings(context).first()
        assertTrue(stored.onboardingCompleted)
    }

    @Test
    fun permissionGateDialog_advancesThroughStepsAndCompletesOnboarding() {
        var completed = false
        composeRule.setContent {
            MyApplicationTheme {
                PermissionGateDialog(
                    onOpenTerms = {},
                    onComplete = { completed = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("permission_gate_dialog").assertExists()
        composeRule.onNodeWithTag("onboarding_step1_continue").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("onboarding_finish_button").performClick()
        composeRule.waitForIdle()
        assertTrue(completed)
    }

    @Test
    fun firstInstallOnboarding_startBrowsingAndSkipRouteDirectlyToSilentSearchHome() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = app.getSharedPreferences("silent_browser_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val vm = BrowserViewModel(app)
        assertFalse(vm.hasCompletedOnboarding.value)
        assertFalse(vm.showOnboardingGate.value)
        assertEquals(ScreenDestination.DASHBOARD, vm.currentScreen.value)
        assertEquals(1, vm.tabs.value.size)
        assertEquals("tab-silent-home", vm.tabs.value.first().id)

        composeRule.setContent {
            MyApplicationTheme {
                OnboardingScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_screen").assertExists()
        composeRule.onNodeWithTag("onboarding_engine_brave").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_theme_midnight").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_start_browsing_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(vm.hasCompletedOnboarding.value)
        assertTrue(prefs.getBoolean("has_completed_onboarding", false))
        assertEquals(SearchEngine.BRAVE, vm.activeSearchEngine.value)
        assertEquals(AppThemePreset.MIDNIGHT, vm.selectedThemePreset.value)
        assertTrue(vm.adblockEnabled.value)
        assertEquals(ScreenDestination.DASHBOARD, vm.currentScreen.value)
        assertNotEquals(ScreenDestination.PRIVACY_DASHBOARD, vm.currentScreen.value)
        assertEquals("tab-silent-home", vm.activeTabId.value)

        // First search after onboarding opens in a new tab and never redirects to Privacy Dashboard
        vm.submitSearchOrUrl("kotlin coroutine error")
        assertEquals(2, vm.tabs.value.size)
        assertEquals(ScreenDestination.BROWSER, vm.currentScreen.value)
        assertTrue(vm.activeTab?.url?.startsWith("https://search.brave.com/search?q=") == true)

        // Verify Skip flow and subsequent launch skipping
        prefs.edit().clear().commit()
        val freshVm = BrowserViewModel(app)
        assertFalse(freshVm.hasCompletedOnboarding.value)
        freshVm.skipFirstRunSetup()
        assertTrue(freshVm.hasCompletedOnboarding.value)
        assertTrue(freshVm.adblockEnabled.value)
        assertEquals(ScreenDestination.DASHBOARD, freshVm.currentScreen.value)
        assertEquals("tab-silent-home", freshVm.activeTabId.value)

        val relaunchedVm = BrowserViewModel(app)
        assertTrue(relaunchedVm.hasCompletedOnboarding.value)
        assertEquals(ScreenDestination.DASHBOARD, relaunchedVm.currentScreen.value)
    }

    @Test
    fun browserViewModel_multiTabAndMultiEngineIsolation() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)

        // 1. Searching "what is silent browser" on Silent Search spawns a new tab while keeping tab-silent-home pinned
        vm.submitSearchOrUrl("what is silent browser", engineOverride = SearchEngine.SILENT)
        assertEquals(2, vm.tabs.value.size)
        assertEquals("tab-silent-home", vm.tabs.value.first().id)
        val tab1 = vm.activeTab!!
        assertEquals(SearchEngine.SILENT, tab1.searchEngine)
        assertEquals(SearchEngine.DUCKDUCKGO, tab1.routedEngine)
        assertTrue(tab1.url.contains("duckduckgo.com"))
        assertTrue(tab1.url.contains("what+is+silent+browser"))
        val tab1Id = tab1.id
        assertEquals(tab1Id, vm.activeTabId.value)

        // 2. User taps + New Tab -> activeTabId == tab2.id, tab2.url == "", tab1.url remains intact
        vm.createNewTab(initialUrl = "")
        val tab2 = vm.activeTab!!
        val tab2Id = tab2.id
        assertNotEquals(tab1Id, tab2Id)
        assertEquals(tab2Id, vm.activeTabId.value)
        assertEquals("", tab2.url)

        val reloadedTab1 = vm.tabs.value.find { it.id == tab1Id }!!
        assertTrue(reloadedTab1.url.contains("what+is+silent+browser"))

        // 3. User switches Tab 2's engine to DuckDuckGo and searches "kotlin compose" -> activeTabId stays tab2.id, tab2.url loads DuckDuckGo, switching back to tab1 still shows Tab 1's Silent Search page
        vm.submitSearchOrUrl("kotlin compose", engineOverride = SearchEngine.DUCKDUCKGO, openInNewTab = false)
        val activeAfterSearch = vm.activeTab!!
        assertEquals(tab2Id, activeAfterSearch.id)
        assertEquals(SearchEngine.DUCKDUCKGO, activeAfterSearch.searchEngine)
        assertTrue(activeAfterSearch.url.contains("duckduckgo.com"))
        assertTrue(activeAfterSearch.url.contains("kotlin+compose"))

        // Switch back to tab1
        vm.selectTab(tab1Id)
        assertEquals(tab1Id, vm.activeTabId.value)
        assertEquals(reloadedTab1.url, vm.activeTab?.url)
        assertEquals(SearchEngine.SILENT, vm.activeTab?.searchEngine)
    }

    @Test
    fun silentSearch_keywordIntentRouterAndPinnedHomeSpawnsNewTab() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)

        // Default pinned Silent Home tab
        assertEquals(SearchEngine.SILENT, vm.activeSearchEngine.value)
        assertEquals("tab-silent-home", vm.activeTabId.value)
        assertEquals(1, vm.tabs.value.size)

        // 1. Developer/code query -> Brave Search in brand-new Tab 2
        vm.submitSearchOrUrl("kotlin coroutine error")
        assertEquals(2, vm.tabs.value.size)
        assertEquals("tab-silent-home", vm.tabs.value.first().id)
        val devTab = vm.activeTab!!
        assertNotEquals("tab-silent-home", devTab.id)
        assertEquals(SearchEngine.SILENT, devTab.searchEngine)
        assertEquals(SearchEngine.BRAVE, devTab.routedEngine)
        assertTrue(devTab.url.startsWith("https://search.brave.com/search?q="))

        // 2. Going Home switches back to tab-silent-home without closing Tab 2
        vm.goHome()
        assertEquals("tab-silent-home", vm.activeTabId.value)
        assertEquals(2, vm.tabs.value.size)

        // 3. Real-time query from Home -> Google in Tab 3
        vm.submitSearchOrUrl("weather new york")
        assertEquals(3, vm.tabs.value.size)
        val weatherTab = vm.activeTab!!
        assertEquals(SearchEngine.GOOGLE, weatherTab.routedEngine)
        assertTrue(weatherTab.url.startsWith("https://www.google.com/search?q="))

        // 4. Visual media query from Home -> Bing in Tab 4
        vm.goHome()
        vm.submitSearchOrUrl("4k dark wallpaper")
        assertEquals(4, vm.tabs.value.size)
        val mediaTab = vm.activeTab!!
        assertEquals(SearchEngine.BING, mediaTab.routedEngine)
        assertTrue(mediaTab.url.startsWith("https://www.bing.com/search?q="))

        // 5. Verify direct resolveSilentSearchRoute classifications for remaining categories
        val privacyRoute = com.example.data.model.resolveSilentSearchRoute("best privacy practices")
        assertEquals(SearchEngine.STARTPAGE, privacyRoute.resolvedEngine)
        assertTrue(privacyRoute.targetUrl.startsWith("https://www.startpage.com/sp/search?query="))

        val ecoRoute = com.example.data.model.resolveSilentSearchRoute("solar climate action")
        assertEquals(SearchEngine.ECOSIA, ecoRoute.resolvedEngine)
        assertTrue(ecoRoute.targetUrl.startsWith("https://www.ecosia.org/search?q="))

        val indieRoute = com.example.data.model.resolveSilentSearchRoute("self-hosted rss reader")
        assertEquals(SearchEngine.QWANT, indieRoute.resolvedEngine)
        assertTrue(indieRoute.targetUrl.startsWith("https://www.qwant.com/?q="))

        val directRoute = com.example.data.model.resolveSilentSearchRoute("example.com")
        assertTrue(directRoute.isDirectUrl)
        assertFalse(directRoute.routedViaSilentSearch)
        assertEquals(SearchEngine.SILENT, directRoute.resolvedEngine)
        assertEquals("https://example.com", directRoute.targetUrl)
    }

    @Test
    fun rotationAndSpoofController_defaultsToGlobalRotateAndRespectsSystemOrientation() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("silent_browser_identity_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val controller = RotationAndSpoofController(app)
        assertEquals(RotationMode.SENSOR_AUTO, controller.state.value.rotationMode)
        assertEquals("Global Rotate", controller.state.value.rotationMode.label)
        assertFalse(controller.state.value.lockRotationOnApply)

        val activityController = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = activityController.get()

        controller.applyOrientationToActivity(activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, activity.requestedOrientation)

        controller.selectSpoofProfile(SpoofProfileId.DESKTOP_LINUX, activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, activity.requestedOrientation)

        controller.setRotationMode(RotationMode.LANDSCAPE_LOCK, activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, activity.requestedOrientation)

        controller.setRotationMode(RotationMode.PORTRAIT_LOCK, activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation)

        controller.setLockRotationOnApply(true, activity)
        controller.setRotationMode(RotationMode.FOLLOW_PROFILE, activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, activity.requestedOrientation)

        controller.setRotationMode(RotationMode.SENSOR_AUTO, activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, activity.requestedOrientation)
        activityController.destroy()
    }

    @Test
    fun mainActivity_proximitySensorListener_triggersPanicWipeWhenNear() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("silent_browser_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("proximity_panic_enabled", true)
            .putBoolean("onboarding_completed", true)
            .commit()
        BrowserPreferencesDataStore.saveProximityPanicEnabled(app, true)
        BrowserPreferencesDataStore.saveOnboardingCompleted(app, true)

        val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val shadowSensorManager = Shadows.shadowOf(sensorManager)
        val proximitySensor = ShadowSensor.newInstance(Sensor.TYPE_PROXIMITY)
        Shadows.shadowOf(proximitySensor).setMaximumRange(5.0f)
        shadowSensorManager.addSensor(proximitySensor)

        val dao = AppDatabase.getInstance(app).historyDao()
        dao.clearAllHistory()
        dao.insertHistory(HistoryItem(title = "Confidential Session", url = "https://secret.example.org"))

        val activityController = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = activityController.get()
        assertTrue(activity is SensorEventListener)
        ShadowLooper.idleMainLooper()

        val actSensorManager = activity.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        assertNotNull("Default proximity sensor must exist", actSensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY))
        assertTrue(
            "SensorManager should have MainActivity registered (isRegistered=${activity.isPanicSensorRegistered()})",
            Shadows.shadowOf(actSensorManager).hasListener(activity, proximitySensor)
        )
        assertTrue(shadowSensorManager.hasListener(activity, proximitySensor))

        // Transition from uncovered (5.0f) to near (0.0f) triggers triggerPanicWipe()
        activity.onSensorChanged(createSensorEvent(proximitySensor, floatArrayOf(5.0f)))
        activity.onSensorChanged(createSensorEvent(proximitySensor, floatArrayOf(0.0f)))
        ShadowLooper.idleMainLooper()
        kotlinx.coroutines.delay(150)

        assertEquals(0, dao.getAllHistoryOnce().size)

        activityController.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
        assertFalse(shadowSensorManager.hasListener(activity))
    }

    @Test
    fun browserViewModel_defaultsToDefaultAndroidAndSupportsFullIphoneSafariWorkflowAndPersistence() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("silent_browser_identity_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("silent_browser_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val freshController = RotationAndSpoofController(app)
        assertEquals(SpoofProfileId.DEFAULT_ANDROID, freshController.state.value.activeProfileId)
        assertTrue(freshController.currentProfile().userAgent.contains("Pixel 9 Pro"))

        val vm = BrowserViewModel(app)
        assertEquals(SpoofProfileId.DEFAULT_ANDROID, vm.identityState.value.activeProfileId)
        assertEquals(SpoofProfileCatalog.DEFAULT_ANDROID_USER_AGENT, vm.getUserAgentString())

        // Switch to iPhone Safari
        vm.selectSpoofProfile(SpoofProfileId.IPHONE_SAFARI)
        ShadowLooper.idleMainLooper()
        assertEquals(SpoofProfileId.IPHONE_SAFARI, vm.identityState.value.activeProfileId)
        assertEquals(SpoofProfileCatalog.IPHONE_SAFARI_USER_AGENT, vm.getUserAgentString())
        assertTrue(NetworkRequestInterceptor.isIphoneSafariActive)

        // Verify NetworkRequestInterceptor strips Android WebView client-hint headers in Safari mode
        var capturedRequest: Request? = null
        val chain = object : Interceptor.Chain {
            val req = Request.Builder()
                .url("https://silentbot.online/check")
                .header("X-Requested-With", "com.aistudio.silentbrowser.xkpztv")
                .header("Sec-CH-UA", "\"Android WebView\";v=\"131\"")
                .header("Sec-CH-UA-Mobile", "?1")
                .header("Sec-CH-UA-Platform", "\"Android\"")
                .build()
            override fun request(): Request = req
            override fun proceed(request: Request): Response {
                capturedRequest = request
                return Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("ok".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            override fun connection() = null
            override fun call(): okhttp3.Call = throw UnsupportedOperationException()
            override fun connectTimeoutMillis() = 5000
            override fun withConnectTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
            override fun readTimeoutMillis() = 5000
            override fun withReadTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
            override fun writeTimeoutMillis() = 5000
            override fun withWriteTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
        }
        NetworkRequestInterceptor.intercept(chain)
        assertNotNull(capturedRequest)
        assertNull(capturedRequest!!.header("X-Requested-With"))
        assertNull(capturedRequest!!.header("Sec-CH-UA"))
        assertNull(capturedRequest!!.header("Sec-CH-UA-Mobile"))
        assertNull(capturedRequest!!.header("Sec-CH-UA-Platform"))

        // Verify per-tab Request Desktop Website switches only active tab UA to macOS Desktop Safari
        vm.toggleActiveTabDesktopSite()
        assertEquals(SpoofProfileCatalog.DESKTOP_SAFARI_USER_AGENT, vm.getUserAgentString())
        vm.createNewTab(initialUrl = "")
        assertEquals(SpoofProfileCatalog.IPHONE_SAFARI_USER_AGENT, vm.getUserAgentString())

        // Verify popup blocking and DataStore persistence across recreation
        vm.toggleBlockPopups(false)
        val storedSettings = kotlinx.coroutines.withTimeout(5000L) {
            var latest = BrowserPreferencesDataStore.observeSettings(
                context = app,
                defaultTheme = vm.selectedThemePreset.value,
                defaultProximityPanic = false,
                defaultBiometricEnabled = true,
                defaultOnboardingCompleted = false
            ).first()
            while (latest.identityProfile != SpoofProfileId.IPHONE_SAFARI || latest.blockPopupsEnabled) {
                ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(25)
                latest = BrowserPreferencesDataStore.observeSettings(
                    context = app,
                    defaultTheme = vm.selectedThemePreset.value,
                    defaultProximityPanic = false,
                    defaultBiometricEnabled = true,
                    defaultOnboardingCompleted = false
                ).first()
            }
            latest
        }
        assertEquals(SpoofProfileId.IPHONE_SAFARI, storedSettings.identityProfile)
        assertFalse(storedSettings.blockPopupsEnabled)

        val recreatedVm = BrowserViewModel(app)
        kotlinx.coroutines.withTimeout(5000L) {
            while (recreatedVm.identityState.value.activeProfileId != SpoofProfileId.IPHONE_SAFARI ||
                recreatedVm.blockPopupsEnabled.value
            ) {
                ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(25)
            }
        }
        assertEquals(SpoofProfileId.IPHONE_SAFARI, recreatedVm.identityState.value.activeProfileId)
        assertFalse(recreatedVm.blockPopupsEnabled.value)

        // Restore default cleanly for isolation
        recreatedVm.selectSpoofProfile(SpoofProfileId.DEFAULT_ANDROID)
        recreatedVm.toggleBlockPopups(true)
        ShadowLooper.idleMainLooper()
        BrowserPreferencesDataStore.saveIdentityProfile(app, SpoofProfileId.DEFAULT_ANDROID)
        BrowserPreferencesDataStore.saveBlockPopupsEnabled(app, true)
    }

    @Test
    fun safariModeUi_rendersBottomCapsuleSheetAndSafariSystemSettingsCard() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)
        vm.selectSpoofProfile(SpoofProfileId.IPHONE_SAFARI)

        composeRule.setContent {
            MyApplicationTheme {
                BrowserScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("safari_bottom_capsule_bar").assertExists()
        composeRule.onNodeWithTag("safari_page_settings_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("safari_page_settings_sheet").assertExists()
        composeRule.onNodeWithTag("safari_reader_mode_toggle").performClick()
        composeRule.waitForIdle()
        assertTrue(vm.activeTab?.isReaderMode == true)

        composeRule.onNodeWithTag("safari_desktop_website_toggle").performClick()
        composeRule.waitForIdle()
        assertTrue(vm.activeTab?.requestDesktopSite == true)
        assertEquals(SpoofProfileCatalog.DESKTOP_SAFARI_USER_AGENT, vm.getUserAgentString())
    }

    @Test
    fun settingsScreen_showsSafariEngineCardWhenIphoneSafariSelected() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)
        vm.selectSpoofProfile(SpoofProfileId.IPHONE_SAFARI)

        composeRule.setContent {
            MyApplicationTheme {
                SettingsScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_lazy_column").performScrollToKey("identity_user_agent_section")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("spoof_profile_iphone_safari").assertExists()
        composeRule.onNodeWithTag("settings_lazy_column").performScrollToNode(hasTestTag("safari_block_popups_switch"))
        composeRule.onNodeWithTag("safari_system_settings_card").assertExists()
        composeRule.onNodeWithTag("safari_block_popups_switch").assertExists()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
    fun dashboardScreen_centeredHeroHeadlineAndUnfocusedRestingSearchCapsuleAt360dp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)

        composeRule.setContent {
            MyApplicationTheme {
                DashboardScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_hero_headline").assertExists().assertIsDisplayed()
        composeRule.onNodeWithText("Start Browsing - Without Footprint").assertIsDisplayed()
        composeRule.onNodeWithText("Self Control Manage Privacy & Security").assertIsDisplayed()

        // Hero headline and Search Capsule should share horizontal center at 360dp
        val headlineBounds = composeRule.onNodeWithTag("home_hero_headline").fetchSemanticsNode().boundsInRoot
        val capsuleBounds = composeRule.onNodeWithTag("dashboard_search_capsule").fetchSemanticsNode().boundsInRoot
        val headlineCenterX = (headlineBounds.left + headlineBounds.right) / 2f
        val capsuleCenterX = (capsuleBounds.left + capsuleBounds.right) / 2f
        assertTrue(
            "Expected hero headline center ($headlineCenterX) to match search capsule center ($capsuleCenterX)",
            kotlin.math.abs(headlineCenterX - capsuleCenterX) < 2.0f
        )

        // Search input starts unfocused so the capsule shows its resting border rather than focus ring
        composeRule.onNodeWithTag("dashboard_search_input").assertExists().assertIsNotFocused()
        composeRule.onNodeWithTag("dashboard_search_go_button").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_routed_engine_preview").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("feed_permission_banner").assertExists()
        composeRule.onNodeWithTag("top_command_hub_btn").assertExists()
        composeRule.onNodeWithTag("top_browser_settings_btn").assertExists()

        // Engine pill opens all 9 search engines
        composeRule.onNodeWithTag("dashboard_engine_pill").performClick()
        composeRule.waitForIdle()
        SearchEngine.entries.forEach { engine ->
            composeRule.onNodeWithTag("dashboard_engine_option_${engine.id}").assertExists()
        }
    }

    @Test
    fun browserScreen_defaultsToSingleTopBar_withShieldPopoverQuickMenuAndSettingsToggle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        runBlocking {
            BrowserPreferencesDataStore.saveIdentityProfile(app, SpoofProfileId.DEFAULT_ANDROID)
            BrowserPreferencesDataStore.saveShowSecondaryToolbar(app, false)
        }
        val vm = BrowserViewModel(app)
        vm.selectSpoofProfile(SpoofProfileId.DEFAULT_ANDROID)
        assertFalse(vm.showSecondaryToolbar.value)

        composeRule.setContent {
            MyApplicationTheme {
                BrowserScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        // Row 1 controls are visible; Row 2 secondary toolbar is hidden by default
        composeRule.onNodeWithTag("omnibox_shield_button").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("omnibox_input").assertExists()
        composeRule.onNodeWithTag("tabs_overview_button").assertExists()
        composeRule.onNodeWithTag("browser_menu_button").assertExists()
        composeRule.onNodeWithTag("browser_bar_back_button").assertDoesNotExist()
        composeRule.onNodeWithTag("browser_bar_forward_button").assertDoesNotExist()

        // Tapping Shield opens compact Site Shield & DNT/GPC popover
        composeRule.onNodeWithTag("omnibox_shield_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("omnibox_shield_popover").assertExists()
        composeRule.onNodeWithTag("omnibox_shield_adblock_item").assertExists()
        composeRule.onNodeWithTag("omnibox_shield_privacy_item").assertExists()

        // Tapping overflow menu reveals quick navigation actions, Command Hub, and Settings
        composeRule.onNodeWithTag("browser_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_back_btn").assertExists()
        composeRule.onNodeWithTag("menu_forward_btn").assertExists()
        composeRule.onNodeWithTag("menu_reload_btn").assertExists()
        composeRule.onNodeWithTag("menu_bookmark_btn").assertExists()
        composeRule.onNodeWithTag("menu_home_btn").assertExists()
        composeRule.onNodeWithTag("menu_command_hub_btn").assertExists()
        composeRule.onNodeWithTag("menu_settings_btn").assertExists()

        // Enabling Show Secondary Navigation Toolbar reveals Row 2 controls
        vm.setShowSecondaryToolbar(true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_bar_back_button").assertExists()
        composeRule.onNodeWithTag("browser_bar_forward_button").assertExists()
    }

    @Test
    fun settingsScreen_togglesSecondaryNavigationToolbarAndUpdatesViewModel() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        runBlocking {
            BrowserPreferencesDataStore.saveShowSecondaryToolbar(app, true)
        }
        val vm = BrowserViewModel(app)
        vm.setShowSecondaryToolbar(true)
        assertTrue(vm.showSecondaryToolbar.value)

        composeRule.setContent {
            MyApplicationTheme {
                SettingsScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("settings_secondary_toolbar_switch"))
        composeRule.onNodeWithTag("settings_secondary_toolbar_switch").performClick()
        composeRule.waitForIdle()
        assertFalse(vm.showSecondaryToolbar.value)
    }

    @Test
    fun downloadWorkflow_confirmationSheetSnackbarVideoSnifferAndDownloadsScreenFiltersWorkCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)

        // 1. Ask where to save = true queues pendingDownloadRequest without immediate snackbar
        vm.setAskWhereToSave(true)
        vm.requestWebDownload(
            url = "https://browser.silentbot.online/files/privacy-whitepaper.pdf",
            mimeType = "application/pdf",
            contentLength = 204800L
        )
        assertNotNull(vm.pendingDownloadRequest.value)
        assertEquals("privacy-whitepaper.pdf", vm.pendingDownloadRequest.value?.suggestedFileName)
        vm.dismissPendingDownload()
        assertNull(vm.pendingDownloadRequest.value)

        // 2. Ask where to save = false starts download directly and emits non-blocking DownloadSnackbarEvent
        vm.setAskWhereToSave(false)
        vm.requestWebDownload(
            url = "https://browser.silentbot.online/files/clip.mp4",
            mimeType = "video/mp4",
            contentLength = 1024000L
        )
        assertNull(vm.pendingDownloadRequest.value)
        assertNotNull(vm.downloadSnackbarEvent.value)
        assertTrue(vm.downloadSnackbarEvent.value?.fileName == "clip.mp4")

        // 3. Smart video detector respects toggle
        vm.setSmartVideoSniffer(true)
        vm.onMediaStreamDetected(
            tabId = "tab-1",
            stream = com.example.data.download.DetectedMediaStream(
                id = "vid-1",
                url = "https://cdn.silentbot.online/demo.mp4",
                title = "Demo Stream",
                mimeType = "video/mp4",
                resolutionLabel = "1080p"
            )
        )
        assertEquals(1, vm.detectedMediaByTab.value["tab-1"]?.size)
        vm.setSmartVideoSniffer(false)
        assertTrue(vm.detectedMediaByTab.value.isEmpty())

        // 4. DownloadsScreen renders category filter chips & clears completed
        composeRule.setContent {
            MyApplicationTheme {
                DownloadsScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloads_filter_all").assertExists()
        composeRule.onNodeWithTag("downloads_filter_videos").assertExists().performClick()
        composeRule.onNodeWithTag("downloads_filter_apks").assertExists().performClick()
        composeRule.onNodeWithTag("downloads_filter_files").assertExists().performClick()
        composeRule.onNodeWithTag("downloads_clear_completed_btn").assertExists()

        // Restore defaults cleanly
        vm.setAskWhereToSave(true)
        vm.setSmartVideoSniffer(true)
    }

    @Test
    fun settingsScreen_exposesDownloadsSafeguardsSectionAndAutoHideToggle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)

        composeRule.setContent {
            MyApplicationTheme {
                SettingsScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        // Auto-hide toggle in Section 1
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("settings_autohide_bar_switch"))
        val initialAutoHide = vm.downloadPrefs.value.autoHideAddressBarOnScroll
        composeRule.onNodeWithTag("settings_autohide_bar_switch").performClick()
        composeRule.waitForIdle()
        assertEquals(!initialAutoHide, vm.downloadPrefs.value.autoHideAddressBarOnScroll)

        // Scroll back to top nav strip and click Downloads section chip
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToKey("settings_section_nav")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_nav_tab_downloads").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_section_downloads").assertExists()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("settings_ask_where_to_save_switch"))
        composeRule.onNodeWithTag("settings_ask_where_to_save_switch").assertExists()
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("settings_default_video_quality_section"))
        composeRule.onNodeWithTag("settings_default_video_quality_section").assertExists()
        composeRule.onNodeWithTag("settings_video_quality_1080p").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("1080p", vm.downloadPrefs.value.defaultVideoQuality)
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("settings_apk_safeguard_row"))
        composeRule.onNodeWithTag("settings_video_sniffer_switch").assertExists()
        composeRule.onNodeWithTag("settings_wifi_only_downloads_switch").assertExists()
        composeRule.onNodeWithTag("settings_apk_safeguard_row").assertExists()

        // Restore auto-hide and video quality defaults
        vm.setDefaultVideoQuality(com.example.data.download.DownloadPreferencesStore.QUALITY_ASK)
        vm.setAutoHideAddressBarOnScroll(true)
    }

    @Test
    fun downloadConfirmationSheet_multiQualityChipsUpdateFileNameAndConfirmSelectedTier() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)
        vm.setAskWhereToSave(true)
        vm.setDefaultVideoQuality("1080p")

        val tabId = vm.activeTabId.value
        vm.onMediaStreamDetected(
            tabId = tabId,
            stream = com.example.data.download.DetectedMediaStream(
                id = "stream-1080",
                url = "https://cdn.silentbot.online/trailer_1080p.mp4",
                title = "Silent Trailer",
                mimeType = "video/mp4",
                resolutionLabel = "1080p",
                sizeBytes = 48L * 1024L * 1024L
            )
        )
        vm.onMediaStreamDetected(
            tabId = tabId,
            stream = com.example.data.download.DetectedMediaStream(
                id = "stream-720",
                url = "https://cdn.silentbot.online/trailer_720p.mp4",
                title = "Silent Trailer",
                mimeType = "video/mp4",
                resolutionLabel = "720p",
                sizeBytes = 24L * 1024L * 1024L
            )
        )

        vm.requestWebDownload(
            url = "https://cdn.silentbot.online/trailer_1080p.mp4",
            mimeType = "video/mp4",
            contentLength = 48L * 1024L * 1024L,
            detectedResolution = "1080p"
        )
        val pending = vm.pendingDownloadRequest.value
        assertNotNull(pending)
        assertEquals(4, pending!!.qualityOptions.size)
        assertEquals(com.example.data.download.VideoQualityTier.Q1080P, pending.selectedQualityTier)

        var confirmedName: String? = null
        var confirmedTier: com.example.data.download.VideoQualityTier? = null

        composeRule.setContent {
            MyApplicationTheme {
                DownloadConfirmationBottomSheet(
                    request = pending,
                    currentLocationUri = vm.downloadPrefs.value.downloadLocationUri,
                    currentLocationLabel = vm.downloadPrefs.value.downloadLocationLabel,
                    onDismiss = { vm.dismissPendingDownload() },
                    onConfirmDownload = { fileName, _, _, selectedQuality ->
                        confirmedName = fileName
                        confirmedTier = selectedQuality?.tier
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("download_confirm_quality_row").performScrollTo().assertExists()
        composeRule.onNodeWithTag("quality_chip_q1080p").assertExists()
        composeRule.onNodeWithTag("quality_chip_q720p").assertExists()
        composeRule.onNodeWithTag("quality_chip_q480p").assertExists()
        composeRule.onNodeWithTag("quality_chip_audio_only").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_confirm_start_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(com.example.data.download.VideoQualityTier.AUDIO_ONLY, confirmedTier)
        assertTrue(confirmedName?.endsWith(".m4a") == true)

        vm.setDefaultVideoQuality(com.example.data.download.DownloadPreferencesStore.QUALITY_ASK)
    }

    @Test
    fun manifest_omitsRequestInstallPackagesAndUsesSilentBrowserApplication() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertTrue(app is SilentBrowserApplication)
        @Suppress("DEPRECATION")
        val pkgInfo = app.packageManager.getPackageInfo(
            app.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse(requested.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertTrue(requested.contains("android.permission.INTERNET"))
    }

    @Test
    fun crashGuard_recordsStacktraceAndEnforcesCooldownLoopProtection() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        SilentBrowserApplication.clearCrashReports(app)
        val boom = IllegalStateException("Synthetic crash test exception")
        val firstRecorded = SilentBrowserApplication.recordCrashReport(
            app,
            Thread.currentThread(),
            boom
        )
        val secondRecorded = SilentBrowserApplication.recordCrashReport(
            app,
            Thread.currentThread(),
            boom
        )
        assertTrue(firstRecorded)
        assertFalse(secondRecorded)
        val logText = SilentBrowserApplication.readLastCrashReport(app)
        assertNotNull(logText)
        assertTrue(logText!!.contains("Synthetic crash test exception"))
        SilentBrowserApplication.clearCrashReports(app)
    }

    @Test
    fun apkInstallerHelper_openNonApkDownloadedFileRejectsApkCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val apkItem = com.example.data.model.DownloadItem(
            fileName = "update.apk",
            url = "https://browser.silentbot.online/releases/update.apk",
            downloadPath = app.filesDir.absolutePath,
            totalBytes = 1024L,
            downloadedBytes = 1024L,
            status = com.example.data.model.DownloadStatus.COMPLETED,
            mimeType = com.example.data.download.ApkInstallerHelper.APK_MIME_TYPE
        )
        val result = com.example.data.download.ApkInstallerHelper.openNonApkDownloadedFile(app, apkItem)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun browserViewModel_notifyRendererRecoveredSetsAndDismissesSnackbar() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)
        assertNull(vm.tabRecoverySnackbar.value)
        vm.notifyRendererRecovered()
        assertEquals("Tab recovered after memory optimization", vm.tabRecoverySnackbar.value)
        vm.dismissTabRecoverySnackbar()
        assertNull(vm.tabRecoverySnackbar.value)
    }

    @Test
    fun manifest_supportsMinSdk24AndAllDeviceHardwareOptional() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(android.os.Build.VERSION_CODES.N, app.applicationInfo.minSdkVersion)

        @Suppress("DEPRECATION")
        val pkgInfo = app.packageManager.getPackageInfo(
            app.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS or
                android.content.pm.PackageManager.GET_CONFIGURATIONS
        )
        val features = pkgInfo.reqFeatures?.toList().orEmpty()
        assertTrue(features.isNotEmpty())
        val requiredFeatures = features.filter {
            (it.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED) != 0 && it.name != null
        }
        assertTrue(
            "Expected all declared hardware features to be optional (required=false), found required: ${requiredFeatures.map { it.name }}",
            requiredFeatures.isEmpty()
        )
        assertTrue(features.any { it.name == android.content.pm.PackageManager.FEATURE_CAMERA_ANY })
        assertTrue(features.any { it.name == android.content.pm.PackageManager.FEATURE_TOUCHSCREEN })

        val requested = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse(requested.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        assertFalse(requested.contains("android.permission.READ_EXTERNAL_STORAGE"))
        assertFalse(requested.contains("android.permission.QUERY_ALL_PACKAGES"))

        val appDetailsIntent = com.example.data.security.SystemPermissionHelper.createAppDetailsSettingsIntent(app)
        assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appDetailsIntent.action)
    }

    @Test
    fun settingsScreen_exposesAllThemesSystemPermissionsRowAndCrashDiagnosticsDialog() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        SilentBrowserApplication.clearCrashReports(app)
        val vm = BrowserViewModel(app)

        composeRule.setContent {
            MyApplicationTheme {
                SettingsScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        // Verify all 5 theme presets are selectable in Section 1
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("appearance_radio_obsidian_mint"))
        composeRule.onNodeWithTag("appearance_radio_obsidian_mint").performClick()
        composeRule.waitForIdle()
        assertEquals(AppThemePreset.OBSIDIAN_MINT, vm.selectedThemePreset.value)
        composeRule.onNodeWithTag("appearance_radio_white").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Filter to Section 5 · System & About and verify App Info + Crash Diagnostics
        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToKey("settings_section_nav")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_nav_tab_system").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("settings_system_permissions_row"))
        composeRule.onNodeWithTag("settings_open_app_info_btn").assertExists()

        composeRule.onNodeWithTag("settings_lazy_column")
            .performScrollToNode(hasTestTag("settings_crash_diagnostics_btn"))
        composeRule.onNodeWithTag("settings_crash_diagnostics_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_crash_diagnostics_dialog_title").assertExists()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()
    }
}


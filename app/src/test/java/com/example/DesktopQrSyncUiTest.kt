package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.model.Bookmark
import com.example.data.model.BrowserTab
import com.example.data.model.SyncConflictItem
import com.example.data.model.SyncedSystemSettings
import com.example.data.security.QrSyncManager
import com.example.data.security.QrSyncPrivacySettings
import com.example.ui.components.QrSyncDialog
import com.example.ui.components.StatusBadge
import com.example.ui.components.SyncConflictDialog
import com.example.ui.components.SyncedSystemSettingsCard
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class DesktopQrSyncUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun qrSyncDialog_supportsTabsToggleBurnRegenerateAndScanDecryptMode() {
        val sampleSession = QrSyncManager.generateEncryptedSyncSession(
            bookmarks = listOf(Bookmark(title = "Portal", url = "https://browser.silentbot.online/")),
            privacySettings = QrSyncPrivacySettings(
                engineMode = "MULTI_ENGINE",
                searchEngineId = "silent",
                adblockEnabled = true,
                fingerprintShieldEnabled = true,
                httpsEverywhereEnabled = true,
                javascriptEnabled = true,
                thirdPartyCookiesBlocked = true,
                doNotTrackEnabled = true,
                antiScamProtectionEnabled = true,
                shieldedIpEnabled = true,
                activeRelayLocation = "Zurich, Switzerland",
                cleanStealthMode = true,
                suggestionsEnabled = false,
                alwaysIncognito = false,
                autoPurgeOnTabClosure = true,
                selectedUserAgent = "Silent Mobile Stealth"
            ),
            openTabs = listOf(BrowserTab(title = "Search", url = "https://duckduckgo.com/?q=silent")),
            includeBookmarks = true,
            includeSettings = true,
            includeTabs = true
        )

        var tabsToggleCalled = false
        var burnCalled = false
        var regenerateCalled = false
        var capturedDecryptUri = ""
        var capturedDecryptCode = ""

        composeRule.setContent {
            MyApplicationTheme {
                QrSyncDialog(
                    session = sampleSession,
                    isGenerating = false,
                    includeBookmarks = true,
                    includeSettings = true,
                    totalBookmarksCount = 1,
                    errorMessage = null,
                    onToggleIncludeBookmarks = {},
                    onToggleIncludeSettings = {},
                    onRegenerate = { regenerateCalled = true },
                    onBurn = { burnCalled = true },
                    onDismiss = {},
                    includeTabs = true,
                    totalTabsCount = 1,
                    onToggleIncludeTabs = { tabsToggleCalled = true },
                    onDecryptScannedQr = { uri, code ->
                        capturedDecryptUri = uri
                        capturedDecryptCode = code
                    },
                    onConfirmImport = {}
                )
            }
        }

        // Send QR mode assertions
        composeRule.onNodeWithTag("qr_sync_matrix_canvas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qr_sync_pairing_code_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qr_sync_toggle_tabs").performScrollTo().performClick()
        assertTrue(tabsToggleCalled)

        composeRule.onNodeWithTag("qr_sync_burn_button").performScrollTo().performClick()
        assertTrue(burnCalled)

        composeRule.onNodeWithTag("qr_sync_regenerate_button").performScrollTo().performClick()
        assertTrue(regenerateCalled)

        // Switch to Scan Desktop QR mode
        composeRule.onNodeWithTag("qr_sync_mode_scan").performScrollTo().performClick()
        composeRule.onNodeWithTag("qr_sync_start_camera_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("qr_sync_scan_uri_input").performScrollTo().performTextInput("SessionXYZ123")
        composeRule.onNodeWithTag("qr_sync_scan_code_input").performScrollTo().performTextInput("AB34CD56EF78")
        composeRule.onNodeWithTag("qr_sync_decrypt_button").performScrollTo().performClick()

        assertEquals("SessionXYZ123", capturedDecryptUri)
        assertEquals("AB34-CD56-EF78", capturedDecryptCode)
    }

    @Test
    fun statusBadge_transitionsSmoothlyBetweenSyncingAndIdleStates() {
        var syncing by mutableStateOf(false)
        composeRule.setContent {
            MyApplicationTheme {
                StatusBadge(
                    text = if (syncing) "Syncing..." else "Active",
                    isActivePulse = syncing,
                    modifier = Modifier.testTag("sync_pill_test")
                )
            }
        }
        composeRule.onNodeWithTag("sync_pill_test").assertIsDisplayed().assertTextEquals("Active")

        composeRule.runOnIdle { syncing = true }
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.onNodeWithTag("sync_pill_test").assertIsDisplayed().assertTextEquals("Syncing...")

        composeRule.runOnIdle { syncing = false }
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.onNodeWithTag("sync_pill_test").assertIsDisplayed().assertTextEquals("Active")
    }

    @Test
    fun syncedSystemSettingsCard_pulsesPillAndLocksSyncActionsWhileSyncing() {
        var isSyncing by mutableStateOf(true)
        composeRule.setContent {
            MyApplicationTheme {
                SyncedSystemSettingsCard(
                    snapshot = SyncedSystemSettings(themeId = "white", searchEngineId = "silent"),
                    isUpdating = false,
                    isSyncing = isSyncing,
                    onPushSettings = {},
                    onPullSettings = {},
                    onOpenFullSettings = {}
                )
            }
        }

        composeRule.onNodeWithTag("account_settings_sync_pill").assertIsDisplayed().assertTextEquals("SYNCING...")
        composeRule.onNodeWithTag("account_push_settings_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("account_pull_settings_button").assertIsNotEnabled()

        composeRule.runOnIdle { isSyncing = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_settings_sync_pill").assertIsDisplayed().assertTextEquals("WHITE")
        composeRule.onNodeWithTag("account_push_settings_button").assertIsEnabled()
        composeRule.onNodeWithTag("account_pull_settings_button").assertIsEnabled()
    }

    @Test
    fun syncConflictDialog_showsPulsingSyncPillOnlyDuringActiveSync() {
        var isSyncing by mutableStateOf(true)
        val conflicts = listOf(
            SyncConflictItem(
                id = "c1",
                itemType = "bookmark",
                url = "https://browser.silentbot.online/",
                localTitle = "Local Portal",
                remoteTitle = "Cloud Portal",
                localTimestamp = 2000L,
                remoteTimestamp = 1000L
            )
        )
        composeRule.setContent {
            MyApplicationTheme {
                SyncConflictDialog(
                    conflicts = conflicts,
                    isSyncing = isSyncing,
                    syncStatusMessage = "Syncing...",
                    onResolveConflict = { _, _ -> },
                    onResolveAllKeepLocal = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("sync_conflict_dialog_sync_pill").assertIsDisplayed().assertTextEquals("Syncing...")

        composeRule.runOnIdle { isSyncing = false }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("sync_conflict_dialog_sync_pill").assertDoesNotExist()
    }
}

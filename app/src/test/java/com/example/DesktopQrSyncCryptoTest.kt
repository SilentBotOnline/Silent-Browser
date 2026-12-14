package com.example

import com.example.data.model.Bookmark
import com.example.data.model.BrowserTab
import com.example.data.security.QrSyncManager
import com.example.data.security.QrSyncPrivacySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.GeneralSecurityException

class DesktopQrSyncCryptoTest {

    private fun samplePrivacySettings(): QrSyncPrivacySettings {
        return QrSyncPrivacySettings(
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
        )
    }

    @Test
    fun qrSync_encryptsBookmarksSettingsAndFiltersOutIncognitoOrInternalTabs() {
        val nowMs = 1_760_000_000_000L
        val bookmarks = listOf(
            Bookmark(title = "Silent Portal", url = "https://browser.silentbot.online/", folder = "Favorites", isPinned = true),
            Bookmark(title = "Privacy Docs", url = "https://silentbot.online/docs", folder = "Research")
        )
        val openTabs = listOf(
            BrowserTab(title = "Home", url = "silent://home", isHome = true, isIncognito = false),
            BrowserTab(title = "Public Tab", url = "https://duckduckgo.com/?q=silent", isHome = false, isIncognito = false),
            BrowserTab(title = "Private Incognito", url = "https://secret.example.com/vault", isHome = false, isIncognito = true),
            BrowserTab(title = "Blank Tab", url = "about:blank", isHome = false, isIncognito = false),
            BrowserTab(title = "Internal Tab", url = "silent://settings", isHome = false, isIncognito = false),
            BrowserTab(title = "Second Public Tab", url = "https://github.com/SilentBotOnline", isHome = false, isIncognito = false)
        )

        val session = QrSyncManager.generateEncryptedSyncSession(
            bookmarks = bookmarks,
            privacySettings = samplePrivacySettings(),
            openTabs = openTabs,
            includeBookmarks = true,
            includeSettings = true,
            includeTabs = true,
            ttlSeconds = 300,
            nowMs = nowMs
        )

        assertEquals(2, session.bookmarkCount)
        assertEquals(2, session.tabCount)
        assertEquals(2, session.totalAvailableTabs)
        assertTrue(session.qrPayload.startsWith("silentbrowser://sync?v=1&id="))
        assertFalse(session.qrPayload.contains(session.pairingCode.replace("-", "")))
        assertFalse(session.qrPayload.contains("secret.example.com"))
        assertFalse(session.qrPayload.contains("browser.silentbot.online"))

        val decrypted = QrSyncManager.decryptSyncSession(
            qrPayload = session.qrPayload,
            pairingCode = session.pairingCode.lowercase().replace("-", " "),
            nowMs = nowMs + 60_000L
        )

        assertTrue(decrypted.bookmarksIncluded)
        assertTrue(decrypted.settingsIncluded)
        assertTrue(decrypted.tabsIncluded)
        assertEquals(2, decrypted.bookmarks.size)
        assertEquals(2, decrypted.openTabs.size)
        assertEquals("https://duckduckgo.com/?q=silent", decrypted.openTabs[0].url)
        assertEquals("https://github.com/SilentBotOnline", decrypted.openTabs[1].url)
        assertFalse(decrypted.openTabs.any { it.url.contains("secret.example.com") })
        assertNotNull(decrypted.privacySettings)
        assertEquals(true, decrypted.privacySettings?.doNotTrackEnabled)
    }

    @Test
    fun qrSync_wrongCodeOrTamperedPayloadOrExpiryFailsCryptographically() {
        val nowMs = 1_760_000_000_000L
        val session = QrSyncManager.generateEncryptedSyncSession(
            bookmarks = listOf(Bookmark(title = "Portal", url = "https://browser.silentbot.online/")),
            privacySettings = samplePrivacySettings(),
            openTabs = emptyList(),
            includeBookmarks = true,
            includeSettings = true,
            includeTabs = false,
            ttlSeconds = 300,
            nowMs = nowMs
        )

        // Wrong pairing code
        try {
            QrSyncManager.decryptSyncSession(session.qrPayload, "ZZZZ-ZZZZ-ZZZZ", nowMs + 5_000L)
            fail("Expected GeneralSecurityException for wrong pairing code")
        } catch (_: GeneralSecurityException) {
            // Expected
        }

        // Tampered ciphertext character
        val ctPrefix = "&ct="
        val ctIdx = session.qrPayload.indexOf(ctPrefix) + ctPrefix.length
        val origChar = session.qrPayload[ctIdx]
        val swappedChar = if (origChar == 'A') 'B' else 'A'
        val tamperedCtUri = session.qrPayload.substring(0, ctIdx) + swappedChar + session.qrPayload.substring(ctIdx + 1)
        try {
            QrSyncManager.decryptSyncSession(tamperedCtUri, session.pairingCode, nowMs + 5_000L)
            fail("Expected GeneralSecurityException for tampered ciphertext")
        } catch (_: GeneralSecurityException) {
            // Expected
        }

        // Tampered expiration AAD binding
        val tamperedExpUri = session.qrPayload.replace("&exp=${session.expiresAtSec}", "&exp=${session.expiresAtSec + 60}")
        try {
            QrSyncManager.decryptSyncSession(tamperedExpUri, session.pairingCode, nowMs + 5_000L)
            fail("Expected GeneralSecurityException for tampered AAD exp field")
        } catch (_: GeneralSecurityException) {
            // Expected
        }

        // Expired session (00:00 reached)
        try {
            QrSyncManager.decryptSyncSession(session.qrPayload, session.pairingCode, session.expiresAtMs + 2_000L)
            fail("Expected IllegalStateException for expired QR session")
        } catch (_: IllegalStateException) {
            // Expected
        }
    }

    @Test
    fun qrSync_uriParserAndPairingCodeFormattingAndBufferWipe() {
        val formatted = QrSyncManager.formatPairingCodeInput("ab34-cd56ef78extra")
        assertEquals("AB34-CD56-EF78", formatted)

        val relayOnlyFromId = QrSyncManager.parseSyncUriMetadata("Session123456")
        assertTrue(relayOnlyFromId.isRelayOnly)
        assertEquals("Session123456", relayOnlyFromId.sessionId)

        val relayOnlyFromHttps = QrSyncManager.parseSyncUriMetadata("https://browser.silentbot.online/?sid=AbCdEf1234")
        assertTrue(relayOnlyFromHttps.isRelayOnly)
        assertEquals("AbCdEf1234", relayOnlyFromHttps.sessionId)

        val secretChars = charArrayOf('A', 'B', 'C', 'D')
        QrSyncManager.wipeKeyMaterial(secretChars)
        assertTrue(secretChars.all { it == '\u0000' })

        val secretBytes = byteArrayOf(1, 2, 3, 4)
        QrSyncManager.wipeBytes(secretBytes)
        assertTrue(secretBytes.all { it == 0.toByte() })
    }
}

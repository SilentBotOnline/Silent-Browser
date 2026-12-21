import test from 'node:test';
import assert from 'node:assert/strict';
import {
  decryptSyncUri,
  formatPairingCodeInput,
  generateDesktopSyncSession,
  parseSyncQrInput,
} from '../dist/main/shared/syncCrypto.js';

const baseSettings = {
  theme: 'white',
  newsFeedEnabled: false,
  searchEngine: 'silent',
  adblockEnabled: true,
  fingerprintShield: true,
  httpsEverywhere: true,
  dntEnabled: true,
  antiScamEnabled: true,
  alwaysIncognito: false,
  autoPurgeOnExit: false,
  userAgentProfile: 'Silent Desktop Stealth',
  autoLockVaultEnabled: false,
  autoLockVaultMinutes: 5,
};

test('Desktop syncCrypto encrypts & decrypts bookmarks, settings, and non-incognito tabs via PBKDF2 + AES-256-GCM', async () => {
  const nowMs = 1_750_000_000_000;
  const session = await generateDesktopSyncSession({
    bookmarks: [
      { id: 1, title: 'Silent Portal', url: 'https://browser.silentbot.online/', folder: 'Favorites', isPinned: true, clientTimestamp: nowMs },
    ],
    settings: baseSettings,
    tabs: [
      { id: 't1', title: 'Docs', url: 'https://silentbot.online/docs', isHome: false, isLoading: false, canGoBack: false, canGoForward: false, isIncognito: false, faviconUrl: null },
      { id: 't2', title: 'Private Secret', url: 'https://secret.example.com/', isHome: false, isLoading: false, canGoBack: false, canGoForward: false, isIncognito: true, faviconUrl: null },
    ],
    includeBookmarks: true,
    includeSettings: true,
    includeTabs: true,
    ttlSeconds: 300,
    nowMs,
  });

  assert.ok(session.qrPayload.startsWith('silentbrowser://sync?v=1'));
  {
    const qrUrl = new URL(session.qrPayload);
    const searchValues = [...qrUrl.searchParams.values()];
    const hasSecretHost = (value) => {
      try {
        return new URL(value).hostname === 'secret.example.com';
      } catch {
        return new URL(value, 'https://placeholder.local').hostname === 'secret.example.com';
      }
    };
    const hasSecretInStructuredParts =
      qrUrl.hostname === 'secret.example.com' ||
      hasSecretHost(qrUrl.pathname) ||
      searchValues.some((value) => hasSecretHost(value));
    assert.ok(!hasSecretInStructuredParts);
  }
  assert.ok(!session.qrPayload.includes(session.pairingCode.replace(/-/g, '')));

  const decrypted = await decryptSyncUri(session.qrPayload, session.pairingCode, nowMs + 10_000);
  assert.equal(decrypted.sessionId, session.sessionId);
  assert.equal(decrypted.bookmarks.length, 1);
  assert.equal(decrypted.openTabs?.length, 1);
  assert.equal(decrypted.openTabs?.[0].url, 'https://silentbot.online/docs');
  assert.equal(decrypted.privacySettings?.adblockEnabled, true);
});

test('Desktop syncCrypto rejects wrong pairing code, tampered exp AAD, and expired sessions', async () => {
  const nowMs = 1_750_000_000_000;
  const session = await generateDesktopSyncSession({
    bookmarks: [],
    settings: baseSettings,
    tabs: [],
    includeBookmarks: false,
    includeSettings: true,
    includeTabs: false,
    ttlSeconds: 60,
    nowMs,
  });

  await assert.rejects(() => decryptSyncUri(session.qrPayload, 'ZZZZ-ZZZZ-ZZZZ', nowMs + 1000));
  const tampered = session.qrPayload.replace('&exp=', '&exp=9');
  await assert.rejects(() => decryptSyncUri(tampered, session.pairingCode, nowMs + 1000));
  await assert.rejects(() => decryptSyncUri(session.qrPayload, session.pairingCode, nowMs + 90_000), /expired/i);

  assert.equal(formatPairingCodeInput('ab12cd34ef56'), 'AB12-CD34-EF56');
  assert.equal(parseSyncQrInput('abcSESSION123').isRelayOnly, true);
});

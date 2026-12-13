import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import Module from 'node:module';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const desktopRoot = path.resolve(__dirname, '..');
const repoRoot = path.resolve(desktopRoot, '..');

function loadCompiledDesktopModules() {
  const originalLoad = Module._load;

  class InMemoryElectronStore {
    constructor(opts = {}) {
      this.data = structuredClone(opts.defaults || {});
    }
    get(key, fallback) {
      if (Object.prototype.hasOwnProperty.call(this.data, key)) {
        return structuredClone(this.data[key]);
      }
      return fallback;
    }
    set(key, value) {
      this.data[key] = structuredClone(value);
    }
  }

  Module._load = function patchedLoad(request, parent, isMain) {
    if (request === 'electron') {
      return {
        app: {
          getPath: () => '/tmp/silent-browser-test',
          getVersion: () => '0.8.0',
        },
        session: {
          fromPartition: () => ({
            fetch: (...args) => globalThis.fetch(...args),
          }),
        },
      };
    }
    if (request === 'electron-store') {
      return InMemoryElectronStore;
    }
    if (request === 'electron-log') {
      return {
        info: () => {},
        warn: () => {},
        error: () => {},
        debug: () => {},
        transports: { file: { resolvePathFn: null, level: 'info' } },
      };
    }
    return originalLoad.call(this, request, parent, isMain);
  };

  try {
    const require = createRequire(import.meta.url);
    const typesPath = path.join(desktopRoot, 'dist/main/shared/types.js');
    const configStorePath = path.join(desktopRoot, 'dist/main/main/services/ConfigStore.js');
    const apiSyncPath = path.join(desktopRoot, 'dist/main/main/services/ApiSyncService.js');

    delete require.cache[require.resolve(typesPath)];
    delete require.cache[require.resolve(configStorePath)];
    delete require.cache[require.resolve(apiSyncPath)];

    const types = require(typesPath);
    const { ConfigStore } = require(configStorePath);
    const { ApiSyncService } = require(apiSyncPath);
    return { types, ConfigStore, ApiSyncService };
  } finally {
    Module._load = originalLoad;
  }
}

function createFakeDbService(initialToken = null) {
  let token = initialToken;
  return {
    encryptSecret: (plain) => (plain ? `enc:${plain}` : ''),
    decryptSecret: (enc) => (enc && enc.startsWith('enc:') ? enc.slice(4) : token || ''),
    listBookmarks: () => [],
    listHistory: () => [],
    upsertBookmark: () => {},
    upsertSyncedHistory: () => {},
  };
}

test('ConfigStore defaults news feed to opt-in hidden state and updates timestamps & reset defaults cleanly', () => {
  const { ConfigStore } = loadCompiledDesktopModules();
  const store = new ConfigStore();

  const initial = store.getSettings();
  assert.equal(initial.theme, 'white');
  assert.equal(initial.newsFeedEnabled, false);
  assert.equal(initial.newsFeedUpdatedAt, 0);
  assert.equal(initial.newsPromptDismissed, false);
  assert.equal(initial.newsFeedRefreshMinutes, 5);
  assert.equal(initial.startupBehavior, 'home');
  assert.equal(initial.showHomePanicWipe, false);
  assert.equal(initial.showHomeHistory, false);
  assert.equal(initial.showSecondaryToolbar, false);

  const enabled = store.updateSettings({
    newsFeedEnabled: true,
    newsFeedUpdatedAt: 1700000001234,
    newsFeedRefreshMinutes: 15,
    startupBehavior: 'restore_home',
    showHomePanicWipe: true,
    showHomeHistory: true,
    showSecondaryToolbar: true,
  });
  assert.equal(enabled.newsFeedEnabled, true);
  assert.equal(enabled.newsFeedUpdatedAt, 1700000001234);
  assert.equal(store.getNewsFeedUpdatedAt(), 1700000001234);
  assert.equal(enabled.newsFeedRefreshMinutes, 15);
  assert.equal(enabled.startupBehavior, 'restore_home');
  assert.equal(enabled.showHomePanicWipe, true);
  assert.equal(enabled.showHomeHistory, true);
  assert.equal(enabled.showSecondaryToolbar, true);

  // Invalid refresh intervals and startup behaviors sanitize back to safe defaults
  const sanitized = store.updateSettings({
    newsFeedRefreshMinutes: 999,
    startupBehavior: 'invalid_mode',
  });
  assert.equal(sanitized.newsFeedRefreshMinutes, 5);
  assert.equal(sanitized.startupBehavior, 'home');

  const reset = store.resetSettingsToDefaults();
  assert.equal(reset.theme, 'white');
  assert.equal(reset.newsFeedEnabled, false);
  assert.equal(reset.newsPromptDismissed, false);
  assert.equal(reset.newsFeedRefreshMinutes, 5);
  assert.equal(reset.startupBehavior, 'home');
  assert.equal(reset.showHomePanicWipe, false);
  assert.equal(reset.showHomeHistory, false);
  assert.equal(reset.showSecondaryToolbar, false);
  assert.ok(reset.newsFeedUpdatedAt > 0);
  assert.ok(reset.themeUpdatedAt > 0);
});

test('ApiSyncService syncs news_feed_enabled by millisecond timestamp conflict resolution', async () => {
  const { ConfigStore, ApiSyncService } = loadCompiledDesktopModules();
  const store = new ConfigStore();
  const db = createFakeDbService();
  const apiSync = new ApiSyncService(store, db);

  // Signed-out updates remain local_only
  const localOnly = await apiSync.syncSettingsToAccount({
    newsFeedEnabled: true,
    newsFeedUpdatedAt: 1700000001000,
  });
  assert.equal(localOnly.synced, false);
  assert.equal(localOnly.newsResolution, 'local_only');
  assert.equal(localOnly.settings.newsFeedEnabled, true);

  store.setAccountSession('user@silentbot.online', 'enc:tok_news_1');
  const calls = [];
  const originalFetch = globalThis.fetch;

  globalThis.fetch = async (url, init = {}) => {
    const body = init.body ? JSON.parse(init.body) : null;
    calls.push({ url, body });
    if (String(url).includes('action=update_settings')) {
      return new Response(
        JSON.stringify({
          ok: true,
          status: 'success',
          resolution: 'client_applied',
          news_resolution: 'remote_newer',
          theme: 'midnight',
          theme_updated_at: 1700000005000,
          news_feed_enabled: false,
          news_feed_updated_at: 9999999999999,
          settings: {
            theme: 'midnight',
            theme_updated_at: 1700000005000,
            news_feed_enabled: false,
            news_feed_updated_at: 9999999999999,
            news_feed_refresh_minutes: 30,
            startup_behavior: 'incognito',
            show_home_panic_wipe: true,
            show_home_history: false,
            show_secondary_toolbar: true,
          },
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      );
    }
    return new Response(
      JSON.stringify({
        ok: true,
        status: 'success',
        settings: {
          theme: 'black',
          theme_updated_at: 10000000000000,
          news_feed_enabled: true,
          news_feed_updated_at: 10000000000000,
          news_feed_refresh_minutes: 60,
          startup_behavior: 'home',
          show_home_panic_wipe: false,
          show_home_history: true,
          show_secondary_toolbar: false,
        },
      }),
      { status: 200, headers: { 'Content-Type': 'application/json' } }
    );
  };

  try {
    const pushed = await apiSync.syncSettingsToAccount({
      newsFeedEnabled: true,
      newsFeedUpdatedAt: 1700000002000,
    });
    assert.equal(pushed.synced, true);
    assert.equal(pushed.newsResolution, 'remote_newer');
    assert.equal(pushed.settings.newsFeedEnabled, false);
    assert.equal(pushed.settings.showHomePanicWipe, true);
    assert.equal(pushed.settings.showSecondaryToolbar, true);
    assert.equal(store.getNewsFeedUpdatedAt(), 9999999999999);
    assert.equal(calls[0].body.news_feed_enabled, true);
    assert.equal(calls[0].body.news_feed_updated_at, 1700000002000);

    // Pull with newer remote timestamp adopts remote opt-in state
    const pulled = await apiSync.pullAccountSettings();
    assert.equal(pulled.synced, true);
    assert.equal(pulled.settings.newsFeedEnabled, true);
    assert.equal(pulled.settings.newsFeedRefreshMinutes, 60);
    assert.equal(pulled.settings.showHomeHistory, true);
    assert.equal(pulled.settings.showSecondaryToolbar, false);
    assert.equal(store.getSettings().theme, 'black');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('Desktop, Web, and Backend uphold zero-leakage opt-in feed gating, Start Browsing White defaults, clean single-word engine pill, and 5-section Enterprise Settings', () => {
  const { types } = loadCompiledDesktopModules();
  const dashboardTsx = fs.readFileSync(path.join(desktopRoot, 'src/renderer/components/DashboardView.tsx'), 'utf8');
  const settingsModalTsx = fs.readFileSync(path.join(desktopRoot, 'src/renderer/components/SettingsModal.tsx'), 'utf8');
  const tokensCss = fs.readFileSync(path.join(desktopRoot, 'src/renderer/styles/tokens.css'), 'utf8');
  const indexHtml = fs.readFileSync(path.join(repoRoot, 'public/index.html'), 'utf8');
  const appJs = fs.readFileSync(path.join(repoRoot, 'public/app.js'), 'utf8');
  const designCss = fs.readFileSync(path.join(repoRoot, 'public/css/design-system.css'), 'utf8');
  const apiPhp = fs.readFileSync(path.join(repoRoot, 'public/api.php'), 'utf8');

  // Engine Registry keeps all 9 engines with full names and first-word shortLabel helper
  assert.equal(types.SEARCH_ENGINES.length, 9);
  assert.equal(types.getSearchEngineShortLabel('Silent Browser'), 'Silent');
  assert.equal(types.getSearchEngineShortLabel('Brave Search'), 'Brave');
  assert.equal(types.getSearchEngineShortLabel('Yahoo Search'), 'Yahoo');
  assert.equal(types.getSearchEngineShortLabel('Microsoft Edge'), 'Microsoft');
  assert.equal(types.getSearchEngineShortLabel('DuckDuckGo'), 'DuckDuckGo');

  // Desktop Dashboard gates fetches, keeps clean Start Browsing Launchpad without duplicate engine pill row
  assert.match(dashboardTsx, /if \(!isNewsFeedEnabled\) return;/);
  assert.match(dashboardTsx, /Enable Live Tech &amp; GitHub Feed\?/);
  assert.match(dashboardTsx, /Allow &amp; Show News/);
  assert.match(dashboardTsx, /Hide Feed/);
  assert.match(dashboardTsx, /fetchLiveFeedPage/);
  assert.match(dashboardTsx, /Start Browsing - Without Footprint/);
  assert.match(dashboardTsx, /Self Control Manage Privacy &amp; Security/);
  assert.equal(dashboardTsx.includes('hero-status-chip-row'), false);
  assert.equal(dashboardTsx.includes('Profiles &amp; Stores'), false);
  assert.equal(dashboardTsx.includes('DNT: 1 • GPC: 1'), false);
  assert.match(dashboardTsx, /getSearchEngineShortLabel/);
  assert.match(dashboardTsx, /Silent Browser · Private multi-engine routing/);
  assert.equal(dashboardTsx.includes('engine-chips-row'), false);
  assert.equal(tokensCss.includes('.hero-status-chip-row'), false);
  assert.match(tokensCss, /\.hero-title-primary/);
  assert.match(tokensCss, /\.hero-launchpad-title[\s\S]*text-align:\s*center/);
  assert.match(tokensCss, /\.hero-search:focus-within[\s\S]*1\.5px solid var\(--brand\)/);
  assert.match(tokensCss, /#F8FAFC/i);
  assert.match(tokensCss, /#0284C7/i);

  // Desktop Settings exposes all 5 enterprise sections + Home visibility toggles + System permissions + Reset
  for (const label of [
    'General & Appearance',
    'Dashboard & Content Feeds',
    'Privacy & Shield Controls',
    'Account & Cross-Device Sync',
    'System, Permissions & About',
    'Default Browser App',
    'System Notifications',
    'Reset All Settings to Default',
    'Quick Panic Wipe Bar on Home',
    'Recent History Strip on Home',
  ]) {
    assert.ok(settingsModalTsx.includes(label), `Desktop SettingsModal missing "${label}"`);
  }

  // Web Portal keeps live-feed-content & Home Panic/History hidden by default, removes clipped strip, uses Silent pill & 2-tier hero header
  assert.match(indexHtml, /<div id="live-feed-content" hidden>/);
  assert.match(indexHtml, /id="live-feed-permission-banner"/);
  assert.match(indexHtml, /id="live-feed-allow-btn"/);
  assert.match(indexHtml, /id="live-feed-hide-btn"/);
  assert.match(indexHtml, /id="home-panic-wipe-bar"/);
  assert.match(indexHtml, /id="sys-show-home-panic-wipe"/);
  assert.match(indexHtml, /id="sys-show-home-history"/);
  assert.match(indexHtml, /id="hero-search-engine-pill"/);
  assert.match(indexHtml, /id="hero-engine-dropdown"/);
  assert.match(indexHtml, /id="sys-default-browser-status"/);
  assert.match(indexHtml, /Start Browsing - Without Footprint/);
  assert.match(indexHtml, /Self Control Manage Privacy &amp; Security/);
  assert.equal(indexHtml.includes('hero-status-chip-row'), false);
  assert.equal(indexHtml.includes('DNT: 1 • GPC: 1'), false);
  assert.equal(indexHtml.includes('id="hero-quick-engines"'), false);
  assert.match(indexHtml, /<strong>Silent Browser<\/strong> · Private multi-engine routing/);
  assert.match(indexHtml, /1\. General &amp; Appearance/);
  assert.match(indexHtml, /2\. Dashboard &amp; Feeds/);
  assert.match(indexHtml, /3\. Privacy &amp; Shields/);
  assert.match(indexHtml, /4\. Account &amp; Sync/);
  assert.match(indexHtml, /5\. System &amp; About/);
  assert.match(indexHtml, /SilentFeedPermission/);
  assert.equal(designCss.includes('.hero-status-chip-row'), false);
  assert.match(designCss, /\.hero-title-primary/);
  assert.match(designCss, /h1\.hero-launchpad-title[\s\S]*text-align:\s*center/);
  assert.match(designCss, /\.search-box:focus-within[\s\S]*1\.5px solid var\(--brand\)/);
  assert.match(designCss, /#F8FAFC/i);
  assert.match(designCss, /#0284C7/i);
  assert.match(indexHtml, /sb-news-feed-enabled/);
  assert.match(appJs, /sb-news-feed-updated-at/);
  assert.match(appJs, /sb-show-home-panic-wipe/);
  assert.match(appJs, /sb-show-home-history/);
  assert.match(appJs, /getSearchEngineShortLabel/);

  // Backend handles news_feed_enabled, show_home_panic_wipe, show_home_history & white default
  assert.match(apiPhp, /news_feed_enabled/);
  assert.match(apiPhp, /news_feed_updated_at/);
  assert.match(apiPhp, /news_resolution/);
  assert.match(apiPhp, /show_home_panic_wipe/);
  assert.match(apiPhp, /show_home_history/);

  // Single top bar consolidation across Desktop & Web Portal
  const addressBarTsx = fs.readFileSync(path.join(desktopRoot, 'src/renderer/components/AddressBar.tsx'), 'utf8');
  const tabManagerTs = fs.readFileSync(path.join(desktopRoot, 'src/main/services/BrowserTabManager.ts'), 'utf8');
  assert.match(addressBarTsx, /Site Shield & Privacy Controls/);
  assert.match(addressBarTsx, /tab-counter-pill/);
  assert.match(addressBarTsx, /secondary-nav-toolbar/);
  assert.match(addressBarTsx, /showSecondaryToolbar && \(/);
  assert.match(tabManagerTs, /const ADDRESS_BAR_HEIGHT = 52/);
  assert.match(tabManagerTs, /getTopChromeHeight\(\)/);
  assert.ok(settingsModalTsx.includes('Show Secondary Navigation Toolbar'));
  assert.match(tokensCss, /\.address-toolbar[\s\S]*height:\s*52px/);

  assert.match(indexHtml, /id="topbar-shield-btn"/);
  assert.match(indexHtml, /id="topbar-tabs-pill"/);
  assert.match(indexHtml, /id="topbar-more-menu-btn"/);
  assert.match(indexHtml, /id="sys-show-secondary-toolbar"/);
  assert.match(designCss, /52px/);
  assert.match(designCss, /data-secondary-toolbar="true"/);
  assert.match(appJs, /sb-show-secondary-toolbar/);
});


import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import Module from 'node:module';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const desktopRoot = path.resolve(__dirname, '..');
const repoRoot = path.resolve(desktopRoot, '..');

function loadCompiledDesktopModules() {
  const originalLoad = Module._load;
  const storeMemory = new Map();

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
      storeMemory.set(key, value);
    }
  }

  Module._load = function patchedLoad(request, parent, isMain) {
    if (request === 'electron') {
      return {
        app: {
          getPath: () => '/tmp/silent-browser-test',
          getVersion: () => '0.0.8',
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
    setToken(next) {
      token = next;
    },
  };
}

test('normalizeThemePreference maps canonical and legacy themes to white, black, midnight', () => {
  const { types } = loadCompiledDesktopModules();
  assert.equal(types.normalizeThemePreference('white'), 'white');
  assert.equal(types.normalizeThemePreference('light'), 'white');
  assert.equal(types.normalizeThemePreference('black'), 'black');
  assert.equal(types.normalizeThemePreference('dark'), 'black');
  assert.equal(types.normalizeThemePreference('midnight'), 'midnight');
  assert.equal(types.normalizeThemePreference('cyber'), 'midnight');
  assert.equal(types.normalizeThemePreference('unknown', 'white'), 'white');
});

test('ConfigStore persists canonical White/Black/Midnight theme and advances themeUpdatedAt', () => {
  const { ConfigStore } = loadCompiledDesktopModules();
  const store = new ConfigStore();

  assert.equal(store.getSettings().theme, 'white');

  const first = store.updateSettings({ theme: 'white', themeUpdatedAt: 1700000001000 });
  assert.equal(first.theme, 'white');
  assert.equal(first.themeUpdatedAt, 1700000001000);
  assert.equal(store.getThemeUpdatedAt(), 1700000001000);

  const second = store.updateSettings({ theme: 'black', themeUpdatedAt: 1700000002000 });
  assert.equal(second.theme, 'black');
  assert.equal(store.getSettings().theme, 'black');
  assert.equal(store.getThemeUpdatedAt(), 1700000002000);

  const third = store.updateSettings({ theme: 'cyber', themeUpdatedAt: 1700000003000 });
  assert.equal(third.theme, 'midnight');
});

test('ApiSyncService syncs account theme changes when signed in and falls back locally when signed out', async () => {
  const { ConfigStore, ApiSyncService } = loadCompiledDesktopModules();
  const store = new ConfigStore();
  const db = createFakeDbService();
  const apiSync = new ApiSyncService(store, db);

  const localRes = await apiSync.syncSettingsToAccount({ theme: 'white', themeUpdatedAt: 1000 });
  assert.equal(localRes.synced, false);
  assert.equal(localRes.resolution, 'local_only');
  assert.equal(localRes.settings.theme, 'white');

  store.setAccountSession('user@silentbot.online', 'enc:tok_123');

  const recordedCalls = [];
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async (url, init = {}) => {
    recordedCalls.push({ url, body: init.body ? JSON.parse(init.body) : null });
    return new Response(
      JSON.stringify({
        ok: true,
        status: 'success',
        resolution: 'client_applied',
        theme: 'black',
        theme_updated_at: 2000,
        settings: { theme: 'black', theme_updated_at: 2000 },
      }),
      { status: 200, headers: { 'Content-Type': 'application/json' } }
    );
  };

  try {
    const syncRes = await apiSync.syncSettingsToAccount({ theme: 'black', themeUpdatedAt: 2000 });
    assert.equal(syncRes.synced, true);
    assert.equal(syncRes.resolution, 'client_applied');
    assert.equal(syncRes.settings.theme, 'black');
    assert.equal(syncRes.settings.themeUpdatedAt, 2000);
    assert.equal(recordedCalls.length, 1);
    assert.match(recordedCalls[0].url, /action=update_settings$/);
    assert.equal(recordedCalls[0].body.theme, 'black');
    assert.equal(recordedCalls[0].body.theme_updated_at, 2000);
    assert.equal(recordedCalls[0].body.platform, 'desktop');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('ApiSyncService adopts remote_newer account theme from another device during syncSettingsToAccount and verifyTwoFactor', async () => {
  const { ConfigStore, ApiSyncService } = loadCompiledDesktopModules();
  const store = new ConfigStore();
  const db = createFakeDbService();
  const apiSync = new ApiSyncService(store, db);

  store.setAccountSession('user@silentbot.online', 'enc:tok_456');
  const originalFetch = globalThis.fetch;

  globalThis.fetch = async (url) => {
    if (String(url).includes('action=update_settings')) {
      return new Response(
        JSON.stringify({
          ok: true,
          status: 'success',
          resolution: 'remote_newer',
          theme: 'white',
          theme_updated_at: 9999999999999,
          settings: { theme: 'white', theme_updated_at: 9999999999999 },
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      );
    }
    return new Response(
      JSON.stringify({
        ok: true,
        status: 'success',
        token: 'tok_verified',
        email: 'user@silentbot.online',
        theme: 'black',
        theme_updated_at: 10000000000000,
        settings: { theme: 'black', theme_updated_at: 10000000000000 },
      }),
      { status: 200, headers: { 'Content-Type': 'application/json' } }
    );
  };

  try {
    const res = await apiSync.syncSettingsToAccount({ theme: 'midnight', themeUpdatedAt: 5000 });
    assert.equal(res.synced, true);
    assert.equal(res.resolution, 'remote_newer');
    assert.equal(res.settings.theme, 'white');
    assert.equal(store.getSettings().theme, 'white');

    const accountState = await apiSync.verifyTwoFactor('user@silentbot.online', '123456');
    assert.equal(accountState.isSignedIn, true);
    assert.equal(store.getSettings().theme, 'black');
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test('Web Portal SilentTheme records timestamped White/Black/Midnight presets without silent-mode loop', () => {
  const themeJsSource = fs.readFileSync(path.join(repoRoot, 'public/js/theme.js'), 'utf8');
  const storage = new Map();
  const attrs = new Map();
  const dispatched = [];

  const sandbox = {
    localStorage: {
      getItem: (k) => (storage.has(k) ? storage.get(k) : null),
      setItem: (k, v) => storage.set(k, String(v)),
    },
    document: {
      documentElement: {
        setAttribute: (k, v) => attrs.set(k, String(v)),
        getAttribute: (k) => attrs.get(k) ?? null,
      },
      querySelectorAll: () => [],
      querySelector: () => null,
      getElementById: () => null,
      addEventListener: () => {},
    },
    CustomEvent: class CustomEvent {
      constructor(type, init = {}) {
        this.type = type;
        this.detail = init.detail;
      }
    },
    window: null,
  };
  sandbox.window = {
    dispatchEvent: (ev) => dispatched.push(ev),
  };

  vm.runInNewContext(themeJsSource, sandbox);

  const SilentTheme = sandbox.window.SilentTheme;
  assert.equal(SilentTheme.toCanonicalTheme('light'), 'white');
  assert.equal(SilentTheme.toCanonicalTheme('black'), 'black');
  assert.equal(SilentTheme.toCanonicalTheme('midnight'), 'midnight');

  SilentTheme.applyPreset('black', { updatedAt: 1800000000000 });
  assert.equal(SilentTheme.getPreset(), 'black');
  assert.equal(SilentTheme.getCanonicalTheme(), 'black');
  assert.equal(SilentTheme.getUpdatedAt(), 1800000000000);
  assert.equal(dispatched.length, 1);
  assert.equal(dispatched[0].detail.canonicalTheme, 'black');

  SilentTheme.applyPreset('midnight', { silent: true, updatedAt: 1800000005000 });
  assert.equal(SilentTheme.getPreset(), 'midnight');
  assert.equal(SilentTheme.getUpdatedAt(), 1800000005000);
  assert.equal(dispatched.length, 1, 'Silent application must not dispatch sb:theme-changed');
});

test('App.tsx handleUpdateSettings and api.php keep White/Black/Midnight themes persisted and synced across devices', () => {
  const appTsx = fs.readFileSync(path.join(desktopRoot, 'src/renderer/App.tsx'), 'utf8');
  const settingsModalTsx = fs.readFileSync(path.join(desktopRoot, 'src/renderer/components/SettingsModal.tsx'), 'utf8');
  const apiPhp = fs.readFileSync(path.join(repoRoot, 'public/api.php'), 'utf8');

  assert.match(appTsx, /const handleUpdateSettings = useCallback\(async \(patch: Partial<BrowserSettings>\)/);
  assert.match(appTsx, /syncSettingsToAccount\(normalizedPatch\)/);
  assert.match(appTsx, /pullAccountSettings\(\)/);
  assert.match(appTsx, /onSettingsUpdated\(/);

  for (const canonical of ["value: 'white'", "value: 'black'", "value: 'midnight'"]) {
    assert.ok(settingsModalTsx.includes(canonical), `SettingsModal missing ${canonical}`);
  }

  assert.match(apiPhp, /function sb_normalize_account_theme/);
  assert.match(apiPhp, /function sb_save_user_settings_with_meta/);
  assert.match(apiPhp, /UPDATE users SET theme_preference = :theme, theme_updated_at = :updated_at WHERE id = :id/);
});

import Store from 'electron-store';
import {
  BrowserSettings,
  CanonicalThemeMode,
  normalizeSearchEngineId,
  normalizeThemePreference,
  ProxyMode,
  SearchEngineId,
  StartupBehavior,
  TabDeviceMode,
} from '../../shared/types';

export interface WindowBounds {
  width: number;
  height: number;
  x?: number;
  y?: number;
  isMaximized: boolean;
}

export interface StoredProxyConfig {
  mode: ProxyMode;
  host: string;
  port: number;
  bypassList: string;
  username: string;
  passwordEncrypted: string | null;
}

interface StoreSchema {
  settings: BrowserSettings;
  themeUpdatedAt: number;
  newsFeedUpdatedAt: number;
  proxyConfig: StoredProxyConfig;
  windowBounds: WindowBounds;
  accountEmail: string | null;
  authTokenEncrypted: string | null;
  lastSyncedAt: number | null;
}

const DEFAULT_SETTINGS: BrowserSettings = {
  theme: 'white',
  themeUpdatedAt: 0,
  newsFeedEnabled: false,
  newsFeedUpdatedAt: 0,
  newsPromptDismissed: false,
  newsFeedRefreshMinutes: 5,
  startupBehavior: 'home',
  searchEngine: 'silent',
  adblockEnabled: true,
  fingerprintShield: true,
  httpsEverywhere: true,
  dntEnabled: true,
  antiScamEnabled: true,
  alwaysIncognito: false,
  autoPurgeOnExit: false,
  cleanStealthMode: true,
  showHomePanicWipe: false,
  showHomeHistory: false,
  showSecondaryToolbar: false,
  userAgentProfile: 'Silent Desktop Stealth (Windows NT 10.0; Win64)',
  activeProfileId: 'default',
  defaultDeviceMode: 'desktop_windows',
  autoLockVaultEnabled: false,
  autoLockVaultMinutes: 5,
};

const DEFAULT_PROXY_CONFIG: StoredProxyConfig = {
  mode: 'direct',
  host: '',
  port: 0,
  bypassList: 'localhost,127.0.0.1',
  username: '',
  passwordEncrypted: null,
};

const DEFAULT_BOUNDS: WindowBounds = {
  width: 1320,
  height: 840,
  isMaximized: false,
};

export class ConfigStore {
  private readonly store: Store<StoreSchema>;

  constructor() {
    this.store = new Store<StoreSchema>({
      name: 'silent-browser-config',
      defaults: {
        settings: DEFAULT_SETTINGS,
        themeUpdatedAt: 0,
        newsFeedUpdatedAt: 0,
        proxyConfig: DEFAULT_PROXY_CONFIG,
        windowBounds: DEFAULT_BOUNDS,
        accountEmail: null,
        authTokenEncrypted: null,
        lastSyncedAt: null,
      },
    });
  }

  getThemeUpdatedAt(): number {
    const direct = Number(this.store.get('themeUpdatedAt', 0));
    if (Number.isFinite(direct) && direct > 0) return direct;
    const nested = Number(this.store.get('settings')?.themeUpdatedAt ?? 0);
    return Number.isFinite(nested) && nested > 0 ? nested : 0;
  }

  setThemeUpdatedAt(ts: number): void {
    const cleanTs = Number.isFinite(ts) && ts > 0 ? Math.trunc(ts) : 0;
    this.store.set('themeUpdatedAt', cleanTs);
  }

  getNewsFeedUpdatedAt(): number {
    const direct = Number(this.store.get('newsFeedUpdatedAt', 0));
    if (Number.isFinite(direct) && direct > 0) return direct;
    const nested = Number(this.store.get('settings')?.newsFeedUpdatedAt ?? 0);
    return Number.isFinite(nested) && nested > 0 ? nested : 0;
  }

  setNewsFeedUpdatedAt(ts: number): void {
    const cleanTs = Number.isFinite(ts) && ts > 0 ? Math.trunc(ts) : 0;
    this.store.set('newsFeedUpdatedAt', cleanTs);
  }

  getSettings(): BrowserSettings {
    const saved = this.store.get('settings');
    const themeUpdatedAt = this.getThemeUpdatedAt();
    const newsFeedUpdatedAt = this.getNewsFeedUpdatedAt();
    return {
      ...DEFAULT_SETTINGS,
      ...saved,
      theme: this.validateTheme(saved?.theme),
      themeUpdatedAt,
      newsFeedEnabled: Boolean(saved?.newsFeedEnabled ?? DEFAULT_SETTINGS.newsFeedEnabled),
      newsFeedUpdatedAt,
      newsPromptDismissed: Boolean(saved?.newsPromptDismissed ?? false),
      newsFeedRefreshMinutes: this.validateFeedRefreshMinutes(saved?.newsFeedRefreshMinutes),
      startupBehavior: this.validateStartupBehavior(saved?.startupBehavior),
      searchEngine: this.validateEngine(saved?.searchEngine),
      showHomePanicWipe: Boolean(saved?.showHomePanicWipe ?? DEFAULT_SETTINGS.showHomePanicWipe),
      showHomeHistory: Boolean(saved?.showHomeHistory ?? DEFAULT_SETTINGS.showHomeHistory),
      showSecondaryToolbar: Boolean(saved?.showSecondaryToolbar ?? DEFAULT_SETTINGS.showSecondaryToolbar),
      activeProfileId: String(saved?.activeProfileId || DEFAULT_SETTINGS.activeProfileId || 'default').trim() || 'default',
      defaultDeviceMode: this.validateDeviceMode(saved?.defaultDeviceMode),
    };
  }

  updateSettings(patch: Partial<BrowserSettings>): BrowserSettings {
    const current = this.getSettings();
    const themeChanged = patch.theme !== undefined;
    const nextTheme = themeChanged ? this.validateTheme(patch.theme) : this.validateTheme(current.theme);
    const nextThemeUpdatedAt =
      typeof patch.themeUpdatedAt === 'number' && patch.themeUpdatedAt > 0
        ? Math.trunc(patch.themeUpdatedAt)
        : themeChanged
          ? Date.now()
          : this.getThemeUpdatedAt();

    const newsChanged = patch.newsFeedEnabled !== undefined;
    const nextNewsEnabled = newsChanged
      ? Boolean(patch.newsFeedEnabled)
      : Boolean(current.newsFeedEnabled);
    const nextNewsUpdatedAt =
      typeof patch.newsFeedUpdatedAt === 'number' && patch.newsFeedUpdatedAt > 0
        ? Math.trunc(patch.newsFeedUpdatedAt)
        : newsChanged
          ? Date.now()
          : this.getNewsFeedUpdatedAt();

    const next: BrowserSettings = {
      ...current,
      ...patch,
      theme: nextTheme,
      themeUpdatedAt: nextThemeUpdatedAt,
      newsFeedEnabled: nextNewsEnabled,
      newsFeedUpdatedAt: nextNewsUpdatedAt,
      newsPromptDismissed:
        patch.newsPromptDismissed !== undefined
          ? Boolean(patch.newsPromptDismissed)
          : Boolean(current.newsPromptDismissed),
      newsFeedRefreshMinutes:
        patch.newsFeedRefreshMinutes !== undefined
          ? this.validateFeedRefreshMinutes(patch.newsFeedRefreshMinutes)
          : this.validateFeedRefreshMinutes(current.newsFeedRefreshMinutes),
      startupBehavior:
        patch.startupBehavior !== undefined
          ? this.validateStartupBehavior(patch.startupBehavior)
          : this.validateStartupBehavior(current.startupBehavior),
      searchEngine: patch.searchEngine
        ? this.validateEngine(patch.searchEngine)
        : current.searchEngine,
      showHomePanicWipe:
        patch.showHomePanicWipe !== undefined
          ? Boolean(patch.showHomePanicWipe)
          : Boolean(current.showHomePanicWipe),
      showHomeHistory:
        patch.showHomeHistory !== undefined
          ? Boolean(patch.showHomeHistory)
          : Boolean(current.showHomeHistory),
      showSecondaryToolbar:
        patch.showSecondaryToolbar !== undefined
          ? Boolean(patch.showSecondaryToolbar)
          : Boolean(current.showSecondaryToolbar),
      activeProfileId:
        patch.activeProfileId !== undefined
          ? String(patch.activeProfileId || 'default').trim() || 'default'
          : current.activeProfileId || 'default',
      defaultDeviceMode:
        patch.defaultDeviceMode !== undefined
          ? this.validateDeviceMode(patch.defaultDeviceMode)
          : this.validateDeviceMode(current.defaultDeviceMode),
    };
    this.store.set('settings', next);
    this.setThemeUpdatedAt(nextThemeUpdatedAt);
    this.setNewsFeedUpdatedAt(nextNewsUpdatedAt);
    return next;
  }

  resetSettingsToDefaults(): BrowserSettings {
    const now = Date.now();
    const reset: BrowserSettings = {
      ...DEFAULT_SETTINGS,
      themeUpdatedAt: now,
      newsFeedUpdatedAt: now,
    };
    this.store.set('settings', reset);
    this.setThemeUpdatedAt(now);
    this.setNewsFeedUpdatedAt(now);
    return reset;
  }

  getStoredProxyConfig(): StoredProxyConfig {
    const saved = this.store.get('proxyConfig', DEFAULT_PROXY_CONFIG);
    const portNum = Number(saved?.port ?? 0);
    return {
      mode: this.validateProxyMode(saved?.mode),
      host: String(saved?.host ?? '').trim().slice(0, 191),
      port: Number.isFinite(portNum) ? Math.max(0, Math.min(65535, Math.trunc(portNum))) : 0,
      bypassList: String(saved?.bypassList ?? 'localhost,127.0.0.1').trim().slice(0, 255) || 'localhost,127.0.0.1',
      username: String(saved?.username ?? '').trim().slice(0, 128),
      passwordEncrypted: typeof saved?.passwordEncrypted === 'string' && saved.passwordEncrypted.length > 0
        ? saved.passwordEncrypted
        : null,
    };
  }

  setStoredProxyConfig(next: StoredProxyConfig): StoredProxyConfig {
    const clean: StoredProxyConfig = {
      mode: this.validateProxyMode(next.mode),
      host: next.host.trim().slice(0, 191),
      port: Math.max(0, Math.min(65535, Math.trunc(next.port))),
      bypassList: next.bypassList.trim().slice(0, 255) || 'localhost,127.0.0.1',
      username: next.username.trim().slice(0, 128),
      passwordEncrypted: next.passwordEncrypted,
    };
    this.store.set('proxyConfig', clean);
    return clean;
  }

  getWindowBounds(): WindowBounds {
    return this.store.get('windowBounds', DEFAULT_BOUNDS);
  }

  setWindowBounds(bounds: WindowBounds): void {
    this.store.set('windowBounds', bounds);
  }

  getAccountEmail(): string | null {
    return this.store.get('accountEmail', null);
  }

  getEncryptedAuthToken(): string | null {
    return this.store.get('authTokenEncrypted', null);
  }

  getLastSyncedAt(): number | null {
    return this.store.get('lastSyncedAt', null);
  }

  setAccountSession(email: string | null, encryptedToken: string | null): void {
    this.store.set('accountEmail', email);
    this.store.set('authTokenEncrypted', encryptedToken);
  }

  setLastSyncedAt(ts: number | null): void {
    this.store.set('lastSyncedAt', ts);
  }

  resetOnPanicWipe(): void {
    this.store.set('accountEmail', null);
    this.store.set('authTokenEncrypted', null);
    this.store.set('lastSyncedAt', null);
  }

  private validateProxyMode(val: unknown): ProxyMode {
    if (
      val === 'direct' ||
      val === 'system' ||
      val === 'http' ||
      val === 'https' ||
      val === 'socks5'
    ) {
      return val;
    }
    return 'direct';
  }

  private validateTheme(val: unknown): CanonicalThemeMode {
    return normalizeThemePreference(val, 'white');
  }

  private validateFeedRefreshMinutes(val: unknown): number {
    const n = Number(val);
    return n === 0 || n === 5 || n === 15 || n === 30 || n === 60 ? n : 5;
  }

  private validateStartupBehavior(val: unknown): StartupBehavior {
    if (val === 'home' || val === 'restore_home' || val === 'incognito') {
      return val;
    }
    return 'home';
  }

  private validateEngine(val: unknown): SearchEngineId {
    return normalizeSearchEngineId(val);
  }

  private validateDeviceMode(val: unknown): TabDeviceMode {
    if (
      val === 'mobile_android' ||
      val === 'mobile_ios' ||
      val === 'desktop_windows' ||
      val === 'desktop_macos' ||
      val === 'desktop_linux'
    ) {
      return val;
    }
    return 'desktop_windows';
  }
}

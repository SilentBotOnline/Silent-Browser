import { session } from 'electron';
import {
  AccountSessionState,
  AuthChallengeResult,
  BrowserSettings,
  ConflictResolutionStrategy,
  FeedSection,
  LiveFeedItem,
  LiveFeedResponse,
  normalizeThemePreference,
  SearchEngineId,
  SettingsAccountSyncResult,
  SyncConflictItem,
  SyncOperationResult,
} from '../../shared/types';
import { ConfigStore } from './ConfigStore';
import { DatabaseService } from './DatabaseService';
import { log } from '../utils/logger';

const PORTAL_BASE_URL = 'https://browser.silentbot.online/';
const API_BASE_URL = 'https://browser.silentbot.online/api.php';

export class ApiSyncService {
  private pageCache = new Map<string, { data: LiveFeedResponse; at: number }>();

  constructor(
    private readonly configStore: ConfigStore,
    private readonly dbService: DatabaseService
  ) {}

  private async sessionFetch(url: string, init?: RequestInit): Promise<Response> {
    try {
      const ses = session.fromPartition('persist:silent-session');
      return (await ses.fetch(url, init)) as unknown as Response;
    } catch {
      return fetch(url, init);
    }
  }

  getAccountState(): AccountSessionState {
    const email = this.configStore.getAccountEmail();
    const token = this.configStore.getEncryptedAuthToken();
    return {
      isSignedIn: Boolean(email && token),
      email,
      lastSyncedAt: this.configStore.getLastSyncedAt(),
      portalUrl: PORTAL_BASE_URL,
    };
  }

  async fetchLiveFeed(forceRefresh = false): Promise<LiveFeedResponse> {
    return this.fetchLiveFeedPage('all', 1, 18, forceRefresh);
  }

  async fetchLiveFeedPage(
    section: FeedSection,
    page: number,
    perPage = 6,
    forceRefresh = false
  ): Promise<LiveFeedResponse> {
    const safePage = Math.max(1, Math.trunc(page));
    const safePerPage = Math.max(1, Math.min(24, Math.trunc(perPage)));
    const cacheKey = `${section}:${safePage}:${safePerPage}`;
    const now = Date.now();

    if (!forceRefresh) {
      const cached = this.pageCache.get(cacheKey);
      if (cached && now - cached.at < 5 * 60 * 1000) {
        return cached.data;
      }
    } else {
      this.pageCache.clear();
    }

    try {
      const url = `${API_BASE_URL}?action=feed&section=${encodeURIComponent(section)}&page=${safePage}&per_page=${safePerPage}${forceRefresh ? '&refresh=1' : ''}`;
      const resp = await this.sessionFetch(url, {
        headers: {
          Accept: 'application/json',
          'User-Agent': 'SilentBrowserDesktop/0.0.8',
        },
        signal: AbortSignal.timeout(10000),
      });

      if (!resp.ok) {
        throw new Error(`Feed HTTP ${resp.status}`);
      }

      const raw = (await resp.json()) as {
        status?: string;
        section?: string;
        page?: number;
        per_page?: number;
        total_items?: number;
        total_pages?: number;
        has_more?: boolean;
        updated_utc?: string;
        news_count?: number;
        github_count?: number;
        highlights_count?: number;
        items?: Array<Record<string, unknown>>;
      };

      const items: LiveFeedItem[] = Array.isArray(raw.items)
        ? raw.items.map((row, idx) => {
            const rawSec = String(row.section ?? row.category ?? 'news');
            const normSec: 'news' | 'github' | 'highlights' =
              rawSec === 'github'
                ? 'github'
                : rawSec === 'highlights'
                  ? 'highlights'
                  : 'news';
            return {
              id: String(row.id ?? `feed_${idx}`),
              section: normSec,
              category: normSec,
              source: String(
                row.source ??
                  (normSec === 'github'
                    ? 'Trending GitHub'
                    : normSec === 'highlights'
                      ? 'Web Highlight'
                      : 'Daily Tech News')
              ),
              title: String(row.title ?? 'Untitled'),
              summary: String(row.summary ?? ''),
              url: String(row.url ?? PORTAL_BASE_URL),
              image: typeof row.image === 'string' && /^https:\/\//i.test(row.image) ? row.image : null,
              avatar: typeof row.avatar === 'string' && /^https:\/\//i.test(row.avatar) ? row.avatar : null,
              metric: String(row.metric ?? ''),
              publishedAt: String(row.published_at ?? ''),
            };
          })
        : [];

      const totalItems = Number(raw.total_items ?? items.length);
      const totalPages = Math.max(1, Number(raw.total_pages ?? 1));
      const actualPage = Math.max(1, Number(raw.page ?? safePage));

      const result: LiveFeedResponse = {
        status: raw.status === 'live' ? 'live' : 'degraded',
        section,
        page: actualPage,
        perPage: Number(raw.per_page ?? safePerPage),
        totalItems,
        totalPages,
        hasMore: Boolean(raw.has_more ?? actualPage < totalPages),
        updatedUtc: String(raw.updated_utc ?? new Date().toISOString()),
        newsCount: Number(raw.news_count ?? items.filter((i) => i.section === 'news').length),
        githubCount: Number(raw.github_count ?? items.filter((i) => i.section === 'github').length),
        highlightsCount: Number(raw.highlights_count ?? items.filter((i) => i.section === 'highlights').length),
        items,
      };

      this.pageCache.set(cacheKey, { data: result, at: now });
      return result;
    } catch (error) {
      log.warn('Live feed page fetch failed:', error);
      const fallbackCached = this.pageCache.get(cacheKey);
      if (fallbackCached) {
        return fallbackCached.data;
      }
      return {
        status: 'degraded',
        section,
        page: safePage,
        perPage: safePerPage,
        totalItems: 0,
        totalPages: 1,
        hasMore: false,
        updatedUtc: 'Unavailable',
        newsCount: 0,
        githubCount: 0,
        highlightsCount: 0,
        items: [],
      };
    }
  }

  async getSearchSuggestions(query: string, engine: SearchEngineId): Promise<string[]> {
    const clean = query.trim().slice(0, 120);
    if (clean.length < 2) {
      return [];
    }

    const q = encodeURIComponent(clean);
    let url = `https://duckduckgo.com/ac/?q=${q}&type=list`;

    switch (engine) {
      case 'google':
        url = `https://suggestqueries.google.com/complete/search?client=firefox&q=${q}`;
        break;
      case 'bing':
      case 'yahoo':
        url = `https://api.bing.com/osjson.aspx?query=${q}`;
        break;
      case 'ecosia':
        url = `https://ac.ecosia.org/?q=${q}`;
        break;
      case 'brave':
        url = `https://search.brave.com/api/suggest?q=${q}`;
        break;
      case 'mojeek':
        url = `https://www.mojeek.com/suggest?q=${q}`;
        break;
      case 'startpage':
      case 'duckduckgo':
      case 'silent':
      default:
        url = `https://duckduckgo.com/ac/?q=${q}&type=list`;
        break;
    }

    try {
      const resp = await fetch(url, {
        headers: {
          Accept: 'application/json',
          'User-Agent': 'SilentBrowserDesktop/0.0.8',
        },
        signal: AbortSignal.timeout(3500),
      });

      if (!resp.ok) {
        return [];
      }

      const data: unknown = await resp.json();
      const rawList: string[] = [];

      // OpenSearch JSON suggestion format: [query, ["s1", "s2", ...]]
      if (Array.isArray(data) && Array.isArray(data[1])) {
        for (const item of data[1]) {
          if (typeof item === 'string' && item.trim()) {
            rawList.push(item.trim());
          }
        }
      } else if (Array.isArray(data)) {
        // Object list format: [{ phrase: "..." }]
        for (const item of data) {
          if (item && typeof item === 'object' && 'phrase' in item) {
            const phrase = String((item as { phrase: unknown }).phrase ?? '').trim();
            if (phrase) rawList.push(phrase);
          } else if (typeof item === 'string' && item.trim()) {
            rawList.push(item.trim());
          }
        }
      } else if (data && typeof data === 'object' && 'suggestions' in data) {
        const sArr = (data as { suggestions: unknown }).suggestions;
        if (Array.isArray(sArr)) {
          for (const item of sArr) {
            if (typeof item === 'string' && item.trim()) rawList.push(item.trim());
          }
        }
      }

      const unique: string[] = [];
      const seen = new Set<string>();
      for (const s of rawList) {
        const key = s.toLowerCase();
        if (!seen.has(key) && key !== clean.toLowerCase()) {
          seen.add(key);
          unique.push(s);
        }
        if (unique.length >= 8) break;
      }
      return unique;
    } catch {
      return [];
    }
  }

  async registerAccount(
    email: string,
    password: string,
    agreeTerms: boolean
  ): Promise<AuthChallengeResult> {
    const cleanEmail = email.trim().toLowerCase();
    if (!cleanEmail.includes('@') || password.length < 6) {
      throw new Error('Provide a valid email and a password with at least 6 characters.');
    }
    if (!agreeTerms) {
      throw new Error('You must select Allow on the Terms & Conditions box before creating an account.');
    }

    const resp = await fetch(`${API_BASE_URL}?action=register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: cleanEmail, password, agree_terms: true }),
      signal: AbortSignal.timeout(15000),
    });

    const data = (await resp.json()) as {
      ok?: boolean;
      status?: string;
      message?: string;
      email?: string;
      token?: string;
    };

    if (!resp.ok) {
      throw new Error(data.message ?? 'Registration failed on sync server.');
    }

    if (data.status === '2fa_required') {
      return {
        status: '2fa_required',
        email: data.email ?? cleanEmail,
        message: data.message ?? '2FA verification code sent to your email.',
      };
    }

    if (data.status !== 'success' || !data.token) {
      throw new Error(data.message ?? 'Registration failed on sync server.');
    }

    const encryptedToken = this.dbService.encryptSecret(data.token);
    this.configStore.setAccountSession(data.email ?? cleanEmail, encryptedToken);
    try {
      await this.pullAccountSettings();
    } catch (err) {
      log.warn('Initial account settings pull skipped after registration:', err);
    }
    return {
      status: 'success',
      account: this.getAccountState(),
      email: data.email ?? cleanEmail,
      message: data.message ?? 'Account registered & authenticated.',
    };
  }

  async loginAccount(email: string, password: string): Promise<AuthChallengeResult> {
    const cleanEmail = email.trim().toLowerCase();
    if (!cleanEmail.includes('@') || password.length === 0) {
      throw new Error('Email and password are required.');
    }

    const resp = await fetch(`${API_BASE_URL}?action=login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: cleanEmail, password }),
      signal: AbortSignal.timeout(15000),
    });

    const data = (await resp.json()) as {
      ok?: boolean;
      status?: string;
      message?: string;
      email?: string;
      token?: string;
    };

    if (!resp.ok) {
      throw new Error(data.message ?? 'Invalid email or password.');
    }

    if (data.status === '2fa_required') {
      return {
        status: '2fa_required',
        email: data.email ?? cleanEmail,
        message: data.message ?? '2FA verification code sent to your email.',
      };
    }

    if (data.status !== 'success' || !data.token) {
      throw new Error(data.message ?? 'Invalid email or password.');
    }

    const encryptedToken = this.dbService.encryptSecret(data.token);
    this.configStore.setAccountSession(data.email ?? cleanEmail, encryptedToken);
    try {
      await this.pullAccountSettings();
    } catch (err) {
      log.warn('Initial account settings pull skipped after login:', err);
    }
    return {
      status: 'success',
      account: this.getAccountState(),
      email: data.email ?? cleanEmail,
      message: data.message ?? 'Signed in cleanly.',
    };
  }

  async verifyTwoFactor(email: string, code: string): Promise<AccountSessionState> {
    const cleanEmail = email.trim().toLowerCase();
    const cleanCode = code.trim();
    if (!cleanEmail.includes('@') || !/^\d{6}$/.test(cleanCode)) {
      throw new Error('Enter the 6-digit 2FA verification code sent to your email.');
    }

    const resp = await fetch(`${API_BASE_URL}?action=verify_2fa`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: cleanEmail, code: cleanCode, platform: 'desktop' }),
      signal: AbortSignal.timeout(15000),
    });

    const data = (await resp.json()) as {
      ok?: boolean;
      status?: string;
      message?: string;
      email?: string;
      token?: string;
      theme?: string;
      theme_updated_at?: number;
      settings?: Record<string, unknown>;
    };

    if (!resp.ok || data.status !== 'success' || !data.token) {
      throw new Error(data.message ?? 'Invalid or expired 2FA code.');
    }

    const encryptedToken = this.dbService.encryptSecret(data.token);
    this.configStore.setAccountSession(data.email ?? cleanEmail, encryptedToken);
    if (data.settings || data.theme) {
      this.applyRemoteSettingsSnapshot(
        data.settings ?? {},
        data.theme,
        typeof data.theme_updated_at === 'number' ? data.theme_updated_at : undefined
      );
      this.configStore.setLastSyncedAt(Date.now());
    } else {
      try {
        await this.pullAccountSettings();
      } catch (err) {
        log.warn('Initial account settings pull skipped after 2FA verification:', err);
      }
    }
    return this.getAccountState();
  }

  async resendTwoFactor(email: string): Promise<{ message: string }> {
    const cleanEmail = email.trim().toLowerCase();
    if (!cleanEmail.includes('@')) {
      throw new Error('Provide a valid email address.');
    }

    const resp = await fetch(`${API_BASE_URL}?action=resend_2fa`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: cleanEmail }),
      signal: AbortSignal.timeout(15000),
    });

    const data = (await resp.json()) as { ok?: boolean; message?: string };
    if (!resp.ok || data.ok === false) {
      throw new Error(data.message ?? 'Unable to resend 2FA code.');
    }
    return { message: data.message ?? 'A new 2FA verification code was dispatched to your email.' };
  }

  async logoutAccount(): Promise<AccountSessionState> {
    const token = this.getPlainAuthToken();
    if (token) {
      try {
        await fetch(`${API_BASE_URL}?action=logout`, {
          method: 'POST',
          headers: { Authorization: `Bearer ${token}` },
          signal: AbortSignal.timeout(6000),
        });
      } catch (err) {
        log.warn('Logout HTTP notification skipped:', err);
      }
    }
    this.configStore.resetOnPanicWipe();
    return this.getAccountState();
  }

  private buildSettingsPayload(settings: BrowserSettings, now = Date.now()): Record<string, unknown> {
    const proxyCfg = this.configStore.getStoredProxyConfig();
    const canonicalTheme = normalizeThemePreference(settings.theme);
    const themeUpdatedAt =
      typeof settings.themeUpdatedAt === 'number' && settings.themeUpdatedAt > 0
        ? settings.themeUpdatedAt
        : this.configStore.getThemeUpdatedAt() || now;
    const newsFeedUpdatedAt =
      typeof settings.newsFeedUpdatedAt === 'number' && settings.newsFeedUpdatedAt > 0
        ? settings.newsFeedUpdatedAt
        : this.configStore.getNewsFeedUpdatedAt();

    return {
      theme: canonicalTheme,
      theme_mode: canonicalTheme,
      theme_updated_at: themeUpdatedAt,
      news_feed_enabled: Boolean(settings.newsFeedEnabled),
      news_feed_updated_at: newsFeedUpdatedAt,
      news_prompt_dismissed: Boolean(settings.newsPromptDismissed),
      news_feed_refresh_minutes: settings.newsFeedRefreshMinutes ?? 5,
      startup_behavior: settings.startupBehavior ?? 'home',
      engine_mode: 'MULTI_ENGINE',
      search_engine_id: settings.searchEngine,
      adblock_enabled: settings.adblockEnabled,
      fingerprint_shield: settings.fingerprintShield,
      https_everywhere: settings.httpsEverywhere,
      dnt_enabled: settings.dntEnabled,
      gpc_enabled: settings.dntEnabled,
      anti_scam_enabled: settings.antiScamEnabled,
      shielded_ip_enabled: proxyCfg.mode !== 'direct' && proxyCfg.mode !== 'system',
      active_relay_location:
        proxyCfg.mode === 'direct'
          ? 'Direct Connection'
          : proxyCfg.mode === 'system'
            ? 'System Proxy'
            : `${proxyCfg.mode.toUpperCase()}://${proxyCfg.host}:${proxyCfg.port}`,
      proxy_mode: proxyCfg.mode,
      proxy_host: proxyCfg.host,
      proxy_port: proxyCfg.port,
      proxy_bypass: proxyCfg.bypassList,
      always_incognito: settings.alwaysIncognito,
      auto_purge_tab_closure: settings.autoPurgeOnExit,
      show_home_panic_wipe: Boolean(settings.showHomePanicWipe),
      show_home_history: Boolean(settings.showHomeHistory),
      show_secondary_toolbar: Boolean(settings.showSecondaryToolbar),
      selected_user_agent: settings.userAgentProfile,
      platform: 'desktop',
      client_timestamp: now,
    };
  }

  private applyRemoteSettingsSnapshot(
    remote: Record<string, unknown>,
    explicitTheme?: string,
    explicitThemeUpdatedAt?: number
  ): { settings: BrowserSettings; appliedRemoteTheme: boolean; appliedRemoteNews: boolean } {
    const current = this.configStore.getSettings();
    const localThemeTs = this.configStore.getThemeUpdatedAt();
    const localNewsTs = this.configStore.getNewsFeedUpdatedAt();
    const rawTheme = String(explicitTheme ?? remote.theme ?? remote.theme_mode ?? '').trim();
    const remoteThemeTs = Number(
      explicitThemeUpdatedAt ?? remote.theme_updated_at ?? remote.client_timestamp ?? 0
    );
    const remoteNewsTs = Number(remote.news_feed_updated_at ?? remote.client_timestamp ?? 0);

    const patch: Partial<BrowserSettings> = {};
    let appliedRemoteTheme = false;
    let appliedRemoteNews = false;

    if (rawTheme) {
      const normalizedRemote = normalizeThemePreference(rawTheme);
      const shouldApplyRemoteTheme =
        localThemeTs === 0 || remoteThemeTs === 0 || remoteThemeTs >= localThemeTs;
      if (shouldApplyRemoteTheme) {
        patch.theme = normalizedRemote;
        patch.themeUpdatedAt = remoteThemeTs > 0 ? remoteThemeTs : Date.now();
        appliedRemoteTheme = normalizeThemePreference(current.theme) !== normalizedRemote;
      }
    }

    if (typeof remote.news_feed_enabled === 'boolean') {
      const shouldApplyRemoteNews =
        localNewsTs === 0 || remoteNewsTs === 0 || remoteNewsTs >= localNewsTs;
      if (shouldApplyRemoteNews) {
        patch.newsFeedEnabled = remote.news_feed_enabled;
        patch.newsFeedUpdatedAt = remoteNewsTs > 0 ? remoteNewsTs : Date.now();
        appliedRemoteNews = current.newsFeedEnabled !== remote.news_feed_enabled;
      }
    }

    if (typeof remote.news_prompt_dismissed === 'boolean') {
      patch.newsPromptDismissed = remote.news_prompt_dismissed;
    }
    if (typeof remote.news_feed_refresh_minutes === 'number') {
      const mins = remote.news_feed_refresh_minutes;
      if (mins === 0 || mins === 5 || mins === 15 || mins === 30 || mins === 60) {
        patch.newsFeedRefreshMinutes = mins;
      }
    }
    if (
      remote.startup_behavior === 'home' ||
      remote.startup_behavior === 'restore_home' ||
      remote.startup_behavior === 'incognito'
    ) {
      patch.startupBehavior = remote.startup_behavior;
    }

    const rawRemoteEngine = String(remote.search_engine_id ?? remote.search_engine ?? '').trim().toLowerCase();
    const normalizedRemoteEngine =
      rawRemoteEngine === 'silent_multi' || rawRemoteEngine === 'silent_stealth'
        ? 'silent'
        : rawRemoteEngine;
    const allowedEngines: SearchEngineId[] = [
      'silent',
      'duckduckgo',
      'brave',
      'startpage',
      'google',
      'yahoo',
      'bing',
      'ecosia',
      'mojeek',
    ];
    if (allowedEngines.includes(normalizedRemoteEngine as SearchEngineId)) {
      patch.searchEngine = normalizedRemoteEngine as SearchEngineId;
    }

    if (typeof remote.adblock_enabled === 'boolean') patch.adblockEnabled = remote.adblock_enabled;
    if (typeof remote.fingerprint_shield === 'boolean') patch.fingerprintShield = remote.fingerprint_shield;
    if (typeof remote.https_everywhere === 'boolean') patch.httpsEverywhere = remote.https_everywhere;
    if (typeof remote.dnt_enabled === 'boolean') patch.dntEnabled = remote.dnt_enabled;
    if (typeof remote.anti_scam_enabled === 'boolean') patch.antiScamEnabled = remote.anti_scam_enabled;
    if (typeof remote.always_incognito === 'boolean') patch.alwaysIncognito = remote.always_incognito;
    if (typeof remote.auto_purge_tab_closure === 'boolean') patch.autoPurgeOnExit = remote.auto_purge_tab_closure;
    if (typeof remote.show_home_panic_wipe === 'boolean') patch.showHomePanicWipe = remote.show_home_panic_wipe;
    if (typeof remote.show_home_history === 'boolean') patch.showHomeHistory = remote.show_home_history;
    if (typeof remote.show_secondary_toolbar === 'boolean') patch.showSecondaryToolbar = remote.show_secondary_toolbar;

    const updated =
      Object.keys(patch).length > 0 ? this.configStore.updateSettings(patch) : current;
    return { settings: updated, appliedRemoteTheme, appliedRemoteNews };
  }

  async syncSettingsToAccount(patch?: Partial<BrowserSettings>): Promise<SettingsAccountSyncResult> {
    const now = Date.now();
    const localSettings = patch && Object.keys(patch).length > 0
      ? this.configStore.updateSettings({
          ...patch,
          ...(patch.theme !== undefined
            ? { themeUpdatedAt: patch.themeUpdatedAt ?? now }
            : {}),
          ...(patch.newsFeedEnabled !== undefined
            ? { newsFeedUpdatedAt: patch.newsFeedUpdatedAt ?? now }
            : {}),
        })
      : this.configStore.getSettings();

    const token = this.getPlainAuthToken();
    if (!token) {
      return {
        synced: false,
        resolution: 'local_only',
        newsResolution: 'local_only',
        settings: localSettings,
        account: this.getAccountState(),
        message: 'Saved locally (sign in to sync theme and settings across devices).',
      };
    }

    const payload = this.buildSettingsPayload(localSettings, now);
    const resp = await fetch(`${API_BASE_URL}?action=update_settings`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(12000),
    });

    const data = (await resp.json().catch(() => ({}))) as {
      ok?: boolean;
      status?: string;
      resolution?: string;
      theme?: string;
      theme_updated_at?: number;
      news_feed_enabled?: boolean;
      news_feed_updated_at?: number;
      news_resolution?: string;
      settings?: Record<string, unknown>;
      message?: string;
    };

    if (!resp.ok || data.ok === false || data.status === 'error') {
      throw new Error(data.message ?? `Settings sync failed (HTTP ${resp.status}).`);
    }

    const serverTheme = data.theme ?? (typeof data.settings?.theme === 'string' ? data.settings.theme : undefined);
    const serverThemeTs = Number(data.theme_updated_at ?? data.settings?.theme_updated_at ?? now);
    const serverNewsEnabled =
      typeof data.news_feed_enabled === 'boolean'
        ? data.news_feed_enabled
        : typeof data.settings?.news_feed_enabled === 'boolean'
          ? data.settings.news_feed_enabled
          : undefined;
    const serverNewsTs = Number(data.news_feed_updated_at ?? data.settings?.news_feed_updated_at ?? 0);

    let finalSettings = localSettings;
    const resolution: SettingsAccountSyncResult['resolution'] =
      data.resolution === 'remote_newer'
        ? 'remote_newer'
        : data.resolution === 'server_authoritative'
          ? 'server_authoritative'
          : 'client_applied';
    const newsResolution: SettingsAccountSyncResult['newsResolution'] =
      data.news_resolution === 'remote_newer'
        ? 'remote_newer'
        : data.news_resolution === 'server_authoritative'
          ? 'server_authoritative'
          : 'client_applied';

    // The API returns a canonical settings snapshot after conflict resolution.
    // Apply every returned field (not only theme/news permission) so settings
    // such as panic-wipe and secondary-toolbar flags do not remain stale on
    // the client after a remote-newer response.
    const remoteSnapshot: Record<string, unknown> =
      data.settings && typeof data.settings === 'object' ? { ...data.settings } : {};
    if (serverNewsEnabled !== undefined) {
      remoteSnapshot.news_feed_enabled = serverNewsEnabled;
    }
    if (serverNewsTs > 0) {
      remoteSnapshot.news_feed_updated_at = serverNewsTs;
    }

    if (Object.keys(remoteSnapshot).length > 0 || serverTheme) {
      finalSettings = this.applyRemoteSettingsSnapshot(
        remoteSnapshot,
        serverTheme,
        serverThemeTs > 0 ? serverThemeTs : now
      ).settings;
    } else {
      finalSettings = this.configStore.getSettings();
    }

    this.configStore.setLastSyncedAt(now);
    const themeLabel = normalizeThemePreference(finalSettings.theme).toUpperCase();
    return {
      synced: true,
      resolution,
      newsResolution,
      settings: finalSettings,
      account: this.getAccountState(),
      message:
        resolution === 'remote_newer'
          ? `Applied newer cloud account theme (${themeLabel}).`
          : newsResolution === 'remote_newer'
            ? 'Applied newer cloud news feed permission preference.'
            : `Theme (${themeLabel}) & settings saved to account.`,
    };
  }

  async pullAccountSettings(): Promise<SettingsAccountSyncResult> {
    const current = this.configStore.getSettings();
    const token = this.getPlainAuthToken();
    if (!token) {
      return {
        synced: false,
        resolution: 'local_only',
        newsResolution: 'local_only',
        settings: current,
        account: this.getAccountState(),
        message: 'Sign in to pull synced account settings.',
      };
    }

    const resp = await fetch(`${API_BASE_URL}?action=get_settings`, {
      headers: { Authorization: `Bearer ${token}` },
      signal: AbortSignal.timeout(12000),
    });

    const data = (await resp.json().catch(() => ({}))) as {
      ok?: boolean;
      status?: string;
      theme?: string;
      theme_updated_at?: number;
      news_feed_enabled?: boolean;
      news_feed_updated_at?: number;
      settings?: Record<string, unknown>;
      message?: string;
    };

    if (!resp.ok || data.ok === false) {
      throw new Error(data.message ?? `Unable to pull account settings (HTTP ${resp.status}).`);
    }

    const localThemeTs = this.configStore.getThemeUpdatedAt();
    const remoteThemeTs = Number(data.theme_updated_at ?? data.settings?.theme_updated_at ?? 0);
    const localNewsTs = this.configStore.getNewsFeedUpdatedAt();
    const remoteNewsTs = Number(data.news_feed_updated_at ?? data.settings?.news_feed_updated_at ?? 0);

    if (
      (localThemeTs > 0 && remoteThemeTs > 0 && localThemeTs > remoteThemeTs) ||
      (localNewsTs > 0 && remoteNewsTs >= 0 && localNewsTs > remoteNewsTs)
    ) {
      return this.syncSettingsToAccount();
    }

    const applied = this.applyRemoteSettingsSnapshot(
      data.settings ?? {},
      data.theme,
      remoteThemeTs
    );
    const now = Date.now();
    this.configStore.setLastSyncedAt(now);
    return {
      synced: true,
      resolution: 'server_authoritative',
      newsResolution: applied.appliedRemoteNews ? 'remote_newer' : 'server_authoritative',
      settings: applied.settings,
      account: this.getAccountState(),
      message: applied.appliedRemoteTheme
        ? `Synced account theme (${normalizeThemePreference(applied.settings.theme).toUpperCase()}).`
        : 'Account settings up to date.',
    };
  }

  async runCloudSync(): Promise<SyncOperationResult> {
    const token = this.getPlainAuthToken();
    if (!token) {
      throw new Error('Sign in to your Silent Sync account first.');
    }

    const bookmarks = this.dbService.listBookmarks();
    const history = this.dbService.listHistory(150);
    const settings = this.configStore.getSettings();
    const now = Date.now();

    const pushBody = {
      settings: this.buildSettingsPayload(settings, now),
      items: [
        ...bookmarks.map((b) => ({
          item_type: 'bookmark',
          title: b.title,
          url: b.url,
          folder: b.folder,
          category: 'Desktop',
          is_pinned: b.isPinned,
          visit_count: 1,
          client_timestamp: b.clientTimestamp,
        })),
        ...history.map((h) => ({
          item_type: 'history',
          title: h.title,
          url: h.url,
          folder: 'History',
          category: 'Desktop',
          is_pinned: false,
          visit_count: h.visitCount,
          client_timestamp: h.clientTimestamp,
        })),
      ],
    };

    const pushResp = await fetch(`${API_BASE_URL}?action=sync_push`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify(pushBody),
      signal: AbortSignal.timeout(15000),
    });

    const pushData = (await pushResp.json()) as {
      status?: string;
      message?: string;
      applied_count?: number;
      conflicts?: Array<Record<string, unknown>>;
    };

    if (!pushResp.ok || pushData.status !== 'success') {
      throw new Error(pushData.message ?? 'Cloud sync push failed.');
    }

    const pullResp = await fetch(`${API_BASE_URL}?action=sync_pull`, {
      headers: { Authorization: `Bearer ${token}` },
      signal: AbortSignal.timeout(15000),
    });
    const pullData = (await pullResp.json()) as {
      status?: string;
      theme?: string;
      theme_updated_at?: number;
      settings?: Record<string, unknown>;
      items?: Array<{
        item_type?: string;
        title?: string;
        url?: string;
        folder?: string;
        is_pinned?: number | boolean;
        visit_count?: number;
        client_timestamp?: number;
      }>;
    };

    if (pullData.settings || pullData.theme) {
      this.applyRemoteSettingsSnapshot(
        pullData.settings ?? {},
        pullData.theme,
        typeof pullData.theme_updated_at === 'number' ? pullData.theme_updated_at : undefined
      );
    }

    const conflicts: SyncConflictItem[] = [];
    const localBookmarkMap = new Map(bookmarks.map((b) => [b.url, b]));
    const localHistoryMap = new Map(history.map((h) => [h.url, h]));

    if (Array.isArray(pullData.items)) {
      for (const remote of pullData.items) {
        const url = String(remote.url ?? '');
        if (!/^https?:\/\//i.test(url)) continue;
        const remoteTs = Number(remote.client_timestamp ?? 0);
        const remoteTitle = String(remote.title ?? url);

        if (remote.item_type === 'bookmark') {
          const local = localBookmarkMap.get(url);
          if (!local) {
            this.dbService.upsertBookmark(
              remoteTitle,
              url,
              String(remote.folder ?? 'Favorites'),
              remoteTs || now,
              Boolean(remote.is_pinned)
            );
          } else if (Math.abs(local.clientTimestamp - remoteTs) > 1000 && local.title !== remoteTitle) {
            conflicts.push({
              id: `bm_${url}`,
              itemType: 'bookmark',
              url,
              localTitle: local.title,
              localTimestamp: local.clientTimestamp,
              remoteTitle,
              remoteTimestamp: remoteTs,
            });
          }
        } else if (remote.item_type === 'history') {
          const localH = localHistoryMap.get(url);
          if (!localH) {
            this.dbService.upsertSyncedHistory(
              remoteTitle,
              url,
              Number(remote.visit_count ?? 1),
              remoteTs || now
            );
          } else if (Math.abs(localH.clientTimestamp - remoteTs) > 5000 && localH.title !== remoteTitle) {
            conflicts.push({
              id: `hist_${url}`,
              itemType: 'history',
              url,
              localTitle: localH.title,
              localTimestamp: localH.clientTimestamp,
              remoteTitle,
              remoteTimestamp: remoteTs,
            });
          }
        }
      }
    }

    if (Array.isArray(pushData.conflicts)) {
      for (const c of pushData.conflicts) {
        const url = String(c.url ?? '');
        if (!url) continue;
        const id = `${String(c.item_type ?? 'bookmark')}_${url}`;
        if (!conflicts.some((existing) => existing.id === id)) {
          conflicts.push({
            id,
            itemType: c.item_type === 'history' ? 'history' : 'bookmark',
            url,
            localTitle: String(c.local_title ?? url),
            localTimestamp: Number(c.local_timestamp ?? now),
            remoteTitle: String(c.remote_title ?? url),
            remoteTimestamp: Number(c.remote_timestamp ?? now),
          });
        }
      }
    }

    this.configStore.setLastSyncedAt(now);

    return {
      success: true,
      message:
        conflicts.length > 0
          ? `Sync finished with ${conflicts.length} timestamp conflict(s) requiring your selection.`
          : 'Cloud sync completed cleanly.',
      appliedCount: Number(pushData.applied_count ?? 0),
      conflicts,
      syncedAt: now,
    };
  }

  async resolveSyncConflict(
    conflict: SyncConflictItem,
    strategy: ConflictResolutionStrategy
  ): Promise<SyncOperationResult> {
    const token = this.getPlainAuthToken();
    const resolvedTs = Date.now();
    let finalTitle = conflict.localTitle;

    if (strategy === 'USE_REMOTE') {
      finalTitle = conflict.remoteTitle;
    } else if (strategy === 'MERGE') {
      finalTitle =
        conflict.localTitle === conflict.remoteTitle
          ? conflict.localTitle
          : `${conflict.localTitle} · ${conflict.remoteTitle}`.slice(0, 160);
    }

    if (conflict.itemType === 'bookmark') {
      this.dbService.upsertBookmark(finalTitle, conflict.url, 'Favorites', resolvedTs);
    } else if (conflict.itemType === 'history') {
      this.dbService.upsertSyncedHistory(finalTitle, conflict.url, 1, resolvedTs);
    }

    if (token && (strategy === 'KEEP_LOCAL' || strategy === 'MERGE')) {
      await fetch(`${API_BASE_URL}?action=sync_push`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({
          items: [
            {
              item_type: conflict.itemType,
              title: finalTitle,
              url: conflict.url,
              folder: 'Favorites',
              category: 'Desktop',
              client_timestamp: resolvedTs,
              force_local: true,
            },
          ],
        }),
        signal: AbortSignal.timeout(10000),
      });
    }

    this.configStore.setLastSyncedAt(resolvedTs);
    return {
      success: true,
      message: `Resolved ${conflict.url} using ${strategy}.`,
      appliedCount: 1,
      conflicts: [],
      syncedAt: resolvedTs,
    };
  }

  private getPlainAuthToken(): string | null {
    const enc = this.configStore.getEncryptedAuthToken();
    if (!enc) return null;
    try {
      return this.dbService.decryptSecret(enc);
    } catch {
      return null;
    }
  }
}

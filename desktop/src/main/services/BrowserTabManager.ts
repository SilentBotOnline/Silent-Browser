import { BrowserWindow, WebContentsView, session, shell } from 'electron';
import crypto from 'node:crypto';
import {
  BrowserTabState,
  buildDeterministicFingerprintShim,
  IsolatedProfile,
  normalizeSearchEngineId,
  resolvePresetForTabDeviceMode,
  runWithConcurrencyLimit,
  SEARCH_ENGINES,
  SearchEngineId,
  STANDARD_MAX_THREADS,
  TabDeviceMode,
  ThreadPoolSnapshot,
} from '../../shared/types';
import { resolveSilentSearchRoute } from '../../utils/searchEngines';
import { ConfigStore } from './ConfigStore';
import { DatabaseService } from './DatabaseService';
import { PrivacyNetworkService } from './PrivacyNetworkService';
import { AdblockerService } from '../security/adblockerService';
import { DownloadScanner } from '../security/downloadScanner';
import { attachSecurityToProfile } from '../security/sessionAttachment';
import { log } from '../utils/logger';

const SILENT_HOME_TAB_ID = 'tab-silent-home';

interface ManagedTab {
  state: BrowserTabState;
  view: WebContentsView | null;
}

const TITLEBAR_HEIGHT = 40;
const ADDRESS_BAR_HEIGHT = 52;
const SECONDARY_TOOLBAR_HEIGHT = 36;
const LEFT_RAIL_WIDTH = 56;

export class BrowserTabManager {
  private tabs: ManagedTab[] = [];
  private activeTabId = '';
  private overlayHidden = false;
  private activeBatchThreads = 0;
  private queuedBatchJobs = 0;
  private onTabsChanged: ((payload: { tabs: BrowserTabState[]; activeTabId: string }) => void) | null = null;

  constructor(
    private readonly mainWindow: BrowserWindow,
    private readonly configStore: ConfigStore,
    private readonly dbService: DatabaseService,
    private readonly privacyService: PrivacyNetworkService,
    private readonly adblockerService: AdblockerService,
    private readonly downloadScanner: DownloadScanner
  ) {
    this.mainWindow.on('resize', () => {
      this.layoutActiveView();
    });
    this.mainWindow.on('maximize', () => this.layoutActiveView());
    this.mainWindow.on('unmaximize', () => this.layoutActiveView());
  }

  setTabsListener(listener: (payload: { tabs: BrowserTabState[]; activeTabId: string }) => void): void {
    this.onTabsChanged = listener;
  }

  initializeDefaultTab(): void {
    const settings = this.configStore.getSettings();
    this.ensurePinnedHomeTab(settings.alwaysIncognito, true);
    this.layoutActiveView();
    this.emitTabs();
  }

  private getDefaultProfileSnapshot(): { profileId: string; profileName: string; deviceMode: TabDeviceMode } {
    const settings = this.configStore.getSettings();
    const targetId = settings.activeProfileId || 'default';
    const profile =
      this.dbService.getIsolatedProfile(targetId) || this.dbService.getIsolatedProfile('default');
    return {
      profileId: profile?.id || 'default',
      profileName: profile?.name || 'Primary Isolated Identity',
      deviceMode: settings.defaultDeviceMode || profile?.deviceMode || 'desktop_windows',
    };
  }

  private ensurePinnedHomeTab(incognito = false, activate = false): ManagedTab {
    let existing = this.tabs.find((t) => t.state.id === SILENT_HOME_TAB_ID || t.state.isHome);
    if (!existing) {
      const def = this.getDefaultProfileSnapshot();
      existing = {
        state: {
          id: SILENT_HOME_TAB_ID,
          title: 'Silent Home',
          url: 'silent://home',
          isHome: true,
          isLoading: false,
          canGoBack: false,
          canGoForward: false,
          isIncognito: incognito,
          faviconUrl: null,
          routedEngineId: null,
          routedEngineName: null,
          profileId: def.profileId,
          profileName: def.profileName,
          deviceMode: def.deviceMode,
        },
        view: null,
      };
      this.tabs.unshift(existing);
    }
    if (activate) {
      this.activeTabId = existing.state.id;
    }
    return existing;
  }

  getSnapshot(): { tabs: BrowserTabState[]; activeTabId: string } {
    return {
      tabs: this.tabs.map((t) => ({ ...t.state })),
      activeTabId: this.activeTabId,
    };
  }

  getThreadPoolSnapshot(): ThreadPoolSnapshot {
    return {
      standardMaxThreads: STANDARD_MAX_THREADS,
      activeThreads: this.activeBatchThreads,
      queuedJobs: this.queuedBatchJobs,
    };
  }

  setOverlayActive(hidden: boolean): void {
    this.overlayHidden = hidden;
    this.layoutActiveView();
  }

  createTab(initialUrl?: string, incognito = false, profileId?: string): void {
    const def = this.getDefaultProfileSnapshot();
    const cleanProfileId = String(profileId || def.profileId || 'default').trim() || 'default';
    const profile = this.dbService.getIsolatedProfile(cleanProfileId);
    const id = crypto.randomUUID();
    const resolution = initialUrl ? this.resolveUserInput(initialUrl) : null;
    const cleanUrl = resolution ? resolution.targetUrl : '';
    const isHome = cleanUrl === '';

    this.ensurePinnedHomeTab(incognito, false);

    const resolvedDeviceMode = profileId
      ? profile?.deviceMode || def.deviceMode
      : def.deviceMode || profile?.deviceMode || 'desktop_windows';

    const tab: ManagedTab = {
      state: {
        id: isHome ? crypto.randomUUID() : id,
        title: isHome ? 'New Tab' : initialUrl?.trim() || cleanUrl,
        url: isHome ? 'silent://home' : cleanUrl,
        isHome,
        isLoading: !isHome,
        canGoBack: false,
        canGoForward: false,
        isIncognito: incognito,
        faviconUrl: null,
        routedEngineId: resolution?.routedEngineId ?? null,
        routedEngineName: resolution?.routedEngineName ?? null,
        profileId: profile?.id || cleanProfileId,
        profileName: profile?.name || def.profileName || 'Primary Isolated Identity',
        deviceMode: resolvedDeviceMode,
      },
      view: null,
    };

    this.tabs.push(tab);
    this.activeTabId = tab.state.id;

    if (!isHome) {
      this.ensureViewForTab(tab);
      void tab.view?.webContents.loadURL(cleanUrl);
    }

    this.layoutActiveView();
    this.emitTabs();
  }

  launchProfileTab(profileId: string, initialUrl?: string, incognito = false): { ok: boolean; error?: string } {
    const cleanId = String(profileId || 'default').trim() || 'default';
    const revCheck = this.dbService.isWorkspaceOrProfileRevoked(cleanId);
    if (revCheck.revoked) {
      this.revokeOpenTabsForProfileOrWorkspace(cleanId);
      return { ok: false, error: revCheck.reason };
    }
    const profile = this.dbService.getIsolatedProfile(cleanId);
    if (!profile) {
      return { ok: false, error: 'Isolated profile not found.' };
    }
    const targetUrl = initialUrl?.trim() || 'https://duckduckgo.com';
    this.createTab(targetUrl, incognito, profile.id);
    this.dbService.markProfileLaunched(profile.id, 14);
    return { ok: true };
  }

  async launchProfilesBatch(
    profileIds: string[],
    initialUrl = 'https://duckduckgo.com'
  ): Promise<{ launched: number; skippedRevoked: number; threadPool: ThreadPoolSnapshot }> {
    const uniqueIds = Array.from(new Set(profileIds.map((id) => String(id || '').trim()).filter(Boolean)));
    this.queuedBatchJobs = uniqueIds.length;
    let launched = 0;
    let skippedRevoked = 0;

    await runWithConcurrencyLimit(uniqueIds, STANDARD_MAX_THREADS, async (pid) => {
      this.activeBatchThreads += 1;
      try {
        const res = this.launchProfileTab(pid, initialUrl, false);
        if (res.ok) {
          launched += 1;
        } else {
          skippedRevoked += 1;
        }
        await new Promise<void>((resolve) => setTimeout(resolve, 25));
      } finally {
        this.activeBatchThreads = Math.max(0, this.activeBatchThreads - 1);
        this.queuedBatchJobs = Math.max(0, this.queuedBatchJobs - 1);
      }
    });

    return {
      launched,
      skippedRevoked,
      threadPool: this.getThreadPoolSnapshot(),
    };
  }

  switchTabDeviceMode(tabId: string, mode: TabDeviceMode): void {
    const tab = this.tabs.find((t) => t.state.id === tabId);
    if (!tab) return;
    const prevMode = tab.state.deviceMode || 'desktop_windows';
    tab.state.deviceMode = mode;

    const spec = resolvePresetForTabDeviceMode(mode);
    const profile = this.dbService.getIsolatedProfile(tab.state.profileId || 'default');
    const fp = profile?.fingerprint;

    if (tab.view) {
      const wc = tab.view.webContents;
      wc.userAgent = spec.userAgent;
      this.applyDeviceEmulation(tab, mode);
      if (fp) {
        const shim = buildDeterministicFingerprintShim(fp, mode);
        void wc.executeJavaScript(shim, true).catch(() => {});
      }
      if (!tab.state.isHome && tab.state.url !== 'silent://home') {
        wc.reload();
      }
    }

    if (profile) {
      this.dbService.recordAuditLog({
        action: 'device_mode_switched',
        actor: 'Workspace Owner',
        clientWorkspace: profile.clientWorkspace,
        targetId: profile.id,
        targetLabel: profile.name,
        detail: `Switched tab device identity ${prevMode} → ${mode} (cookies/session preserved)`,
      });
    }

    this.emitTabs();
  }

  applyGlobalIdentityAndDeviceMode(profileId?: string, mode?: TabDeviceMode): void {
    const def = this.getDefaultProfileSnapshot();
    const nextProfileId = String(profileId || def.profileId || 'default').trim() || 'default';
    const nextProfile =
      this.dbService.getIsolatedProfile(nextProfileId) || this.dbService.getIsolatedProfile('default');
    const nextMode = mode || def.deviceMode || nextProfile?.deviceMode || 'desktop_windows';

    const homeTab = this.tabs.find((t) => t.state.id === SILENT_HOME_TAB_ID || t.state.isHome);
    if (homeTab) {
      homeTab.state.profileId = nextProfile?.id || nextProfileId;
      homeTab.state.profileName = nextProfile?.name || 'Primary Isolated Identity';
      homeTab.state.deviceMode = nextMode;
    }

    const active = this.getActiveTab();
    if (active) {
      active.state.profileId = nextProfile?.id || nextProfileId;
      active.state.profileName = nextProfile?.name || 'Primary Isolated Identity';
      active.state.deviceMode = nextMode;

      if (active.view) {
        const spec = resolvePresetForTabDeviceMode(nextMode);
        const wc = active.view.webContents;
        wc.userAgent = spec.userAgent;
        this.applyDeviceEmulation(active, nextMode);
        if (nextProfile?.fingerprint) {
          const shim = buildDeterministicFingerprintShim(nextProfile.fingerprint, nextMode);
          void wc.executeJavaScript(shim, true).catch(() => {});
        }
        if (!active.state.isHome && active.state.url !== 'silent://home') {
          wc.reload();
        }
      }
    }

    this.emitTabs();
  }

  async clearProfileStorage(profileId: string): Promise<IsolatedProfile> {
    const cleanId = String(profileId || 'default').trim() || 'default';
    const persistentName = cleanId === 'default' ? 'persist:silent-session' : `persist:profile-${cleanId}`;
    const incognitoName = cleanId === 'default' ? 'silent-incognito' : `silent-incognito-${cleanId}`;

    const persistentSession = session.fromPartition(persistentName);
    const incognitoSession = session.fromPartition(incognitoName);

    await Promise.all([
      persistentSession.clearStorageData(),
      persistentSession.clearCache(),
      incognitoSession.clearStorageData(),
      incognitoSession.clearCache(),
    ]);

    return this.dbService.markProfileCacheCleared(cleanId);
  }

  revokeOpenTabsForWorkspace(clientWorkspace: string): void {
    const profiles = this.dbService.listIsolatedProfiles(clientWorkspace);
    const revokedIds = new Set(profiles.filter((p) => p.id !== 'default').map((p) => p.id));
    if (revokedIds.size === 0) return;

    const toClose = this.tabs.filter((t) => t.state.profileId && revokedIds.has(t.state.profileId)).map((t) => t.state.id);
    for (const tid of toClose) {
      this.closeTab(tid);
    }
  }

  private revokeOpenTabsForProfileOrWorkspace(profileId: string): void {
    const toClose = this.tabs.filter((t) => t.state.profileId === profileId).map((t) => t.state.id);
    for (const tid of toClose) {
      this.closeTab(tid);
    }
  }

  closeTab(tabId: string): void {
    const idx = this.tabs.findIndex((t) => t.state.id === tabId);
    if (idx === -1) return;

    const [removed] = this.tabs.splice(idx, 1);
    this.destroyView(removed);

    const settings = this.configStore.getSettings();
    const home = this.ensurePinnedHomeTab(settings.alwaysIncognito, false);

    if (this.activeTabId === tabId) {
      const nextIdx = Math.max(0, Math.min(idx - 1, this.tabs.length - 1));
      this.activeTabId = this.tabs[nextIdx]?.state.id || home.state.id;
    }

    this.layoutActiveView();
    this.emitTabs();
  }

  selectTab(tabId: string): void {
    if (!this.tabs.some((t) => t.state.id === tabId)) return;
    this.activeTabId = tabId;
    this.layoutActiveView();
    this.emitTabs();
  }

  navigate(urlOrQuery: string): void {
    const activeTab = this.getActiveTab();
    const trimmed = urlOrQuery.trim();
    if (trimmed === '' || trimmed.toLowerCase() === 'silent://home' || trimmed.toLowerCase() === 'about:blank') {
      this.goHome();
      return;
    }

    const resolution = this.resolveUserInput(trimmed);
    const settings = this.configStore.getSettings();
    const def = this.getDefaultProfileSnapshot();
    const activeProfileId = activeTab?.state.profileId || def.profileId;
    const activeProfile = this.dbService.getIsolatedProfile(activeProfileId);
    const activeIncognito = activeTab?.state.isIncognito ?? settings.alwaysIncognito;

    // If navigating from Silent Home or a blank New Tab, keep Silent Home pinned and spawn a brand-new tab
    if (!activeTab || activeTab.state.isHome || activeTab.state.id === SILENT_HOME_TAB_ID || activeTab.state.url === 'silent://home') {
      this.ensurePinnedHomeTab(settings.alwaysIncognito, false);
      const newTab: ManagedTab = {
        state: {
          id: crypto.randomUUID(),
          title: trimmed,
          url: resolution.targetUrl,
          isHome: false,
          isLoading: true,
          canGoBack: false,
          canGoForward: false,
          isIncognito: activeIncognito,
          faviconUrl: null,
          routedEngineId: resolution.routedEngineId,
          routedEngineName: resolution.routedEngineName,
          profileId: activeProfile?.id || activeProfileId,
          profileName: activeProfile?.name || def.profileName,
          deviceMode: activeTab?.state.deviceMode || def.deviceMode,
        },
        view: null,
      };
      this.tabs.push(newTab);
      this.activeTabId = newTab.state.id;
      this.ensureViewForTab(newTab);
      this.layoutActiveView();
      this.emitTabs();
      newTab.view?.webContents.loadURL(resolution.targetUrl).catch((err) => {
        log.warn('Navigation error for', resolution.targetUrl, err);
      });
      return;
    }

    activeTab.state.isHome = false;
    activeTab.state.url = resolution.targetUrl;
    activeTab.state.title = trimmed;
    activeTab.state.isLoading = true;
    activeTab.state.routedEngineId = resolution.routedEngineId;
    activeTab.state.routedEngineName = resolution.routedEngineName;
    this.ensureViewForTab(activeTab);
    this.layoutActiveView();
    this.emitTabs();

    activeTab.view?.webContents.loadURL(resolution.targetUrl).catch((err) => {
      log.warn('Navigation error for', resolution.targetUrl, err);
    });
  }

  goHome(): void {
    const settings = this.configStore.getSettings();
    const home = this.ensurePinnedHomeTab(settings.alwaysIncognito, true);
    home.state.isHome = true;
    home.state.url = 'silent://home';
    home.state.title = 'Silent Home';
    home.state.isLoading = false;
    home.state.canGoBack = false;
    home.state.canGoForward = false;
    home.state.routedEngineId = null;
    home.state.routedEngineName = null;
    this.detachViewFromWindow(home);
    this.layoutActiveView();
    this.emitTabs();
  }

  goBack(): void {
    const tab = this.getActiveTab();
    if (!tab || !tab.view) return;
    const wc = tab.view.webContents;
    if (wc.navigationHistory.canGoBack()) {
      wc.navigationHistory.goBack();
    } else if (!tab.state.isHome) {
      this.goHome();
    }
  }

  goForward(): void {
    const tab = this.getActiveTab();
    if (!tab || !tab.view) return;
    const wc = tab.view.webContents;
    if (wc.navigationHistory.canGoForward()) {
      wc.navigationHistory.goForward();
    }
  }

  reloadTab(): void {
    const tab = this.getActiveTab();
    if (!tab || tab.state.isHome || !tab.view) return;
    tab.view.webContents.reload();
  }

  async panicWipe(): Promise<number> {
    for (const tab of this.tabs) {
      this.destroyView(tab);
    }
    this.tabs = [];

    // Clear every profile partition, not only the default pair. A profile can
    // have no open tabs and still retain cookies, local storage, and cache.
    const partitions = new Set<string>(['persist:silent-session', 'silent-incognito']);
    for (const profile of this.dbService.listIsolatedProfiles()) {
      const profileId = profile.id || 'default';
      partitions.add(profileId === 'default' ? 'persist:silent-session' : `persist:profile-${profileId}`);
      partitions.add(profileId === 'default' ? 'silent-incognito' : `silent-incognito-${profileId}`);
    }

    await Promise.all(
      Array.from(partitions).flatMap((partition) => {
        const targetSession = session.fromPartition(partition);
        return [targetSession.clearStorageData(), targetSession.clearCache()];
      })
    );

    this.dbService.purgeAllBrowsingData();
    this.privacyService.resetStats();

    const settings = this.configStore.getSettings();
    this.createTab(undefined, settings.alwaysIncognito);
    return Date.now();
  }

  disposeAll(): void {
    for (const tab of this.tabs) {
      this.destroyView(tab);
    }
    this.tabs = [];
  }

  private getActiveTab(): ManagedTab | undefined {
    return this.tabs.find((t) => t.state.id === this.activeTabId);
  }

  private applyDeviceEmulation(tab: ManagedTab, mode: TabDeviceMode): void {
    if (!tab.view) return;
    const wc = tab.view.webContents;
    const spec = resolvePresetForTabDeviceMode(mode);
    if (spec.platformKind === 'mobile') {
      wc.enableDeviceEmulation({
        screenPosition: 'mobile',
        screenSize: { width: spec.screenWidth, height: spec.screenHeight },
        viewPosition: { x: 0, y: 0 },
        deviceScaleFactor: spec.deviceScaleFactor,
        viewSize: { width: spec.screenWidth, height: spec.screenHeight },
        scale: 1,
      });
    } else {
      wc.disableDeviceEmulation();
    }
  }

  private ensureViewForTab(tab: ManagedTab): void {
    if (tab.view) return;

    const profileId = tab.state.profileId || 'default';
    const profile = this.dbService.getIsolatedProfile(profileId);
    const partition = tab.state.isIncognito
      ? profileId === 'default'
        ? 'silent-incognito'
        : `silent-incognito-${profileId}`
      : profileId === 'default'
        ? 'persist:silent-session'
        : `persist:profile-${profileId}`;

    const tabSession = session.fromPartition(partition);
    void this.privacyService.applyProxyToSession(tabSession);
    const profileSec = this.dbService.getProfileSecuritySettings(profileId);
    attachSecurityToProfile({
      profileId,
      targetSession: tabSession,
      adblockEnabled: profileSec.adblockEnabled,
      privacyService: this.privacyService,
      adblockerService: this.adblockerService,
      downloadScanner: this.downloadScanner,
    });

    const view = new WebContentsView({
      webPreferences: {
        session: tabSession,
        contextIsolation: true,
        nodeIntegration: false,
        sandbox: true,
        webSecurity: true,
        allowRunningInsecureContent: false,
      },
    });

    const wc = view.webContents;
    const activeMode = tab.state.deviceMode || profile?.deviceMode || 'desktop_windows';
    const activeSpec = resolvePresetForTabDeviceMode(activeMode);
    wc.userAgent = activeSpec.userAgent;

    wc.setWindowOpenHandler(({ url }) => {
      if (/^https?:\/\//i.test(url)) {
        this.createTab(url, tab.state.isIncognito, profileId);
      }
      return { action: 'deny' };
    });

    wc.on('dom-ready', () => {
      const latestProfile = this.dbService.getIsolatedProfile(profileId);
      if (latestProfile) {
        const modeNow = tab.state.deviceMode || latestProfile.deviceMode;
        const shim = buildDeterministicFingerprintShim(latestProfile.fingerprint, modeNow);
        void wc.executeJavaScript(shim, true).catch(() => {});
      }
    });

    wc.on('did-start-loading', () => {
      tab.state.isLoading = true;
      this.emitTabs();
    });

    wc.on('did-stop-loading', () => {
      tab.state.isLoading = false;
      tab.state.canGoBack = wc.navigationHistory.canGoBack();
      tab.state.canGoForward = wc.navigationHistory.canGoForward();
      this.emitTabs();
    });

    wc.on('page-title-updated', (_event, title) => {
      if (!tab.state.isHome) {
        tab.state.title = title || tab.state.url;
        this.emitTabs();
      }
    });

    wc.on('did-navigate', (_event, url) => {
      tab.state.url = url;
      tab.state.title = wc.getTitle() || url;
      tab.state.canGoBack = wc.navigationHistory.canGoBack();
      tab.state.canGoForward = wc.navigationHistory.canGoForward();
      if (!tab.state.isIncognito) {
        this.dbService.recordVisit(tab.state.title, url, Date.now());
      }
      this.emitTabs();
    });

    wc.on('did-navigate-in-page', (_event, url) => {
      tab.state.url = url;
      tab.state.canGoBack = wc.navigationHistory.canGoBack();
      tab.state.canGoForward = wc.navigationHistory.canGoForward();
      this.emitTabs();
    });

    wc.on('page-favicon-updated', (_event, favicons) => {
      tab.state.faviconUrl = favicons.length > 0 ? favicons[0] : null;
      this.emitTabs();
    });

    let rendererRecoveries = 0;
    wc.on('render-process-gone', (_event, details) => {
      log.warn('WebContentsView renderer exited:', details.reason, 'exitCode=', details.exitCode);
      const savedUrl = tab.state.url;
      this.destroyView(tab);
      tab.state.isLoading = false;
      if (details.reason !== 'clean-exit' && rendererRecoveries < 2 && /^https?:\/\//i.test(savedUrl)) {
        rendererRecoveries += 1;
        this.ensureViewForTab(tab);
        void tab.view?.webContents.loadURL(savedUrl);
        this.layoutActiveView();
      }
      this.emitTabs();
    });

    wc.on('unresponsive', () => {
      log.warn('WebContentsView became unresponsive for tab:', tab.state.id);
    });

    tab.view = view;
    this.applyDeviceEmulation(tab, activeMode);
  }

  public refreshLayout(): void {
    this.layoutActiveView();
  }

  private getTopChromeHeight(): number {
    const showSecondary = Boolean(this.configStore.getSettings().showSecondaryToolbar);
    return TITLEBAR_HEIGHT + ADDRESS_BAR_HEIGHT + (showSecondary ? SECONDARY_TOOLBAR_HEIGHT : 0);
  }

  private layoutActiveView(): void {
    const [contentWidth, contentHeight] = this.mainWindow.getContentSize();
    const active = this.getActiveTab();
    const topChromeHeight = this.getTopChromeHeight();

    for (const tab of this.tabs) {
      if (!tab.view) continue;
      const shouldShow =
        !this.overlayHidden &&
        active?.state.id === tab.state.id &&
        !tab.state.isHome;

      if (shouldShow) {
        if (!this.mainWindow.contentView.children.includes(tab.view)) {
          this.mainWindow.contentView.addChildView(tab.view);
        }
        tab.view.setBounds({
          x: LEFT_RAIL_WIDTH,
          y: topChromeHeight,
          width: Math.max(200, contentWidth - LEFT_RAIL_WIDTH),
          height: Math.max(120, contentHeight - topChromeHeight),
        });
      } else {
        this.detachViewFromWindow(tab);
      }
    }
  }

  private detachViewFromWindow(tab: ManagedTab): void {
    if (tab.view && this.mainWindow.contentView.children.includes(tab.view)) {
      this.mainWindow.contentView.removeChildView(tab.view);
    }
  }

  private destroyView(tab: ManagedTab): void {
    if (!tab.view) return;
    this.detachViewFromWindow(tab);
    try {
      tab.view.webContents.close();
    } catch (err) {
      log.warn('View close error:', err);
    }
    tab.view = null;
  }

  private resolveUserInput(input: string): {
    targetUrl: string;
    routedEngineId: SearchEngineId | null;
    routedEngineName: string | null;
  } {
    const trimmed = input.trim();
    const settings = this.configStore.getSettings();
    if (/^https?:\/\//i.test(trimmed)) {
      return { targetUrl: trimmed, routedEngineId: null, routedEngineName: null };
    }
    if (!trimmed.includes(' ') && /^[a-z0-9.-]+\.[a-z]{2,}(\/.*)?$/i.test(trimmed)) {
      const proto = settings.httpsEverywhere ? 'https://' : 'http://';
      return { targetUrl: `${proto}${trimmed}`, routedEngineId: null, routedEngineName: null };
    }
    const engine = normalizeSearchEngineId(settings.searchEngine);
    if (engine === 'silent') {
      const route = resolveSilentSearchRoute(trimmed, settings.httpsEverywhere);
      return {
        targetUrl: route.targetUrl,
        routedEngineId: route.routedViaSilentSearch ? route.routedEngineId : null,
        routedEngineName: route.routedViaSilentSearch ? route.routedEngineName : null,
      };
    }
    return {
      targetUrl: this.buildSearchUrl(trimmed, engine),
      routedEngineId: null,
      routedEngineName: null,
    };
  }

  private buildSearchUrl(query: string, engine: SearchEngineId): string {
    const encoded = encodeURIComponent(query);
    const matched = SEARCH_ENGINES.find((item) => item.id === engine) ?? SEARCH_ENGINES[0];
    return matched.queryTemplate.replace('{q}', encoded);
  }

  openExternalSafe(url: string): void {
    if (/^https:\/\//i.test(url)) {
      void shell.openExternal(url);
    }
  }

  private emitTabs(): void {
    if (this.onTabsChanged) {
      this.onTabsChanged(this.getSnapshot());
    }
  }
}

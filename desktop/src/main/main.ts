import { app, BrowserWindow, ipcMain, nativeTheme, session, shell, Notification } from 'electron';
import path from 'node:path';
import {
  BrowserSettings,
  ConflictResolutionStrategy,
  DevicePresetId,
  FeedSection,
  ProxyUpdatePayload,
  RecordBackupHistoryPayload,
  SearchEngineId,
  StoreMarketplace,
  StoreStatus,
  SyncConflictItem,
  TabDeviceMode,
  ThemeMode,
  WorkspaceRole,
} from '../shared/types';
import { initializeLogging, registerGlobalErrorHandlers, log } from './utils/logger';
import { getDatabaseFilePath, getMainLogPath, getUserDataDirectory, resolveResourcePath } from './utils/paths';
import { ConfigStore } from './services/ConfigStore';
import { DatabaseService } from './services/DatabaseService';
import { PrivacyNetworkService } from './services/PrivacyNetworkService';
import { ApiSyncService } from './services/ApiSyncService';
import { BrowserTabManager } from './services/BrowserTabManager';
import { AdblockerService } from './security/adblockerService';
import { DownloadScanner } from './security/downloadScanner';
import { attachSecurityToProfile, getProfileIdForSession } from './security/sessionAttachment';

initializeLogging();
registerGlobalErrorHandlers();

const gotSingleInstanceLock = app.requestSingleInstanceLock();
if (!gotSingleInstanceLock) {
  app.quit();
  process.exit(0);
}

let mainWindow: BrowserWindow | null = null;
const configStore = new ConfigStore();
const dbService = new DatabaseService();
const adblockerService = new AdblockerService();
const downloadScanner = new DownloadScanner();
const privacyService = new PrivacyNetworkService(configStore);
privacyService.setAdblockerService(adblockerService);
privacyService.setDatabaseService(dbService);

const apiSyncService = new ApiSyncService(configStore, dbService);
let tabManager: BrowserTabManager | null = null;
let isShuttingDown = false;
const proxyAuthAttempts = new Map<string, number>();

function getTitleBarOverlayColors(theme: ThemeMode): { color: string; symbolColor: string } {
  if (theme === 'black') {
    return { color: '#0A0A0A', symbolColor: '#FFFFFF' };
  }
  if (theme === 'cyber' || theme === 'midnight') {
    return { color: '#060B14', symbolColor: '#E2E8F0' };
  }
  return { color: '#FFFFFF', symbolColor: '#0F172A' };
}

function applyNativeTheme(theme: ThemeMode): void {
  const isLight = theme === 'white' || theme === 'light';
  nativeTheme.themeSource = isLight ? 'light' : 'dark';
  if (mainWindow && !mainWindow.isDestroyed() && process.platform === 'win32') {
    const overlay = getTitleBarOverlayColors(theme);
    mainWindow.setTitleBarOverlay({
      color: overlay.color,
      symbolColor: overlay.symbolColor,
      height: 40,
    });
  }
}

function broadcastSettingsUpdate(updated: BrowserSettings): void {
  applyNativeTheme(updated.theme);
  tabManager?.refreshLayout();
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send('settings:updated', updated);
  }
}

function wireSecurityTelemetry(): void {
  adblockerService.setStatsListener((stats) => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('security:adblock-stats', stats);
    }
  });

  downloadScanner.configure({
    getProfileForSession: (targetSession) => getProfileIdForSession(targetSession),
    getVtApiKey: (profileId) => dbService.getDecryptedVtApiKey(profileId),
    persistScanRecord: (record) => dbService.saveDownloadScanRecord(record),
    onProgress: (ev) => {
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('security:download-progress', ev);
      }
    },
    onComplete: (rec) => {
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('security:download-complete', rec);
      }
    },
    onThreat: (rec) => {
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('security:download-threat', rec);
      }
    },
  });
}

function createMainWindow(): void {
  const settings = configStore.getSettings();
  const savedBounds = configStore.getWindowBounds();
  const overlay = getTitleBarOverlayColors(settings.theme);

  const preloadPath = path.resolve(__dirname, '../preload/preload.js');
  const iconPath = resolveResourcePath('icon.ico');

  mainWindow = new BrowserWindow({
    width: savedBounds.width,
    height: savedBounds.height,
    x: savedBounds.x,
    y: savedBounds.y,
    minWidth: 1024,
    minHeight: 680,
    title: 'Silent Browser',
    icon: iconPath,
    backgroundColor:
      settings.theme === 'white' || settings.theme === 'light'
        ? '#F8FAFC'
        : settings.theme === 'black'
          ? '#000000'
          : '#060B14',
    titleBarStyle: 'hidden',
    titleBarOverlay: {
      color: overlay.color,
      symbolColor: overlay.symbolColor,
      height: 40,
    },
    webPreferences: {
      preload: preloadPath,
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      webSecurity: true,
      devTools: !app.isPackaged,
    },
  });

  if (savedBounds.isMaximized) {
    mainWindow.maximize();
  }

  mainWindow.webContents.on('will-attach-webview', (event) => {
    event.preventDefault();
  });

  mainWindow.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));

  const saveWindowGeometry = (): void => {
    if (!mainWindow || mainWindow.isDestroyed()) return;
    const isMaximized = mainWindow.isMaximized();
    const bounds = mainWindow.getBounds();
    configStore.setWindowBounds({
      width: bounds.width,
      height: bounds.height,
      x: bounds.x,
      y: bounds.y,
      isMaximized,
    });
  };

  mainWindow.on('resized', saveWindowGeometry);
  mainWindow.on('moved', saveWindowGeometry);

  tabManager = new BrowserTabManager(
    mainWindow,
    configStore,
    dbService,
    privacyService,
    adblockerService,
    downloadScanner
  );

  tabManager.setTabsListener((payload) => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('tabs:updated', payload);
    }
  });

  privacyService.setStatsListener((stats) => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('shields:updated', stats);
    }
  });

  if (app.isPackaged) {
    const rendererIndex = path.resolve(__dirname, '../../renderer/index.html');
    void mainWindow.loadFile(rendererIndex);
  } else {
    void mainWindow.loadURL('http://localhost:5173');
  }

  tabManager.initializeDefaultTab();
  applyNativeTheme(settings.theme);

  mainWindow.on('closed', () => {
    tabManager?.disposeAll();
    tabManager = null;
    mainWindow = null;
  });
}

function registerIpcHandlers(): void {
  ipcMain.handle('settings:get', () => configStore.getSettings());

  ipcMain.handle('settings:update', (_event, patch: Partial<BrowserSettings>) => {
    const updated = configStore.updateSettings(patch);
    if (patch.theme !== undefined) {
      applyNativeTheme(updated.theme);
    }
    if (typeof patch.adblockEnabled === 'boolean') {
      dbService.setProfileAdblockEnabled('default', patch.adblockEnabled);
      adblockerService.setProfileEnabled('default', patch.adblockEnabled);
    }
    if (typeof patch.showSecondaryToolbar === 'boolean') {
      tabManager?.refreshLayout();
    }
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('settings:updated', updated);
    }
    return updated;
  });

  ipcMain.handle('settings:syncToAccount', async (_event, patch?: Partial<BrowserSettings>) => {
    const res = await apiSyncService.syncSettingsToAccount(patch);
    if (typeof patch?.adblockEnabled === 'boolean') {
      dbService.setProfileAdblockEnabled('default', res.settings.adblockEnabled);
      adblockerService.setProfileEnabled('default', res.settings.adblockEnabled);
    }
    broadcastSettingsUpdate(res.settings);
    return res;
  });

  ipcMain.handle('settings:pullFromAccount', async () => {
    const res = await apiSyncService.pullAccountSettings();
    dbService.setProfileAdblockEnabled('default', res.settings.adblockEnabled);
    adblockerService.setProfileEnabled('default', res.settings.adblockEnabled);
    broadcastSettingsUpdate(res.settings);
    return res;
  });

  ipcMain.handle('settings:resetDefaults', () => {
    const reset = configStore.resetSettingsToDefaults();
    dbService.setProfileAdblockEnabled('default', reset.adblockEnabled);
    adblockerService.setProfileEnabled('default', reset.adblockEnabled);
    tabManager?.applyGlobalIdentityAndDeviceMode(reset.activeProfileId, reset.defaultDeviceMode);
    broadcastSettingsUpdate(reset);
    return reset;
  });

  ipcMain.handle(
    'settings:applyIdentity',
    (_event, payload: { profileId?: string; deviceMode?: TabDeviceMode }) => {
      const current = configStore.getSettings();
      const targetProfileId =
        payload?.profileId !== undefined
          ? String(payload.profileId || 'default').trim() || 'default'
          : current.activeProfileId || 'default';
      const targetMode = payload?.deviceMode || current.defaultDeviceMode || 'desktop_windows';
      const updated = configStore.updateSettings({
        activeProfileId: targetProfileId,
        defaultDeviceMode: targetMode,
      });
      if (payload?.deviceMode) {
        dbService.updateProfileDeviceMode(targetProfileId, payload.deviceMode);
      }
      tabManager?.applyGlobalIdentityAndDeviceMode(updated.activeProfileId, updated.defaultDeviceMode);
      broadcastSettingsUpdate(updated);
      return updated;
    }
  );

  ipcMain.handle('overlay:setActive', (_event, hidden: boolean) => {
    tabManager?.setOverlayActive(Boolean(hidden));
  });

  ipcMain.handle('tabs:snapshot', () => {
    return tabManager ? tabManager.getSnapshot() : { tabs: [], activeTabId: '' };
  });

  ipcMain.handle('tabs:create', (_event, url?: string, incognito?: boolean) => {
    tabManager?.createTab(url, Boolean(incognito));
  });

  ipcMain.handle('tabs:close', (_event, tabId: string) => {
    tabManager?.closeTab(String(tabId));
  });

  ipcMain.handle('tabs:select', (_event, tabId: string) => {
    tabManager?.selectTab(String(tabId));
  });

  ipcMain.handle('tabs:navigate', (_event, urlOrQuery: string) => {
    tabManager?.navigate(String(urlOrQuery));
  });

  ipcMain.handle('tabs:back', () => {
    tabManager?.goBack();
  });

  ipcMain.handle('tabs:forward', () => {
    tabManager?.goForward();
  });

  ipcMain.handle('tabs:reload', () => {
    tabManager?.reloadTab();
  });

  ipcMain.handle('tabs:home', () => {
    tabManager?.goHome();
  });

  ipcMain.handle('search:suggestions', async (_event, query: string, engine: SearchEngineId) => {
    return apiSyncService.getSearchSuggestions(String(query), engine);
  });

  ipcMain.handle('shields:getStats', () => privacyService.getStats());

  ipcMain.handle('proxy:get', () => privacyService.getPublicProxyConfig());

  ipcMain.handle('proxy:update', async (_event, payload: ProxyUpdatePayload) => {
    return privacyService.updateProxyConfig(payload);
  });

  ipcMain.handle('proxy:test', async () => {
    return privacyService.testProxyConnection();
  });

  ipcMain.handle('security:toggle-adblock', (_event, profileId: string, enabled: boolean) => {
    const cleanProfile = String(profileId || 'default');
    const saved = dbService.setProfileAdblockEnabled(cleanProfile, Boolean(enabled));
    adblockerService.setProfileEnabled(cleanProfile, Boolean(enabled));
    if (cleanProfile === 'default') {
      configStore.updateSettings({ adblockEnabled: Boolean(enabled) });
    }
    return saved;
  });

  ipcMain.handle('security:get-adblock-stats', (_event, profileId?: string) => {
    return adblockerService.getStats(profileId || 'default');
  });

  ipcMain.handle('security:get-profile-config', (_event, profileId?: string) => {
    return dbService.getProfileSecuritySettings(profileId || 'default');
  });

  ipcMain.handle('security:save-vt-key', (_event, profileId: string, apiKey: string) => {
    return dbService.saveProfileVtApiKey(String(profileId || 'default'), String(apiKey || ''));
  });

  ipcMain.handle('security:list-scans', (_event, profileId?: string, limit?: number) => {
    return dbService.listDownloadScans(profileId, typeof limit === 'number' ? limit : 50);
  });

  ipcMain.handle('panic:wipe', async () => {
    const clearedAt = tabManager ? await tabManager.panicWipe() : Date.now();
    dbService.lockVault();
    adblockerService.resetCounts();
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.webContents.send('panic:wiped', { clearedAt });
    }
    return { clearedAt };
  });

  ipcMain.handle('bookmarks:list', () => dbService.listBookmarks());

  ipcMain.handle('bookmarks:add', (_event, title: string, url: string, folder?: string) => {
    return dbService.upsertBookmark(String(title), String(url), folder ? String(folder) : 'Favorites');
  });

  ipcMain.handle('bookmarks:delete', (_event, id: number) => {
    dbService.deleteBookmark(Number(id));
  });

  ipcMain.handle('history:list', (_event, limit?: number) => {
    return dbService.listHistory(typeof limit === 'number' ? limit : 150);
  });

  ipcMain.handle('history:clear', () => {
    dbService.clearHistory();
  });

  ipcMain.handle('vault:list', () => dbService.listVaultEntries());

  ipcMain.handle('vault:status', () => dbService.getVaultStatus());

  ipcMain.handle('vault:unlock', (_event, passphrase: string, confirmation?: string) => {
    return dbService.unlockVault(String(passphrase), confirmation == null ? undefined : String(confirmation));
  });

  ipcMain.handle('vault:lock', () => {
    dbService.lockVault();
  });

  ipcMain.handle('vault:reveal', (_event, id: number) => {
    return dbService.revealVaultPassword(Number(id));
  });

  ipcMain.handle(
    'vault:save',
    (_event, origin: string, username: string, password: string, notes?: string) => {
      return dbService.saveVaultEntry(String(origin), String(username), String(password), notes ? String(notes) : '');
    }
  );

  ipcMain.handle('vault:delete', (_event, id: number) => {
    dbService.deleteVaultEntry(Number(id));
  });

  ipcMain.handle('backupHistory:list', (_event, limit?: number) => {
    return dbService.listBackupHistory(typeof limit === 'number' ? limit : 100);
  });

  ipcMain.handle('backupHistory:record', (_event, payload: RecordBackupHistoryPayload) => {
    return dbService.recordBackupHistory(payload);
  });

  ipcMain.handle('feed:fetch', async (_event, forceRefresh?: boolean) => {
    return apiSyncService.fetchLiveFeed(Boolean(forceRefresh));
  });

  ipcMain.handle(
    'feed:fetchPage',
    async (_event, section: FeedSection, page: number, perPage?: number, forceRefresh?: boolean) => {
      return apiSyncService.fetchLiveFeedPage(
        section,
        Number(page || 1),
        typeof perPage === 'number' ? perPage : 6,
        Boolean(forceRefresh)
      );
    }
  );

  ipcMain.handle('account:state', () => apiSyncService.getAccountState());

  ipcMain.handle(
    'account:register',
    async (_event, email: string, password: string, agreeTerms: boolean) => {
      const res = await apiSyncService.registerAccount(String(email), String(password), Boolean(agreeTerms));
      if (res.status === 'success') {
        broadcastSettingsUpdate(configStore.getSettings());
      }
      return res;
    }
  );

  ipcMain.handle('account:login', async (_event, email: string, password: string) => {
    const res = await apiSyncService.loginAccount(String(email), String(password));
    if (res.status === 'success') {
      broadcastSettingsUpdate(configStore.getSettings());
    }
    return res;
  });

  ipcMain.handle('account:verify2fa', async (_event, email: string, code: string) => {
    const state = await apiSyncService.verifyTwoFactor(String(email), String(code));
    broadcastSettingsUpdate(configStore.getSettings());
    return state;
  });

  ipcMain.handle('account:resend2fa', async (_event, email: string) => {
    return apiSyncService.resendTwoFactor(String(email));
  });

  ipcMain.handle('account:logout', async () => {
    return apiSyncService.logoutAccount();
  });

  ipcMain.handle('sync:run', async () => {
    const res = await apiSyncService.runCloudSync();
    broadcastSettingsUpdate(configStore.getSettings());
    return res;
  });

  ipcMain.handle(
    'sync:resolveConflict',
    async (_event, conflict: SyncConflictItem, strategy: ConflictResolutionStrategy) => {
      const res = await apiSyncService.resolveSyncConflict(conflict, strategy);
      broadcastSettingsUpdate(configStore.getSettings());
      return res;
    }
  );

  ipcMain.handle('workspace:listProfiles', (_event, clientWorkspace?: string) => {
    return dbService.listIsolatedProfiles(clientWorkspace);
  });

  ipcMain.handle(
    'workspace:createProfile',
    (
      _event,
      payload: {
        name: string;
        presetId: DevicePresetId;
        clientWorkspace?: string;
        timezone?: string;
        proxyNote?: string;
        notes?: string;
        tags?: string[];
      }
    ) => {
      return dbService.createIsolatedProfile(payload);
    }
  );

  ipcMain.handle('workspace:cloneProfile', (_event, profileId: string, newName?: string) => {
    return dbService.cloneIsolatedProfile(String(profileId), newName);
  });

  ipcMain.handle('workspace:recalibrateProfile', (_event, profileId: string) => {
    return dbService.recalibrateProfileFingerprint(String(profileId));
  });

  ipcMain.handle('workspace:clearProfileStorage', async (_event, profileId: string) => {
    if (tabManager) {
      return tabManager.clearProfileStorage(String(profileId));
    }
    return dbService.markProfileCacheCleared(String(profileId));
  });

  ipcMain.handle('workspace:deleteProfile', (_event, profileId: string) => {
    dbService.deleteIsolatedProfile(String(profileId));
  });

  ipcMain.handle(
    'workspace:launchProfileTab',
    (_event, profileId: string, initialUrl?: string, incognito?: boolean) => {
      if (!tabManager) {
        return { ok: false, error: 'Tab manager is not ready yet.' };
      }
      return tabManager.launchProfileTab(String(profileId), initialUrl, Boolean(incognito));
    }
  );

  ipcMain.handle(
    'workspace:launchProfilesBatch',
    async (_event, profileIds: string[], initialUrl?: string) => {
      if (!tabManager) {
        return {
          launched: 0,
          skippedRevoked: 0,
          threadPool: { standardMaxThreads: 5, activeThreads: 0, queuedJobs: 0 },
        };
      }
      return tabManager.launchProfilesBatch(Array.isArray(profileIds) ? profileIds : [], initialUrl);
    }
  );

  ipcMain.handle('workspace:switchTabDeviceMode', (_event, tabId: string, mode: TabDeviceMode) => {
    tabManager?.switchTabDeviceMode(String(tabId), mode);
  });

  ipcMain.handle('workspace:exportProfileBundle', (_event, profileId: string) => {
    return dbService.exportSafeProfileBundle(String(profileId));
  });

  ipcMain.handle('workspace:importProfileBundle', (_event, rawJson: string) => {
    return dbService.importSafeProfileBundle(String(rawJson));
  });

  ipcMain.handle('workspace:listMembers', (_event, clientWorkspace?: string) => {
    return dbService.listWorkspaceMembers(clientWorkspace);
  });

  ipcMain.handle(
    'workspace:upsertMember',
    (
      _event,
      payload: {
        id?: string;
        displayName: string;
        email: string;
        role: WorkspaceRole;
        clientWorkspace: string;
      }
    ) => {
      return dbService.upsertWorkspaceMember(payload);
    }
  );

  ipcMain.handle('workspace:revokeMember', (_event, memberId: string, reason?: string) => {
    const member = dbService.revokeWorkspaceMemberAccess(String(memberId), reason);
    tabManager?.revokeOpenTabsForWorkspace(member.clientWorkspace);
    return member;
  });

  ipcMain.handle('workspace:restoreMember', (_event, memberId: string) => {
    return dbService.restoreWorkspaceMemberAccess(String(memberId));
  });

  ipcMain.handle('workspace:listAuditLogs', (_event, limit?: number, clientWorkspace?: string) => {
    return dbService.listWorkspaceAuditLogs(typeof limit === 'number' ? limit : 120, clientWorkspace);
  });

  ipcMain.handle('workspace:listStores', (_event, clientWorkspace?: string) => {
    return dbService.listStoreIdentities(clientWorkspace);
  });

  ipcMain.handle(
    'workspace:saveStore',
    (
      _event,
      payload: {
        id?: string;
        storeName: string;
        marketplace: StoreMarketplace;
        storeUrl: string;
        clientWorkspace: string;
        profileId: string;
        status: StoreStatus;
        tags?: string[];
        notes?: string;
      }
    ) => {
      return dbService.saveStoreIdentity(payload);
    }
  );

  ipcMain.handle('workspace:deleteStore', (_event, storeId: string) => {
    dbService.deleteStoreIdentity(String(storeId));
  });

  ipcMain.handle('workspace:launchStore', (_event, storeId: string) => {
    const store = dbService.listStoreIdentities().find((s) => s.id === storeId);
    if (!store) {
      return { ok: false, error: 'Store identity not found.' };
    }
    if (!tabManager) {
      return { ok: false, error: 'Tab manager is not ready yet.' };
    }
    const res = tabManager.launchProfileTab(store.profileId, store.storeUrl, false);
    if (res.ok) {
      dbService.markStoreLaunched(store.id);
    }
    return res;
  });

  ipcMain.handle('workspace:threadPool', () => {
    return tabManager
      ? tabManager.getThreadPoolSnapshot()
      : { standardMaxThreads: 5, activeThreads: 0, queuedJobs: 0 };
  });

  ipcMain.handle('app:diagnostics', () => ({
    appVersion: app.getVersion(),
    electronVersion: process.versions.electron,
    platform: process.platform,
    arch: process.arch,
    userDataPath: getUserDataDirectory(),
    logFilePath: getMainLogPath(),
    dbFilePath: getDatabaseFilePath(),
  }));

  ipcMain.handle('shell:openExternalSafe', (_event, url: string) => {
    tabManager?.openExternalSafe(String(url));
  });

  ipcMain.handle('system:getDefaultBrowserStatus', () => {
    try {
      const isHttp = app.isDefaultProtocolClient('http');
      const isHttps = app.isDefaultProtocolClient('https');
      return { isDefault: Boolean(isHttp && isHttps) };
    } catch {
      return { isDefault: false };
    }
  });

  ipcMain.handle('system:setDefaultBrowser', () => {
    let success = false;
    try {
      const setHttp = app.setAsDefaultProtocolClient('http');
      const setHttps = app.setAsDefaultProtocolClient('https');
      success = Boolean(setHttp && setHttps);
      if (!success && process.platform === 'win32') {
        shell.openExternal('ms-settings:defaultapps').catch(() => {});
      }
    } catch {
      if (process.platform === 'win32') {
        shell.openExternal('ms-settings:defaultapps').catch(() => {});
      }
    }
    const isHttp = app.isDefaultProtocolClient('http');
    const isHttps = app.isDefaultProtocolClient('https');
    return { success, isDefault: Boolean(isHttp && isHttps) };
  });

  ipcMain.handle('system:getNotificationStatus', () => {
    const supported = Notification.isSupported();
    return { supported, permission: supported ? 'granted' : 'denied' };
  });

  ipcMain.handle('system:requestNotifications', () => {
    const supported = Notification.isSupported();
    if (supported) {
      try {
        new Notification({
          title: 'Silent Browser',
          body: 'System notifications are active and verified.',
          silent: true,
        }).show();
      } catch {
        // Notification unsupported on running headless runtime
      }
    }
    return { supported, permission: supported ? 'granted' : 'denied' };
  });
}

app.on('second-instance', () => {
  if (mainWindow) {
    if (mainWindow.isMinimized()) {
      mainWindow.restore();
    }
    mainWindow.focus();
  }
});

app.whenReady().then(async () => {
  dbService.initialize();
  wireSecurityTelemetry();
  await adblockerService.initialize();

  const defaultSec = dbService.getProfileSecuritySettings('default');
  const adblockOn = configStore.getSettings().adblockEnabled && defaultSec.adblockEnabled;

  attachSecurityToProfile({
    profileId: 'default',
    targetSession: session.defaultSession,
    adblockEnabled: adblockOn,
    privacyService,
    adblockerService,
    downloadScanner,
  });

  attachSecurityToProfile({
    profileId: 'default',
    targetSession: session.fromPartition('persist:silent-session'),
    adblockEnabled: adblockOn,
    privacyService,
    adblockerService,
    downloadScanner,
  });

  await privacyService.applyProxyConfiguration();

  app.on('login', (event, _webContents, details, authInfo, callback) => {
    if (!authInfo.isProxy) return;
    const creds = privacyService.getProxyCredentials();
    if (!creds) return;
    const key = `${authInfo.host}:${authInfo.port}:${details.url}`;
    const count = proxyAuthAttempts.get(key) ?? 0;
    if (count >= 2) {
      proxyAuthAttempts.delete(key);
      return;
    }
    proxyAuthAttempts.set(key, count + 1);
    setTimeout(() => proxyAuthAttempts.delete(key), 10000);
    event.preventDefault();
    callback(creds.username, creds.password);
  });

  registerIpcHandlers();
  createMainWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createMainWindow();
    }
  });
});

app.on('before-quit', async (event) => {
  if (isShuttingDown) return;
  isShuttingDown = true;

  const settings = configStore.getSettings();
  if (settings.autoPurgeOnExit) {
    event.preventDefault();
    try {
      await session.fromPartition('persist:silent-session').clearStorageData();
      dbService.purgeAllBrowsingData();
    } catch (err) {
      log.warn('Auto-purge on exit encountered an error:', err);
    } finally {
      tabManager?.disposeAll();
      dbService.close();
      app.quit();
    }
    return;
  }

  tabManager?.disposeAll();
  dbService.close();
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});

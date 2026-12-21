import { contextBridge, ipcRenderer, IpcRendererEvent } from 'electron';
import {
  AdblockStats,
  BrowserSettings,
  BrowserTabState,
  ConflictResolutionStrategy,
  DevicePresetId,
  DownloadProgressEvent,
  DownloadScanRecord,
  ElectronAPI,
  FeedSection,
  ProxyUpdatePayload,
  RecordBackupHistoryPayload,
  SearchEngineId,
  ShieldStats,
  SilentSecurityBridge,
  StoreMarketplace,
  StoreStatus,
  SyncConflictItem,
  TabDeviceMode,
  WorkspaceRole,
} from '../shared/types';

const electronAPI: ElectronAPI = {
  getSettings: () => ipcRenderer.invoke('settings:get'),
  updateSettings: (patch: Partial<BrowserSettings>) => ipcRenderer.invoke('settings:update', patch),
  resetAllSettings: () => ipcRenderer.invoke('settings:resetDefaults'),
  syncSettingsToAccount: (patch?: Partial<BrowserSettings>) =>
    ipcRenderer.invoke('settings:syncToAccount', patch),
  pullAccountSettings: () => ipcRenderer.invoke('settings:pullFromAccount'),
  setOverlayActive: (hidden: boolean) => ipcRenderer.invoke('overlay:setActive', hidden),

  getTabsSnapshot: () => ipcRenderer.invoke('tabs:snapshot'),
  createTab: (url?: string, incognito?: boolean) => ipcRenderer.invoke('tabs:create', url, incognito),
  closeTab: (tabId: string) => ipcRenderer.invoke('tabs:close', tabId),
  selectTab: (tabId: string) => ipcRenderer.invoke('tabs:select', tabId),
  navigate: (urlOrQuery: string) => ipcRenderer.invoke('tabs:navigate', urlOrQuery),
  goBack: () => ipcRenderer.invoke('tabs:back'),
  goForward: () => ipcRenderer.invoke('tabs:forward'),
  reloadTab: () => ipcRenderer.invoke('tabs:reload'),
  goHome: () => ipcRenderer.invoke('tabs:home'),

  getSearchSuggestions: (query: string, engine: SearchEngineId) =>
    ipcRenderer.invoke('search:suggestions', query, engine),

  getShieldStats: () => ipcRenderer.invoke('shields:getStats'),
  triggerPanicWipe: () => ipcRenderer.invoke('panic:wipe'),

  getProxyConfig: () => ipcRenderer.invoke('proxy:get'),
  updateProxyConfig: (payload: ProxyUpdatePayload) => ipcRenderer.invoke('proxy:update', payload),
  testProxyConnection: () => ipcRenderer.invoke('proxy:test'),

  listBookmarks: () => ipcRenderer.invoke('bookmarks:list'),
  addBookmark: (title: string, url: string, folder?: string) =>
    ipcRenderer.invoke('bookmarks:add', title, url, folder),
  deleteBookmark: (id: number) => ipcRenderer.invoke('bookmarks:delete', id),

  listHistory: (limit?: number) => ipcRenderer.invoke('history:list', limit),
  clearHistory: () => ipcRenderer.invoke('history:clear'),

  listVault: () => ipcRenderer.invoke('vault:list'),
  getVaultStatus: () => ipcRenderer.invoke('vault:status'),
  unlockVault: (passphrase: string, confirmation?: string) => ipcRenderer.invoke('vault:unlock', passphrase, confirmation),
  lockVault: () => ipcRenderer.invoke('vault:lock'),
  revealVaultPassword: (id: number) => ipcRenderer.invoke('vault:reveal', id),
  saveVaultEntry: (origin: string, username: string, password: string, notes?: string) =>
    ipcRenderer.invoke('vault:save', origin, username, password, notes),
  deleteVaultEntry: (id: number) => ipcRenderer.invoke('vault:delete', id),

  listBackupHistory: (limit?: number) => ipcRenderer.invoke('backupHistory:list', limit),
  recordBackupHistory: (payload: RecordBackupHistoryPayload) =>
    ipcRenderer.invoke('backupHistory:record', payload),

  fetchLiveFeed: (forceRefresh?: boolean) => ipcRenderer.invoke('feed:fetch', forceRefresh),
  fetchLiveFeedPage: (
    section: FeedSection,
    page: number,
    perPage?: number,
    forceRefresh?: boolean
  ) => ipcRenderer.invoke('feed:fetchPage', section, page, perPage, forceRefresh),
  getAccountState: () => ipcRenderer.invoke('account:state'),
  registerAccount: (email: string, password: string, agreeTerms: boolean) =>
    ipcRenderer.invoke('account:register', email, password, agreeTerms),
  loginAccount: (email: string, password: string) =>
    ipcRenderer.invoke('account:login', email, password),
  verifyTwoFactor: (email: string, code: string) =>
    ipcRenderer.invoke('account:verify2fa', email, code),
  resendTwoFactor: (email: string) =>
    ipcRenderer.invoke('account:resend2fa', email),
  logoutAccount: () => ipcRenderer.invoke('account:logout'),
  runCloudSync: () => ipcRenderer.invoke('sync:run'),
  resolveSyncConflict: (conflict: SyncConflictItem, strategy: ConflictResolutionStrategy) =>
    ipcRenderer.invoke('sync:resolveConflict', conflict, strategy),

  listIsolatedProfiles: (clientWorkspace?: string) =>
    ipcRenderer.invoke('workspace:listProfiles', clientWorkspace),
  createIsolatedProfile: (payload: {
    name: string;
    presetId: DevicePresetId;
    clientWorkspace?: string;
    timezone?: string;
    proxyNote?: string;
    notes?: string;
    tags?: string[];
  }) => ipcRenderer.invoke('workspace:createProfile', payload),
  cloneIsolatedProfile: (profileId: string, newName?: string) =>
    ipcRenderer.invoke('workspace:cloneProfile', profileId, newName),
  recalibrateProfileFingerprint: (profileId: string) =>
    ipcRenderer.invoke('workspace:recalibrateProfile', profileId),
  clearProfileStorage: (profileId: string) =>
    ipcRenderer.invoke('workspace:clearProfileStorage', profileId),
  deleteIsolatedProfile: (profileId: string) =>
    ipcRenderer.invoke('workspace:deleteProfile', profileId),
  launchProfileTab: (profileId: string, initialUrl?: string, incognito?: boolean) =>
    ipcRenderer.invoke('workspace:launchProfileTab', profileId, initialUrl, incognito),
  launchProfilesBatch: (profileIds: string[], initialUrl?: string) =>
    ipcRenderer.invoke('workspace:launchProfilesBatch', profileIds, initialUrl),
  switchTabDeviceMode: (tabId: string, mode: TabDeviceMode) =>
    ipcRenderer.invoke('workspace:switchTabDeviceMode', tabId, mode),
  applyIdentitySettings: (payload: { profileId?: string; deviceMode?: TabDeviceMode }) =>
    ipcRenderer.invoke('settings:applyIdentity', payload),
  exportSafeProfileBundle: (profileId: string) =>
    ipcRenderer.invoke('workspace:exportProfileBundle', profileId),
  importSafeProfileBundle: (rawJson: string) =>
    ipcRenderer.invoke('workspace:importProfileBundle', rawJson),
  listWorkspaceMembers: (clientWorkspace?: string) =>
    ipcRenderer.invoke('workspace:listMembers', clientWorkspace),
  upsertWorkspaceMember: (payload: {
    id?: string;
    displayName: string;
    email: string;
    role: WorkspaceRole;
    clientWorkspace: string;
  }) => ipcRenderer.invoke('workspace:upsertMember', payload),
  revokeWorkspaceMemberAccess: (memberId: string, reason?: string) =>
    ipcRenderer.invoke('workspace:revokeMember', memberId, reason),
  restoreWorkspaceMemberAccess: (memberId: string) =>
    ipcRenderer.invoke('workspace:restoreMember', memberId),
  listWorkspaceAuditLogs: (limit?: number, clientWorkspace?: string) =>
    ipcRenderer.invoke('workspace:listAuditLogs', limit, clientWorkspace),
  listStoreIdentities: (clientWorkspace?: string) =>
    ipcRenderer.invoke('workspace:listStores', clientWorkspace),
  saveStoreIdentity: (payload: {
    id?: string;
    storeName: string;
    marketplace: StoreMarketplace;
    storeUrl: string;
    clientWorkspace: string;
    profileId: string;
    status: StoreStatus;
    tags?: string[];
    notes?: string;
  }) => ipcRenderer.invoke('workspace:saveStore', payload),
  deleteStoreIdentity: (storeId: string) => ipcRenderer.invoke('workspace:deleteStore', storeId),
  launchStoreIdentity: (storeId: string) => ipcRenderer.invoke('workspace:launchStore', storeId),
  getThreadPoolSnapshot: () => ipcRenderer.invoke('workspace:threadPool'),

  getDiagnostics: () => ipcRenderer.invoke('app:diagnostics'),
  openExternalSafe: (url: string) => ipcRenderer.invoke('shell:openExternalSafe', url),

  getDefaultBrowserStatus: () => ipcRenderer.invoke('system:getDefaultBrowserStatus'),
  setDefaultBrowser: () => ipcRenderer.invoke('system:setDefaultBrowser'),
  getNotificationStatus: () => ipcRenderer.invoke('system:getNotificationStatus'),
  requestNotifications: () => ipcRenderer.invoke('system:requestNotifications'),

  onTabsUpdated: (cb: (payload: { tabs: BrowserTabState[]; activeTabId: string }) => void) => {
    const handler = (
      _event: IpcRendererEvent,
      payload: { tabs: BrowserTabState[]; activeTabId: string }
    ) => cb(payload);
    ipcRenderer.on('tabs:updated', handler);
    return () => {
      ipcRenderer.removeListener('tabs:updated', handler);
    };
  },

  onSettingsUpdated: (cb: (settings: BrowserSettings) => void) => {
    const handler = (_event: IpcRendererEvent, settings: BrowserSettings) => cb(settings);
    ipcRenderer.on('settings:updated', handler);
    return () => {
      ipcRenderer.removeListener('settings:updated', handler);
    };
  },

  onShieldStatsUpdated: (cb: (stats: ShieldStats) => void) => {
    const handler = (_event: IpcRendererEvent, stats: ShieldStats) => cb(stats);
    ipcRenderer.on('shields:updated', handler);
    return () => {
      ipcRenderer.removeListener('shields:updated', handler);
    };
  },

  onPanicWiped: (cb: (payload: { clearedAt: number }) => void) => {
    const handler = (_event: IpcRendererEvent, payload: { clearedAt: number }) => cb(payload);
    ipcRenderer.on('panic:wiped', handler);
    return () => {
      ipcRenderer.removeListener('panic:wiped', handler);
    };
  },
};

const silentSecurity: SilentSecurityBridge = {
  toggleAdblock: (profileId: string, enabled: boolean) =>
    ipcRenderer.invoke('security:toggle-adblock', profileId, enabled),
  getAdblockStats: (profileId?: string) =>
    ipcRenderer.invoke('security:get-adblock-stats', profileId),
  getProfileConfig: (profileId?: string) =>
    ipcRenderer.invoke('security:get-profile-config', profileId),
  saveVtApiKey: (profileId: string, apiKey: string) =>
    ipcRenderer.invoke('security:save-vt-key', profileId, apiKey),
  listDownloadScans: (profileId?: string, limit?: number) =>
    ipcRenderer.invoke('security:list-scans', profileId, limit),

  onAdblockStats: (cb: (stats: AdblockStats) => void) => {
    const handler = (_event: IpcRendererEvent, stats: AdblockStats) => cb(stats);
    ipcRenderer.on('security:adblock-stats', handler);
    return () => {
      ipcRenderer.removeListener('security:adblock-stats', handler);
    };
  },

  onDownloadProgress: (cb: (ev: DownloadProgressEvent) => void) => {
    const handler = (_event: IpcRendererEvent, ev: DownloadProgressEvent) => cb(ev);
    ipcRenderer.on('security:download-progress', handler);
    return () => {
      ipcRenderer.removeListener('security:download-progress', handler);
    };
  },

  onDownloadComplete: (cb: (rec: DownloadScanRecord) => void) => {
    const handler = (_event: IpcRendererEvent, rec: DownloadScanRecord) => cb(rec);
    ipcRenderer.on('security:download-complete', handler);
    return () => {
      ipcRenderer.removeListener('security:download-complete', handler);
    };
  },

  onDownloadThreat: (cb: (rec: DownloadScanRecord) => void) => {
    const handler = (_event: IpcRendererEvent, rec: DownloadScanRecord) => cb(rec);
    ipcRenderer.on('security:download-threat', handler);
    return () => {
      ipcRenderer.removeListener('security:download-threat', handler);
    };
  },
};

contextBridge.exposeInMainWorld('electronAPI', electronAPI);
contextBridge.exposeInMainWorld('silentSecurity', silentSecurity);

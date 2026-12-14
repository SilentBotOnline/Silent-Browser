import {
  DevicePresetId,
  IsolatedProfile,
  SafeProfileExportBundle,
  StoreIdentity,
  StoreMarketplace,
  StoreStatus,
  TabDeviceMode,
  ThreadPoolSnapshot,
  WorkspaceAuditLogEntry,
  WorkspaceMember,
  WorkspaceRole,
} from './identityAndWorkspace';

export * from './identityAndWorkspace';

export type ThemeMode = 'cyber' | 'light' | 'white' | 'black' | 'midnight';
export type CanonicalThemeMode = 'white' | 'black' | 'midnight';

export function normalizeThemePreference(raw: unknown, fallback: CanonicalThemeMode = 'white'): CanonicalThemeMode {
  const norm = String(raw ?? '').trim().toLowerCase();
  if (norm === 'white' || norm === 'light') return 'white';
  if (norm === 'black' || norm === 'dark') return 'black';
  if (norm === 'midnight' || norm === 'cyber') return 'midnight';
  return fallback;
}

export function normalizeSearchEngineId(raw: unknown): SearchEngineId {
  const norm = String(raw ?? '').trim().toLowerCase();
  if (norm === 'silent' || norm === 'silent_multi' || norm === 'silent_stealth') return 'silent';
  if (norm === 'duckduckgo' || norm === 'brave' || norm === 'startpage' || norm === 'google' || norm === 'yahoo' || norm === 'bing' || norm === 'ecosia' || norm === 'mojeek') {
    return norm;
  }
  return 'silent';
}

export type SearchEngineId =
  | 'silent'
  | 'duckduckgo'
  | 'brave'
  | 'startpage'
  | 'google'
  | 'yahoo'
  | 'bing'
  | 'ecosia'
  | 'mojeek';

export interface SearchEngineOption {
  id: SearchEngineId;
  displayName: string;
  badge: string;
  queryTemplate: string;
}

export function getSearchEngineShortLabel(displayName: string): string {
  const firstWord = String(displayName || '').trim().split(/\s+/)[0];
  return firstWord || displayName;
}

export const SEARCH_ENGINES: SearchEngineOption[] = [
  {
    id: 'silent',
    displayName: 'Silent Browser',
    badge: '⚡',
    queryTemplate: 'https://duckduckgo.com/?q={q}&kae=d&kp=-1',
  },
  {
    id: 'duckduckgo',
    displayName: 'DuckDuckGo',
    badge: '🦆',
    queryTemplate: 'https://duckduckgo.com/?q={q}',
  },
  {
    id: 'brave',
    displayName: 'Brave Search',
    badge: '🦁',
    queryTemplate: 'https://search.brave.com/search?q={q}',
  },
  {
    id: 'startpage',
    displayName: 'Startpage',
    badge: 'SP',
    queryTemplate: 'https://www.startpage.com/sp/search?query={q}',
  },
  {
    id: 'mojeek',
    displayName: 'Mojeek',
    badge: 'M',
    queryTemplate: 'https://www.mojeek.com/search?q={q}',
  },
  {
    id: 'google',
    displayName: 'Google',
    badge: 'G',
    queryTemplate: 'https://www.google.com/search?q={q}',
  },
  {
    id: 'yahoo',
    displayName: 'Yahoo Search',
    badge: 'Y!',
    queryTemplate: 'https://search.yahoo.com/search?p={q}',
  },
  {
    id: 'bing',
    displayName: 'Microsoft Edge',
    badge: 'B',
    queryTemplate: 'https://www.bing.com/search?q={q}&form=EDGE',
  },
  {
    id: 'ecosia',
    displayName: 'Ecosia',
    badge: '🌱',
    queryTemplate: 'https://www.ecosia.org/search?q={q}',
  },
];

export type FeedSection = 'all' | 'news' | 'github' | 'highlights';
export type FeedCategory = FeedSection;

export type ProxyMode = 'direct' | 'system' | 'http' | 'https' | 'socks5';

export interface ProxyConfig {
  mode: ProxyMode;
  host: string;
  port: number;
  bypassList: string;
  username: string;
  hasPassword: boolean;
}

export interface ProxyUpdatePayload {
  mode: ProxyMode;
  host: string;
  port: number;
  bypassList: string;
  username?: string;
  password?: string;
  clearPassword?: boolean;
}

export interface NetworkTestResult {
  ok: boolean;
  detectedIp: string;
  externalIp: string | null;
  country: string | null;
  city?: string | null;
  isp: string | null;
  latencyMs?: number;
  source?: string;
  tlsActive: boolean;
  dntHeader: boolean;
  gpcHeader: boolean;
  proxyMode: ProxyMode;
  proxyRuleSummary: string;
  testedAtUtc: string;
  error: string | null;
}

export type StartupBehavior = 'home' | 'restore_home' | 'incognito';

export interface BrowserSettings {
  theme: ThemeMode;
  themeUpdatedAt?: number;
  newsFeedEnabled: boolean;
  newsFeedUpdatedAt?: number;
  newsPromptDismissed?: boolean;
  newsFeedRefreshMinutes?: number;
  startupBehavior?: StartupBehavior;
  searchEngine: SearchEngineId;
  adblockEnabled: boolean;
  fingerprintShield: boolean;
  httpsEverywhere: boolean;
  dntEnabled: boolean;
  antiScamEnabled: boolean;
  alwaysIncognito: boolean;
  autoPurgeOnExit: boolean;
  cleanStealthMode?: boolean;
  showHomePanicWipe?: boolean;
  showHomeHistory?: boolean;
  showSecondaryToolbar?: boolean;
  userAgentProfile: string;
  activeProfileId?: string;
  defaultDeviceMode?: TabDeviceMode;
  autoLockVaultEnabled: boolean;
  autoLockVaultMinutes: number;
}

export interface BrowserTabState {
  id: string;
  title: string;
  url: string;
  isHome: boolean;
  isLoading: boolean;
  canGoBack: boolean;
  canGoForward: boolean;
  isIncognito: boolean;
  faviconUrl: string | null;
  routedEngineId?: SearchEngineId | null;
  routedEngineName?: string | null;
  profileId?: string;
  profileName?: string;
  deviceMode?: TabDeviceMode;
}

export interface ShieldStats {
  blockedAds: number;
  blockedTrackers: number;
  blockedScams: number;
  upgradedHttps: number;
  lastBlockedDomain: string | null;
}

export type ScanVerdict = 'clean' | 'malicious' | 'unscanned' | 'scanning';

export interface AdblockStats {
  profileId: string;
  enabled: boolean;
  engineLoaded: boolean;
  blockedCount: number;
  lastBlockedUrl: string | null;
}

export interface DownloadProgressEvent {
  id: string;
  profileId: string;
  filename: string;
  receivedBytes: number;
  totalBytes: number;
  percent: number;
  state: 'progressing' | 'scanning' | 'completed' | 'interrupted';
}

export interface DownloadScanRecord {
  id: string;
  profileId: string;
  filename: string;
  filePath: string;
  url: string;
  sha256: string;
  verdict: ScanVerdict;
  threatName: string | null;
  timestamp: number;
}

export interface ProfileSecuritySettings {
  profileId: string;
  adblockEnabled: boolean;
  vtApiKey: string;
  hasVtApiKey: boolean;
  updatedAt: number;
}

export type BackupActionType = 'generated' | 'imported';

export interface BackupHistoryRecord {
  id: string;
  action: BackupActionType;
  fileName: string;
  sha256: string;
  byteSize: number;
  itemCount: number;
  cipher: string;
  source: 'sync-modal' | 'settings-export';
  timestamp: number;
}

export interface RecordBackupHistoryPayload {
  action: BackupActionType;
  fileName: string;
  sha256: string;
  byteSize: number;
  itemCount: number;
  cipher?: string;
  source: 'sync-modal' | 'settings-export';
  timestamp?: number;
}

export interface BookmarkRecord {
  id: number;
  title: string;
  url: string;
  folder: string;
  isPinned: boolean;
  clientTimestamp: number;
}

export interface HistoryRecord {
  id: number;
  title: string;
  url: string;
  visitCount: number;
  clientTimestamp: number;
}

export interface VaultEntry {
  id: number;
  origin: string;
  username: string;
  password: string;
  notes: string;
  updatedAt: number;
}

export interface VaultDisplayEntry {
  id: number;
  origin: string;
  username: string;
  passwordMasked: string;
  notes: string;
  updatedAt: number;
}

export interface LiveFeedItem {
  id: string;
  section: 'news' | 'github' | 'highlights';
  category: 'news' | 'github' | 'highlights';
  source: string;
  title: string;
  summary: string;
  url: string;
  image: string | null;
  avatar: string | null;
  metric: string;
  publishedAt: string;
}

export interface LiveFeedResponse {
  status: 'live' | 'degraded';
  section: FeedSection;
  page: number;
  perPage: number;
  totalItems: number;
  totalPages: number;
  hasMore: boolean;
  updatedUtc: string;
  newsCount: number;
  githubCount: number;
  highlightsCount: number;
  items: LiveFeedItem[];
}

export interface SyncConflictItem {
  id: string;
  itemType: 'bookmark' | 'history' | 'settings';
  url: string;
  localTitle: string;
  localTimestamp: number;
  remoteTitle: string;
  remoteTimestamp: number;
}

export type ConflictResolutionStrategy = 'KEEP_LOCAL' | 'USE_REMOTE' | 'MERGE';

export interface AccountSessionState {
  isSignedIn: boolean;
  email: string | null;
  lastSyncedAt: number | null;
  portalUrl: string;
  twoFactorEnabled?: boolean;
}

export interface AuthChallengeResult {
  status: 'success' | '2fa_required';
  account?: AccountSessionState;
  email?: string;
  message?: string;
}

export interface SyncOperationResult {
  success: boolean;
  message: string;
  appliedCount: number;
  conflicts: SyncConflictItem[];
  syncedAt: number;
}

export interface SettingsAccountSyncResult {
  synced: boolean;
  resolution: 'local_only' | 'client_applied' | 'remote_newer' | 'server_authoritative' | 'error';
  newsResolution?: 'local_only' | 'client_applied' | 'remote_newer' | 'server_authoritative' | 'error';
  settings: BrowserSettings;
  account: AccountSessionState;
  message: string;
}

export interface AppDiagnosticInfo {
  appVersion: string;
  electronVersion: string;
  platform: string;
  arch: string;
  userDataPath: string;
  logFilePath: string;
  dbFilePath: string;
}

export interface ElectronAPI {
  // Window & Chrome
  getSettings: () => Promise<BrowserSettings>;
  updateSettings: (patch: Partial<BrowserSettings>) => Promise<BrowserSettings>;
  resetAllSettings: () => Promise<BrowserSettings>;
  syncSettingsToAccount: (patch?: Partial<BrowserSettings>) => Promise<SettingsAccountSyncResult>;
  pullAccountSettings: () => Promise<SettingsAccountSyncResult>;
  setOverlayActive: (hidden: boolean) => Promise<void>;

  // Tabs & Navigation
  getTabsSnapshot: () => Promise<{ tabs: BrowserTabState[]; activeTabId: string }>;
  createTab: (url?: string, incognito?: boolean) => Promise<void>;
  closeTab: (tabId: string) => Promise<void>;
  selectTab: (tabId: string) => Promise<void>;
  navigate: (urlOrQuery: string) => Promise<void>;
  goBack: () => Promise<void>;
  goForward: () => Promise<void>;
  reloadTab: () => Promise<void>;
  goHome: () => Promise<void>;

  // Search Suggestions
  getSearchSuggestions: (query: string, engine: SearchEngineId) => Promise<string[]>;

  // Privacy & Panic Wipe
  getShieldStats: () => Promise<ShieldStats>;
  triggerPanicWipe: () => Promise<{ clearedAt: number }>;

  // Proxy & Network Diagnostics
  getProxyConfig: () => Promise<ProxyConfig>;
  updateProxyConfig: (payload: ProxyUpdatePayload) => Promise<ProxyConfig>;
  testProxyConnection: () => Promise<NetworkTestResult>;

  // Local SQLite Data
  listBookmarks: () => Promise<BookmarkRecord[]>;
  addBookmark: (title: string, url: string, folder?: string) => Promise<BookmarkRecord>;
  deleteBookmark: (id: number) => Promise<void>;
  listHistory: (limit?: number) => Promise<HistoryRecord[]>;
  clearHistory: () => Promise<void>;

  // Encrypted Vault
  listVault: () => Promise<VaultDisplayEntry[]>;
  getVaultStatus: () => Promise<{ configured: boolean; unlocked: boolean }>;
  unlockVault: (passphrase: string, confirmation?: string) => Promise<{
    configured: boolean;
    unlocked: boolean;
    requiresSetup: boolean;
  }>;
  lockVault: () => Promise<void>;
  revealVaultPassword: (id: number) => Promise<string>;
  saveVaultEntry: (origin: string, username: string, password: string, notes?: string) => Promise<VaultDisplayEntry>;
  deleteVaultEntry: (id: number) => Promise<void>;

  // Read-only Encrypted Backup Audit History
  listBackupHistory: (limit?: number) => Promise<BackupHistoryRecord[]>;
  recordBackupHistory: (payload: RecordBackupHistoryPayload) => Promise<BackupHistoryRecord>;

  // Live Feed & Cloud Sync
  fetchLiveFeed: (forceRefresh?: boolean) => Promise<LiveFeedResponse>;
  fetchLiveFeedPage: (
    section: FeedSection,
    page: number,
    perPage?: number,
    forceRefresh?: boolean
  ) => Promise<LiveFeedResponse>;
  getAccountState: () => Promise<AccountSessionState>;
  registerAccount: (email: string, password: string, agreeTerms: boolean) => Promise<AuthChallengeResult>;
  loginAccount: (email: string, password: string) => Promise<AuthChallengeResult>;
  verifyTwoFactor: (email: string, code: string) => Promise<AccountSessionState>;
  resendTwoFactor: (email: string) => Promise<{ message: string }>;
  logoutAccount: () => Promise<AccountSessionState>;
  runCloudSync: () => Promise<SyncOperationResult>;
  resolveSyncConflict: (
    conflict: SyncConflictItem,
    strategy: ConflictResolutionStrategy
  ) => Promise<SyncOperationResult>;

  // Workspace Profiles, Anti-Chain-Ban Isolation, Team Governance & Multi-Store
  listIsolatedProfiles: (clientWorkspace?: string) => Promise<IsolatedProfile[]>;
  createIsolatedProfile: (payload: {
    name: string;
    presetId: DevicePresetId;
    clientWorkspace?: string;
    timezone?: string;
    proxyNote?: string;
    notes?: string;
    tags?: string[];
  }) => Promise<IsolatedProfile>;
  cloneIsolatedProfile: (profileId: string, newName?: string) => Promise<IsolatedProfile>;
  recalibrateProfileFingerprint: (profileId: string) => Promise<IsolatedProfile>;
  clearProfileStorage: (profileId: string) => Promise<IsolatedProfile>;
  deleteIsolatedProfile: (profileId: string) => Promise<void>;
  launchProfileTab: (profileId: string, initialUrl?: string, incognito?: boolean) => Promise<{ ok: boolean; error?: string }>;
  launchProfilesBatch: (profileIds: string[], initialUrl?: string) => Promise<{ launched: number; skippedRevoked: number; threadPool: ThreadPoolSnapshot }>;
  switchTabDeviceMode: (tabId: string, mode: TabDeviceMode) => Promise<void>;
  applyIdentitySettings: (payload: { profileId?: string; deviceMode?: TabDeviceMode }) => Promise<BrowserSettings>;
  exportSafeProfileBundle: (profileId: string) => Promise<SafeProfileExportBundle>;
  importSafeProfileBundle: (rawJson: string) => Promise<IsolatedProfile>;
  listWorkspaceMembers: (clientWorkspace?: string) => Promise<WorkspaceMember[]>;
  upsertWorkspaceMember: (payload: {
    id?: string;
    displayName: string;
    email: string;
    role: WorkspaceRole;
    clientWorkspace: string;
  }) => Promise<WorkspaceMember>;
  revokeWorkspaceMemberAccess: (memberId: string, reason?: string) => Promise<WorkspaceMember>;
  restoreWorkspaceMemberAccess: (memberId: string) => Promise<WorkspaceMember>;
  listWorkspaceAuditLogs: (limit?: number, clientWorkspace?: string) => Promise<WorkspaceAuditLogEntry[]>;
  listStoreIdentities: (clientWorkspace?: string) => Promise<StoreIdentity[]>;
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
  }) => Promise<StoreIdentity>;
  deleteStoreIdentity: (storeId: string) => Promise<void>;
  launchStoreIdentity: (storeId: string) => Promise<{ ok: boolean; error?: string }>;
  getThreadPoolSnapshot: () => Promise<ThreadPoolSnapshot>;

  // Diagnostics & Support
  getDiagnostics: () => Promise<AppDiagnosticInfo>;
  openExternalSafe: (url: string) => Promise<void>;

  // System Defaults & Permissions
  getDefaultBrowserStatus: () => Promise<{ isDefault: boolean }>;
  setDefaultBrowser: () => Promise<{ success: boolean; isDefault: boolean }>;
  getNotificationStatus: () => Promise<{ supported: boolean; permission: 'granted' | 'denied' | 'default' }>;
  requestNotifications: () => Promise<{ supported: boolean; permission: 'granted' | 'denied' | 'default' }>;

  // Main -> Renderer push subscriptions (returns unsubscribe function)
  onTabsUpdated: (cb: (payload: { tabs: BrowserTabState[]; activeTabId: string }) => void) => () => void;
  onSettingsUpdated: (cb: (settings: BrowserSettings) => void) => () => void;
  onShieldStatsUpdated: (cb: (stats: ShieldStats) => void) => () => void;
  onPanicWiped: (cb: (payload: { clearedAt: number }) => void) => () => void;
}

export interface SilentSecurityBridge {
  toggleAdblock: (profileId: string, enabled: boolean) => Promise<ProfileSecuritySettings>;
  getAdblockStats: (profileId?: string) => Promise<AdblockStats>;
  getProfileConfig: (profileId?: string) => Promise<ProfileSecuritySettings>;
  saveVtApiKey: (profileId: string, apiKey: string) => Promise<ProfileSecuritySettings>;
  listDownloadScans: (profileId?: string, limit?: number) => Promise<DownloadScanRecord[]>;
  onAdblockStats: (cb: (stats: AdblockStats) => void) => () => void;
  onDownloadProgress: (cb: (ev: DownloadProgressEvent) => void) => () => void;
  onDownloadComplete: (cb: (rec: DownloadScanRecord) => void) => () => void;
  onDownloadThreat: (cb: (rec: DownloadScanRecord) => void) => () => void;
}

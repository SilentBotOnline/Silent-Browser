import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  AccountSessionState,
  AppDiagnosticInfo,
  BookmarkRecord,
  BrowserSettings,
  BrowserTabState,
  ConflictResolutionStrategy,
  HistoryRecord,
  normalizeThemePreference,
  ProxyConfig,
  SearchEngineId,
  ShieldStats,
  SyncConflictItem,
  TabDeviceMode,
  VaultDisplayEntry,
} from '../shared/types';
import { TitleBar } from './components/TitleBar';
import { AddressBar } from './components/AddressBar';
import { DashboardView } from './components/DashboardView';
import { SettingsModal } from './components/SettingsModal';
import { SyncConflictsModal } from './components/SyncConflictsModal';
import { QrSyncReceiverModal } from './components/QrSyncReceiverModal';
import { VaultBookmarksModal } from './components/VaultBookmarksModal';
import { WorkspaceProfilesModal } from './components/WorkspaceProfilesModal';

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
  showHomePanicWipe: false,
  showHomeHistory: false,
  showSecondaryToolbar: false,
  userAgentProfile: 'Silent Desktop Stealth',
  activeProfileId: 'default',
  defaultDeviceMode: 'desktop_windows',
  autoLockVaultEnabled: false,
  autoLockVaultMinutes: 5,
};

const DEFAULT_PROXY_CONFIG: ProxyConfig = {
  mode: 'direct',
  host: '',
  port: 0,
  bypassList: 'localhost,127.0.0.1',
  username: '',
  hasPassword: false,
};

const DEFAULT_STATS: ShieldStats = {
  blockedAds: 0,
  blockedTrackers: 0,
  blockedScams: 0,
  upgradedHttps: 0,
  lastBlockedDomain: null,
};

const DEFAULT_ACCOUNT: AccountSessionState = {
  isSignedIn: false,
  email: null,
  lastSyncedAt: null,
  portalUrl: 'https://browser.silentbot.online/',
};

export const App: React.FC = () => {
  const [settings, setSettings] = useState<BrowserSettings>(DEFAULT_SETTINGS);
  const [proxyConfig, setProxyConfig] = useState<ProxyConfig>(DEFAULT_PROXY_CONFIG);
  const [tabs, setTabs] = useState<BrowserTabState[]>([]);
  const [activeTabId, setActiveTabId] = useState('');
  const [shieldStats, setShieldStats] = useState<ShieldStats>(DEFAULT_STATS);
  const [account, setAccount] = useState<AccountSessionState>(DEFAULT_ACCOUNT);
  const [conflicts, setConflicts] = useState<SyncConflictItem[]>([]);
  const [syncBusy, setSyncBusy] = useState(false);
  const [syncMessage, setSyncMessage] = useState<string | null>(null);
  const [lastSyncResolution, setLastSyncResolution] = useState<
    'local_only' | 'client_applied' | 'remote_newer' | 'server_authoritative' | 'error'
  >('local_only');
  const [diagnostics, setDiagnostics] = useState<AppDiagnosticInfo | null>(null);

  const [bookmarks, setBookmarks] = useState<BookmarkRecord[]>([]);
  const [history, setHistory] = useState<HistoryRecord[]>([]);
  const [vaultEntries, setVaultEntries] = useState<VaultDisplayEntry[]>([]);
  const [vaultConfigured, setVaultConfigured] = useState(false);

  const [activeModal, setActiveModal] = useState<'none' | 'settings' | 'sync' | 'qr_sync' | 'vault' | 'workspace'>('none');
  const [chromeDropdownOpen, setChromeDropdownOpen] = useState(false);
  const [toastText, setToastText] = useState<string | null>(null);
  const accountRef = useRef<AccountSessionState>(DEFAULT_ACCOUNT);

  useEffect(() => {
    accountRef.current = account;
  }, [account]);

  const showToast = useCallback((msg: string): void => {
    setToastText(msg);
    window.setTimeout(() => {
      setToastText((curr) => (curr === msg ? null : curr));
    }, 3500);
  }, []);

  const refreshLibraryData = useCallback(async (): Promise<void> => {
    const [bms, hist, vault] = await Promise.all([
      window.electronAPI.listBookmarks(),
      window.electronAPI.listHistory(150),
      window.electronAPI.listVault(),
    ]);
    const vaultStatus = await window.electronAPI.getVaultStatus();
    setBookmarks(bms);
    setHistory(hist);
    setVaultEntries(vault);
    setVaultConfigured(vaultStatus.configured);
  }, []);

  // Auto-Lock Vault Inactivity Timer
  useEffect(() => {
    if (!settings.autoLockVaultEnabled) return;
    const timeoutMs = Math.max(1, settings.autoLockVaultMinutes) * 60 * 1000;
    let timer: NodeJS.Timeout;

    const resetTimer = () => {
      clearTimeout(timer);
      timer = setTimeout(() => {
        void window.electronAPI.lockVault();
        setActiveModal((prev) => (prev === 'vault' ? 'none' : prev));
        showToast('Password vault auto-locked due to inactivity.');
      }, timeoutMs);
    };

    const events = ['mousedown', 'keydown', 'scroll', 'mousemove', 'touchstart'];
    events.forEach((ev) => window.addEventListener(ev, resetTimer, { passive: true }));
    resetTimer();

    return () => {
      clearTimeout(timer);
      events.forEach((ev) => window.removeEventListener(ev, resetTimer));
    };
  }, [settings.autoLockVaultEnabled, settings.autoLockVaultMinutes, showToast]);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', normalizeThemePreference(settings.theme));
  }, [settings.theme]);

  useEffect(() => {
    void window.electronAPI.setOverlayActive(activeModal !== 'none' || chromeDropdownOpen);
  }, [activeModal, chromeDropdownOpen]);

  useEffect(() => {
    let mounted = true;
    void (async () => {
      const [loadedSettings, loadedProxy, snapshot, stats, acct, diag] = await Promise.all([
        window.electronAPI.getSettings(),
        window.electronAPI.getProxyConfig(),
        window.electronAPI.getTabsSnapshot(),
        window.electronAPI.getShieldStats(),
        window.electronAPI.getAccountState(),
        window.electronAPI.getDiagnostics(),
      ]);
      if (!mounted) return;
      setSettings(loadedSettings);
      setProxyConfig(loadedProxy);
      setTabs(snapshot.tabs);
      setActiveTabId(snapshot.activeTabId);
      setShieldStats(stats);
      setAccount(acct);
      accountRef.current = acct;
      setDiagnostics(diag);
      await refreshLibraryData();

      if (acct.isSignedIn) {
        setLastSyncResolution('server_authoritative');
        try {
          const pulled = await window.electronAPI.pullAccountSettings();
          if (!mounted) return;
          if (pulled.synced) {
            setSettings(pulled.settings);
            setAccount(pulled.account);
            setLastSyncResolution(pulled.resolution);
          }
        } catch {
          // Keep locally cached theme & settings when offline
        }
      }
    })();

    const unsubTabs = window.electronAPI.onTabsUpdated((payload) => {
      setTabs(payload.tabs);
      setActiveTabId(payload.activeTabId);
    });
    const unsubSettings = window.electronAPI.onSettingsUpdated((nextSettings) => {
      setSettings(nextSettings);
    });
    const unsubShields = window.electronAPI.onShieldStatsUpdated((stats) => {
      setShieldStats(stats);
    });
    const unsubPanic = window.electronAPI.onPanicWiped(() => {
      setHistory([]);
      setConflicts([]);
      showToast('Amnesic Panic Wipe completed — tabs, cache, cookies & history purged.');
    });

    return () => {
      mounted = false;
      unsubTabs();
      unsubSettings();
      unsubShields();
      unsubPanic();
    };
  }, [refreshLibraryData, showToast]);

  const activeTab = tabs.find((t) => t.id === activeTabId);

  const handleUpdateSettings = useCallback(async (patch: Partial<BrowserSettings>): Promise<void> => {
    const now = Date.now();
    const normalizedPatch: Partial<BrowserSettings> = {
      ...patch,
      ...(patch.theme !== undefined
        ? {
            theme: normalizeThemePreference(patch.theme),
            themeUpdatedAt:
              typeof patch.themeUpdatedAt === 'number' && patch.themeUpdatedAt > 0
                ? patch.themeUpdatedAt
                : now,
          }
        : {}),
      ...(patch.newsFeedEnabled !== undefined
        ? {
            newsFeedEnabled: Boolean(patch.newsFeedEnabled),
            newsFeedUpdatedAt:
              typeof patch.newsFeedUpdatedAt === 'number' && patch.newsFeedUpdatedAt > 0
                ? patch.newsFeedUpdatedAt
                : now,
          }
        : {}),
    };

    const updated = await window.electronAPI.updateSettings(normalizedPatch);
    setSettings(updated);

    if (accountRef.current.isSignedIn) {
      try {
        const syncResult = await window.electronAPI.syncSettingsToAccount(normalizedPatch);
        if (syncResult.synced) {
          setSettings(syncResult.settings);
          setAccount(syncResult.account);
          setLastSyncResolution(syncResult.newsResolution ?? syncResult.resolution);
          if (normalizedPatch.theme !== undefined) {
            const label = normalizeThemePreference(syncResult.settings.theme).toUpperCase();
            showToast(
              syncResult.resolution === 'remote_newer'
                ? `Synced newer account theme (${label}).`
                : `Theme (${label}) saved & synced across devices.`
            );
          } else if (normalizedPatch.newsFeedEnabled !== undefined) {
            showToast(
              syncResult.settings.newsFeedEnabled
                ? 'Live Tech & GitHub Feed enabled & synced.'
                : 'Live Tech & GitHub Feed hidden & synced.'
            );
          }
        }
      } catch {
        setLastSyncResolution('error');
        if (normalizedPatch.theme !== undefined) {
          showToast('Theme saved locally — cloud account sync will retry on next sync.');
        }
      }
    } else {
      setLastSyncResolution('local_only');
    }
  }, [showToast]);

  const handleResetAllSettings = useCallback(async (): Promise<void> => {
    const reset = await window.electronAPI.resetAllSettings();
    setSettings(reset);
    if (accountRef.current.isSignedIn) {
      try {
        const syncResult = await window.electronAPI.syncSettingsToAccount(reset);
        if (syncResult.synced) {
          setSettings(syncResult.settings);
          setAccount(syncResult.account);
          setLastSyncResolution(syncResult.resolution);
        }
      } catch {
        setLastSyncResolution('error');
      }
    } else {
      setLastSyncResolution('local_only');
    }
    showToast('All browser settings restored to secure defaults.');
  }, [showToast]);

  const handlePullAccountSettings = useCallback(async (): Promise<void> => {
    setSyncBusy(true);
    try {
      const pulled = await window.electronAPI.pullAccountSettings();
      setSettings(pulled.settings);
      setAccount(pulled.account);
      setLastSyncResolution(pulled.resolution);
      showToast(pulled.message);
    } catch (err) {
      setLastSyncResolution('error');
      showToast(err instanceof Error ? err.message : 'Unable to pull cloud settings.');
    } finally {
      setSyncBusy(false);
    }
  }, [showToast]);

  const handleBookmarkCurrent = async (): Promise<void> => {
    if (!activeTab || activeTab.isHome) return;
    await window.electronAPI.addBookmark(activeTab.title, activeTab.url, 'Favorites');
    await refreshLibraryData();
    showToast(`Bookmarked ${activeTab.title}`);
  };

  const handlePanicWipe = async (): Promise<void> => {
    setActiveModal('none');
    await window.electronAPI.triggerPanicWipe();
    await refreshLibraryData();
  };

  const handleRunSync = async (): Promise<void> => {
    setSyncBusy(true);
    setSyncMessage(null);
    try {
      const result = await window.electronAPI.runCloudSync();
      setConflicts(result.conflicts);
      setSyncMessage(result.message);
      const [nextAccount, nextSettings] = await Promise.all([
        window.electronAPI.getAccountState(),
        window.electronAPI.getSettings(),
      ]);
      setAccount(nextAccount);
      setSettings(nextSettings);
      await refreshLibraryData();
    } catch (err) {
      setSyncMessage(err instanceof Error ? err.message : 'Cloud sync error.');
    } finally {
      setSyncBusy(false);
    }
  };

  const handleResolveConflict = async (
    conflict: SyncConflictItem,
    strategy: ConflictResolutionStrategy
  ): Promise<void> => {
    setSyncBusy(true);
    try {
      const res = await window.electronAPI.resolveSyncConflict(conflict, strategy);
      setConflicts((prev) => prev.filter((c) => c.id !== conflict.id));
      setSyncMessage(res.message);
      setSettings(await window.electronAPI.getSettings());
      await refreshLibraryData();
    } catch (err) {
      setSyncMessage(err instanceof Error ? err.message : 'Conflict resolution failed.');
    } finally {
      setSyncBusy(false);
    }
  };

  return (
    <div className="app-shell">
      <TitleBar
        tabs={tabs}
        activeTabId={activeTabId}
        syncBusy={syncBusy}
        conflictCount={conflicts.length}
        onOpenSync={() => setActiveModal('sync')}
        onSelectTab={(id) => void window.electronAPI.selectTab(id)}
        onCloseTab={(id) => void window.electronAPI.closeTab(id)}
        onNewTab={(incognito) => void window.electronAPI.createTab(undefined, incognito)}
      />

      <AddressBar
        activeTab={activeTab}
        tabs={tabs}
        activeTabId={activeTabId}
        searchEngine={settings.searchEngine}
        dntEnabled={settings.dntEnabled}
        showSecondaryToolbar={Boolean(settings.showSecondaryToolbar)}
        shieldStats={shieldStats}
        conflictCount={conflicts.length}
        showPanicButton={!activeTab?.isHome || Boolean(settings.showHomePanicWipe)}
        onGoBack={() => void window.electronAPI.goBack()}
        onGoForward={() => void window.electronAPI.goForward()}
        onReload={() => void window.electronAPI.reloadTab()}
        onGoHome={() => void window.electronAPI.goHome()}
        onNavigate={(input) => void window.electronAPI.navigate(input)}
        onBookmarkCurrent={() => void handleBookmarkCurrent()}
        onSelectTab={(id) => void window.electronAPI.selectTab(id)}
        onNewTab={(incognito) => void window.electronAPI.createTab(undefined, incognito)}
        onOpenWorkspace={() => setActiveModal('workspace')}
        onOpenVault={() => {
          void refreshLibraryData();
          setActiveModal('vault');
        }}
        onOpenSync={() => setActiveModal('sync')}
        onOpenQrSync={() => setActiveModal('qr_sync')}
        onOpenSettings={() => setActiveModal('settings')}
        onPanicWipe={() => void handlePanicWipe()}
        onDropdownVisibilityChange={setChromeDropdownOpen}
      />

      {toastText && (
        <div className="floating-toast" role="status" aria-live="polite">
          {toastText}
        </div>
      )}

      {(!activeTab || activeTab.isHome) && (
        <DashboardView
          settings={settings}
          proxyConfig={proxyConfig}
          shieldStats={shieldStats}
          account={account}
          onNavigate={(input) => void window.electronAPI.navigate(input)}
          onUpdateSearchEngine={(engine: SearchEngineId) =>
            void handleUpdateSettings({ searchEngine: engine })
          }
          onUpdateSettings={(patch) => void handleUpdateSettings(patch)}
          onOpenPortal={() =>
            void window.electronAPI.navigate('https://browser.silentbot.online/')
          }
          onOpenSettings={() => setActiveModal('settings')}
          onOpenWorkspace={() => setActiveModal('workspace')}
          onOpenSync={() => setActiveModal('sync')}
          onTriggerPanicWipe={() => void handlePanicWipe()}
        />
      )}

      {activeModal === 'settings' && (
        <SettingsModal
          settings={settings}
          proxyConfig={proxyConfig}
          diagnostics={diagnostics}
          account={account}
          syncBusy={syncBusy}
          lastSyncResolution={lastSyncResolution}
          onUpdateSettings={(patch) => void handleUpdateSettings(patch)}
          onApplyIdentitySettings={async (payload: { profileId?: string; deviceMode?: TabDeviceMode }) => {
            const updated = await window.electronAPI.applyIdentitySettings(payload);
            setSettings(updated);
            if (payload.deviceMode) {
              showToast(`Device identity applied: ${payload.deviceMode.replace('_', ' ').toUpperCase()}`);
            } else if (payload.profileId) {
              showToast('Active Identity Profile updated for current & new tabs.');
            }
          }}
          onProxyUpdated={(next) => setProxyConfig(next)}
          onRunSync={() => void handleRunSync()}
          onPullAccountSettings={() => void handlePullAccountSettings()}
          onResetAllSettings={() => void handleResetAllSettings()}
          onClearHistory={async () => {
            await window.electronAPI.clearHistory();
            await refreshLibraryData();
            showToast('Browsing history & recent search traces cleared.');
          }}
          onPanicWipe={() => void handlePanicWipe()}
          onOpenSyncModal={() => setActiveModal('sync')}
          onOpenQrSyncModal={() => setActiveModal('qr_sync')}
          onOpenWorkspace={() => setActiveModal('workspace')}
          onClose={() => setActiveModal('none')}
        />
      )}

      {activeModal === 'sync' && (
        <SyncConflictsModal
          account={account}
          conflicts={conflicts}
          syncBusy={syncBusy}
          statusMessage={syncMessage}
          onLogin={async (email, password) => {
            setSyncBusy(true);
            try {
              const res = await window.electronAPI.loginAccount(email, password);
              if (res.status === 'success' && res.account) {
                setAccount(res.account);
                accountRef.current = res.account;
                setSettings(await window.electronAPI.getSettings());
                setSyncMessage(res.message ?? 'Signed in cleanly.');
              } else {
                setSyncMessage(res.message ?? '2FA verification code sent to your email.');
              }
              return res;
            } finally {
              setSyncBusy(false);
            }
          }}
          onRegister={async (email, password, agreeTerms) => {
            setSyncBusy(true);
            try {
              const res = await window.electronAPI.registerAccount(email, password, agreeTerms);
              if (res.status === 'success' && res.account) {
                setAccount(res.account);
                accountRef.current = res.account;
                setSettings(await window.electronAPI.getSettings());
                setSyncMessage(res.message ?? 'Account registered & authenticated.');
              } else {
                setSyncMessage(res.message ?? '2FA verification code sent to your email.');
              }
              return res;
            } finally {
              setSyncBusy(false);
            }
          }}
          onVerifyTwoFactor={async (email, code) => {
            setSyncBusy(true);
            try {
              const state = await window.electronAPI.verifyTwoFactor(email, code);
              setAccount(state);
              accountRef.current = state;
              setSettings(await window.electronAPI.getSettings());
              setSyncMessage('2FA verified. Silent Sync session active.');
            } finally {
              setSyncBusy(false);
            }
          }}
          onResendTwoFactor={async (email) => {
            setSyncBusy(true);
            try {
              const res = await window.electronAPI.resendTwoFactor(email);
              setSyncMessage(res.message);
            } finally {
              setSyncBusy(false);
            }
          }}
          onLogout={async () => {
            setSyncBusy(true);
            try {
              const state = await window.electronAPI.logoutAccount();
              setAccount(state);
              setConflicts([]);
              setSyncMessage('Signed out.');
            } finally {
              setSyncBusy(false);
            }
          }}
          onRunSync={handleRunSync}
          onResolveConflict={handleResolveConflict}
          onRefreshData={refreshLibraryData}
          onClose={() => setActiveModal('none')}
        />
      )}

      {activeModal === 'vault' && (
        <VaultBookmarksModal
          bookmarks={bookmarks}
          history={history}
          vaultEntries={vaultEntries}
          vaultConfigured={vaultConfigured}
          lastSyncedAt={account.lastSyncedAt}
          onOpenUrl={(url) => void window.electronAPI.navigate(url)}
          onDeleteBookmark={async (id) => {
            await window.electronAPI.deleteBookmark(id);
            await refreshLibraryData();
          }}
          onClearHistory={async () => {
            await window.electronAPI.clearHistory();
            await refreshLibraryData();
          }}
          onSaveVaultEntry={async (origin, username, password) => {
            await window.electronAPI.saveVaultEntry(origin, username, password);
            await refreshLibraryData();
          }}
          onUnlockVault={async (passphrase, confirmation) => {
            await window.electronAPI.unlockVault(passphrase, confirmation);
            setVaultConfigured(true);
          }}
          onLockVault={async () => {
            await window.electronAPI.lockVault();
          }}
          onRevealVaultPassword={(id) => window.electronAPI.revealVaultPassword(id)}
          onDeleteVaultEntry={async (id) => {
            await window.electronAPI.deleteVaultEntry(id);
            await refreshLibraryData();
          }}
          onClose={() => {
            void window.electronAPI.lockVault();
            setActiveModal('none');
          }}
        />
      )}

      {activeModal === 'workspace' && (
        <WorkspaceProfilesModal
          onClose={() => setActiveModal('none')}
          onShowToast={showToast}
        />
      )}

      {activeModal === 'qr_sync' && (
        <QrSyncReceiverModal
          bookmarks={bookmarks}
          settings={settings}
          tabs={tabs}
          onApplyImportedSettings={async (patch) => {
            await handleUpdateSettings(patch);
          }}
          onImportBookmarks={async (items) => {
            const existing = await window.electronAPI.listBookmarks();
            const existingUrls = new Set(existing.map((b) => b.url.trim().toLowerCase()));
            let added = 0;
            for (const item of items) {
              const cleanUrl = item.url.trim();
              if (!cleanUrl || (!/^https?:\/\//i.test(cleanUrl))) continue;
              const norm = cleanUrl.toLowerCase();
              if (existingUrls.has(norm)) continue;
              existingUrls.add(norm);
              await window.electronAPI.addBookmark(item.title || cleanUrl, cleanUrl, item.folder || 'QR Sync');
              added++;
            }
            await refreshLibraryData();
            return added;
          }}
          onOpenTabs={async (urls) => {
            const existingUrls = new Set(
              tabs
                .filter((t) => !t.isIncognito && !t.isHome)
                .map((t) => t.url.trim().toLowerCase())
            );
            let opened = 0;
            for (const rawUrl of urls) {
              const cleanUrl = rawUrl.trim();
              if (!cleanUrl || !/^https?:\/\//i.test(cleanUrl)) continue;
              const norm = cleanUrl.toLowerCase();
              if (existingUrls.has(norm)) continue;
              existingUrls.add(norm);
              await window.electronAPI.createTab(cleanUrl, false);
              opened++;
            }
            return opened;
          }}
          onShowToast={showToast}
          onClose={() => setActiveModal('none')}
        />
      )}
    </div>
  );
};

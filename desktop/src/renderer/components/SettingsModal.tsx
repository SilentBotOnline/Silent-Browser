import React, { useEffect, useState } from 'react';
import {
  Bell,
  Cloud,
  Download,
  Flame,
  Globe,
  History,
  Info,
  KeyRound,
  Layers,
  Monitor,
  QrCode,
  RefreshCw,
  RotateCcw,
  Rss,
  ShieldCheck,
  Sliders,
  Smartphone,
  Trash2,
  X,
} from 'lucide-react';
import { computeSha256Hex, encryptConfig } from '../../shared/encryption';
import { BackupHistoryModal } from './BackupHistoryModal';
import {
  AccountSessionState,
  AppDiagnosticInfo,
  BrowserSettings,
  CanonicalThemeMode,
  DownloadScanRecord,
  IsolatedProfile,
  NetworkTestResult,
  normalizeThemePreference,
  ProfileSecuritySettings,
  ProxyConfig,
  ProxyMode,
  SEARCH_ENGINES,
  SearchEngineId,
  StartupBehavior,
  TabDeviceMode,
} from '../../shared/types';

type SettingsSectionId = 'general' | 'feeds' | 'privacy' | 'sync' | 'system';

interface SettingsModalProps {
  settings: BrowserSettings;
  proxyConfig: ProxyConfig;
  diagnostics: AppDiagnosticInfo | null;
  account: AccountSessionState;
  syncBusy: boolean;
  lastSyncResolution: 'local_only' | 'client_applied' | 'remote_newer' | 'server_authoritative' | 'error';
  onUpdateSettings: (patch: Partial<BrowserSettings>) => void;
  onApplyIdentitySettings?: (payload: { profileId?: string; deviceMode?: TabDeviceMode }) => Promise<void> | void;
  onProxyUpdated: (next: ProxyConfig) => void;
  onRunSync: () => void;
  onPullAccountSettings: () => void;
  onResetAllSettings: () => void;
  onClearHistory?: () => void;
  onPanicWipe?: () => void;
  onOpenSyncModal: () => void;
  onOpenQrSyncModal?: () => void;
  onOpenWorkspace?: () => void;
  onClose: () => void;
}

const THEME_OPTIONS: Array<{
  value: CanonicalThemeMode;
  label: string;
  subtitle: string;
  swatchBg: string;
  swatchAccent: string;
}> = [
  {
    value: 'white',
    label: 'White',
    subtitle: 'Daylight Alabaster White (#F8FAFC / #0284C7)',
    swatchBg: '#F8FAFC',
    swatchAccent: '#0284C7',
  },
  {
    value: 'black',
    label: 'Black',
    subtitle: 'Pure pitch OLED black (#000000)',
    swatchBg: '#000000',
    swatchAccent: '#00E676',
  },
  {
    value: 'midnight',
    label: 'Midnight',
    subtitle: 'Deep indigo obsidian & cyan (#060B14)',
    swatchBg: '#060B14',
    swatchAccent: '#00F0FF',
  },
];

const NAV_ITEMS: Array<{ id: SettingsSectionId; label: string; icon: React.ReactNode }> = [
  { id: 'general', label: 'General & Appearance', icon: <Sliders size={15} /> },
  { id: 'feeds', label: 'Dashboard & Content Feeds', icon: <Rss size={15} /> },
  { id: 'privacy', label: 'Privacy & Shield Controls', icon: <ShieldCheck size={15} /> },
  { id: 'sync', label: 'Account & Cross-Device Sync', icon: <Cloud size={15} /> },
  { id: 'system', label: 'System, Permissions & About', icon: <Info size={15} /> },
];

export const SettingsModal: React.FC<SettingsModalProps> = ({
  settings,
  proxyConfig,
  diagnostics,
  account,
  syncBusy,
  lastSyncResolution,
  onUpdateSettings,
  onApplyIdentitySettings,
  onProxyUpdated,
  onRunSync,
  onPullAccountSettings,
  onResetAllSettings,
  onClearHistory,
  onPanicWipe,
  onOpenSyncModal,
  onOpenQrSyncModal,
  onOpenWorkspace,
  onClose,
}) => {
  const [section, setSection] = useState<SettingsSectionId>('general');
  const [isolatedProfiles, setIsolatedProfiles] = useState<IsolatedProfile[]>([]);

  const [profileSec, setProfileSec] = useState<ProfileSecuritySettings | null>(null);
  const [vtInput, setVtInput] = useState('');
  const [vtSavedMsg, setVtSavedMsg] = useState<string | null>(null);
  const [scans, setScans] = useState<DownloadScanRecord[]>([]);

  const [proxyMode, setProxyMode] = useState<ProxyMode>(proxyConfig.mode);
  const [proxyHost, setProxyHost] = useState(proxyConfig.host);
  const [proxyPort, setProxyPort] = useState(proxyConfig.port > 0 ? String(proxyConfig.port) : '');
  const [proxyBypass, setProxyBypass] = useState(proxyConfig.bypassList || 'localhost,127.0.0.1');
  const [proxyUsername, setProxyUsername] = useState(proxyConfig.username);
  const [proxyPassword, setProxyPassword] = useState('');
  const [proxyStatusMsg, setProxyStatusMsg] = useState<string | null>(null);
  const [proxyBusy, setProxyBusy] = useState(false);
  const [networkTest, setNetworkTest] = useState<NetworkTestResult | null>(null);

  const [exportPassphrase, setExportPassphrase] = useState('');
  const [exportBusy, setExportBusy] = useState(false);
  const [exportStatus, setExportStatus] = useState<string | null>(null);
  const [exportError, setExportError] = useState<string | null>(null);
  const [showBackupHistory, setShowBackupHistory] = useState(false);

  const [feedPromptFeedback, setFeedPromptFeedback] = useState<string | null>(null);
  const [confirmResetOpen, setConfirmResetOpen] = useState(false);
  const [isDefaultBrowser, setIsDefaultBrowser] = useState(false);
  const [defaultBrowserBusy, setDefaultBrowserBusy] = useState(false);
  const [notifBusy, setNotifBusy] = useState(false);
  const [notifStatus, setNotifStatus] = useState<string>(() =>
    typeof Notification !== 'undefined' ? Notification.permission : 'default'
  );

  useEffect(() => {
    let active = true;
    window.electronAPI?.getDefaultBrowserStatus?.().then((res) => {
      if (active && res) setIsDefaultBrowser(Boolean(res.isDefault));
    });
    window.electronAPI?.getNotificationStatus?.().then((res) => {
      if (active && res) setNotifStatus(res.permission);
    });
    window.electronAPI?.listIsolatedProfiles?.().then((list) => {
      if (active && Array.isArray(list)) setIsolatedProfiles(list);
    });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    setProxyMode(proxyConfig.mode);
    setProxyHost(proxyConfig.host);
    setProxyPort(proxyConfig.port > 0 ? String(proxyConfig.port) : '');
    setProxyBypass(proxyConfig.bypassList || 'localhost,127.0.0.1');
    setProxyUsername(proxyConfig.username);
  }, [proxyConfig]);

  useEffect(() => {
    let active = true;
    void Promise.all([
      window.silentSecurity?.getProfileConfig('default'),
      window.silentSecurity?.listDownloadScans('default', 10),
    ]).then(([sec, scanList]) => {
      if (!active) return;
      if (sec) setProfileSec(sec);
      if (Array.isArray(scanList)) setScans(scanList);
    });
    return () => {
      active = false;
    };
  }, []);

  const handleSaveVtKey = async (e: React.FormEvent): Promise<void> => {
    e.preventDefault();
    if (!window.silentSecurity) return;
    const saved = await window.silentSecurity.saveVtApiKey('default', vtInput);
    setProfileSec(saved);
    setVtInput('');
    setVtSavedMsg(saved.hasVtApiKey ? 'Encrypted VirusTotal API key saved.' : 'VirusTotal key cleared.');
  };

  const handleSaveProxy = async (e: React.FormEvent): Promise<void> => {
    e.preventDefault();
    setProxyBusy(true);
    setProxyStatusMsg(null);
    try {
      const parsedPort = Number.parseInt(proxyPort, 10);
      const updated = await window.electronAPI.updateProxyConfig({
        mode: proxyMode,
        host: proxyHost,
        port: Number.isFinite(parsedPort) ? parsedPort : 0,
        bypassList: proxyBypass,
        username: proxyUsername,
        password: proxyPassword || undefined,
      });
      onProxyUpdated(updated);
      setProxyPassword('');
      setProxyStatusMsg(
        updated.mode === 'direct'
          ? 'Switched to Direct routing (bypassing system proxy).'
          : updated.mode === 'system'
            ? 'Switched to OS System Proxy routing.'
            : `Applied ${updated.mode.toUpperCase()} proxy (${updated.host}:${updated.port}) across all Chromium partitions.`
      );
    } catch (err) {
      setProxyStatusMsg(err instanceof Error ? err.message : 'Unable to update proxy settings.');
    } finally {
      setProxyBusy(false);
    }
  };

  const handleTestProxy = async (): Promise<void> => {
    setProxyBusy(true);
    setProxyStatusMsg(null);
    try {
      const result = await window.electronAPI.testProxyConnection();
      setNetworkTest(result);
    } catch (err) {
      setProxyStatusMsg(err instanceof Error ? err.message : 'Connection test failed.');
    } finally {
      setProxyBusy(false);
    }
  };

  const handleExportConfiguration = async (e: React.FormEvent): Promise<void> => {
    e.preventDefault();
    setExportError(null);
    setExportStatus(null);

    if (!exportPassphrase || exportPassphrase.length < 4) {
      setExportError('Enter an encryption passphrase (at least 4 characters) before exporting.');
      return;
    }

    setExportBusy(true);
    try {
      const [latestSettings, bookmarks] = await Promise.all([
        window.electronAPI.getSettings(),
        window.electronAPI.listBookmarks(),
      ]);

      const payload = {
        version: 1,
        app: 'Silent Browser Desktop',
        exportedAt: new Date().toISOString(),
        settings: latestSettings ?? settings,
        bookmarks,
      };

      const encryptedJson = await encryptConfig(payload, exportPassphrase);
      const sha256 = await computeSha256Hex(encryptedJson);
      const fileName = `silentbrowser-config-${new Date().toISOString().slice(0, 10)}.json`;
      const blob = new Blob([encryptedJson], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.download = fileName;
      document.body.appendChild(anchor);
      anchor.click();
      document.body.removeChild(anchor);
      URL.revokeObjectURL(url);

      try {
        await window.electronAPI?.recordBackupHistory?.({
          action: 'generated',
          fileName,
          sha256,
          byteSize: blob.size,
          itemCount: bookmarks.length,
          cipher: 'AES-256-GCM',
          source: 'settings-export',
        });
      } catch {
        // Ignore audit persistence failures during export
      }

      setExportPassphrase('');
      setExportStatus(
        `Encrypted configuration exported (${bookmarks.length} bookmark${bookmarks.length === 1 ? '' : 's'}, ${blob.size} bytes · SHA-256 ${sha256.slice(0, 12)}…).`
      );
    } catch (err) {
      setExportError(err instanceof Error ? err.message : 'Failed to export encrypted configuration.');
    } finally {
      setExportBusy(false);
    }
  };

  const handleSetDefaultBrowser = async (): Promise<void> => {
    setDefaultBrowserBusy(true);
    try {
      if (window.electronAPI?.setDefaultBrowser) {
        const res = await window.electronAPI.setDefaultBrowser();
        setIsDefaultBrowser(Boolean(res.isDefault));
      }
    } catch (err) {
      console.warn('Failed to set default browser:', err);
    } finally {
      setDefaultBrowserBusy(false);
    }
  };

  const handleRequestNotifications = async (): Promise<void> => {
    setNotifBusy(true);
    try {
      if (window.electronAPI?.requestNotifications) {
        const res = await window.electronAPI.requestNotifications();
        setNotifStatus(res.permission);
      } else if (typeof Notification !== 'undefined' && Notification.requestPermission) {
        const perm = await Notification.requestPermission();
        setNotifStatus(perm);
      } else {
        setNotifStatus('unsupported');
      }
    } catch (err) {
      console.warn('Failed to request notifications:', err);
    } finally {
      setNotifBusy(false);
    }
  };

  const resolutionLabel =
    lastSyncResolution === 'client_applied'
      ? 'Client Applied (Local Timestamp Won)'
      : lastSyncResolution === 'remote_newer'
        ? 'Remote Newer Applied'
        : lastSyncResolution === 'server_authoritative'
          ? 'Server Authoritative Synced'
          : lastSyncResolution === 'error'
            ? 'Sync Retry Needed'
            : 'Local Only';

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Browser Settings">
      <div className="modal-card settings-modal-card">
        <div className="modal-header">
          <div>
            <h2 style={{ fontSize: 17, fontWeight: 800 }}>Silent Browser Settings</h2>
            <p style={{ fontSize: 12, color: 'var(--muted)' }}>
              Sectioned enterprise preferences · instant local persistence &amp; cross-device account sync.
            </p>
          </div>
          <button type="button" className="icon-btn" aria-label="Close settings" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        <div className="settings-shell">
          <nav className="settings-nav" aria-label="Settings Sections">
            {NAV_ITEMS.map((item) => (
              <button
                key={item.id}
                type="button"
                className={`settings-nav-item ${section === item.id ? 'active' : ''}`}
                onClick={() => setSection(item.id)}
              >
                {item.icon}
                <span>{item.label}</span>
              </button>
            ))}
          </nav>

          <div className="settings-pane">
            {section === 'general' && (
              <>
                <div className="settings-section-card">
                  <div className="settings-section-title">
                    <Sliders size={15} color="var(--brand)" />
                    <span>Theme &amp; Appearance</span>
                  </div>
                  <p style={{ fontSize: 12, color: 'var(--muted)' }}>
                    Choose a surface palette with live preview swatches. Theme updates propagate immediately and sync by millisecond timestamp.
                  </p>
                  <div className="radio-group" role="radiogroup" aria-label="Theme selection">
                    {THEME_OPTIONS.map((opt) => {
                      const selected = normalizeThemePreference(settings.theme) === opt.value;
                      return (
                        <label
                          key={opt.value}
                          className={`radio-card ${selected ? 'selected' : ''}`}
                        >
                          <input
                            type="radio"
                            name="theme-mode"
                            checked={selected}
                            onChange={() => onUpdateSettings({ theme: opt.value })}
                          />
                          <span
                            className="theme-swatch"
                            style={{
                              background: `linear-gradient(135deg, ${opt.swatchBg} 65%, ${opt.swatchAccent} 100%)`,
                            }}
                          />
                          <div>
                            <div>{opt.label}</div>
                            <div style={{ fontSize: 11, color: 'var(--muted)', fontWeight: 500 }}>
                              {opt.subtitle}
                            </div>
                          </div>
                        </label>
                      );
                    })}
                  </div>
                </div>

                <div className="settings-section-card">
                  <div className="settings-section-title">
                    <Globe size={15} color="var(--brand)" />
                    <span>Startup &amp; Search Defaults</span>
                  </div>

                  <div className="setting-row">
                    <div>
                      <div style={{ fontWeight: 700, fontSize: 13 }}>Startup Behavior</div>
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                        Control which surface opens when launching Silent Browser Desktop.
                      </div>
                    </div>
                    <select
                      className="field-select"
                      style={{ width: 215 }}
                      value={settings.startupBehavior ?? 'home'}
                      onChange={(e) =>
                        onUpdateSettings({ startupBehavior: e.target.value as StartupBehavior })
                      }
                    >
                      <option value="home">Silent Search Home (Pinned)</option>
                      <option value="restore_home">Restore Home Dashboard</option>
                      <option value="incognito">Always Open Incognito Session</option>
                    </select>
                  </div>

                  <div className="setting-row">
                    <div>
                      <div style={{ fontWeight: 700, fontSize: 13 }}>Default Search Engine</div>
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                        Applied when submitting queries from the Home Search Launchpad or omnibox.
                      </div>
                    </div>
                    <select
                      className="field-select"
                      style={{ width: 215 }}
                      value={settings.searchEngine}
                      onChange={(e) =>
                        onUpdateSettings({ searchEngine: e.target.value as SearchEngineId })
                      }
                    >
                      {SEARCH_ENGINES.map((eng) => (
                        <option key={eng.id} value={eng.id}>
                          {eng.displayName}
                        </option>
                      ))}
                    </select>
                  </div>

                  <label className="setting-row" style={{ cursor: 'pointer' }}>
                    <div>
                      <div style={{ fontWeight: 700, fontSize: 13 }}>Show Secondary Navigation Toolbar</div>
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                        Pin Back, Forward, Reload, Bookmark, Shield &amp; Hub controls in a second bar during browsing (off by default).
                      </div>
                    </div>
                    <input
                      type="checkbox"
                      aria-label="Show Secondary Navigation Toolbar"
                      checked={Boolean(settings.showSecondaryToolbar)}
                      onChange={(e) => onUpdateSettings({ showSecondaryToolbar: e.target.checked })}
                      style={{ width: 18, height: 18 }}
                    />
                  </label>
                </div>
              </>
            )}

            {section === 'feeds' && (
              <div className="settings-section-card">
                <div className="settings-section-title">
                  <Rss size={15} color="var(--brand)" />
                  <span>Dashboard &amp; Content Feeds (Opt-In Permission)</span>
                </div>
                <p style={{ fontSize: 12, color: 'var(--muted)' }}>
                  Fetch curated tech news and trending repositories on the Home dashboard. Kept off by default so no background feed calls happen until permitted.
                </p>

                <label className="setting-row" style={{ cursor: 'pointer' }}>
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13 }}>Enable Live Tech &amp; GitHub Feed</div>
                    <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                      {settings.newsFeedEnabled
                        ? 'Permitted — Tech News, Trending GitHub, and Web Highlights load on Home.'
                        : 'Hidden — zero background news fetches or auto-refresh timers running.'}
                    </div>
                  </div>
                  <input
                    type="checkbox"
                    checked={Boolean(settings.newsFeedEnabled)}
                    onChange={(e) =>
                      onUpdateSettings({
                        newsFeedEnabled: e.target.checked,
                        newsPromptDismissed: e.target.checked ? false : settings.newsPromptDismissed,
                        newsFeedUpdatedAt: Date.now(),
                      })
                    }
                    style={{ width: 18, height: 18 }}
                  />
                </label>

                <div className="setting-row">
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13 }}>Feed Refresh Interval</div>
                    <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                      Periodic background sync cadence when Live Feed permission is enabled.
                    </div>
                  </div>
                  <select
                    className="field-select"
                    style={{ width: 185 }}
                    value={settings.newsFeedRefreshMinutes ?? 5}
                    onChange={(e) =>
                      onUpdateSettings({ newsFeedRefreshMinutes: Number(e.target.value) })
                    }
                  >
                    <option value={0}>Manual Only (0 min)</option>
                    <option value={5}>Every 5 Minutes</option>
                    <option value={15}>Every 15 Minutes</option>
                    <option value={30}>Every 30 Minutes</option>
                    <option value={60}>Every 60 Minutes</option>
                  </select>
                </div>

                <div className="setting-row">
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13 }}>Dashboard Permission Banner</div>
                    <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                      Restore the “Enable Live Tech &amp; GitHub Feed?” opt-in banner if you previously selected Keep Hidden.
                    </div>
                  </div>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => {
                      onUpdateSettings({ newsPromptDismissed: false });
                      setFeedPromptFeedback('Permission prompt restored on Home dashboard.');
                    }}
                  >
                    Reset Permission Prompt
                  </button>
                </div>
                {feedPromptFeedback && (
                  <span style={{ fontSize: 11, color: 'var(--brand)', fontWeight: 600 }}>
                    {feedPromptFeedback}
                  </span>
                )}

                <label className="setting-row" style={{ cursor: 'pointer' }}>
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13 }}>Quick Panic Wipe Bar on Home</div>
                    <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                      {settings.showHomePanicWipe
                        ? 'Visible on Start Browsing Home.'
                        : 'Hidden from Home (Panic Wipe remains active inside Privacy & Active Tabs).'}
                    </div>
                  </div>
                  <input
                    type="checkbox"
                    checked={Boolean(settings.showHomePanicWipe)}
                    onChange={(e) => onUpdateSettings({ showHomePanicWipe: e.target.checked })}
                    style={{ width: 18, height: 18 }}
                  />
                </label>

                <label className="setting-row" style={{ cursor: 'pointer' }}>
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13 }}>Recent History Strip on Home</div>
                    <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                      {settings.showHomeHistory
                        ? 'Recent Searches strip is displayed below the Start Browsing bar.'
                        : 'Hidden from Home for a clean, distraction-free search launchpad.'}
                    </div>
                  </div>
                  <input
                    type="checkbox"
                    checked={Boolean(settings.showHomeHistory)}
                    onChange={(e) => onUpdateSettings({ showHomeHistory: e.target.checked })}
                    style={{ width: 18, height: 18 }}
                  />
                </label>
              </div>
            )}

            {section === 'privacy' && (
              <>
                <div className="settings-section-card" data-testid="settings_identity_profiles_card">
                  <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8, flexWrap: 'wrap' }}>
                    <div className="settings-section-title">
                      <Layers size={15} color="var(--brand)" />
                      <span>Privacy &amp; Identity Profiles</span>
                    </div>
                    {onOpenWorkspace && (
                      <button
                        type="button"
                        className="btn btn-secondary"
                        style={{ height: 30, padding: '0 10px', fontSize: 11 }}
                        onClick={onOpenWorkspace}
                      >
                        Manage Profiles
                      </button>
                    )}
                  </div>
                  <p style={{ fontSize: 12, color: 'var(--muted)' }}>
                    Select the active isolated identity container and device emulation mode applied immediately to active and new tabs.
                  </p>

                  <div>
                    <div style={{ fontWeight: 700, fontSize: 12, marginBottom: 8 }}>Active Identity Profile</div>
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
                      {(isolatedProfiles.length > 0
                        ? isolatedProfiles
                        : [{ id: 'default', name: 'Primary Isolated Identity' } as IsolatedProfile]
                      ).map((profile) => {
                        const selected = (settings.activeProfileId || 'default') === profile.id;
                        return (
                          <button
                            key={profile.id}
                            type="button"
                            className={`btn ${selected ? 'btn-primary' : 'btn-secondary'}`}
                            style={{ height: 34, padding: '0 12px', fontSize: 12 }}
                            onClick={() => {
                              if (onApplyIdentitySettings) {
                                void onApplyIdentitySettings({ profileId: profile.id });
                              } else {
                                onUpdateSettings({ activeProfileId: profile.id });
                              }
                            }}
                          >
                            {profile.name}
                          </button>
                        );
                      })}
                    </div>
                  </div>

                  <div>
                    <div style={{ fontWeight: 700, fontSize: 12, marginBottom: 8 }}>
                      Device / User-Agent Emulation (Active &amp; New Tabs)
                    </div>
                    <div className="device-switcher-pill" role="group" aria-label="Default Device Emulation Mode">
                      <button
                        type="button"
                        className={`device-switch-btn ${settings.defaultDeviceMode === 'mobile_android' ? 'active' : ''}`}
                        onClick={() => {
                          if (onApplyIdentitySettings) {
                            void onApplyIdentitySettings({ deviceMode: 'mobile_android' });
                          } else {
                            onUpdateSettings({ defaultDeviceMode: 'mobile_android' });
                          }
                        }}
                      >
                        <Smartphone size={13} />
                        <span>Android</span>
                      </button>
                      <button
                        type="button"
                        className={`device-switch-btn ${settings.defaultDeviceMode === 'mobile_ios' ? 'active' : ''}`}
                        onClick={() => {
                          if (onApplyIdentitySettings) {
                            void onApplyIdentitySettings({ deviceMode: 'mobile_ios' });
                          } else {
                            onUpdateSettings({ defaultDeviceMode: 'mobile_ios' });
                          }
                        }}
                      >
                        <Smartphone size={13} />
                        <span>iPhone / iOS</span>
                      </button>
                      <button
                        type="button"
                        className={`device-switch-btn ${
                          !settings.defaultDeviceMode ||
                          settings.defaultDeviceMode === 'desktop_windows' ||
                          settings.defaultDeviceMode === 'desktop_macos' ||
                          settings.defaultDeviceMode === 'desktop_linux'
                            ? 'active'
                            : ''
                        }`}
                        onClick={() => {
                          if (onApplyIdentitySettings) {
                            void onApplyIdentitySettings({ deviceMode: 'desktop_windows' });
                          } else {
                            onUpdateSettings({ defaultDeviceMode: 'desktop_windows' });
                          }
                        }}
                      >
                        <Monitor size={13} />
                        <span>Desktop</span>
                      </button>
                    </div>
                  </div>
                </div>

                <div className="settings-section-card">
                  <div className="settings-section-title">
                    <ShieldCheck size={15} color="var(--brand)" />
                    <span>Privacy &amp; Shield Controls</span>
                  </div>
                  {[
                    {
                      key: 'adblockEnabled' as const,
                      title: 'EasyList / EasyPrivacy Ad & Tracker Shield',
                      desc: 'Blocks ads, behavioral trackers, cosmetic ad elements, and strips UTM/fbclid/gclid parameters.',
                    },
                    {
                      key: 'antiScamEnabled' as const,
                      title: 'Anti-Scam & Punycode Protection',
                      desc: 'Blocks suspicious lookalike xn-- domains and common credential phishing routes.',
                    },
                    {
                      key: 'dntEnabled' as const,
                      title: 'Send DNT: 1 & Sec-GPC: 1 Headers',
                      desc: 'Appends Do Not Track and Global Privacy Control signals on outbound HTTP requests.',
                    },
                    {
                      key: 'httpsEverywhere' as const,
                      title: 'Upgrade HTTP Requests to HTTPS',
                      desc: 'Redirects unencrypted public HTTP traffic to HTTPS automatically.',
                    },
                    {
                      key: 'fingerprintShield' as const,
                      title: 'Canvas & Audio Fingerprint Shield',
                      desc: 'Randomizes device entropy signals to mitigate cross-site tracking.',
                    },
                    {
                      key: 'alwaysIncognito' as const,
                      title: 'Always Open New Tabs in Incognito',
                      desc: 'New tabs use ephemeral in-memory session storage and omit local history.',
                    },
                    {
                      key: 'autoPurgeOnExit' as const,
                      title: 'Auto-Purge Session on Exit',
                      desc: 'Clears persistent web storage and local SQLite history before application quit.',
                    },
                  ].map((item) => (
                    <label key={item.key} className="setting-row" style={{ cursor: 'pointer' }}>
                      <div>
                        <div style={{ fontWeight: 700, fontSize: 13 }}>{item.title}</div>
                        <div style={{ fontSize: 12, color: 'var(--muted)' }}>{item.desc}</div>
                      </div>
                      <input
                        type="checkbox"
                        checked={Boolean(settings[item.key])}
                        onChange={(e) => onUpdateSettings({ [item.key]: e.target.checked })}
                        style={{ width: 18, height: 18 }}
                      />
                    </label>
                  ))}
                </div>

                {/* Session & History Purge Actions */}
                <div className="settings-section-card">
                  <div className="settings-section-title">
                    <Flame size={15} color="var(--danger)" />
                    <span>Session Clear, History Purge &amp; Panic Wipe</span>
                  </div>
                  <p style={{ fontSize: 12, color: 'var(--muted)' }}>
                    Panic Wipe and History controls stay accessible here even when hidden from the Start Browsing Home screen.
                  </p>
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10 }}>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      onClick={() => onClearHistory?.()}
                    >
                      <Trash2 size={14} />
                      <span>Clear Browsing History</span>
                    </button>
                    <button
                      type="button"
                      className="btn btn-danger"
                      onClick={() => onPanicWipe?.()}
                    >
                      <Flame size={14} />
                      <span>Trigger Panic Wipe Now</span>
                    </button>
                  </div>
                </div>

                {/* Auto-Lock Vault */}
                <div className="settings-section-card">
                  <div className="settings-section-title">
                    <KeyRound size={15} color="var(--brand)" />
                    <span>Auto-Lock Vault (Inactivity Protection)</span>
                  </div>
                  <label className="setting-row" style={{ cursor: 'pointer' }}>
                    <div style={{ fontWeight: 600, fontSize: 13 }}>Enable Auto-Lock Vault</div>
                    <input
                      type="checkbox"
                      checked={settings.autoLockVaultEnabled}
                      onChange={(e) => onUpdateSettings({ autoLockVaultEnabled: e.target.checked })}
                      style={{ width: 18, height: 18 }}
                    />
                  </label>
                  {settings.autoLockVaultEnabled && (
                    <div className="setting-row">
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>Inactivity Timeout Period</div>
                      <select
                        className="field-select"
                        style={{ width: 160 }}
                        value={settings.autoLockVaultMinutes}
                        onChange={(e) => onUpdateSettings({ autoLockVaultMinutes: Number(e.target.value) })}
                      >
                        <option value={1}>1 Minute</option>
                        <option value={5}>5 Minutes</option>
                        <option value={15}>15 Minutes</option>
                        <option value={30}>30 Minutes</option>
                        <option value={60}>60 Minutes</option>
                      </select>
                    </div>
                  )}
                </div>

                {/* SHA-256 Download Quarantine */}
                <div className="settings-section-card">
                  <div className="settings-section-title">
                    <ShieldCheck size={15} color="var(--brand)" />
                    <span>SHA-256 Download Quarantine Scanner (VirusTotal + MalwareBazaar)</span>
                  </div>
                  <p style={{ fontSize: 12, color: 'var(--muted)' }}>
                    Every downloaded file is hashed locally via SHA-256 and checked against Abuse.ch MalwareBazaar automatically.
                  </p>
                  <form onSubmit={(e) => void handleSaveVtKey(e)} style={{ display: 'flex', gap: 8 }}>
                    <input
                      type="password"
                      className="field-input"
                      value={vtInput}
                      onChange={(e) => setVtInput(e.target.value)}
                      placeholder={
                        profileSec?.hasVtApiKey
                          ? `Configured (${profileSec.vtApiKey}) — enter new key or leave blank to clear`
                          : 'Optional VirusTotal API v3 Key'
                      }
                    />
                    <button type="submit" className="btn btn-secondary" style={{ whiteSpace: 'nowrap' }}>
                      Save Key
                    </button>
                  </form>
                  {vtSavedMsg && (
                    <span style={{ fontSize: 11, color: 'var(--brand)', fontWeight: 600 }}>
                      {vtSavedMsg}
                    </span>
                  )}
                  {scans.length > 0 && (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                      <strong style={{ fontSize: 11, color: 'var(--muted)' }}>Recent Download Scans</strong>
                      {scans.map((scan) => (
                        <div key={scan.id} className="list-item-row" style={{ fontSize: 11 }}>
                          <div style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                            <strong>{scan.filename}</strong> · <code>{scan.sha256.slice(0, 12)}…</code>
                          </div>
                          <span
                            className="badge-pill"
                            style={{
                              marginBottom: 0,
                              color: scan.verdict === 'malicious' ? 'var(--danger)' : undefined,
                              background: scan.verdict === 'malicious' ? 'var(--danger-soft)' : undefined,
                              borderColor: scan.verdict === 'malicious' ? 'var(--danger)' : undefined,
                            }}
                          >
                            {scan.verdict.toUpperCase()}
                          </span>
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                {/* Configuration Portability Export */}
                <div className="settings-section-card">
                  <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8, flexWrap: 'wrap' }}>
                    <div className="settings-section-title">
                      <KeyRound size={15} color="var(--brand)" />
                      <span>Configuration Portability (AES-256-GCM Encrypted Export)</span>
                    </div>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      style={{ height: 30, padding: '0 10px', fontSize: 11 }}
                      onClick={() => setShowBackupHistory(true)}
                    >
                      <History size={13} />
                      <span>Backup History</span>
                    </button>
                  </div>
                  <form onSubmit={(e) => void handleExportConfiguration(e)} style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                    <input
                      type="password"
                      className="field-input"
                      style={{ flex: 1, minWidth: 200 }}
                      placeholder="Enter encryption passphrase (min 4 characters)"
                      aria-label="Configuration export passphrase"
                      value={exportPassphrase}
                      onChange={(e) => setExportPassphrase(e.target.value)}
                    />
                    <button
                      type="submit"
                      className="btn btn-primary"
                      disabled={exportBusy}
                      style={{ whiteSpace: 'nowrap', display: 'inline-flex', alignItems: 'center', gap: 6 }}
                    >
                      <Download size={14} />
                      <span>{exportBusy ? 'Encrypting…' : 'Export Configuration'}</span>
                    </button>
                  </form>
                  {exportStatus && (
                    <span style={{ fontSize: 11, color: 'var(--brand)', fontWeight: 600 }}>{exportStatus}</span>
                  )}
                  {exportError && (
                    <span style={{ fontSize: 11, color: 'var(--danger)', fontWeight: 600 }}>{exportError}</span>
                  )}
                </div>

                {/* IP & Proxy Routing */}
                <div className="settings-section-card">
                  <div className="settings-section-title">
                    <Globe size={15} color="var(--brand)" />
                    <span>IP &amp; Proxy Routing (Real Chromium Session Proxy)</span>
                  </div>
                  <form onSubmit={(e) => void handleSaveProxy(e)} style={{ display: 'grid', gap: 8 }}>
                    <div style={{ display: 'grid', gridTemplateColumns: '1fr 1.2fr 0.7fr', gap: 8 }}>
                      <select
                        className="field-select"
                        aria-label="Proxy mode"
                        value={proxyMode}
                        onChange={(e) => setProxyMode(e.target.value as ProxyMode)}
                      >
                        <option value="direct">Direct (No Proxy)</option>
                        <option value="system">System Proxy</option>
                        <option value="http">HTTP Proxy</option>
                        <option value="https">HTTPS Proxy</option>
                        <option value="socks5">SOCKS5 Proxy</option>
                      </select>
                      <input
                        type="text"
                        className="field-input"
                        placeholder="Proxy Host (e.g. 127.0.0.1)"
                        value={proxyHost}
                        disabled={proxyMode === 'direct' || proxyMode === 'system'}
                        onChange={(e) => setProxyHost(e.target.value)}
                      />
                      <input
                        type="number"
                        className="field-input"
                        placeholder="Port"
                        min={1}
                        max={65535}
                        value={proxyPort}
                        disabled={proxyMode === 'direct' || proxyMode === 'system'}
                        onChange={(e) => setProxyPort(e.target.value)}
                      />
                    </div>
                    {proxyMode !== 'direct' && proxyMode !== 'system' && (
                      <>
                        <input
                          type="text"
                          className="field-input"
                          placeholder="Bypass list (comma separated, e.g. localhost,127.0.0.1)"
                          value={proxyBypass}
                          onChange={(e) => setProxyBypass(e.target.value)}
                        />
                        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
                          <input
                            type="text"
                            className="field-input"
                            placeholder="Optional Proxy Username"
                            value={proxyUsername}
                            onChange={(e) => setProxyUsername(e.target.value)}
                          />
                          <input
                            type="password"
                            className="field-input"
                            placeholder={proxyConfig.hasPassword ? 'Password saved (enter to replace)' : 'Optional Proxy Password'}
                            value={proxyPassword}
                            onChange={(e) => setProxyPassword(e.target.value)}
                          />
                        </div>
                      </>
                    )}
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
                      <button type="submit" className="btn btn-primary" disabled={proxyBusy}>
                        Save &amp; Apply Proxy
                      </button>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        disabled={proxyBusy}
                        onClick={() => void handleTestProxy()}
                      >
                        {proxyBusy ? 'Testing…' : 'Test IP & Proxy Connection'}
                      </button>
                    </div>
                  </form>
                  {proxyStatusMsg && (
                    <span style={{ fontSize: 11, color: 'var(--brand)', fontWeight: 600 }}>{proxyStatusMsg}</span>
                  )}
                  {networkTest && (
                    <div
                      style={{
                        padding: 10,
                        borderRadius: 10,
                        border: '1px solid var(--border)',
                        background: 'var(--surface-elevated)',
                        fontSize: 11,
                        display: 'grid',
                        gap: 4,
                      }}
                    >
                      <strong style={{ color: networkTest.ok ? 'var(--brand)' : 'var(--danger)' }}>
                        {networkTest.ok ? 'Live Network Diagnostic Verified' : `Connection Failed: ${networkTest.error ?? 'Unknown error'}`}
                      </strong>
                      <span>Routing: {networkTest.proxyRuleSummary}</span>
                      <span>Detected Exit IP: {networkTest.detectedIp}</span>
                    </div>
                  )}
                </div>
              </>
            )}

            {section === 'sync' && (
              <div className="settings-section-card">
                <div className="settings-section-title">
                  <Cloud size={15} color="var(--brand)" />
                  <span>Account &amp; Cross-Device Sync</span>
                </div>

                <div className="setting-row">
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13 }}>
                      {account.isSignedIn ? `Signed in as ${account.email ?? 'Silent Sync User'}` : 'Not Signed In'}
                    </div>
                    <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                      {account.lastSyncedAt
                        ? `Last synced: ${new Date(account.lastSyncedAt).toLocaleString()}`
                        : 'Sign in to sync Theme, Live Feed opt-in preference, bookmarks & history across Desktop, Web, and Android.'}
                    </div>
                  </div>
                  <span className={`badge-pill sync-status-indicator ${syncBusy ? 'sync-pill-pulsing' : ''}`} style={{ marginBottom: 0 }}>
                    {syncBusy
                      ? 'Syncing…'
                      : account.isSignedIn
                      ? account.twoFactorEnabled === false
                        ? '2FA Optional'
                        : '2FA Session Active'
                      : 'Local Only'}
                  </span>
                </div>

                <div className="setting-row">
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13 }}>Conflict Resolution Status</div>
                    <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                      Millisecond timestamp priority across Web, Windows Desktop &amp; Android (`theme_updated_at` / `news_feed_updated_at`).
                    </div>
                  </div>
                  <span className={`badge-pill sync-status-indicator ${syncBusy ? 'sync-pill-pulsing' : ''}`} style={{ marginBottom: 0 }}>
                    {syncBusy ? 'Syncing…' : resolutionLabel}
                  </span>
                </div>

                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  {account.isSignedIn ? (
                    <>
                      <button
                        type="button"
                        className="btn btn-primary"
                        disabled={syncBusy}
                        onClick={onRunSync}
                      >
                        <RefreshCw size={14} />
                        <span>{syncBusy ? 'Syncing…' : 'Sync Now'}</span>
                      </button>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        disabled={syncBusy}
                        onClick={onPullAccountSettings}
                      >
                        Pull Cloud Settings
                      </button>
                      <button type="button" className="btn btn-secondary" onClick={onOpenSyncModal}>
                        Manage Sync &amp; Conflicts
                      </button>
                    </>
                  ) : (
                    <button type="button" className="btn btn-primary" onClick={onOpenSyncModal}>
                      Sign In / Create Sync Account
                    </button>
                  )}
                  {onOpenQrSyncModal && (
                    <button
                      type="button"
                      className="btn btn-secondary"
                      data-testid="settings_open_qr_sync_btn"
                      onClick={onOpenQrSyncModal}
                    >
                      <QrCode size={14} />
                      <span>Pair Mobile Device (QR Sync)</span>
                    </button>
                  )}
                </div>
              </div>
            )}

            {section === 'system' && (
              <>
                <div className="settings-section-card">
                  <div className="settings-section-title">
                    <Bell size={15} color="var(--brand)" />
                    <span>System Permissions &amp; Browser Handlers</span>
                  </div>

                  <div className="setting-row">
                    <div>
                      <div style={{ fontWeight: 700, fontSize: 13 }}>Default Browser App</div>
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                        Open web links and HTTP/HTTPS URLs directly in Silent Browser.
                      </div>
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                      <span
                        className="badge-pill"
                        style={{
                          marginBottom: 0,
                          backgroundColor: isDefaultBrowser ? 'rgba(22, 163, 74, 0.12)' : 'rgba(217, 119, 6, 0.12)',
                          color: isDefaultBrowser ? '#16A34A' : '#D97706',
                          borderColor: isDefaultBrowser ? 'rgba(22, 163, 74, 0.3)' : 'rgba(217, 119, 6, 0.3)',
                          fontWeight: 700,
                        }}
                      >
                        {isDefaultBrowser ? 'Default' : 'Not Default'}
                      </span>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        data-testid="settings_set_default_browser_btn"
                        disabled={defaultBrowserBusy || isDefaultBrowser}
                        onClick={() => void handleSetDefaultBrowser()}
                      >
                        {isDefaultBrowser ? 'Default Set' : defaultBrowserBusy ? 'Opening…' : 'Set Default'}
                      </button>
                    </div>
                  </div>

                  <div className="setting-row">
                    <div>
                      <div style={{ fontWeight: 700, fontSize: 13 }}>System Notifications</div>
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                        Receive real-time download completions, security threats, and sync alerts.
                      </div>
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                      <span
                        className="badge-pill"
                        style={{
                          marginBottom: 0,
                          backgroundColor: notifStatus === 'granted' ? 'rgba(22, 163, 74, 0.12)' : 'rgba(217, 119, 6, 0.12)',
                          color: notifStatus === 'granted' ? '#16A34A' : '#D97706',
                          borderColor: notifStatus === 'granted' ? 'rgba(22, 163, 74, 0.3)' : 'rgba(217, 119, 6, 0.3)',
                          fontWeight: 700,
                        }}
                      >
                        {notifStatus === 'granted' ? 'Enabled' : 'Disabled'}
                      </span>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        data-testid="settings_notifications_action_btn"
                        disabled={notifBusy}
                        onClick={() => void handleRequestNotifications()}
                      >
                        {notifStatus === 'granted' ? 'Manage' : notifBusy ? 'Requesting…' : 'Allow'}
                      </button>
                    </div>
                  </div>

                  <div className="setting-row">
                    <div>
                      <div style={{ fontWeight: 700, fontSize: 13 }}>Search Engine &amp; Startup Protocol</div>
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                        Active engine: <strong>{settings.searchEngine}</strong> · Startup:{' '}
                        <strong>{settings.startupBehavior ?? 'home'}</strong>
                      </div>
                    </div>
                    <span className="badge-pill" style={{ marginBottom: 0 }}>
                      Ready
                    </span>
                  </div>
                </div>

                <div className="settings-section-card">
                  <div className="settings-section-title">
                    <Info size={15} color="var(--brand)" />
                    <span>About &amp; Diagnostics (v0.8.0)</span>
                  </div>
                  <div style={{ fontSize: 12, color: 'var(--muted)', display: 'grid', gap: 4 }}>
                    <span>
                      <strong>Silent Browser Desktop</strong> · Release v0.8.0
                      {diagnostics ? ` (Build ${diagnostics.appVersion} · Electron ${diagnostics.electronVersion} · ${diagnostics.platform}/${diagnostics.arch})` : ''}
                    </span>
                    {diagnostics && (
                      <>
                        <span>UserData: {diagnostics.userDataPath}</span>
                        <span>SQLite DB: {diagnostics.dbFilePath}</span>
                        <span>Main Log: {diagnostics.logFilePath}</span>
                      </>
                    )}
                  </div>
                </div>

                <div
                  className="settings-section-card"
                  style={{ borderColor: 'var(--danger)' }}
                >
                  <div className="settings-section-title" style={{ color: 'var(--danger)' }}>
                    <RotateCcw size={15} />
                    <span>Reset All Settings to Default</span>
                  </div>
                  <p style={{ fontSize: 12, color: 'var(--muted)' }}>
                    Restores theme (White), default search engine (Silent Multi-Engine), privacy shields, and resets Home History / Panic Wipe strips &amp; Live Tech &amp; GitHub Feed back to hidden. Bookmarks and Vault entries are preserved.
                  </p>
                  {!confirmResetOpen ? (
                    <div>
                      <button
                        type="button"
                        className="btn btn-danger"
                        onClick={() => setConfirmResetOpen(true)}
                      >
                        Reset All Settings to Default
                      </button>
                    </div>
                  ) : (
                    <div
                      style={{
                        padding: 12,
                        borderRadius: 10,
                        border: '1px solid var(--danger)',
                        background: 'var(--danger-soft)',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: 10,
                        flexWrap: 'wrap',
                      }}
                    >
                      <span style={{ fontSize: 12, fontWeight: 700, color: 'var(--danger)' }}>
                        Confirm resetting all browser preferences to factory defaults?
                      </span>
                      <div style={{ display: 'flex', gap: 8 }}>
                        <button
                          type="button"
                          className="btn btn-secondary"
                          onClick={() => setConfirmResetOpen(false)}
                        >
                          Cancel
                        </button>
                        <button
                          type="button"
                          className="btn btn-danger"
                          onClick={() => {
                            setConfirmResetOpen(false);
                            onResetAllSettings();
                          }}
                        >
                          Confirm Reset
                        </button>
                      </div>
                    </div>
                  )}
                </div>
              </>
            )}
          </div>
        </div>
      </div>

      {showBackupHistory && (
        <BackupHistoryModal onClose={() => setShowBackupHistory(false)} />
      )}
    </div>
  );
};

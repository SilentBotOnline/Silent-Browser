import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  Bookmark,
  Cloud,
  Flame,
  Home,
  Layers,
  Lock,
  MoreVertical,
  Plus,
  QrCode,
  RotateCw,
  Search,
  Settings,
  Shield,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import {
  AdblockStats,
  BrowserTabState,
  SearchEngineId,
  ShieldStats,
} from '../../shared/types';

interface AddressBarProps {
  activeTab: BrowserTabState | undefined;
  tabs?: BrowserTabState[];
  activeTabId?: string;
  searchEngine: SearchEngineId;
  dntEnabled?: boolean;
  showSecondaryToolbar?: boolean;
  shieldStats: ShieldStats;
  conflictCount: number;
  showPanicButton?: boolean;
  onGoBack: () => void;
  onGoForward: () => void;
  onReload: () => void;
  onGoHome: () => void;
  onNavigate: (input: string) => void;
  onBookmarkCurrent: () => void;
  onSelectTab?: (tabId: string) => void;
  onNewTab?: (incognito: boolean) => void;
  onOpenWorkspace: () => void;
  onOpenVault: () => void;
  onOpenSync: () => void;
  onOpenQrSync?: () => void;
  onOpenSettings: () => void;
  onPanicWipe: () => void;
  onDropdownVisibilityChange?: (visible: boolean) => void;
}

export const AddressBar: React.FC<AddressBarProps> = ({
  activeTab,
  tabs = [],
  activeTabId = '',
  searchEngine,
  dntEnabled = true,
  showSecondaryToolbar = false,
  shieldStats,
  conflictCount,
  showPanicButton = true,
  onGoBack,
  onGoForward,
  onReload,
  onGoHome,
  onNavigate,
  onBookmarkCurrent,
  onSelectTab,
  onNewTab,
  onOpenWorkspace,
  onOpenVault,
  onOpenSync,
  onOpenQrSync,
  onOpenSettings,
  onPanicWipe,
  onDropdownVisibilityChange,
}) => {
  const [addressInput, setAddressInput] = useState(activeTab?.url ?? 'silent://home');
  const [isFocused, setIsFocused] = useState(false);
  const [suggestions, setSuggestions] = useState<string[]>([]);
  const [highlightedIdx, setHighlightedIdx] = useState(-1);
  const [showShieldPopover, setShowShieldPopover] = useState(false);
  const [showTabsPopover, setShowTabsPopover] = useState(false);
  const [showCommandMenu, setShowCommandMenu] = useState(false);
  const [adblockStats, setAdblockStats] = useState<AdblockStats>({
    profileId: 'default',
    enabled: true,
    engineLoaded: false,
    blockedCount: 0,
    lastBlockedUrl: null,
  });
  const [togglingShield, setTogglingShield] = useState(false);

  const requestSeqRef = useRef(0);
  const barRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    setAddressInput(activeTab?.isHome ? '' : activeTab?.url ?? '');
    setSuggestions([]);
    setHighlightedIdx(-1);
  }, [activeTab?.id, activeTab?.url, activeTab?.isHome]);

  useEffect(() => {
    let active = true;
    void window.silentSecurity?.getAdblockStats('default').then((stats) => {
      if (active && stats) {
        setAdblockStats(stats);
      }
    });
    const unsubStats = window.silentSecurity?.onAdblockStats((stats) => {
      if (stats.profileId === 'default') {
        setAdblockStats(stats);
      }
    });
    return () => {
      active = false;
      unsubStats?.();
    };
  }, []);

  const showDropdown = isFocused && suggestions.length > 0;
  const anyOverlayOpen = showDropdown || showShieldPopover || showTabsPopover || showCommandMenu;

  useEffect(() => {
    onDropdownVisibilityChange?.(anyOverlayOpen);
  }, [anyOverlayOpen, onDropdownVisibilityChange]);

  // 300ms debounced autocomplete suggestion lookup
  useEffect(() => {
    if (!isFocused) {
      setSuggestions([]);
      return;
    }

    const trimmed = addressInput.trim();
    const looksLikeUrl =
      /^https?:\/\//i.test(trimmed) ||
      /^silent:\/\//i.test(trimmed) ||
      (!trimmed.includes(' ') && /^[a-z0-9.-]+\.[a-z]{2,}(\/.*)?$/i.test(trimmed));

    if (trimmed.length < 2 || looksLikeUrl) {
      setSuggestions([]);
      setHighlightedIdx(-1);
      return;
    }

    const currentSeq = ++requestSeqRef.current;
    const timerId = window.setTimeout(() => {
      void window.electronAPI
        .getSearchSuggestions(trimmed, searchEngine)
        .then((items) => {
          if (requestSeqRef.current === currentSeq) {
            setSuggestions(Array.isArray(items) ? items : []);
            setHighlightedIdx(-1);
          }
        })
        .catch(() => {
          if (requestSeqRef.current === currentSeq) {
            setSuggestions([]);
          }
        });
    }, 300);

    return () => {
      window.clearTimeout(timerId);
    };
  }, [addressInput, isFocused, searchEngine]);

  useEffect(() => {
    const handleOutsideClick = (event: MouseEvent): void => {
      if (barRef.current && !barRef.current.contains(event.target as Node)) {
        setIsFocused(false);
        setShowShieldPopover(false);
        setShowTabsPopover(false);
        setShowCommandMenu(false);
      }
    };
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, []);

  const totalNetBlocked =
    adblockStats.blockedCount +
    shieldStats.blockedAds +
    shieldStats.blockedTrackers +
    shieldStats.blockedScams;

  const activeUrl = activeTab?.isHome ? '' : activeTab?.url ?? '';
  const isHttps = /^https:\/\//i.test(activeUrl);
  const isHttp = /^http:\/\//i.test(activeUrl);
  const currentHost = (() => {
    if (!activeUrl) return 'Silent Start Page';
    try {
      return new URL(activeUrl).hostname || activeUrl;
    } catch {
      return activeUrl;
    }
  })();

  const commitNavigation = (value: string): void => {
    const target = value.trim();
    setIsFocused(false);
    setSuggestions([]);
    setHighlightedIdx(-1);
    onNavigate(target);
  };

  const handleSubmit = (e: React.FormEvent): void => {
    e.preventDefault();
    if (highlightedIdx >= 0 && highlightedIdx < suggestions.length) {
      commitNavigation(suggestions[highlightedIdx]);
      return;
    }
    commitNavigation(addressInput);
  };

  const handleKeyDown = (e: React.KeyboardEvent<HTMLInputElement>): void => {
    if (e.key === 'Escape') {
      setIsFocused(false);
      setSuggestions([]);
      setHighlightedIdx(-1);
      setShowShieldPopover(false);
      setShowTabsPopover(false);
      setShowCommandMenu(false);
      return;
    }
    if (!suggestions.length) return;
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      setHighlightedIdx((prev) => (prev + 1) % suggestions.length);
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      setHighlightedIdx((prev) => (prev <= 0 ? suggestions.length - 1 : prev - 1));
    }
  };

  const handleToggleAdblock = async (): Promise<void> => {
    if (togglingShield || !window.silentSecurity) return;
    setTogglingShield(true);
    try {
      const updated = await window.silentSecurity.toggleAdblock('default', !adblockStats.enabled);
      setAdblockStats((prev) => ({
        ...prev,
        enabled: updated.adblockEnabled,
      }));
    } finally {
      setTogglingShield(false);
    }
  };

  const tabCount = Math.max(1, tabs.length);

  return (
    <div ref={barRef} className="address-bar-container">
      {/* Row 1: Single Clean 52px Active Browsing Top Bar */}
      <div className="address-toolbar">
        {/* Left: Privacy Shield / Lock status icon (tapping opens Site Shield & DNT/GPC popover) */}
        <div className="chrome-popover-anchor">
          <button
            type="button"
            className={`icon-btn shield-trigger-btn ${adblockStats.enabled ? 'shield-active' : 'shield-paused'}`}
            title="Site Shield & Privacy Controls"
            aria-label="Site Shield & Privacy Controls"
            aria-expanded={showShieldPopover}
            onClick={() => {
              setShowShieldPopover((prev) => !prev);
              setShowTabsPopover(false);
              setShowCommandMenu(false);
            }}
          >
            {activeTab?.isIncognito ? (
              <ShieldCheck size={17} color="#A855F7" />
            ) : isHttps || adblockStats.enabled ? (
              <ShieldCheck size={17} color="var(--brand)" />
            ) : (
              <ShieldAlert size={17} color="var(--warn)" />
            )}
          </button>

          {showShieldPopover && (
            <div className="chrome-popover-panel shield-popover" role="dialog" aria-label="Site Shield & DNT/GPC Controls">
              <div className="popover-head-row">
                <div>
                  <div className="popover-host-title">{currentHost}</div>
                  <div className="popover-subtext">
                    {activeTab?.isIncognito
                      ? 'Private Incognito Session'
                      : isHttps
                        ? 'TLS HTTPS Encrypted'
                        : isHttp
                          ? 'Unencrypted HTTP'
                          : 'Silent Multi-Engine Start'}
                  </div>
                </div>
                <span className={`popover-status-pill ${adblockStats.enabled ? 'ok' : 'warn'}`}>
                  {adblockStats.enabled ? 'SHIELD ON' : 'PAUSED'}
                </span>
              </div>

              <div className="popover-meta-strip">
                <span>DNT: {dntEnabled ? '1' : 'Off'} • GPC: {dntEnabled ? '1' : 'Off'}</span>
                <span>{totalNetBlocked} blocked</span>
              </div>

              <button
                type="button"
                className="popover-action-row"
                disabled={togglingShield}
                onClick={() => void handleToggleAdblock()}
              >
                <span className="popover-row-left">
                  <Shield size={14} color={adblockStats.enabled ? 'var(--brand)' : 'var(--muted)'} />
                  <span>Ad &amp; Tracker Shield</span>
                </span>
                <strong>{adblockStats.enabled ? 'ON' : 'OFF'}</strong>
              </button>

              <button
                type="button"
                className="popover-action-row"
                onClick={() => {
                  setShowShieldPopover(false);
                  onOpenSettings();
                }}
              >
                <span className="popover-row-left">
                  <Lock size={14} color="var(--cyan)" />
                  <span>Privacy &amp; Shield Settings</span>
                </span>
                <span>Open</span>
              </button>
            </div>
          )}
        </div>

        {/* Center: Clean URL / Search Capsule */}
        <div className={`omnibox-wrapper ${isFocused ? 'omnibox-expanded' : ''}`}>
          <form className="omnibox-form" onSubmit={handleSubmit}>
            <Lock size={13} color={isHttp ? 'var(--warn)' : 'var(--brand)'} />
            <input
              type="text"
              className="omnibox-input"
              value={addressInput}
              onFocus={() => {
                setIsFocused(true);
                setShowShieldPopover(false);
                setShowTabsPopover(false);
                setShowCommandMenu(false);
              }}
              onChange={(e) => {
                setAddressInput(e.target.value);
                if (!isFocused) setIsFocused(true);
              }}
              onKeyDown={handleKeyDown}
              placeholder="Search with Silent Multi-Engine or enter HTTPS URL..."
              aria-label="Address bar"
              aria-autocomplete="list"
              aria-expanded={showDropdown}
            />
            {isFocused && activeTab?.routedEngineName && (
              <span
                className="badge-pill"
                style={{ marginBottom: 0, fontSize: 10, padding: '2px 8px', whiteSpace: 'nowrap' }}
                title={`Silent Multi-Engine routed query to ${activeTab.routedEngineName}`}
              >
                ⚡ {activeTab.routedEngineName}
              </span>
            )}
            {!activeTab?.isHome && (
              <button
                type="button"
                className="icon-btn"
                style={{ width: 28, height: 28 }}
                title="Reload"
                aria-label="Reload"
                onClick={onReload}
              >
                <RotateCw size={13} />
              </button>
            )}
          </form>

          {showDropdown && (
            <ul className="suggestions-dropdown" role="listbox" aria-label="Search suggestions">
              {suggestions.map((suggestion, idx) => (
                <li
                  key={suggestion}
                  role="option"
                  aria-selected={idx === highlightedIdx}
                  className={`suggestion-item ${idx === highlightedIdx ? 'highlighted' : ''}`}
                  onMouseDown={(e) => {
                    e.preventDefault();
                    commitNavigation(suggestion);
                  }}
                >
                  <Search size={13} color="var(--brand)" />
                  <span>{suggestion}</span>
                </li>
              ))}
            </ul>
          )}
        </div>

        {/* Right: Tab Switcher Pill + Overflow Command Menu (⋮) */}
        <div className="nav-cluster">
          <div className="chrome-popover-anchor">
            <button
              type="button"
              className="tab-counter-pill"
              title="Open Tabs Switcher"
              aria-label={`Open tabs (${tabCount})`}
              aria-expanded={showTabsPopover}
              onClick={() => {
                setShowTabsPopover((prev) => !prev);
                setShowShieldPopover(false);
                setShowCommandMenu(false);
              }}
            >
              <span>{tabCount > 99 ? '99' : tabCount}</span>
            </button>

            {showTabsPopover && (
              <div className="chrome-popover-panel tabs-popover" role="dialog" aria-label="Tabs Switcher">
                <div className="popover-quick-grid two-col">
                  <button
                    type="button"
                    className="popover-quick-btn"
                    onClick={() => {
                      setShowTabsPopover(false);
                      onNewTab?.(false);
                    }}
                  >
                    <Plus size={14} />
                    <span>New Tab</span>
                  </button>
                  <button
                    type="button"
                    className="popover-quick-btn"
                    onClick={() => {
                      setShowTabsPopover(false);
                      onNewTab?.(true);
                    }}
                  >
                    <Shield size={14} />
                    <span>Private Tab</span>
                  </button>
                </div>
                <div className="popover-tabs-list">
                  {tabs.map((tab) => (
                    <button
                      key={tab.id}
                      type="button"
                      className={`popover-action-row ${tab.id === activeTabId ? 'active' : ''}`}
                      onClick={() => {
                        setShowTabsPopover(false);
                        onSelectTab?.(tab.id);
                      }}
                    >
                      <span className="popover-row-left" style={{ minWidth: 0 }}>
                        <span className="popover-tab-title">{tab.title || 'Silent Home'}</span>
                      </span>
                      {tab.id === activeTabId && <strong>Active</strong>}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>

          <div className="chrome-popover-anchor">
            <button
              type="button"
              className="icon-btn"
              title="Browser Command Menu"
              aria-label="Browser Command Menu"
              aria-expanded={showCommandMenu}
              onClick={() => {
                setShowCommandMenu((prev) => !prev);
                setShowShieldPopover(false);
                setShowTabsPopover(false);
              }}
            >
              <MoreVertical size={17} />
            </button>

            {showCommandMenu && (
              <div className="chrome-popover-panel command-menu-popover" role="menu" aria-label="Browser Command Menu">
                <div className="popover-quick-grid">
                  <button
                    type="button"
                    className="popover-quick-btn"
                    disabled={!activeTab?.canGoBack}
                    title="Back"
                    aria-label="Back"
                    onClick={() => {
                      setShowCommandMenu(false);
                      onGoBack();
                    }}
                  >
                    <ArrowLeft size={14} />
                    <span>Back</span>
                  </button>
                  <button
                    type="button"
                    className="popover-quick-btn"
                    disabled={!activeTab?.canGoForward}
                    title="Forward"
                    aria-label="Forward"
                    onClick={() => {
                      setShowCommandMenu(false);
                      onGoForward();
                    }}
                  >
                    <ArrowRight size={14} />
                    <span>Forward</span>
                  </button>
                  <button
                    type="button"
                    className="popover-quick-btn"
                    disabled={!activeTab || activeTab.isHome}
                    title="Reload"
                    aria-label="Reload Page"
                    onClick={() => {
                      setShowCommandMenu(false);
                      onReload();
                    }}
                  >
                    <RotateCw size={14} />
                    <span>Reload</span>
                  </button>
                  <button
                    type="button"
                    className="popover-quick-btn"
                    disabled={!activeTab || activeTab.isHome}
                    title="Bookmark Page"
                    aria-label="Bookmark Current Page"
                    onClick={() => {
                      setShowCommandMenu(false);
                      onBookmarkCurrent();
                    }}
                  >
                    <Bookmark size={14} />
                    <span>Bookmark</span>
                  </button>
                </div>

                <div className="popover-divider" />

                <button
                  type="button"
                  className="popover-action-row"
                  onClick={() => {
                    setShowCommandMenu(false);
                    onGoHome();
                  }}
                >
                  <span className="popover-row-left">
                    <Home size={14} color="var(--brand)" />
                    <span>Start Page (Home)</span>
                  </span>
                </button>

                <button
                  type="button"
                  className="popover-action-row"
                  onClick={() => {
                    setShowCommandMenu(false);
                    onOpenWorkspace();
                  }}
                >
                  <span className="popover-row-left">
                    <Layers size={14} color="var(--cyan)" />
                    <span>Command Hub (Profiles &amp; Stores)</span>
                  </span>
                </button>

                <button
                  type="button"
                  className="popover-action-row"
                  onClick={() => {
                    setShowCommandMenu(false);
                    onOpenVault();
                  }}
                >
                  <span className="popover-row-left">
                    <Shield size={14} color="var(--brand)" />
                    <span>Bookmarks &amp; Password Vault</span>
                  </span>
                </button>

                <button
                  type="button"
                  className="popover-action-row"
                  onClick={() => {
                    setShowCommandMenu(false);
                    onOpenSync();
                  }}
                >
                  <span className="popover-row-left">
                    <Cloud size={14} color={conflictCount > 0 ? 'var(--warn)' : 'var(--muted)'} />
                    <span>Cloud Sync{conflictCount > 0 ? ` (${conflictCount})` : ''}</span>
                  </span>
                </button>

                {onOpenQrSync && (
                  <button
                    type="button"
                    className="popover-action-row"
                    data-testid="menu_qr_sync_btn"
                    onClick={() => {
                      setShowCommandMenu(false);
                      onOpenQrSync();
                    }}
                  >
                    <span className="popover-row-left">
                      <QrCode size={14} color="var(--brand)" />
                      <span>Pair Mobile Device (QR Sync)</span>
                    </span>
                  </button>
                )}

                <button
                  type="button"
                  className="popover-action-row"
                  onClick={() => {
                    setShowCommandMenu(false);
                    onOpenSettings();
                  }}
                >
                  <span className="popover-row-left">
                    <Settings size={14} />
                    <span>Settings</span>
                  </span>
                </button>

                {showPanicButton && (
                  <>
                    <div className="popover-divider" />
                    <button
                      type="button"
                      className="popover-action-row danger"
                      onClick={() => {
                        setShowCommandMenu(false);
                        onPanicWipe();
                      }}
                    >
                      <span className="popover-row-left">
                        <Flame size={14} />
                        <span>Panic Wipe Session</span>
                      </span>
                    </button>
                  </>
                )}
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Row 2: Optional Secondary Navigation Toolbar (hidden by default; 36px when enabled in Settings) */}
      {showSecondaryToolbar && (
        <div className="secondary-nav-toolbar" role="toolbar" aria-label="Secondary Navigation Toolbar">
          <div className="nav-cluster">
            <button
              type="button"
              className="secondary-tool-btn"
              title="Back"
              aria-label="Back"
              disabled={!activeTab?.canGoBack}
              onClick={onGoBack}
            >
              <ArrowLeft size={14} />
            </button>
            <button
              type="button"
              className="secondary-tool-btn"
              title="Forward"
              aria-label="Forward"
              disabled={!activeTab?.canGoForward}
              onClick={onGoForward}
            >
              <ArrowRight size={14} />
            </button>
            <button
              type="button"
              className="secondary-tool-btn"
              title="Reload"
              aria-label="Reload"
              disabled={!activeTab || activeTab.isHome}
              onClick={onReload}
            >
              <RotateCw size={13} />
            </button>
            <button
              type="button"
              className="secondary-tool-btn"
              title="Bookmark this page"
              aria-label="Bookmark page"
              disabled={!activeTab || activeTab.isHome}
              onClick={onBookmarkCurrent}
            >
              <Bookmark size={13} />
            </button>
            <button
              type="button"
              className="secondary-tool-btn"
              title="Silent Home"
              aria-label="Home"
              onClick={onGoHome}
            >
              <Home size={13} />
            </button>
          </div>

          <div className="nav-cluster">
            <span className="secondary-status-badge">
              {adblockStats.enabled ? 'Protected' : 'Standard'} · DNT: {dntEnabled ? '1' : 'Off'}
            </span>
            <button
              type="button"
              className="secondary-tool-btn text"
              onClick={onOpenWorkspace}
            >
              <Layers size={13} />
              <span>Hub</span>
            </button>
            <button
              type="button"
              className="secondary-tool-btn text"
              onClick={onOpenSettings}
            >
              <Settings size={13} />
              <span>Settings</span>
            </button>
          </div>
        </div>
      )}
    </div>
  );
};

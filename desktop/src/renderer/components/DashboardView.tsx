import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ChevronDown,
  Clock,
  Cloud,
  ExternalLink,
  EyeOff,
  Flame,
  Globe,
  Layers,
  RefreshCw,
  Rss,
  Search,
  Settings,
  ShieldCheck,
  Trash2,
  X,
} from 'lucide-react';
import {
  AccountSessionState,
  BrowserSettings,
  FeedSection,
  getSearchEngineShortLabel,
  LiveFeedItem,
  normalizeSearchEngineId,
  ProxyConfig,
  SEARCH_ENGINES,
  SearchEngineId,
  ShieldStats,
} from '../../shared/types';
import { resolveSilentSearchRoute } from '../../utils/searchEngines';
import brandLogo from '../assets/brand-logo.png';

const RECENT_SEARCHES_KEY = 'sb_recent_searches_v1';
const MAX_RECENT_SEARCHES = 10;
const PER_PAGE = 6;

type SectionKey = 'news' | 'github' | 'highlights';

interface SectionFeedState {
  page: number;
  totalPages: number;
  totalItems: number;
  hasMore: boolean;
  loading: boolean;
  updatedUtc: string;
  items: LiveFeedItem[];
}

const INITIAL_SECTION_STATE: SectionFeedState = {
  page: 1,
  totalPages: 1,
  totalItems: 0,
  hasMore: false,
  loading: false,
  updatedUtc: 'Idle',
  items: [],
};

const SECTION_META: Array<{ key: SectionKey; title: string; subtitle: string; emptyLabel: string }> = [
  {
    key: 'news',
    title: 'Latest Tech News',
    subtitle: 'Live engineering stories from DEV Community & Hacker News.',
    emptyLabel: 'Daily Tech News',
  },
  {
    key: 'github',
    title: 'Trending GitHub',
    subtitle: 'Actively pushed high-star repositories ranked via GitHub Search.',
    emptyLabel: 'GitHub Trending Repository',
  },
  {
    key: 'highlights',
    title: 'Web Highlights',
    subtitle: 'Open-source privacy utilities, security references & curated picks.',
    emptyLabel: 'Web Highlight',
  },
];

function readRecentSearches(): string[] {
  try {
    const raw = window.localStorage.getItem(RECENT_SEARCHES_KEY);
    if (!raw) return [];
    const parsed: unknown = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter((item): item is string => typeof item === 'string' && item.trim().length > 0)
      .slice(0, MAX_RECENT_SEARCHES);
  } catch {
    return [];
  }
}

function writeRecentSearches(items: string[]): void {
  try {
    window.localStorage.setItem(RECENT_SEARCHES_KEY, JSON.stringify(items.slice(0, MAX_RECENT_SEARCHES)));
  } catch {
    // Ignore storage quota issues safely
  }
}

interface DashboardViewProps {
  settings: BrowserSettings;
  proxyConfig: ProxyConfig | null;
  shieldStats: ShieldStats;
  account?: AccountSessionState;
  onNavigate: (urlOrQuery: string) => void;
  onUpdateSearchEngine: (engine: SearchEngineId) => void;
  onUpdateSettings: (patch: Partial<BrowserSettings>) => void;
  onOpenPortal: () => void;
  onOpenSettings: () => void;
  onOpenWorkspace?: () => void;
  onOpenSync?: () => void;
  onTriggerPanicWipe?: () => void;
}

export const DashboardView: React.FC<DashboardViewProps> = ({
  settings,
  proxyConfig,
  shieldStats,
  account,
  onNavigate,
  onUpdateSearchEngine,
  onUpdateSettings,
  onOpenPortal,
  onOpenSettings,
  onOpenWorkspace,
  onOpenSync,
  onTriggerPanicWipe,
}) => {
  const [query, setQuery] = useState('');
  const [recentSearches, setRecentSearches] = useState<string[]>(() => readRecentSearches());
  const [suggestions, setSuggestions] = useState<string[]>([]);
  const [suggestionsOpen, setSuggestionsOpen] = useState(false);
  const [engineMenuOpen, setEngineMenuOpen] = useState(false);
  const [highlightedIdx, setHighlightedIdx] = useState(-1);
  const [sectionFilter, setSectionFilter] = useState<FeedSection>('all');
  const [failedImages, setFailedImages] = useState<Record<string, boolean>>({});
  const [sections, setSections] = useState<Record<SectionKey, SectionFeedState>>({
    news: { ...INITIAL_SECTION_STATE },
    github: { ...INITIAL_SECTION_STATE },
    highlights: { ...INITIAL_SECTION_STATE },
  });

  const reqSeqRef = useRef(0);
  const feedEpochRef = useRef(0);
  const searchBoxRef = useRef<HTMLDivElement | null>(null);
  const enginePickerRef = useRef<HTMLDivElement | null>(null);
  const isNewsFeedEnabled = Boolean(settings.newsFeedEnabled);

  const loadSectionPage = useCallback(
    async (sectionKey: SectionKey, page: number, append: boolean, forceRefresh: boolean): Promise<void> => {
      if (!isNewsFeedEnabled) return;
      const epoch = feedEpochRef.current;
      setSections((prev) => ({
        ...prev,
        [sectionKey]: { ...prev[sectionKey], loading: true },
      }));
      try {
        const res = await window.electronAPI.fetchLiveFeedPage(sectionKey, page, PER_PAGE, forceRefresh);
        if (feedEpochRef.current !== epoch) return;
        setSections((prev) => {
          const curr = prev[sectionKey];
          let nextItems = res.items;
          if (append) {
            const seen = new Set(curr.items.map((x) => x.id));
            nextItems = [...curr.items, ...res.items.filter((x) => !seen.has(x.id))];
          }
          return {
            ...prev,
            [sectionKey]: {
              page: res.page,
              totalPages: res.totalPages,
              totalItems: res.totalItems,
              hasMore: res.hasMore,
              loading: false,
              updatedUtc: res.updatedUtc,
              items: nextItems,
            },
          };
        });
      } catch {
        if (feedEpochRef.current !== epoch) return;
        setSections((prev) => ({
          ...prev,
          [sectionKey]: { ...prev[sectionKey], loading: false },
        }));
      }
    },
    [isNewsFeedEnabled]
  );

  const refreshAllSections = useCallback(async (forceRefresh: boolean): Promise<void> => {
    if (!isNewsFeedEnabled) return;
    await loadSectionPage('news', 1, false, forceRefresh);
    await Promise.all([
      loadSectionPage('github', 1, false, false),
      loadSectionPage('highlights', 1, false, false),
    ]);
  }, [isNewsFeedEnabled, loadSectionPage]);

  useEffect(() => {
    feedEpochRef.current += 1;
    if (!isNewsFeedEnabled) {
      setSections({
        news: { ...INITIAL_SECTION_STATE },
        github: { ...INITIAL_SECTION_STATE },
        highlights: { ...INITIAL_SECTION_STATE },
      });
      return;
    }

    void refreshAllSections(false);
    const intervalMinutes = settings.newsFeedRefreshMinutes ?? 5;
    if (intervalMinutes <= 0) {
      return;
    }
    const timer = window.setInterval(() => {
      void refreshAllSections(false);
    }, intervalMinutes * 60 * 1000);
    return () => {
      window.clearInterval(timer);
    };
  }, [isNewsFeedEnabled, settings.newsFeedRefreshMinutes, refreshAllSections]);

  // 300ms debounced search suggestions for dashboard omnibox
  useEffect(() => {
    if (!suggestionsOpen) return;

    const trimmed = query.trim();
    const looksLikeUrl =
      /^https?:\/\//i.test(trimmed) ||
      (!trimmed.includes(' ') && /^[a-z0-9.-]+\.[a-z]{2,}(\/.*)?$/i.test(trimmed));

    if (trimmed.length < 2 || looksLikeUrl) {
      setSuggestions([]);
      setHighlightedIdx(-1);
      return;
    }

    const currentSeq = ++reqSeqRef.current;
    const timer = window.setTimeout(() => {
      void window.electronAPI
        .getSearchSuggestions(trimmed, settings.searchEngine)
        .then((results) => {
          if (reqSeqRef.current === currentSeq) {
            setSuggestions(Array.isArray(results) ? results : []);
            setHighlightedIdx(-1);
          }
        })
        .catch(() => {
          if (reqSeqRef.current === currentSeq) {
            setSuggestions([]);
          }
        });
    }, 300);

    return () => {
      window.clearTimeout(timer);
    };
  }, [query, settings.searchEngine, suggestionsOpen]);

  useEffect(() => {
    const onDocMouseDown = (ev: MouseEvent): void => {
      if (searchBoxRef.current && !searchBoxRef.current.contains(ev.target as Node)) {
        setSuggestionsOpen(false);
      }
      if (enginePickerRef.current && !enginePickerRef.current.contains(ev.target as Node)) {
        setEngineMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', onDocMouseDown);
    return () => document.removeEventListener('mousedown', onDocMouseDown);
  }, []);

  const persistSearchQuery = (rawQuery: string): void => {
    const clean = rawQuery.trim();
    if (!clean || /^https?:\/\//i.test(clean)) return;
    setRecentSearches((prev) => {
      const next = [clean, ...prev.filter((q) => q.toLowerCase() !== clean.toLowerCase())].slice(
        0,
        MAX_RECENT_SEARCHES
      );
      writeRecentSearches(next);
      return next;
    });
  };

  const removeRecentSearch = (target: string): void => {
    setRecentSearches((prev) => {
      const next = prev.filter((q) => q !== target);
      writeRecentSearches(next);
      return next;
    });
  };

  const clearRecentSearches = (): void => {
    setRecentSearches([]);
    writeRecentSearches([]);
  };

  const executeSearch = (rawInput: string, overrideEngine?: SearchEngineId): void => {
    const clean = rawInput.trim();
    if (!clean) return;
    persistSearchQuery(clean);
    setSuggestionsOpen(false);
    setSuggestions([]);
    setHighlightedIdx(-1);

    if (overrideEngine) {
      const eng = SEARCH_ENGINES.find((item) => item.id === overrideEngine) ?? SEARCH_ENGINES[0];
      onNavigate(eng.queryTemplate.replace('{q}', encodeURIComponent(clean)));
      return;
    }
    onNavigate(clean);
  };

  const handleSearchSubmit = (e: React.FormEvent): void => {
    e.preventDefault();
    if (highlightedIdx >= 0 && highlightedIdx < suggestions.length) {
      const picked = suggestions[highlightedIdx];
      setQuery(picked);
      executeSearch(picked);
      return;
    }
    executeSearch(query);
  };

  const handleSearchKeyDown = (e: React.KeyboardEvent<HTMLInputElement>): void => {
    if (!suggestions.length) return;
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      setHighlightedIdx((prev) => (prev + 1) % suggestions.length);
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      setHighlightedIdx((prev) => (prev <= 0 ? suggestions.length - 1 : prev - 1));
    } else if (e.key === 'Escape') {
      setSuggestionsOpen(false);
      setHighlightedIdx(-1);
    }
  };

  const visibleSections = SECTION_META.filter((meta) =>
    sectionFilter === 'all' ? true : meta.key === sectionFilter
  );

  const anyLoading =
    sections.news.loading || sections.github.loading || sections.highlights.loading;

  const proxySummary =
    proxyConfig && proxyConfig.mode !== 'direct' && proxyConfig.host
      ? `${proxyConfig.mode.toUpperCase()} · ${proxyConfig.host}:${proxyConfig.port}`
      : 'Direct / System Routing';

  const activeEngineId = normalizeSearchEngineId(settings.searchEngine);
  const activeEngineMeta =
    SEARCH_ENGINES.find((item) => item.id === activeEngineId) ?? SEARCH_ENGINES[0];
  const showHomePanicWipe = Boolean(settings.showHomePanicWipe);
  const showHomeHistory = Boolean(settings.showHomeHistory);
  const totalBlocked =
    shieldStats.blockedAds + shieldStats.blockedTrackers + shieldStats.blockedScams;
  const routePreview =
    activeEngineId === 'silent' && query.trim().length > 0
      ? resolveSilentSearchRoute(query, settings.httpsEverywhere)
      : null;

  return (
    <div className="workspace-scroll">
      <div className="dashboard-container">
        <header className="cyber-card dash-top-header">
          <div className="dash-brand-cluster">
            <img src={brandLogo} alt="Silent Browser emblem" className="dash-brand-emblem" />
            <div>
              <div className="dash-brand-title-row">
                <span className="dash-brand-title">Silent Browser</span>
                <span className="secure-pill">
                  <ShieldCheck size={12} />
                  <span>
                    Shield Active · {totalBlocked} blocked · {settings.dntEnabled ? 'DNT + GPC' : 'Standard'}
                  </span>
                </span>
              </div>
              <div className="dash-brand-sub">
                Start Browsing · Sandboxed tabs · SHA-256 quarantine · {proxySummary}
              </div>
            </div>
          </div>

          <div className="dash-header-actions">
            <button
              type="button"
              className="top-square-btn"
              title={account?.isSignedIn ? `Synced Account (${account.email ?? 'Signed In'})` : 'Account & Cloud Sync'}
              aria-label="Account and Cloud Sync"
              onClick={onOpenSync ?? onOpenSettings}
            >
              <Cloud size={18} />
            </button>
            <button
              type="button"
              className="top-square-btn"
              title="Open Silent Browser Settings"
              aria-label="Settings"
              onClick={onOpenSettings}
            >
              <Settings size={18} />
            </button>
          </div>
        </header>

        <section className="cyber-card hero-omnibox-card" aria-label="Start Browsing - Without Footprint Self Control Manage Privacy &amp; Security Search Launchpad">
          <div className="hero-launchpad-center">
            <div className="hero-header-stack">
              <h1 className="hero-launchpad-title">
                <span className="hero-title-line hero-title-primary">Start Browsing - Without Footprint</span>
                <span className="hero-title-line hero-title-accent">Self Control Manage Privacy &amp; Security</span>
              </h1>
            </div>

            <div className="hero-omnibox-form-wrap" ref={searchBoxRef}>
              <form className="hero-search" onSubmit={handleSearchSubmit}>
                <div className="hero-engine-picker-wrap" ref={enginePickerRef}>
                  <button
                    type="button"
                    className="hero-engine-pill"
                    data-testid="dashboard_engine_pill"
                    aria-haspopup="listbox"
                    aria-expanded={engineMenuOpen}
                    aria-label={`Search engine: ${activeEngineMeta.displayName}`}
                    onClick={() => setEngineMenuOpen((prev) => !prev)}
                  >
                    <span>{activeEngineMeta.badge}</span>
                    <span>{getSearchEngineShortLabel(activeEngineMeta.displayName)}</span>
                    <ChevronDown size={14} />
                  </button>

                  {engineMenuOpen && (
                    <div
                      className="hero-engine-dropdown"
                      role="listbox"
                      aria-label="Select Search Engine"
                    >
                      {SEARCH_ENGINES.map((eng) => {
                        const selected = eng.id === activeEngineId;
                        return (
                          <button
                            key={eng.id}
                            type="button"
                            role="option"
                            aria-selected={selected}
                            className={`hero-engine-dropdown-item ${selected ? 'active' : ''}`}
                            onClick={() => {
                              onUpdateSearchEngine(eng.id);
                              setEngineMenuOpen(false);
                            }}
                          >
                            <span>{eng.badge}</span>
                            <span>{eng.displayName}</span>
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>

                <Search size={17} style={{ color: 'var(--muted)', flexShrink: 0 }} />
                <input
                  type="text"
                  value={query}
                  onFocus={() => setSuggestionsOpen(true)}
                  onChange={(e) => {
                    setQuery(e.target.value);
                    setSuggestionsOpen(true);
                  }}
                  onKeyDown={handleSearchKeyDown}
                  placeholder="Search or enter URL"
                  aria-label="Private dashboard search"
                  aria-autocomplete="list"
                  aria-expanded={suggestionsOpen && suggestions.length > 0}
                />
                <button type="submit" className="hero-go-btn">
                  Go
                </button>
              </form>

              <div className="route-preview-slot" aria-live="polite">
                {routePreview ? (
                  <span style={{ fontSize: 12, fontWeight: 600, color: 'var(--brand)' }}>
                    {routePreview.isDirectUrl
                      ? '⚡ Silent Browser → Direct URL'
                      : `⚡ Silent Browser → ${routePreview.routedEngineName}`}
                  </span>
                ) : (
                  <span style={{ fontSize: 12, color: 'var(--text-muted, var(--muted))' }}>
                    {activeEngineId === 'silent'
                      ? 'Silent Browser · Private multi-engine routing'
                      : `${activeEngineMeta.displayName} · Private direct routing`}
                  </span>
                )}
              </div>

              {suggestionsOpen && suggestions.length > 0 && (
                <ul className="suggestions-dropdown" role="listbox" aria-label="Search query suggestions">
                  {suggestions.map((item, idx) => (
                    <li
                      key={item}
                      role="option"
                      aria-selected={idx === highlightedIdx}
                      className={`suggestion-item ${idx === highlightedIdx ? 'highlighted' : ''}`}
                      onMouseDown={(e) => {
                        e.preventDefault();
                        setQuery(item);
                        executeSearch(item);
                      }}
                    >
                      <Search size={14} color="var(--brand)" />
                      <span>{item}</span>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            {showHomeHistory && recentSearches.length > 0 && (
              <div className="recent-searches-bar" aria-label="Recent searches">
                <div className="recent-searches-head">
                  <span style={{ display: 'inline-flex', alignItems: 'center', gap: 5 }}>
                    <Clock size={12} /> Recent Searches
                  </span>
                  <button
                    type="button"
                    className="recent-clear-btn"
                    onClick={clearRecentSearches}
                    title="Clear all recent searches"
                  >
                    <Trash2 size={11} /> Clear
                  </button>
                </div>
                <div className="recent-chips-row">
                  {recentSearches.map((term) => (
                    <div key={term} className="recent-chip">
                      <button
                        type="button"
                        className="recent-chip-trigger"
                        onClick={() => {
                          setQuery(term);
                          executeSearch(term);
                        }}
                        title={`Search again for "${term}"`}
                      >
                        <Clock size={11} />
                        <span>{term}</span>
                      </button>
                      <button
                        type="button"
                        className="recent-chip-remove"
                        aria-label={`Remove ${term} from recent searches`}
                        onClick={() => removeRecentSearch(term)}
                      >
                        <X size={11} />
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {showHomePanicWipe && (
              <div className="home-panic-strip" aria-label="Home Panic Wipe Strip">
                <span style={{ fontSize: 12, color: 'var(--muted)', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                  <Flame size={14} color="var(--danger)" />
                  Quick Panic Wipe Bar enabled in Dashboard Settings
                </span>
                <button
                  type="button"
                  className="panic-btn"
                  onClick={() => onTriggerPanicWipe?.()}
                >
                  <Flame size={14} />
                  <span>Panic Wipe — Clear Session &amp; History</span>
                </button>
              </div>
            )}
          </div>
        </section>

        <section className="cyber-card shield-status-banner" aria-label="Privacy Shield Summary">
          <div className="shield-banner-left">
            <div className="shield-icon-orb">
              <ShieldCheck size={18} />
            </div>
            <div>
              <div style={{ fontWeight: 800, fontSize: 14 }}>Live Privacy Shield</div>
              <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                {shieldStats.blockedAds} ads · {shieldStats.blockedTrackers} trackers · {shieldStats.blockedScams} scams blocked · {shieldStats.upgradedHttps} HTTPS upgrades
              </div>
            </div>
          </div>

          <div className="shield-pills-cluster">
            {onOpenWorkspace && (
              <button type="button" className="btn btn-secondary" onClick={onOpenWorkspace}>
                <Layers size={14} />
                <span>Profiles &amp; Multi-Store</span>
              </button>
            )}
            <button type="button" className="btn btn-secondary" onClick={onOpenSettings}>
              <Globe size={14} />
              <span>{proxySummary}</span>
            </button>
            <button type="button" className="btn btn-secondary" onClick={onOpenPortal}>
              <ExternalLink size={14} />
              <span>Web Portal</span>
            </button>
          </div>
        </section>

        {!isNewsFeedEnabled ? (
          !settings.newsPromptDismissed ? (
            <section className="feed-permission-banner" aria-label="Live News Feed Permission">
              <div style={{ display: 'flex', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
                <div
                  style={{
                    width: 38,
                    height: 38,
                    borderRadius: 10,
                    background: 'var(--brand-soft)',
                    border: '1px solid var(--cyan-border)',
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'var(--brand)',
                    flexShrink: 0,
                  }}
                >
                  <Rss size={18} />
                </div>
                <div>
                  <h2 style={{ fontSize: 15, fontWeight: 800, marginBottom: 2 }}>
                    Enable Live Tech &amp; GitHub Feed?
                  </h2>
                  <p style={{ fontSize: 12, color: 'var(--muted)' }}>
                    Silent Browser keeps external news &amp; repository feeds off by default for zero background network leakage.
                    Allow curated tech news, trending GitHub repositories, and web highlights on your Home dashboard?
                  </p>
                </div>
              </div>

              <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexShrink: 0, flexWrap: 'wrap' }}>
                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={() =>
                    onUpdateSettings({
                      newsFeedEnabled: true,
                      newsPromptDismissed: false,
                      newsFeedUpdatedAt: Date.now(),
                    })
                  }
                >
                  Allow &amp; Show News
                </button>
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={() =>
                    onUpdateSettings({
                      newsFeedEnabled: false,
                      newsPromptDismissed: true,
                    })
                  }
                >
                  Keep Hidden
                </button>
              </div>
            </section>
          ) : (
            <div className="feed-hidden-pill-bar">
              <span style={{ fontSize: 12, color: 'var(--muted)', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                <EyeOff size={13} />
                Live Feed Hidden (zero background feed traffic)
              </span>
              <div style={{ display: 'flex', gap: 8 }}>
                <button
                  type="button"
                  className="btn btn-secondary"
                  style={{ height: 30, padding: '0 10px', fontSize: 11 }}
                  onClick={() =>
                    onUpdateSettings({
                      newsFeedEnabled: true,
                      newsPromptDismissed: false,
                      newsFeedUpdatedAt: Date.now(),
                    })
                  }
                >
                  Enable
                </button>
                <button
                  type="button"
                  className="btn btn-secondary"
                  style={{ height: 30, padding: '0 10px', fontSize: 11 }}
                  onClick={onOpenSettings}
                >
                  Feed Settings
                </button>
              </div>
            </div>
          )
        ) : (
        <section style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          <div className="feed-header">
            <div>
              <h2 style={{ fontSize: 20, fontWeight: 800 }}>
                Latest Tech News, Trending GitHub &amp; Web Highlights
              </h2>
              <p style={{ fontSize: 12, color: 'var(--muted)' }}>
                Independent live section pagination from silentbrowser.silentbot.online · Updated:{' '}
                {sections.news.updatedUtc}
              </p>
            </div>

            <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
              <div className="filter-tabs" role="tablist" aria-label="Filter discovery sections">
                <button
                  type="button"
                  className={`filter-tab ${sectionFilter === 'all' ? 'active' : ''}`}
                  onClick={() => setSectionFilter('all')}
                >
                  All Sections
                </button>
                <button
                  type="button"
                  className={`filter-tab ${sectionFilter === 'news' ? 'active' : ''}`}
                  onClick={() => setSectionFilter('news')}
                >
                  Latest News ({sections.news.totalItems})
                </button>
                <button
                  type="button"
                  className={`filter-tab ${sectionFilter === 'github' ? 'active' : ''}`}
                  onClick={() => setSectionFilter('github')}
                >
                  Trending GitHub ({sections.github.totalItems})
                </button>
                <button
                  type="button"
                  className={`filter-tab ${sectionFilter === 'highlights' ? 'active' : ''}`}
                  onClick={() => setSectionFilter('highlights')}
                >
                  Web Highlights ({sections.highlights.totalItems})
                </button>
              </div>

              <button
                type="button"
                className="btn btn-secondary"
                disabled={anyLoading}
                onClick={() => void refreshAllSections(true)}
              >
                <RefreshCw size={14} />
                <span>{anyLoading ? 'Refreshing…' : 'Refresh All'}</span>
              </button>

              <button
                type="button"
                className="btn btn-secondary"
                title="Hide Live Tech & GitHub Feed and stop background refreshes"
                onClick={() =>
                  onUpdateSettings({
                    newsFeedEnabled: false,
                    newsPromptDismissed: true,
                    newsFeedUpdatedAt: Date.now(),
                  })
                }
              >
                <EyeOff size={14} />
                <span>Hide Feed</span>
              </button>
            </div>
          </div>

          {visibleSections.map((meta) => {
            const state = sections[meta.key];
            const pageNumbers = Array.from({ length: state.totalPages }, (_, i) => i + 1);

            return (
              <div key={meta.key} className="feed-section-block">
                <div className="feed-section-head">
                  <div>
                    <h3 style={{ fontSize: 16, fontWeight: 800 }}>{meta.title}</h3>
                    <p style={{ fontSize: 12, color: 'var(--muted)' }}>{meta.subtitle}</p>
                  </div>
                  <span className="badge-pill" style={{ marginBottom: 0 }}>
                    Page {state.page} / {state.totalPages} · {state.totalItems} items
                  </span>
                </div>

                {state.items.length === 0 ? (
                  <div
                    style={{
                      padding: 20,
                      borderRadius: 12,
                      border: '1px solid var(--border)',
                      background: 'var(--surface)',
                    }}
                  >
                    <strong style={{ display: 'block', marginBottom: 4 }}>
                      {state.loading ? `Loading ${meta.title}…` : `No items loaded for ${meta.title}`}
                    </strong>
                    <span style={{ fontSize: 12, color: 'var(--muted)' }}>
                      Check your internet or proxy connection and click Refresh All.
                    </span>
                  </div>
                ) : (
                  <div className="feed-grid">
                    {state.items.map((item) => {
                      const showImage = Boolean(item.image) && !failedImages[item.id];
                      return (
                        <article
                          key={item.id}
                          className="feed-card"
                          onClick={() => onNavigate(item.url)}
                        >
                          <div className="feed-thumb">
                            {showImage && item.image ? (
                              <img
                                src={item.image}
                                alt={item.title}
                                loading="lazy"
                                onError={() =>
                                  setFailedImages((prev) => ({ ...prev, [item.id]: true }))
                                }
                              />
                            ) : (
                              <div className="feed-thumb-fallback">{meta.emptyLabel}</div>
                            )}
                          </div>

                          <div className="feed-card-body">
                            <div
                              style={{
                                display: 'flex',
                                alignItems: 'center',
                                justifyContent: 'space-between',
                                gap: 8,
                              }}
                            >
                              <span className="badge-pill" style={{ marginBottom: 0 }}>
                                {item.source}
                              </span>
                              <span style={{ fontSize: 11, color: 'var(--muted)' }}>{item.metric}</span>
                            </div>
                            <h3 className="feed-card-title">{item.title}</h3>
                            <p className="feed-card-summary">
                              {item.summary || 'Click to open inside a sandboxed Silent Browser tab.'}
                            </p>
                            <div
                              style={{
                                display: 'flex',
                                alignItems: 'center',
                                justifyContent: 'space-between',
                                paddingTop: 8,
                                borderTop: '1px solid var(--border)',
                                fontSize: 11,
                                color: 'var(--muted)',
                              }}
                            >
                              <span>{item.publishedAt.slice(0, 10)}</span>
                              <span style={{ color: 'var(--brand)', fontWeight: 700 }}>Open Tab →</span>
                            </div>
                          </div>
                        </article>
                      );
                    })}
                  </div>
                )}

                <div className="pagination-bar">
                  <div className="pagination-pages" aria-label={`${meta.title} pages`}>
                    <button
                      type="button"
                      className="page-btn"
                      disabled={state.loading || state.page <= 1}
                      onClick={() => void loadSectionPage(meta.key, state.page - 1, false, false)}
                    >
                      « Prev
                    </button>
                    {pageNumbers.map((pg) => (
                      <button
                        key={pg}
                        type="button"
                        className={`page-btn ${pg === state.page ? 'active' : ''}`}
                        disabled={state.loading}
                        aria-current={pg === state.page ? 'page' : undefined}
                        onClick={() => void loadSectionPage(meta.key, pg, false, false)}
                      >
                        {pg}
                      </button>
                    ))}
                    <button
                      type="button"
                      className="page-btn"
                      disabled={state.loading || state.page >= state.totalPages}
                      onClick={() => void loadSectionPage(meta.key, state.page + 1, false, false)}
                    >
                      Next »
                    </button>
                  </div>

                  {state.hasMore && (
                    <button
                      type="button"
                      className="btn btn-primary"
                      disabled={state.loading}
                      onClick={() => void loadSectionPage(meta.key, state.page + 1, true, false)}
                    >
                      {state.loading
                        ? 'Loading…'
                        : `See More (+${Math.min(PER_PAGE, Math.max(1, state.totalItems - state.items.length))})`}
                    </button>
                  )}
                </div>
              </div>
            );
          })}
        </section>
        )}
      </div>
    </div>
  );
};

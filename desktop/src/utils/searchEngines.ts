import { normalizeSearchEngineId, SearchEngineId } from '../shared/types';

export type { SearchEngineId };

export interface SearchEngineConfig {
  id: SearchEngineId;
  displayName: string;
  badge: string;
  queryTemplate: string;
}

export interface SilentSearchRoute {
  targetUrl: string;
  routedEngineId: SearchEngineId;
  routedEngineName: string;
  routedViaSilentSearch: boolean;
  isDirectUrl: boolean;
}

export const SEARCH_ENGINES: Record<SearchEngineId, SearchEngineConfig> = {
  silent: {
    id: 'silent',
    displayName: 'Silent Browser',
    badge: '⚡',
    queryTemplate: 'https://duckduckgo.com/?q={query}&kae=d&kp=-1',
  },
  duckduckgo: {
    id: 'duckduckgo',
    displayName: 'DuckDuckGo',
    badge: '🦆',
    queryTemplate: 'https://duckduckgo.com/?q={query}',
  },
  brave: {
    id: 'brave',
    displayName: 'Brave Search',
    badge: '🦁',
    queryTemplate: 'https://search.brave.com/search?q={query}',
  },
  startpage: {
    id: 'startpage',
    displayName: 'Startpage',
    badge: 'SP',
    queryTemplate: 'https://www.startpage.com/sp/search?query={query}',
  },
  google: {
    id: 'google',
    displayName: 'Google',
    badge: 'G',
    queryTemplate: 'https://www.google.com/search?q={query}',
  },
  bing: {
    id: 'bing',
    displayName: 'Microsoft Edge',
    badge: 'B',
    queryTemplate: 'https://www.bing.com/search?q={query}&form=EDGE',
  },
  ecosia: {
    id: 'ecosia',
    displayName: 'Ecosia',
    badge: '🌱',
    queryTemplate: 'https://www.ecosia.org/search?q={query}',
  },
  mojeek: {
    id: 'mojeek',
    displayName: 'Mojeek',
    badge: 'M',
    queryTemplate: 'https://www.mojeek.com/search?q={query}',
  },
  yahoo: {
    id: 'yahoo',
    displayName: 'Yahoo Search',
    badge: 'Y!',
    queryTemplate: 'https://search.yahoo.com/search?p={query}',
  },
};

export const SEARCH_ENGINE_LIST: SearchEngineConfig[] = [
  SEARCH_ENGINES.silent,
  SEARCH_ENGINES.duckduckgo,
  SEARCH_ENGINES.brave,
  SEARCH_ENGINES.startpage,
  SEARCH_ENGINES.google,
  SEARCH_ENGINES.bing,
  SEARCH_ENGINES.ecosia,
  SEARCH_ENGINES.mojeek,
  SEARCH_ENGINES.yahoo,
];

const STORAGE_KEY = 'silent_browser_search_engine';

function buildKeywordRegex(keywords: string[]): RegExp {
  const escaped = keywords.map((kw) => kw.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'));
  return new RegExp(`(?:^|[^a-z0-9])(?:${escaped.join('|')})(?:$|[^a-z0-9])`, 'i');
}

const DEV_KEYWORDS_RE = buildKeywordRegex([
  'github', 'kotlin', 'android', 'gradle', 'php', 'mysql',
  'javascript', 'typescript', 'python', 'rust', 'docker', 'linux',
  'api', 'json', 'regex', 'error', 'exception', 'stacktrace', 'npm', 'ssh',
]);

const PRIVACY_KEYWORDS_RE = buildKeywordRegex([
  'privacy', 'security', 'encryption', 'vpn', 'tor', 'pgp',
  '2fa', 'password', 'breach', 'malware', 'zero-day', 'legal', 'medical', 'health',
]);

const REALTIME_KEYWORDS_RE = buildKeywordRegex([
  'near me', 'weather', 'forecast', 'map', 'directions',
  'flight', 'hotel', 'price', 'buy', 'score', 'live', 'stock', 'news today',
]);

const MEDIA_KEYWORDS_RE = buildKeywordRegex([
  'image', 'images', 'wallpaper', '4k', 'png', 'svg',
  'icon', 'logo', 'photo', 'video', 'gif',
]);

const ECO_KEYWORDS_RE = buildKeywordRegex([
  'climate', 'solar', 'renewable', 'carbon', 'sustainability',
  'eco', 'forest', 'wildlife',
]);

const INDIE_KEYWORDS_RE = buildKeywordRegex([
  'indie web', 'rss', 'federated', 'mastodon', 'self-hosted', 'decentralized',
]);

export function isLocalHostOrIp(input: string): boolean {
  const trimmed = input.trim();
  return (
    trimmed.startsWith('localhost') ||
    trimmed.startsWith('127.0.0.1') ||
    /^\d{1,3}(\.\d{1,3}){3}(:\d+)?(\/.*)?$/.test(trimmed)
  );
}

export function looksLikeDomain(input: string): boolean {
  const trimmed = input.trim();
  if (trimmed.includes(' ') || trimmed.includes('\n')) return false;
  return /^[a-zA-Z0-9-]+(\.[a-zA-Z0-9-]+)+([:/?#].*)?$/.test(trimmed);
}

export function isUrl(input: string): boolean {
  const trimmed = input.trim();
  if (!trimmed) return false;
  if (/^(https?|about|chrome|file|data):/i.test(trimmed)) return true;
  if (isLocalHostOrIp(trimmed)) return true;
  return looksLikeDomain(trimmed);
}

/**
 * Normalizes input to a full URL, prepending https:// if needed.
 */
export function normalizeUrl(input: string, httpsEverywhere = true): string {
  const trimmed = input.trim();
  if (!trimmed) return 'about:blank';
  if (/^about:/i.test(trimmed)) return trimmed;
  if (/^http:\/\//i.test(trimmed)) {
    if (!httpsEverywhere || isLocalHostOrIp(trimmed.slice(7))) {
      return trimmed;
    }
    return 'https://' + trimmed.slice(7);
  }
  if (/^https:\/\//i.test(trimmed)) return trimmed;
  if (isLocalHostOrIp(trimmed)) return `http://${trimmed}`;
  if (looksLikeDomain(trimmed)) return `${httpsEverywhere ? 'https://' : 'http://'}${trimmed}`;
  return trimmed;
}

/**
 * Deterministic <1ms on-device keyword intent router for Silent Search.
 */
export function resolveSilentSearchRoute(rawQuery: string, httpsEverywhere = true): SilentSearchRoute {
  const trimmed = rawQuery.trim();
  if (!trimmed) {
    return {
      targetUrl: 'about:blank',
      routedEngineId: 'silent',
      routedEngineName: 'Silent Browser',
      routedViaSilentSearch: false,
      isDirectUrl: true,
    };
  }

  if (isUrl(trimmed)) {
    return {
      targetUrl: normalizeUrl(trimmed, httpsEverywhere),
      routedEngineId: 'silent',
      routedEngineName: 'Direct URL',
      routedViaSilentSearch: false,
      isDirectUrl: true,
    };
  }

  let routedEngineId: SearchEngineId = 'duckduckgo';
  if (DEV_KEYWORDS_RE.test(trimmed)) {
    routedEngineId = 'brave';
  } else if (PRIVACY_KEYWORDS_RE.test(trimmed)) {
    routedEngineId = 'startpage';
  } else if (REALTIME_KEYWORDS_RE.test(trimmed)) {
    routedEngineId = 'google';
  } else if (MEDIA_KEYWORDS_RE.test(trimmed)) {
    routedEngineId = 'bing';
  } else if (ECO_KEYWORDS_RE.test(trimmed)) {
    routedEngineId = 'ecosia';
  } else if (INDIE_KEYWORDS_RE.test(trimmed)) {
    routedEngineId = 'mojeek';
  }

  const encoded = encodeURIComponent(trimmed);
  const engineCfg = SEARCH_ENGINES[routedEngineId];
  const targetUrl =
    routedEngineId === 'duckduckgo'
      ? `https://duckduckgo.com/?q=${encoded}&kae=d&kp=-1`
      : engineCfg.queryTemplate.replace('{query}', encoded).replace('{q}', encoded);

  return {
    targetUrl,
    routedEngineId,
    routedEngineName: engineCfg.displayName,
    routedViaSilentSearch: true,
    isDirectUrl: false,
  };
}

/**
 * Resolves a search input or URL string using the specified search engine.
 * - Detects valid URLs/domains and normalizes to https://...
 * - When engineId === 'silent', delegates to resolveSilentSearchRoute.
 * - Otherwise routes queries using encodeURIComponent(query.trim()) through the selected engine.
 */
export function resolveSearchInput(rawInput: string, engineId: SearchEngineId | string = 'silent'): string {
  const trimmed = rawInput.trim();
  if (!trimmed) return 'about:blank';

  if (isUrl(trimmed)) {
    return normalizeUrl(trimmed);
  }

  const normalizedEngineId = normalizeSearchEngineId(engineId);
  if (normalizedEngineId === 'silent') {
    return resolveSilentSearchRoute(trimmed).targetUrl;
  }

  const engine = SEARCH_ENGINES[normalizedEngineId] || SEARCH_ENGINES.silent;
  const encodedQuery = encodeURIComponent(trimmed);
  return engine.queryTemplate.replace('{query}', encodedQuery).replace('{q}', encodedQuery);
}

/**
 * Get current persisted search engine from localStorage with fallback to 'silent'.
 */
export function getPersistedSearchEngine(): SearchEngineId {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved) {
      return normalizeSearchEngineId(saved);
    }
  } catch {
    // Ignore localStorage access errors
  }
  return 'silent';
}

/**
 * Persists selected engine in localStorage and syncs with api.php if authenticated.
 */
export function persistSearchEngine(engineId: SearchEngineId): void {
  try {
    localStorage.setItem(STORAGE_KEY, engineId);
    localStorage.setItem('sb_search_engine', engineId);
  } catch {
    // Ignore storage errors
  }

  // Attempt sync with backend api.php if session token exists
  try {
    const token =
      sessionStorage.getItem('sb_portal_token') ||
      localStorage.getItem('sb_portal_token') ||
      '';
    if (token) {
      void fetch('https://browser.silentbot.online/api.php?action=settings', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({
          search_engine: engineId,
          search_engine_id: engineId,
          client_timestamp: Date.now(),
        }),
      }).catch(() => {
        // Silent failure on transient network issues
      });
    }
  } catch {
    // Ignore background sync errors
  }
}

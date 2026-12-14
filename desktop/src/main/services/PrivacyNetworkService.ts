import { ProxyConfig as ElectronProxyConfig, Session, session } from 'electron';
import { URL } from 'node:url';
import {
  NetworkTestResult,
  ProxyConfig,
  ProxyUpdatePayload,
  ShieldStats,
} from '../../shared/types';
import { ConfigStore, StoredProxyConfig } from './ConfigStore';
import { DatabaseService } from './DatabaseService';
import { AdblockerService } from '../security/adblockerService';
import { log } from '../utils/logger';

const AD_AND_TRACKER_DOMAINS = [
  'doubleclick.net',
  'googlesyndication.com',
  'googleadservices.com',
  'google-analytics.com',
  'googletagmanager.com',
  'adservice.google.com',
  'connect.facebook.net',
  'pixel.facebook.com',
  'analytics.twitter.com',
  'ads-twitter.com',
  'scorecardresearch.com',
  'quantserve.com',
  'taboola.com',
  'outbrain.com',
  'criteo.com',
  'pubmatic.com',
  'rubiconproject.com',
  'openx.net',
  'adnxs.com',
  'hotjar.com',
  'mixpanel.com',
  'segment.io',
  'amplitude.com',
  'bugsnag.com',
  'sentry.io',
  'coin-hive.com',
  'coinhive.com',
  'cryptoloot.pro',
];

const SCAM_KEYWORDS = [
  'free-crypto-claim',
  'verify-wallet-now',
  'urgent-account-suspend',
  'airdrop-claim-now',
];

export class PrivacyNetworkService {
  private stats: ShieldStats = {
    blockedAds: 0,
    blockedTrackers: 0,
    blockedScams: 0,
    upgradedHttps: 0,
    lastBlockedDomain: null,
  };

  private attachedSessions = new WeakSet<Session>();
  // Keep a strong reference to every profile session that has been created so
  // a proxy change also reaches tabs whose WebContentsView already exists.
  // Electron sessions are long-lived for the lifetime of the app, so this set
  // is bounded by the number of profiles opened in the current process.
  private trackedSessions = new Set<Session>();
  private sessionProfiles = new WeakMap<Session, string>();
  private onStatsChanged: ((stats: ShieldStats) => void) | null = null;
  private adblockerService: AdblockerService | null = null;
  private dbService: DatabaseService | null = null;

  constructor(private readonly configStore: ConfigStore) {}

  setDatabaseService(dbService: DatabaseService): void {
    this.dbService = dbService;
  }

  setAdblockerService(service: AdblockerService): void {
    this.adblockerService = service;
  }

  setStatsListener(listener: (stats: ShieldStats) => void): void {
    this.onStatsChanged = listener;
  }

  getStats(): ShieldStats {
    return { ...this.stats };
  }

  resetStats(): void {
    this.stats = {
      blockedAds: 0,
      blockedTrackers: 0,
      blockedScams: 0,
      upgradedHttps: 0,
      lastBlockedDomain: null,
    };
    this.emitStats();
  }

  getPublicProxyConfig(): ProxyConfig {
    const stored = this.configStore.getStoredProxyConfig();
    return {
      mode: stored.mode,
      host: stored.host,
      port: stored.port,
      bypassList: stored.bypassList,
      username: stored.username,
      hasPassword: Boolean(stored.passwordEncrypted),
    };
  }

  getProxyCredentials(): { username: string; password: string } | null {
    const stored = this.configStore.getStoredProxyConfig();
    if (!stored.username || !stored.passwordEncrypted || !this.dbService) {
      return null;
    }
    try {
      const password = this.dbService.decryptSecret(stored.passwordEncrypted);
      return { username: stored.username, password };
    } catch {
      return null;
    }
  }

  async updateProxyConfig(payload: ProxyUpdatePayload): Promise<ProxyConfig> {
    const current = this.configStore.getStoredProxyConfig();
    const cleanHost = payload.host
      .trim()
      .replace(/^(https?|socks5?):\/\//i, '')
      .replace(/\/.*$/, '')
      .slice(0, 191);
    const cleanPort = Number.isFinite(payload.port)
      ? Math.max(0, Math.min(65535, Math.trunc(payload.port)))
      : 0;

    if (
      payload.mode !== 'direct' &&
      payload.mode !== 'system' &&
      (!cleanHost || cleanPort <= 0 || cleanPort > 65535)
    ) {
      throw new Error('Enter a valid proxy host and port (1–65535) for HTTP, HTTPS, or SOCKS5 mode.');
    }

    let passwordEncrypted = current.passwordEncrypted;
    if (payload.clearPassword) {
      passwordEncrypted = null;
    } else if (typeof payload.password === 'string' && payload.password.length > 0 && this.dbService) {
      passwordEncrypted = this.dbService.encryptSecret(payload.password);
    }

    this.configStore.setStoredProxyConfig({
      mode: payload.mode,
      host: cleanHost,
      port: cleanPort,
      bypassList: payload.bypassList.trim() || '<local>;localhost;127.0.0.1',
      username: typeof payload.username === 'string' ? payload.username.trim() : current.username,
      passwordEncrypted,
    });

    await this.applyProxyConfiguration();
    return this.getPublicProxyConfig();
  }

  buildProxyRules(cfg: StoredProxyConfig): string {
    if (cfg.mode === 'direct' || cfg.mode === 'system') {
      return '';
    }
    const cleanHost = cfg.host
      .trim()
      .replace(/^(https?|socks5?):\/\//i, '')
      .replace(/\/.*$/, '');
    const cleanPort = Number(cfg.port);
    if (!cleanHost || !Number.isInteger(cleanPort) || cleanPort <= 0 || cleanPort > 65535) {
      throw new Error('Invalid proxy host or port (1-65535).');
    }

    switch (cfg.mode) {
      case 'socks5':
        return `socks5://${cleanHost}:${cleanPort}`;
      case 'https':
        return `https=${cleanHost}:${cleanPort};http=${cleanHost}:${cleanPort}`;
      case 'http':
      default:
        return `http=${cleanHost}:${cleanPort};https=${cleanHost}:${cleanPort}`;
    }
  }

  buildElectronProxyConfig(cfg: StoredProxyConfig): ElectronProxyConfig {
    const bypass = cfg.bypassList.trim() || '<local>;localhost;127.0.0.1';
    if (cfg.mode === 'direct') {
      return {
        mode: 'fixed_servers',
        proxyRules: '',
        proxyBypassRules: bypass,
      };
    }
    if (cfg.mode === 'system') {
      return {
        mode: 'system',
        proxyBypassRules: bypass,
      };
    }
    const cleanHost = cfg.host
      .trim()
      .replace(/^(https?|socks5?):\/\//i, '')
      .replace(/\/.*$/, '');
    if (!cleanHost || cfg.port <= 0 || cfg.port > 65535) {
      return { mode: 'system', proxyBypassRules: bypass };
    }
    return {
      mode: 'fixed_servers',
      proxyRules: this.buildProxyRules(cfg),
      proxyBypassRules: bypass,
    };
  }

  async applyProxyToSession(targetSession: Session): Promise<void> {
    this.trackedSessions.add(targetSession);
    const stored = this.configStore.getStoredProxyConfig();
    const proxyCfg = this.buildElectronProxyConfig(stored);
    await targetSession.setProxy(proxyCfg);
  }

  async applyProxyConfiguration(extraSessions: Session[] = []): Promise<void> {
    const stored = this.configStore.getStoredProxyConfig();
    const proxyCfg = this.buildElectronProxyConfig(stored);
    const sessions = new Set<Session>([
      session.defaultSession,
      session.fromPartition('persist:silent-session'),
      session.fromPartition('silent-incognito'),
      ...this.trackedSessions,
      ...extraSessions,
    ]);
    await Promise.all(Array.from(sessions).map((ses) => ses.setProxy(proxyCfg)));
    log.info('Proxy configuration applied across sessions:', proxyCfg.mode, proxyCfg.proxyRules || 'direct/system');
  }

  async testProxyConnection(): Promise<NetworkTestResult> {
    const startMs = Date.now();
    const stored = this.configStore.getStoredProxyConfig();
    const electronCfg = this.buildElectronProxyConfig(stored);
    const summary = electronCfg.proxyRules
      ? `${stored.mode.toUpperCase()} (${electronCfg.proxyRules})`
      : stored.mode === 'system'
        ? 'System Proxy'
        : 'Direct Route (Bypass OS Proxy)';
    const testSession = session.fromPartition('persist:silent-session');

    type PortalNetworkPayload = {
      detected_ip?: string;
      tls_active?: boolean;
      dnt_header?: boolean;
      gpc_header?: boolean;
      server_time_utc?: string;
    };
    let portalData: PortalNetworkPayload | null = null;

    try {
      const resp = await testSession.fetch('https://silentbrowser.silentbot.online/api.php?action=network_check', {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          'User-Agent': 'SilentBrowserDesktop/0.0.8',
        },
        signal: AbortSignal.timeout(8000),
      });
      if (resp.ok) {
        portalData = (await resp.json()) as PortalNetworkPayload;
      }
    } catch {
      // Fallback live egress endpoints below will still verify proxy routing
    }

    let externalIp: string | null = null;
    let country: string | null = null;
    let city: string | null = null;
    let isp: string | null = null;
    let source = portalData?.detected_ip ? 'silentbrowser.silentbot.online' : 'none';

    const geoEndpoints = [
      { url: 'https://ipwho.is/', name: 'ipwho.is' },
      { url: 'https://ipapi.co/json/', name: 'ipapi.co' },
      { url: 'https://api.ipify.org?format=json', name: 'ipify.org' },
    ];

    for (const ep of geoEndpoints) {
      try {
        const res = await testSession.fetch(ep.url, {
          method: 'GET',
          headers: { Accept: 'application/json' },
          signal: AbortSignal.timeout(6000),
        });
        if (!res.ok) continue;
        const json = (await res.json()) as {
          success?: boolean;
          ip?: string;
          country?: string;
          country_name?: string;
          city?: string;
          org?: string;
          connection?: { isp?: string; org?: string };
        };
        if (json.success === false) continue;
        if (typeof json.ip === 'string' && json.ip.length > 0) {
          externalIp = json.ip;
          country = typeof json.country_name === 'string'
            ? json.country_name
            : (typeof json.country === 'string' ? json.country : null);
          city = typeof json.city === 'string' && json.city.length > 0 ? json.city : null;
          isp = json.connection?.isp ?? json.connection?.org ?? (typeof json.org === 'string' ? json.org : null);
          if (source === 'none') {
            source = ep.name;
          }
          break;
        }
      } catch {
        // Try next live endpoint
      }
    }

    const latencyMs = Date.now() - startMs;
    const detectedIp = portalData?.detected_ip || externalIp;

    if (detectedIp) {
      return {
        ok: true,
        detectedIp: String(detectedIp),
        externalIp,
        country,
        city,
        isp,
        latencyMs,
        source,
        tlsActive: portalData ? Boolean(portalData.tls_active) : true,
        dntHeader: portalData ? Boolean(portalData.dnt_header) : true,
        gpcHeader: portalData ? Boolean(portalData.gpc_header) : true,
        proxyMode: stored.mode,
        proxyRuleSummary: summary,
        testedAtUtc: String(portalData?.server_time_utc ?? new Date().toISOString()),
        error: null,
      };
    }

    return {
      ok: false,
      detectedIp: 'Unreachable',
      externalIp: null,
      country: null,
      city: null,
      isp: null,
      latencyMs,
      source: 'none',
      tlsActive: false,
      dntHeader: false,
      gpcHeader: false,
      proxyMode: stored.mode,
      proxyRuleSummary: summary,
      testedAtUtc: new Date().toISOString(),
      error: 'Unable to reach live IP verification endpoints through current network/proxy.',
    };
  }

  attachToSession(targetSession: Session, profileId = 'default'): void {
    this.sessionProfiles.set(targetSession, profileId);
    if (this.attachedSessions.has(targetSession)) {
      return;
    }
    this.attachedSessions.add(targetSession);

    targetSession.webRequest.onBeforeRequest(
      { urls: ['http://*/*', 'https://*/*'] },
      (details, callback) => {
        const settings = this.configStore.getSettings();
        const activeProfile = this.sessionProfiles.get(targetSession) ?? 'default';
        const profileAdblockOn =
          settings.adblockEnabled &&
          (this.adblockerService ? this.adblockerService.isProfileEnabled(activeProfile) : true);

        let parsed: URL;
        try {
          parsed = new URL(details.url);
        } catch {
          callback({});
          return;
        }

        const host = parsed.hostname.toLowerCase();

        // 1. Anti-scam & punycode phishing check
        if (settings.antiScamEnabled && this.isSuspiciousHost(host, details.url)) {
          this.stats.blockedScams += 1;
          this.stats.lastBlockedDomain = host;
          this.emitStats();
          callback({ cancel: true });
          return;
        }

        // 2. HTTPS upgrade for non-local plaintext requests
        if (
          settings.httpsEverywhere &&
          parsed.protocol === 'http:' &&
          host !== 'localhost' &&
          host !== '127.0.0.1'
        ) {
          parsed.protocol = 'https:';
          this.stats.upgradedHttps += 1;
          this.emitStats();
          callback({ redirectURL: parsed.toString() });
          return;
        }

        // 3. Tracking query param stripping (mainFrame / subFrame only, prevents redirect loops)
        if (
          profileAdblockOn &&
          this.adblockerService &&
          (details.resourceType === 'mainFrame' || details.resourceType === 'subFrame')
        ) {
          const cleanedUrl = this.adblockerService.stripTrackingParams(details.url);
          if (cleanedUrl && cleanedUrl !== details.url) {
            this.stats.blockedTrackers += 1;
            this.adblockerService.recordExternalBlock(activeProfile, `${host} (tracking params)`);
            this.emitStats();
            callback({ redirectURL: cleanedUrl });
            return;
          }
        }

        // 4. Native @cliqz/adblocker-electron EasyList + EasyPrivacy network rules
        if (profileAdblockOn && this.adblockerService) {
          const abResult = this.adblockerService.shouldBlockRequest(details, activeProfile);
          if (abResult.redirectURL) {
            this.stats.blockedTrackers += 1;
            this.stats.lastBlockedDomain = abResult.matchedDomain ?? host;
            this.emitStats();
            callback({ redirectURL: abResult.redirectURL });
            return;
          }
          if (abResult.cancel) {
            this.stats.blockedAds += 1;
            this.stats.lastBlockedDomain = abResult.matchedDomain ?? host;
            this.emitStats();
            callback({ cancel: true });
            return;
          }
        }

        // 5. Fallback domain filtering when prebuilt filter engine is offline / uncached
        if (
          profileAdblockOn &&
          details.resourceType !== 'mainFrame' &&
          this.matchesTrackerDomain(host)
        ) {
          if (
            host.includes('analytics') ||
            host.includes('pixel') ||
            host.includes('mixpanel') ||
            host.includes('segment')
          ) {
            this.stats.blockedTrackers += 1;
          } else {
            this.stats.blockedAds += 1;
          }
          this.stats.lastBlockedDomain = host;
          this.adblockerService?.recordExternalBlock(activeProfile, details.url);
          this.emitStats();
          callback({ cancel: true });
          return;
        }

        callback({});
      }
    );

    targetSession.webRequest.onBeforeSendHeaders(
      { urls: ['http://*/*', 'https://*/*'] },
      (details, callback) => {
        const settings = this.configStore.getSettings();
        const requestHeaders = { ...details.requestHeaders };

        if (settings.dntEnabled) {
          requestHeaders['DNT'] = '1';
          requestHeaders['Sec-GPC'] = '1';
        }

        callback({ requestHeaders });
      }
    );
  }

  private matchesTrackerDomain(host: string): boolean {
    return AD_AND_TRACKER_DOMAINS.some(
      (domain) => host === domain || host.endsWith(`.${domain}`)
    );
  }

  private isSuspiciousHost(host: string, fullUrl: string): boolean {
    if (host.includes('xn--')) {
      return true;
    }
    const lowerUrl = fullUrl.toLowerCase();
    return SCAM_KEYWORDS.some((kw) => lowerUrl.includes(kw));
  }

  private emitStats(): void {
    if (this.onStatsChanged) {
      this.onStatsChanged(this.getStats());
    }
  }
}

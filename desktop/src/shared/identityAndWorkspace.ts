export const STANDARD_MAX_THREADS = 5;

export type DevicePresetId =
  | 'android_pixel'
  | 'android_galaxy'
  | 'ios_iphone'
  | 'desktop_windows'
  | 'desktop_macos'
  | 'desktop_linux';

export type TabDeviceMode =
  | 'mobile_android'
  | 'mobile_ios'
  | 'desktop_windows'
  | 'desktop_macos'
  | 'desktop_linux';

export interface DevicePresetSpec {
  id: DevicePresetId;
  label: string;
  platformKind: 'mobile' | 'desktop';
  osLabel: string;
  defaultDeviceMode: TabDeviceMode;
  userAgent: string;
  navigatorPlatform: string;
  vendor: string;
  screenWidth: number;
  screenHeight: number;
  deviceScaleFactor: number;
  maxTouchPoints: number;
  hardwareConcurrency: number;
  deviceMemoryGb: number;
  webglVendor: string;
  webglRenderer: string;
  defaultTimezone: string;
  defaultLocale: string;
  sensorProfile: string;
}

export const DEVICE_PRESET_CATALOG: Record<DevicePresetId, DevicePresetSpec> = {
  android_pixel: {
    id: 'android_pixel',
    label: 'Android 15 · Pixel 9 Pro',
    platformKind: 'mobile',
    osLabel: 'Android 15',
    defaultDeviceMode: 'mobile_android',
    userAgent:
      'Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36',
    navigatorPlatform: 'Linux armv8l',
    vendor: 'Google Inc.',
    screenWidth: 412,
    screenHeight: 915,
    deviceScaleFactor: 2.625,
    maxTouchPoints: 5,
    hardwareConcurrency: 8,
    deviceMemoryGb: 8,
    webglVendor: 'Qualcomm',
    webglRenderer: 'Adreno (TM) 750',
    defaultTimezone: 'America/New_York',
    defaultLocale: 'en-US',
    sensorProfile: 'BMI260 Accel/Gyro + Magnetometer (Calibrated)',
  },
  android_galaxy: {
    id: 'android_galaxy',
    label: 'Android 14 · Galaxy S24 Ultra',
    platformKind: 'mobile',
    osLabel: 'Android 14',
    defaultDeviceMode: 'mobile_android',
    userAgent:
      'Mozilla/5.0 (Linux; Android 14; SM-S928U) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36',
    navigatorPlatform: 'Linux armv81',
    vendor: 'Google Inc.',
    screenWidth: 384,
    screenHeight: 854,
    deviceScaleFactor: 3.0,
    maxTouchPoints: 5,
    hardwareConcurrency: 8,
    deviceMemoryGb: 12,
    webglVendor: 'Qualcomm',
    webglRenderer: 'Adreno (TM) 740',
    defaultTimezone: 'America/Chicago',
    defaultLocale: 'en-US',
    sensorProfile: 'LSM6DSO 6-Axis IMU + Barometer (Calibrated)',
  },
  ios_iphone: {
    id: 'ios_iphone',
    label: 'iPhone 16 Pro · Safari iOS 18.1',
    platformKind: 'mobile',
    osLabel: 'iOS 18.1',
    defaultDeviceMode: 'mobile_ios',
    userAgent:
      'Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1',
    navigatorPlatform: 'iPhone',
    vendor: 'Apple Computer, Inc.',
    screenWidth: 393,
    screenHeight: 852,
    deviceScaleFactor: 3.0,
    maxTouchPoints: 5,
    hardwareConcurrency: 6,
    deviceMemoryGb: 6,
    webglVendor: 'Apple Inc.',
    webglRenderer: 'Apple GPU',
    defaultTimezone: 'America/Los_Angeles',
    defaultLocale: 'en-US',
    sensorProfile: 'Apple Motion Co-Processor M18 (Mobile)',
  },
  desktop_windows: {
    id: 'desktop_windows',
    label: 'Windows 11 · Chrome 131',
    platformKind: 'desktop',
    osLabel: 'Windows 11',
    defaultDeviceMode: 'desktop_windows',
    userAgent:
      'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
    navigatorPlatform: 'Win32',
    vendor: 'Google Inc.',
    screenWidth: 1920,
    screenHeight: 1080,
    deviceScaleFactor: 1.0,
    maxTouchPoints: 0,
    hardwareConcurrency: 8,
    deviceMemoryGb: 16,
    webglVendor: 'Google Inc. (NVIDIA)',
    webglRenderer: 'ANGLE (NVIDIA, NVIDIA GeForce RTX 4070 Direct3D11 vs_5_0 ps_5_0)',
    defaultTimezone: 'America/New_York',
    defaultLocale: 'en-US',
    sensorProfile: 'Desktop Workstation (No Inertial Sensors)',
  },
  desktop_macos: {
    id: 'desktop_macos',
    label: 'macOS Sequoia · Safari 18.1',
    platformKind: 'desktop',
    osLabel: 'macOS 15.1',
    defaultDeviceMode: 'desktop_macos',
    userAgent:
      'Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15',
    navigatorPlatform: 'MacIntel',
    vendor: 'Apple Computer, Inc.',
    screenWidth: 1440,
    screenHeight: 900,
    deviceScaleFactor: 2.0,
    maxTouchPoints: 0,
    hardwareConcurrency: 10,
    deviceMemoryGb: 16,
    webglVendor: 'Apple Inc.',
    webglRenderer: 'Apple M3 Pro',
    defaultTimezone: 'America/Los_Angeles',
    defaultLocale: 'en-US',
    sensorProfile: 'Desktop MacBook Trackpad (No Mobile IMU)',
  },
  desktop_linux: {
    id: 'desktop_linux',
    label: 'Ubuntu Linux · Firefox 120',
    platformKind: 'desktop',
    osLabel: 'Ubuntu Linux',
    defaultDeviceMode: 'desktop_linux',
    userAgent:
      'Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0',
    navigatorPlatform: 'Linux x86_64',
    vendor: '',
    screenWidth: 1920,
    screenHeight: 1080,
    deviceScaleFactor: 1.0,
    maxTouchPoints: 0,
    hardwareConcurrency: 8,
    deviceMemoryGb: 16,
    webglVendor: 'Intel',
    webglRenderer: 'Mesa Intel(R) Arc(tm) Graphics (MTL)',
    defaultTimezone: 'Europe/London',
    defaultLocale: 'en-GB',
    sensorProfile: 'Linux X11 Workstation (No Mobile IMU)',
  },
};

export interface FingerprintIdentity {
  deviceId: string;
  presetId: DevicePresetId;
  webglVendor: string;
  webglRenderer: string;
  webglHash: string;
  canvasSeed: string;
  canvasHash: string;
  timezone: string;
  locale: string;
  screenWidth: number;
  screenHeight: number;
  deviceScaleFactor: number;
  maxTouchPoints: number;
  hardwareConcurrency: number;
  deviceMemoryGb: number;
  sensorProfile: string;
  userAgent: string;
  navigatorPlatform: string;
  vendor: string;
  stabilityStatus: 'locked' | 'recalibrated';
  lastVerifiedAt: number;
}

export type WorkspaceRole = 'owner' | 'admin' | 'operator' | 'viewer';

export type WorkspaceAuditAction =
  | 'profile_created'
  | 'profile_launched'
  | 'profile_edited'
  | 'profile_cloned'
  | 'profile_deleted'
  | 'cache_cleared'
  | 'fingerprint_recalibrated'
  | 'device_mode_switched'
  | 'session_exported'
  | 'session_imported'
  | 'role_changed'
  | 'access_revoked'
  | 'access_restored'
  | 'store_created'
  | 'store_updated'
  | 'store_launched';

export interface IsolatedProfile {
  id: string;
  name: string;
  clientWorkspace: string;
  partitionName: string;
  deviceMode: TabDeviceMode;
  fingerprint: FingerprintIdentity;
  proxyNote: string;
  notes: string;
  tags: string[];
  storageFootprintKb: number;
  cookieCount: number;
  cacheClearedAt: number | null;
  lastLaunchedAt: number | null;
  accessRevoked: boolean;
  createdAt: number;
  updatedAt: number;
}

export interface WorkspaceMember {
  id: string;
  displayName: string;
  email: string;
  role: WorkspaceRole;
  clientWorkspace: string;
  isRevoked: boolean;
  revokedAt: number | null;
  revokedReason: string;
  updatedAt: number;
}

export type StoreMarketplace =
  | 'shopify'
  | 'amazon'
  | 'ebay'
  | 'etsy'
  | 'tiktok_shop'
  | 'stripe'
  | 'custom';

export type StoreStatus = 'active' | 'warmup' | 'flagged' | 'paused';

export interface StoreIdentity {
  id: string;
  storeName: string;
  marketplace: StoreMarketplace;
  storeUrl: string;
  clientWorkspace: string;
  profileId: string;
  status: StoreStatus;
  tags: string[];
  notes: string;
  lastLaunchedAt: number | null;
  createdAt: number;
  updatedAt: number;
}

export interface WorkspaceAuditLogEntry {
  id: string;
  action: WorkspaceAuditAction;
  actor: string;
  clientWorkspace: string;
  targetId: string;
  targetLabel: string;
  detail: string;
  timestamp: number;
}

export interface ThreadPoolSnapshot {
  standardMaxThreads: number;
  activeThreads: number;
  queuedJobs: number;
}

export interface SafeProfileExportBundle {
  schema: 'silent-browser-profile-bundle-v1';
  exportedAt: string;
  profile: Omit<IsolatedProfile, 'partitionName'>;
  stores: StoreIdentity[];
}

export function deterministicHexHash(seedInput: string, length = 16): string {
  let h1 = 0x811c9dc5;
  let h2 = 0xdeadbeef;
  for (let i = 0; i < seedInput.length; i += 1) {
    const ch = seedInput.charCodeAt(i);
    h1 ^= ch;
    h1 = Math.imul(h1, 0x01000193);
    h2 ^= ch + (i << 1);
    h2 = Math.imul(h2, 0x85ebca6b);
  }
  const partA = (h1 >>> 0).toString(16).padStart(8, '0');
  const partB = (h2 >>> 0).toString(16).padStart(8, '0');
  const combined = `${partA}${partB}${((h1 ^ h2) >>> 0).toString(16).padStart(8, '0')}`;
  return combined.slice(0, length);
}

export function buildStableFingerprint(
  presetId: DevicePresetId,
  seed: string,
  now = Date.now(),
  stabilityStatus: 'locked' | 'recalibrated' = 'locked'
): FingerprintIdentity {
  const spec = DEVICE_PRESET_CATALOG[presetId] ?? DEVICE_PRESET_CATALOG.android_pixel;
  const normalizedSeed = String(seed || presetId).trim();
  const deviceId = `sbdev-${deterministicHexHash(`dev:${presetId}:${normalizedSeed}`, 12)}`;
  const canvasSeed = deterministicHexHash(`canvas-seed:${presetId}:${normalizedSeed}`, 12);
  const canvasHash = deterministicHexHash(`canvas-hash:${presetId}:${canvasSeed}`, 16);
  const webglHash = deterministicHexHash(
    `webgl:${spec.webglVendor}:${spec.webglRenderer}:${normalizedSeed}`,
    16
  );

  return {
    deviceId,
    presetId: spec.id,
    webglVendor: spec.webglVendor,
    webglRenderer: spec.webglRenderer,
    webglHash,
    canvasSeed,
    canvasHash,
    timezone: spec.defaultTimezone,
    locale: spec.defaultLocale,
    screenWidth: spec.screenWidth,
    screenHeight: spec.screenHeight,
    deviceScaleFactor: spec.deviceScaleFactor,
    maxTouchPoints: spec.maxTouchPoints,
    hardwareConcurrency: spec.hardwareConcurrency,
    deviceMemoryGb: spec.deviceMemoryGb,
    sensorProfile: spec.sensorProfile,
    userAgent: spec.userAgent,
    navigatorPlatform: spec.navigatorPlatform,
    vendor: spec.vendor,
    stabilityStatus,
    lastVerifiedAt: now,
  };
}

export function resolvePresetForTabDeviceMode(mode: TabDeviceMode): DevicePresetSpec {
  switch (mode) {
    case 'mobile_android':
      return DEVICE_PRESET_CATALOG.android_pixel;
    case 'mobile_ios':
      return DEVICE_PRESET_CATALOG.ios_iphone;
    case 'desktop_macos':
      return DEVICE_PRESET_CATALOG.desktop_macos;
    case 'desktop_linux':
      return DEVICE_PRESET_CATALOG.desktop_linux;
    case 'desktop_windows':
    default:
      return DEVICE_PRESET_CATALOG.desktop_windows;
  }
}

export function buildDeterministicFingerprintShim(
  fingerprint: FingerprintIdentity,
  overrideMode?: TabDeviceMode | null
): string {
  const activeSpec = overrideMode
    ? resolvePresetForTabDeviceMode(overrideMode)
    : DEVICE_PRESET_CATALOG[fingerprint.presetId] ?? DEVICE_PRESET_CATALOG.desktop_windows;

  const ua = overrideMode ? activeSpec.userAgent : fingerprint.userAgent;
  const platform = overrideMode ? activeSpec.navigatorPlatform : fingerprint.navigatorPlatform;
  const vendor = overrideMode ? activeSpec.vendor : fingerprint.vendor;
  const width = overrideMode ? activeSpec.screenWidth : fingerprint.screenWidth;
  const height = overrideMode ? activeSpec.screenHeight : fingerprint.screenHeight;
  const dpr = overrideMode ? activeSpec.deviceScaleFactor : fingerprint.deviceScaleFactor;
  const touchPoints = overrideMode ? activeSpec.maxTouchPoints : fingerprint.maxTouchPoints;
  const isMobile = activeSpec.platformKind === 'mobile';

  const payload = JSON.stringify({
    deviceId: fingerprint.deviceId,
    ua,
    platform,
    vendor,
    width,
    height,
    dpr,
    touchPoints,
    isMobile,
    hardwareConcurrency: fingerprint.hardwareConcurrency,
    deviceMemoryGb: fingerprint.deviceMemoryGb,
    webglVendor: fingerprint.webglVendor,
    webglRenderer: fingerprint.webglRenderer,
    canvasSeed: fingerprint.canvasSeed,
    timezone: fingerprint.timezone,
    locale: fingerprint.locale,
  });

  return `(function(){
    try {
      const cfg = ${payload};
      const def = function(obj, prop, val) {
        try { Object.defineProperty(obj, prop, { get: function(){ return val; }, configurable: true }); } catch(e) {}
      };
      def(navigator, 'userAgent', cfg.ua);
      def(navigator, 'platform', cfg.platform);
      def(navigator, 'vendor', cfg.vendor);
      def(navigator, 'maxTouchPoints', cfg.touchPoints);
      def(navigator, 'hardwareConcurrency', cfg.hardwareConcurrency);
      def(navigator, 'deviceMemory', cfg.deviceMemoryGb);
      def(navigator, 'language', cfg.locale);
      def(navigator, 'languages', [cfg.locale, cfg.locale.split('-')[0] || 'en']);
      def(window, 'devicePixelRatio', cfg.dpr);
      if (typeof screen !== 'undefined') {
        def(screen, 'width', cfg.width);
        def(screen, 'height', cfg.height);
        def(screen, 'availWidth', cfg.width);
        def(screen, 'availHeight', cfg.height);
      }
      if (cfg.isMobile && !('ontouchstart' in window)) {
        try { window.ontouchstart = null; } catch(e) {}
      }
      if (typeof WebGLRenderingContext !== 'undefined') {
        const origGetParam = WebGLRenderingContext.prototype.getParameter;
        WebGLRenderingContext.prototype.getParameter = function(param) {
          if (param === 37445) return cfg.webglVendor;
          if (param === 37446) return cfg.webglRenderer;
          return origGetParam.apply(this, arguments);
        };
      }
      if (typeof WebGL2RenderingContext !== 'undefined') {
        const origGetParam2 = WebGL2RenderingContext.prototype.getParameter;
        WebGL2RenderingContext.prototype.getParameter = function(param) {
          if (param === 37445) return cfg.webglVendor;
          if (param === 37446) return cfg.webglRenderer;
          return origGetParam2.apply(this, arguments);
        };
      }
      if (typeof Intl !== 'undefined' && Intl.DateTimeFormat) {
        const origResolved = Intl.DateTimeFormat.prototype.resolvedOptions;
        Intl.DateTimeFormat.prototype.resolvedOptions = function() {
          const base = origResolved.apply(this, arguments);
          return Object.assign({}, base, { timeZone: cfg.timezone, locale: cfg.locale });
        };
      }
      window.__SILENT_PROFILE_IDENTITY__ = {
        deviceId: cfg.deviceId,
        canvasSeed: cfg.canvasSeed,
        timezone: cfg.timezone,
        isMobile: cfg.isMobile
      };
    } catch(e) {}
  })();`;
}

export async function runWithConcurrencyLimit<T, R>(
  items: T[],
  limit = STANDARD_MAX_THREADS,
  worker: (item: T, index: number) => Promise<R>
): Promise<R[]> {
  const safeLimit = Math.max(1, Math.min(limit, STANDARD_MAX_THREADS));
  const results: R[] = new Array(items.length);
  let cursor = 0;

  async function next(): Promise<void> {
    while (cursor < items.length) {
      const idx = cursor;
      cursor += 1;
      results[idx] = await worker(items[idx], idx);
    }
  }

  const runners = Array.from({ length: Math.min(safeLimit, items.length) }, () => next());
  await Promise.all(runners);
  return results;
}

export function serializeSafeProfileBundle(
  profile: IsolatedProfile,
  linkedStores: StoreIdentity[] = []
): SafeProfileExportBundle {
  const { partitionName: _partitionOmitted, ...safeProfile } = profile;
  return {
    schema: 'silent-browser-profile-bundle-v1',
    exportedAt: new Date().toISOString(),
    profile: {
      ...safeProfile,
      proxyNote: safeProfile.proxyNote || '',
    },
    stores: linkedStores.map((s) => ({ ...s })),
  };
}

export function parseSafeProfileBundle(rawJson: string): SafeProfileExportBundle {
  const parsed = JSON.parse(rawJson) as Partial<SafeProfileExportBundle>;
  if (!parsed || parsed.schema !== 'silent-browser-profile-bundle-v1' || !parsed.profile) {
    throw new Error('Invalid Silent Browser profile bundle format.');
  }
  const fp = parsed.profile.fingerprint;
  if (!fp || !fp.deviceId || !fp.webglHash || !fp.canvasHash) {
    throw new Error('Profile bundle is missing deterministic fingerprint identity fields.');
  }
  return parsed as SafeProfileExportBundle;
}

import { BookmarkRecord, BrowserSettings, BrowserTabState, normalizeSearchEngineId } from './types';

export const QR_SYNC_DEFAULT_TTL_SECONDS = 300;
export const QR_SYNC_RELAY_BASE_URL = 'https://browser.silentbot.online/api/sync.php';

const MAX_QR_URI_LENGTH = 1850;
const PBKDF2_ITERATIONS = 100_000;
const AES_KEY_BITS = 256;
const GCM_IV_BYTES = 12;
const SALT_BYTES = 16;
const SESSION_ID_BYTES = 8;
const PAIRING_ALPHABET = '23456789ABCDEFGHJKLMNPQRSTUVWXYZ';

export interface QrSyncPrivacySettings {
  engineMode: string;
  searchEngineId: string;
  adblockEnabled: boolean;
  fingerprintShieldEnabled: boolean;
  httpsEverywhereEnabled: boolean;
  javascriptEnabled: boolean;
  thirdPartyCookiesBlocked: boolean;
  doNotTrackEnabled: boolean;
  antiScamProtectionEnabled: boolean;
  shieldedIpEnabled: boolean;
  activeRelayLocation: string;
  cleanStealthMode: boolean;
  suggestionsEnabled: boolean;
  alwaysIncognito: boolean;
  autoPurgeOnTabClosure: boolean;
  selectedUserAgent: string;
}

export interface QrSyncBookmarkItem {
  title: string;
  url: string;
  folder: string;
  category: string;
  isPinned: boolean;
}

export interface QrSyncTabItem {
  title: string;
  url: string;
  isPinned?: boolean;
}

export interface QrSyncPayload {
  version: number;
  sessionId: string;
  origin: string;
  createdAtMs: number;
  expiresAtMs: number;
  bookmarksIncluded: boolean;
  settingsIncluded: boolean;
  tabsIncluded?: boolean;
  bookmarks: QrSyncBookmarkItem[];
  privacySettings?: QrSyncPrivacySettings | null;
  openTabs?: QrSyncTabItem[];
}

export interface QrSyncEnvelope {
  sessionId: string;
  expSec: number;
  saltB64: string;
  ivB64: string;
  ctB64: string;
}

export interface QrSyncGeneratedSession {
  sessionId: string;
  qrPayload: string;
  pairingCode: string;
  createdAtMs: number;
  expiresAtMs: number;
  expiresAtSec: number;
  saltB64: string;
  ivB64: string;
  ctB64: string;
  bookmarkCount: number;
  tabCount: number;
  wasTruncatedForQrCapacity: boolean;
  payloadBytes: number;
}

export interface ParsedQrSyncInput {
  sessionId: string;
  expSec: number | null;
  saltB64: string | null;
  ivB64: string | null;
  ctB64: string | null;
  isRelayOnly: boolean;
}

function getSubtleCrypto(): SubtleCrypto {
  const cryptoObj = globalThis.crypto;
  if (!cryptoObj?.subtle) {
    throw new Error('Web Crypto SubtleCrypto API is unavailable in this environment.');
  }
  return cryptoObj.subtle;
}

function toArrayBuffer(bytes: Uint8Array): ArrayBuffer {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  return copy.buffer;
}

export function base64UrlEncode(bytes: Uint8Array): string {
  if (bytes.length === 0) return '';
  let binary = '';
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  const b64 = typeof btoa === 'function'
    ? btoa(binary)
    : Buffer.from(bytes).toString('base64');
  return b64.replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export function base64UrlDecode(encoded: string): Uint8Array {
  const clean = encoded.trim().replace(/-/g, '+').replace(/_/g, '/');
  if (!clean) return new Uint8Array(0);
  const padLen = (4 - (clean.length % 4)) % 4;
  const padded = clean + '='.repeat(padLen);
  if (typeof atob === 'function') {
    const bin = atob(padded);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) {
      out[i] = bin.charCodeAt(i);
    }
    return out;
  }
  return new Uint8Array(Buffer.from(padded, 'base64'));
}

export function normalizePairingCode(code: string): string {
  return String(code ?? '').trim().toUpperCase().replace(/[-\s]/g, '');
}

export function formatPairingCodeInput(raw: string): string {
  const cleaned = String(raw ?? '')
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, '')
    .slice(0, 12);
  const parts: string[] = [];
  for (let i = 0; i < cleaned.length; i += 4) {
    parts.push(cleaned.slice(i, i + 4));
  }
  return parts.join('-');
}

function generatePairingCode(): string {
  const randomBytes = new Uint8Array(12);
  globalThis.crypto.getRandomValues(randomBytes);
  let out = '';
  for (let i = 0; i < 12; i++) {
    out += PAIRING_ALPHABET[randomBytes[i] % PAIRING_ALPHABET.length];
  }
  randomBytes.fill(0);
  return `${out.slice(0, 4)}-${out.slice(4, 8)}-${out.slice(8, 12)}`;
}

async function gzipBytes(input: Uint8Array): Promise<Uint8Array> {
  if (typeof CompressionStream === 'undefined') {
    return input;
  }
  const cs = new CompressionStream('gzip');
  const writer = cs.writable.getWriter();
  // Node's Web Streams implementation rejects a bare ArrayBuffer here while
  // browsers accept it. Uint8Array is a portable BufferSource for both.
  await writer.write(input as unknown as BufferSource);
  await writer.close();
  const ab = await new Response(cs.readable).arrayBuffer();
  return new Uint8Array(ab);
}

async function gunzipBytes(input: Uint8Array): Promise<Uint8Array> {
  if (input.length < 2 || input[0] !== 0x1f || input[1] !== 0x8b) {
    return input;
  }
  if (typeof DecompressionStream === 'undefined') {
    throw new Error('GZIP DecompressionStream is unavailable in this environment.');
  }
  const ds = new DecompressionStream('gzip');
  const writer = ds.writable.getWriter();
  await writer.write(input as unknown as BufferSource);
  await writer.close();
  const ab = await new Response(ds.readable).arrayBuffer();
  return new Uint8Array(ab);
}

async function deriveSyncAesKey(
  pairingCode: string,
  salt: Uint8Array,
  sessionId: string,
  expiresAtSec: number,
  usage: KeyUsage[]
): Promise<CryptoKey> {
  const subtle = getSubtleCrypto();
  const normalized = normalizePairingCode(pairingCode);
  const encoder = new TextEncoder();
  const keyMaterial = encoder.encode(`${normalized}|${sessionId}|${expiresAtSec}`);
  try {
    const baseKey = await subtle.importKey(
      'raw',
      toArrayBuffer(keyMaterial),
      { name: 'PBKDF2' },
      false,
      ['deriveKey']
    );
    return await subtle.deriveKey(
      {
        name: 'PBKDF2',
        salt: toArrayBuffer(salt),
        iterations: PBKDF2_ITERATIONS,
        hash: 'SHA-256',
      },
      baseKey,
      {
        name: 'AES-GCM',
        length: AES_KEY_BITS,
      },
      false,
      usage
    );
  } finally {
    keyMaterial.fill(0);
  }
}

function buildAadBytes(sessionId: string, expiresAtSec: number): Uint8Array {
  return new TextEncoder().encode(`SB_SYNC_V1|${sessionId}|${expiresAtSec}`);
}

export function parseSyncQrInput(rawInput: string): ParsedQrSyncInput {
  const trimmed = String(rawInput ?? '').trim();
  if (!trimmed) {
    throw new Error('Scan or paste a Silent Browser QR sync URI or session ID.');
  }

  if (!trimmed.includes('://') && !trimmed.includes('?')) {
    return {
      sessionId: trimmed,
      expSec: null,
      saltB64: null,
      ivB64: null,
      ctB64: null,
      isRelayOnly: true,
    };
  }

  let query = '';
  if (trimmed.startsWith('silentbrowser://sync?')) {
    query = trimmed.slice('silentbrowser://sync?'.length);
  } else if (trimmed.startsWith('https://browser.silentbot.online/') && trimmed.includes('?')) {
    query = trimmed.slice(trimmed.indexOf('?') + 1);
  } else {
    throw new Error('Unrecognized Silent Browser QR sync URI.');
  }

  const params = new URLSearchParams(query);
  const version = params.get('v') || '1';
  if (version !== '1') {
    throw new Error(`Unsupported QR sync protocol version: ${version}`);
  }

  const sessionId = (params.get('id') || params.get('sid') || '').trim();
  if (!sessionId) {
    throw new Error('Missing session identifier in QR sync URI.');
  }

  const expRaw = params.get('exp');
  const expSec = expRaw !== null && /^\d+$/.test(expRaw) ? Number(expRaw) : null;
  const saltB64 = params.get('salt');
  const ivB64 = params.get('iv');
  const ctB64 = params.get('ct');
  const isRelayOnly = !saltB64 || !ivB64 || !ctB64;

  return {
    sessionId,
    expSec,
    saltB64,
    ivB64,
    ctB64,
    isRelayOnly,
  };
}

export async function decryptEnvelope(
  envelope: QrSyncEnvelope,
  pairingCode: string,
  nowMs: number = Date.now()
): Promise<QrSyncPayload> {
  const nowSec = Math.floor(nowMs / 1000);
  if (nowSec > envelope.expSec) {
    throw new Error('Temporary QR sync session has expired. Generate a fresh code.');
  }

  const salt = base64UrlDecode(envelope.saltB64);
  const iv = base64UrlDecode(envelope.ivB64);
  const ciphertext = base64UrlDecode(envelope.ctB64);

  if (iv.length !== GCM_IV_BYTES || salt.length < 8) {
    throw new Error('Malformed cryptographic envelope parameters.');
  }

  const key = await deriveSyncAesKey(
    pairingCode,
    salt,
    envelope.sessionId,
    envelope.expSec,
    ['decrypt']
  );

  const subtle = getSubtleCrypto();
  let decryptedBuf: ArrayBuffer;
  try {
    decryptedBuf = await subtle.decrypt(
      {
        name: 'AES-GCM',
        iv: toArrayBuffer(iv),
        additionalData: toArrayBuffer(buildAadBytes(envelope.sessionId, envelope.expSec)),
        tagLength: 128,
      },
      key,
      toArrayBuffer(ciphertext)
    );
  } catch {
    throw new Error('Invalid pairing code or tampered QR payload.');
  }

  const plainCompressed = new Uint8Array(decryptedBuf);
  const jsonBytes = await gunzipBytes(plainCompressed);
  const jsonStr = new TextDecoder().decode(jsonBytes);
  jsonBytes.fill(0);

  const parsed = JSON.parse(jsonStr) as QrSyncPayload;
  if (!parsed || parsed.version !== 1 || !parsed.sessionId) {
    throw new Error('Invalid decrypted QR sync payload structure.');
  }
  return parsed;
}

export async function decryptSyncUri(
  qrUri: string,
  pairingCode: string,
  nowMs: number = Date.now()
): Promise<QrSyncPayload> {
  const parsed = parseSyncQrInput(qrUri);
  if (parsed.isRelayOnly || parsed.expSec === null || !parsed.saltB64 || !parsed.ivB64 || !parsed.ctB64) {
    throw new Error('QR payload uses relay mode and requires fetching the encrypted envelope first.');
  }
  return decryptEnvelope(
    {
      sessionId: parsed.sessionId,
      expSec: parsed.expSec,
      saltB64: parsed.saltB64,
      ivB64: parsed.ivB64,
      ctB64: parsed.ctB64,
    },
    pairingCode,
    nowMs
  );
}

export async function generateDesktopSyncSession(options: {
  bookmarks: BookmarkRecord[];
  settings: BrowserSettings;
  tabs: BrowserTabState[];
  includeBookmarks: boolean;
  includeSettings: boolean;
  includeTabs: boolean;
  ttlSeconds?: number;
  nowMs?: number;
}): Promise<QrSyncGeneratedSession> {
  const {
    bookmarks,
    settings,
    tabs,
    includeBookmarks,
    includeSettings,
    includeTabs,
    ttlSeconds = QR_SYNC_DEFAULT_TTL_SECONDS,
    nowMs = Date.now(),
  } = options;

  if (!includeBookmarks && !includeSettings && !includeTabs) {
    throw new Error('Select Bookmarks, Privacy Settings, or Open Tabs to sync.');
  }

  const safeTtl = Math.min(900, Math.max(30, Math.round(ttlSeconds)));
  const expiresAtSec = Math.floor(nowMs / 1000) + safeTtl;
  const expiresAtMs = expiresAtSec * 1000;

  const sessionIdBytes = new Uint8Array(SESSION_ID_BYTES);
  const salt = new Uint8Array(SALT_BYTES);
  const iv = new Uint8Array(GCM_IV_BYTES);
  globalThis.crypto.getRandomValues(sessionIdBytes);
  globalThis.crypto.getRandomValues(salt);
  globalThis.crypto.getRandomValues(iv);

  const sessionId = base64UrlEncode(sessionIdBytes);
  const pairingCode = generatePairingCode();
  const key = await deriveSyncAesKey(pairingCode, salt, sessionId, expiresAtSec, ['encrypt']);

  const candidateBookmarks: QrSyncBookmarkItem[] = includeBookmarks
    ? [...bookmarks]
        .sort((a, b) => Number(b.isPinned) - Number(a.isPinned) || b.clientTimestamp - a.clientTimestamp)
        .map((bm) => ({
          title: (bm.title || bm.url).slice(0, 80),
          url: bm.url.slice(0, 256),
          folder: (bm.folder || 'Favorites').slice(0, 40),
          category: 'Synced',
          isPinned: Boolean(bm.isPinned),
        }))
    : [];

  const candidateTabs: QrSyncTabItem[] = includeTabs
    ? tabs
        .filter(
          (t) =>
            !t.isIncognito &&
            !t.isHome &&
            /^https?:\/\//i.test((t.url || '').trim())
        )
        .slice(0, 25)
        .map((t) => ({
          title: (t.title || t.url).slice(0, 80),
          url: t.url.trim().slice(0, 256),
          isPinned: false,
        }))
    : [];

  const privacySnapshot: QrSyncPrivacySettings | null = includeSettings
    ? {
        engineMode: 'MULTI_ENGINE',
        searchEngineId: normalizeSearchEngineId(settings.searchEngine),
        adblockEnabled: Boolean(settings.adblockEnabled),
        fingerprintShieldEnabled: Boolean(settings.fingerprintShield),
        httpsEverywhereEnabled: Boolean(settings.httpsEverywhere),
        javascriptEnabled: true,
        thirdPartyCookiesBlocked: true,
        doNotTrackEnabled: Boolean(settings.dntEnabled),
        antiScamProtectionEnabled: Boolean(settings.antiScamEnabled),
        shieldedIpEnabled: false,
        activeRelayLocation: 'Zurich, Switzerland',
        cleanStealthMode: Boolean(settings.cleanStealthMode),
        suggestionsEnabled: true,
        alwaysIncognito: Boolean(settings.alwaysIncognito),
        autoPurgeOnTabClosure: Boolean(settings.autoPurgeOnExit),
        selectedUserAgent: settings.userAgentProfile || 'Silent Desktop Stealth',
      }
    : null;

  let includedBookmarks = candidateBookmarks.length;
  let includedTabs = candidateTabs.length;
  let wasTruncated = false;
  let encodedUri = '';
  let ctB64 = '';
  const saltB64 = base64UrlEncode(salt);
  const ivB64 = base64UrlEncode(iv);
  const subtle = getSubtleCrypto();

  while (true) {
    const payload: QrSyncPayload = {
      version: 1,
      sessionId,
      origin: 'desktop',
      createdAtMs: nowMs,
      expiresAtMs,
      bookmarksIncluded: includeBookmarks,
      settingsIncluded: includeSettings,
      tabsIncluded: includeTabs,
      bookmarks: candidateBookmarks.slice(0, includedBookmarks),
      privacySettings: privacySnapshot,
      openTabs: candidateTabs.slice(0, includedTabs),
    };

    const jsonBytes = new TextEncoder().encode(JSON.stringify(payload));
    const compressed = await gzipBytes(jsonBytes);
    jsonBytes.fill(0);

    const ctBuf = await subtle.encrypt(
      {
        name: 'AES-GCM',
        iv: toArrayBuffer(iv),
        additionalData: toArrayBuffer(buildAadBytes(sessionId, expiresAtSec)),
        tagLength: 128,
      },
      key,
      toArrayBuffer(compressed)
    );
    compressed.fill(0);

    ctB64 = base64UrlEncode(new Uint8Array(ctBuf));
    encodedUri =
      `silentbrowser://sync?v=1&id=${encodeURIComponent(sessionId)}` +
      `&exp=${expiresAtSec}&salt=${saltB64}&iv=${ivB64}&ct=${ctB64}`;

    if (encodedUri.length <= MAX_QR_URI_LENGTH || (includedBookmarks === 0 && includedTabs === 0)) {
      break;
    }
    wasTruncated = true;
    if (includedBookmarks > 0) {
      includedBookmarks = includedBookmarks > 12 ? Math.floor((includedBookmarks * 2) / 3) : includedBookmarks - 1;
    } else if (includedTabs > 0) {
      includedTabs = includedTabs > 6 ? Math.floor((includedTabs * 2) / 3) : includedTabs - 1;
    }
  }

  return {
    sessionId,
    qrPayload: encodedUri,
    pairingCode,
    createdAtMs: nowMs,
    expiresAtMs,
    expiresAtSec,
    saltB64,
    ivB64,
    ctB64,
    bookmarkCount: includedBookmarks,
    tabCount: includedTabs,
    wasTruncatedForQrCapacity: wasTruncated,
    payloadBytes: new TextEncoder().encode(encodedUri).length,
  };
}

export async function pushRelayEnvelope(
  session: QrSyncGeneratedSession,
  ttlSeconds: number = QR_SYNC_DEFAULT_TTL_SECONDS,
  endpoint: string = QR_SYNC_RELAY_BASE_URL
): Promise<boolean> {
  try {
    const res = await fetch(endpoint, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
      },
      body: JSON.stringify({
        action: 'push',
        sid: session.sessionId,
        session_id: session.sessionId,
        exp: session.expiresAtSec,
        ttl: ttlSeconds,
        salt: session.saltB64,
        iv: session.ivB64,
        ciphertext: session.ctB64,
        ct: session.ctB64,
        origin: 'desktop',
      }),
    });
    if (!res.ok) return false;
    const data = (await res.json()) as { ok?: boolean };
    return data.ok !== false;
  } catch {
    return false;
  }
}

export async function pullRelayEnvelope(
  sessionId: string,
  endpoint: string = QR_SYNC_RELAY_BASE_URL
): Promise<QrSyncEnvelope> {
  const cleanId = sessionId.trim();
  const res = await fetch(endpoint, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'application/json',
    },
    body: JSON.stringify({
      action: 'pull',
      sid: cleanId,
      session_id: cleanId,
    }),
  });
  const data = (await res.json()) as {
    ok?: boolean;
    error?: string;
    session?: { sid?: string; session_id?: string; exp?: number; salt?: string; iv?: string; ct?: string; ciphertext?: string };
    sid?: string;
    session_id?: string;
    exp?: number;
    salt?: string;
    iv?: string;
    ct?: string;
    ciphertext?: string;
  };
  if (!res.ok || data.ok === false) {
    throw new Error(data.error || `Relay session unavailable or already burned (HTTP ${res.status}).`);
  }
  const src = data.session ?? data;
  const ctVal = src.ciphertext || src.ct;
  if (!src.exp || !src.salt || !src.iv || !ctVal) {
    throw new Error('Incomplete encrypted relay envelope received.');
  }
  return {
    sessionId: src.sid || src.session_id || cleanId,
    expSec: Number(src.exp),
    saltB64: src.salt,
    ivB64: src.iv,
    ctB64: ctVal,
  };
}

export async function burnRelaySession(
  sessionId: string,
  endpoint: string = QR_SYNC_RELAY_BASE_URL
): Promise<void> {
  try {
    await fetch(`${endpoint}?action=burn&sid=${encodeURIComponent(sessionId.trim())}`, {
      method: 'DELETE',
      headers: { Accept: 'application/json' },
    });
  } catch {
    // Best-effort relay purge
  }
}

export function mapQrPrivacyToDesktopPatch(
  privacy: QrSyncPrivacySettings
): Partial<BrowserSettings> {
  return {
    searchEngine: normalizeSearchEngineId(privacy.searchEngineId),
    adblockEnabled: Boolean(privacy.adblockEnabled),
    fingerprintShield: Boolean(privacy.fingerprintShieldEnabled),
    httpsEverywhere: Boolean(privacy.httpsEverywhereEnabled),
    dntEnabled: Boolean(privacy.doNotTrackEnabled),
    antiScamEnabled: Boolean(privacy.antiScamProtectionEnabled),
    alwaysIncognito: Boolean(privacy.alwaysIncognito),
    autoPurgeOnExit: Boolean(privacy.autoPurgeOnTabClosure),
    cleanStealthMode: Boolean(privacy.cleanStealthMode),
  };
}

/**
 * Silent Browser - Encrypted Configuration & Data Portability Utility
 *
 * Implements non-cloud data portability using the Web Crypto API (AES-GCM with
 * PBKDF2 key derivation) across Desktop (Electron Main & Renderer) and Web Portal.
 */

export interface EncryptedConfigEnvelope {
  version: number;
  cipher: 'AES-GCM';
  kdf: 'PBKDF2';
  iterations: number;
  salt: string;       // Base64-encoded 16-byte PBKDF2 salt
  iv: string;         // Base64-encoded 12-byte initialization vector
  ciphertext: string; // Base64-encoded AES-GCM ciphertext + auth tag
  exportedAt?: string;
  app?: string;
}

export interface ExportableBrowserConfig {
  version: number;
  exportedAt: string;
  accountEmail?: string | null;
  settings?: Record<string, unknown>;
  bookmarks?: Array<{
    id?: number;
    title: string;
    url: string;
    folder?: string;
    clientTimestamp?: number;
  }>;
  history?: Array<{
    id?: number;
    title: string;
    url: string;
    visitCount?: number;
    clientTimestamp?: number;
  }>;
  proxyConfig?: Record<string, unknown>;
  meta?: Record<string, unknown>;
}

const DEFAULT_ITERATIONS = 100000;
const SALT_BYTE_LENGTH = 16;
const IV_BYTE_LENGTH = 12; // 96 bits for AES-GCM
const KEY_LENGTH_BITS = 256;

/**
 * Returns the environment's Web Crypto instance (Node 18+, Electron, or Browser).
 */
function getWebCrypto(): {
  subtle: any;
  getRandomValues: (array: Uint8Array) => Uint8Array;
} {
  if (typeof globalThis !== 'undefined' && globalThis.crypto && globalThis.crypto.subtle) {
    return globalThis.crypto as any;
  }
  if (typeof window !== 'undefined' && window.crypto && window.crypto.subtle) {
    return window.crypto as any;
  }
  throw new Error('Web Crypto API (crypto.subtle) is not available in the current runtime environment.');
}

/**
 * Converts a Uint8Array into a Base64 string across Node.js and Browser environments.
 */
export function uint8ArrayToBase64(bytes: Uint8Array): string {
  if (typeof Buffer !== 'undefined') {
    return Buffer.from(bytes).toString('base64');
  }
  let binary = '';
  const len = bytes.byteLength;
  for (let i = 0; i < len; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

/**
 * Converts a Base64 string into a Uint8Array across Node.js and Browser environments.
 */
export function base64ToUint8Array(base64: string): Uint8Array {
  if (typeof Buffer !== 'undefined') {
    const buf = Buffer.from(base64, 'base64');
    return new Uint8Array(buf.buffer, buf.byteOffset, buf.byteLength);
  }
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

/**
 * Derives a 256-bit AES-GCM key from a user passphrase and salt using PBKDF2 with SHA-256.
 */
async function deriveAesGcmKey(
  subtle: any,
  passphrase: string,
  salt: Uint8Array,
  iterations: number
): Promise<any> {
  const encoder = new TextEncoder();
  const passwordKey = await subtle.importKey(
    'raw',
    encoder.encode(passphrase),
    { name: 'PBKDF2' },
    false,
    ['deriveKey']
  );

  return subtle.deriveKey(
    {
      name: 'PBKDF2',
      salt: salt,
      iterations: iterations,
      hash: 'SHA-256',
    },
    passwordKey,
    { name: 'AES-GCM', length: KEY_LENGTH_BITS },
    false,
    ['encrypt', 'decrypt']
  );
}

/**
 * Encrypts an arbitrary configuration or sync object using Web Crypto AES-GCM.
 *
 * @param data Object containing browser configuration, bookmarks, settings, or sync payload.
 * @param key User passphrase used to derive the 256-bit AES-GCM encryption key.
 * @returns JSON envelope string containing algorithm parameters, salt, IV, and ciphertext.
 */
export async function encryptConfig(
  data: object,
  key: string
): Promise<string> {
  if (!key || typeof key !== 'string') {
    throw new Error('Encryption key must be a non-empty string.');
  }
  if (!data || typeof data !== 'object') {
    throw new Error('Configuration data must be a valid object.');
  }

  const cryptoObj = getWebCrypto();
  const subtle = cryptoObj.subtle;

  const salt = new Uint8Array(SALT_BYTE_LENGTH);
  cryptoObj.getRandomValues(salt);

  const iv = new Uint8Array(IV_BYTE_LENGTH);
  cryptoObj.getRandomValues(iv);

  const aesKey = await deriveAesGcmKey(subtle, key, salt, DEFAULT_ITERATIONS);

  const jsonString = JSON.stringify(data);
  const plaintext = new TextEncoder().encode(jsonString);

  const ciphertextBuffer = await subtle.encrypt(
    {
      name: 'AES-GCM',
      iv: iv,
      tagLength: 128,
    },
    aesKey,
    plaintext
  );

  const envelope: EncryptedConfigEnvelope = {
    version: 1,
    cipher: 'AES-GCM',
    kdf: 'PBKDF2',
    iterations: DEFAULT_ITERATIONS,
    salt: uint8ArrayToBase64(salt),
    iv: uint8ArrayToBase64(iv),
    ciphertext: uint8ArrayToBase64(new Uint8Array(ciphertextBuffer)),
    exportedAt: new Date().toISOString(),
    app: 'Silent Browser',
  };

  return JSON.stringify(envelope, null, 2);
}

/**
 * Decrypts an encrypted configuration envelope string or object using Web Crypto AES-GCM.
 *
 * @param data Serialized JSON envelope string or envelope object.
 * @param key User passphrase used to derive the 256-bit AES-GCM decryption key.
 * @returns The original decrypted configuration object.
 */
export async function decryptConfig(
  data: string | object,
  key: string
): Promise<object> {
  if (!key || typeof key !== 'string') {
    throw new Error('Decryption key must be a non-empty string.');
  }

  let envelope: EncryptedConfigEnvelope;
  if (typeof data === 'string') {
    try {
      envelope = JSON.parse(data) as EncryptedConfigEnvelope;
    } catch {
      throw new Error('Failed to parse encrypted payload: input is not valid JSON.');
    }
  } else if (typeof data === 'object' && data !== null) {
    envelope = data as EncryptedConfigEnvelope;
  } else {
    throw new Error('Invalid input: expected encrypted JSON string or envelope object.');
  }

  if (
    !envelope ||
    envelope.cipher !== 'AES-GCM' ||
    !envelope.salt ||
    !envelope.iv ||
    !envelope.ciphertext
  ) {
    throw new Error('Unsupported or malformed encrypted payload envelope: missing required AES-GCM parameters.');
  }

  const cryptoObj = getWebCrypto();
  const subtle = cryptoObj.subtle;

  const salt = base64ToUint8Array(envelope.salt);
  const iv = base64ToUint8Array(envelope.iv);
  const ciphertext = base64ToUint8Array(envelope.ciphertext);
  const iterations =
    typeof envelope.iterations === 'number' && envelope.iterations > 0
      ? envelope.iterations
      : DEFAULT_ITERATIONS;

  const aesKey = await deriveAesGcmKey(subtle, key, salt, iterations);

  let decryptedBuffer: ArrayBuffer;
  try {
    decryptedBuffer = await subtle.decrypt(
      {
        name: 'AES-GCM',
        iv: iv,
        tagLength: 128,
      },
      aesKey,
      ciphertext
    );
  } catch {
    throw new Error('Decryption failed: invalid key/passphrase or corrupted configuration file.');
  }

  const decryptedText = new TextDecoder().decode(decryptedBuffer);
  try {
    return JSON.parse(decryptedText) as object;
  } catch {
    throw new Error('Decrypted payload does not contain valid JSON configuration data.');
  }
}

/**
 * Computes a lowercase hex SHA-256 digest of a UTF-8 string using Web Crypto API.
 */
export async function computeSha256Hex(content: string): Promise<string> {
  const cryptoObj = getWebCrypto();
  const bytes = new TextEncoder().encode(content);
  const digestBuffer = await cryptoObj.subtle.digest('SHA-256', bytes);
  const hashBytes = new Uint8Array(digestBuffer);
  let hex = '';
  for (let i = 0; i < hashBytes.length; i++) {
    hex += hashBytes[i].toString(16).padStart(2, '0');
  }
  return hex;
}

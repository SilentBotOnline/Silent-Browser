import Database from 'better-sqlite3';
import { safeStorage } from 'electron';
import crypto from 'node:crypto';
import {
  BackupActionType,
  BackupHistoryRecord,
  BookmarkRecord,
  buildStableFingerprint,
  DevicePresetId,
  DownloadScanRecord,
  FingerprintIdentity,
  HistoryRecord,
  IsolatedProfile,
  parseSafeProfileBundle,
  ProfileSecuritySettings,
  RecordBackupHistoryPayload,
  SafeProfileExportBundle,
  ScanVerdict,
  serializeSafeProfileBundle,
  StoreIdentity,
  StoreMarketplace,
  StoreStatus,
  TabDeviceMode,
  VaultDisplayEntry,
  WorkspaceAuditAction,
  WorkspaceAuditLogEntry,
  WorkspaceMember,
  WorkspaceRole,
} from '../../shared/types';
import { getDatabaseFilePath } from '../utils/paths';
import { log } from '../utils/logger';

export class DatabaseService {
  private db: Database.Database | null = null;
  private vaultUnlocked = false;

  initialize(): void {
    if (this.db) return;
    const dbPath = getDatabaseFilePath();
    this.db = new Database(dbPath);
    this.db.pragma('journal_mode = WAL');
    this.db.pragma('foreign_keys = ON');

    this.db.exec(`
      CREATE TABLE IF NOT EXISTS bookmarks (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        title TEXT NOT NULL,
        url TEXT NOT NULL UNIQUE,
        folder TEXT NOT NULL DEFAULT 'Favorites',
        is_pinned INTEGER NOT NULL DEFAULT 0,
        client_timestamp INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS history (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        title TEXT NOT NULL,
        url TEXT NOT NULL UNIQUE,
        visit_count INTEGER NOT NULL DEFAULT 1,
        client_timestamp INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS vault_entries (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        origin TEXT NOT NULL,
        username TEXT NOT NULL,
        encrypted_password TEXT NOT NULL,
        notes TEXT NOT NULL DEFAULT '',
        updated_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS vault_settings (
        id INTEGER PRIMARY KEY CHECK (id = 1),
        passphrase_salt TEXT NOT NULL,
        passphrase_hash TEXT NOT NULL,
        updated_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS profile_security_settings (
        profile_id TEXT PRIMARY KEY,
        adblock_enabled INTEGER NOT NULL DEFAULT 1,
        vt_api_key TEXT NOT NULL DEFAULT '',
        updated_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS download_scans (
        id TEXT PRIMARY KEY,
        profile_id TEXT NOT NULL DEFAULT 'default',
        filename TEXT NOT NULL,
        file_path TEXT NOT NULL,
        url TEXT NOT NULL,
        sha256 TEXT NOT NULL,
        verdict TEXT NOT NULL,
        threat_name TEXT,
        timestamp INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS backup_history (
        id TEXT PRIMARY KEY,
        action TEXT NOT NULL,
        file_name TEXT NOT NULL,
        sha256 TEXT NOT NULL,
        byte_size INTEGER NOT NULL DEFAULT 0,
        item_count INTEGER NOT NULL DEFAULT 0,
        cipher TEXT NOT NULL DEFAULT 'AES-256-GCM',
        source TEXT NOT NULL DEFAULT 'sync-modal',
        timestamp INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS isolated_profiles (
        id TEXT PRIMARY KEY,
        name TEXT NOT NULL,
        client_workspace TEXT NOT NULL DEFAULT 'Personal Workspace',
        partition_name TEXT NOT NULL,
        device_mode TEXT NOT NULL DEFAULT 'desktop_windows',
        fingerprint_json TEXT NOT NULL,
        proxy_note TEXT NOT NULL DEFAULT '',
        notes TEXT NOT NULL DEFAULT '',
        tags_json TEXT NOT NULL DEFAULT '[]',
        storage_footprint_kb INTEGER NOT NULL DEFAULT 0,
        cookie_count INTEGER NOT NULL DEFAULT 0,
        cache_cleared_at INTEGER,
        last_launched_at INTEGER,
        access_revoked INTEGER NOT NULL DEFAULT 0,
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS workspace_members (
        id TEXT PRIMARY KEY,
        display_name TEXT NOT NULL,
        email TEXT NOT NULL,
        role TEXT NOT NULL DEFAULT 'operator',
        client_workspace TEXT NOT NULL DEFAULT 'Personal Workspace',
        is_revoked INTEGER NOT NULL DEFAULT 0,
        revoked_at INTEGER,
        revoked_reason TEXT NOT NULL DEFAULT '',
        updated_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS store_identities (
        id TEXT PRIMARY KEY,
        store_name TEXT NOT NULL,
        marketplace TEXT NOT NULL DEFAULT 'shopify',
        store_url TEXT NOT NULL,
        client_workspace TEXT NOT NULL DEFAULT 'Personal Workspace',
        profile_id TEXT NOT NULL,
        status TEXT NOT NULL DEFAULT 'active',
        tags_json TEXT NOT NULL DEFAULT '[]',
        notes TEXT NOT NULL DEFAULT '',
        last_launched_at INTEGER,
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS workspace_audit_logs (
        id TEXT PRIMARY KEY,
        action TEXT NOT NULL,
        actor TEXT NOT NULL,
        client_workspace TEXT NOT NULL,
        target_id TEXT NOT NULL,
        target_label TEXT NOT NULL,
        detail TEXT NOT NULL,
        timestamp INTEGER NOT NULL
      );

      CREATE INDEX IF NOT EXISTS idx_history_ts ON history (client_timestamp DESC);
      CREATE INDEX IF NOT EXISTS idx_bookmarks_ts ON bookmarks (client_timestamp DESC);
      CREATE INDEX IF NOT EXISTS idx_download_scans_ts ON download_scans (timestamp DESC);
      CREATE INDEX IF NOT EXISTS idx_download_scans_profile ON download_scans (profile_id, timestamp DESC);
      CREATE INDEX IF NOT EXISTS idx_backup_history_ts ON backup_history (timestamp DESC);
      CREATE INDEX IF NOT EXISTS idx_isolated_profiles_ws ON isolated_profiles (client_workspace, updated_at DESC);
      CREATE INDEX IF NOT EXISTS idx_workspace_members_ws ON workspace_members (client_workspace, is_revoked);
      CREATE INDEX IF NOT EXISTS idx_store_identities_ws ON store_identities (client_workspace, updated_at DESC);
      CREATE INDEX IF NOT EXISTS idx_workspace_audit_ts ON workspace_audit_logs (timestamp DESC);
    `);

    this.ensureDefaultWorkspaceSeed();
    log.info('SQLite database initialized at', dbPath);
  }

  private ensureDefaultWorkspaceSeed(): void {
    const conn = this.getConn();
    const now = Date.now();
    const profileCount = (conn.prepare('SELECT COUNT(*) as c FROM isolated_profiles').get() as { c: number }).c;
    if (profileCount === 0) {
      const fp = buildStableFingerprint('desktop_windows', 'default-primary-profile', now, 'locked');
      conn.prepare(
        `INSERT INTO isolated_profiles (
          id, name, client_workspace, partition_name, device_mode, fingerprint_json,
          proxy_note, notes, tags_json, storage_footprint_kb, cookie_count,
          cache_cleared_at, last_launched_at, access_revoked, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, '', ?, ?, 0, 0, NULL, NULL, 0, ?, ?)`
      ).run(
        'default',
        'Primary Isolated Identity',
        'Personal Workspace',
        'persist:silent-session',
        'desktop_windows',
        JSON.stringify(fp),
        'Primary desktop browser identity. Proxies remain strictly user-configured.',
        JSON.stringify(['primary', 'zero-drift']),
        now,
        now
      );
    }

    const memberCount = (conn.prepare('SELECT COUNT(*) as c FROM workspace_members').get() as { c: number }).c;
    if (memberCount === 0) {
      conn.prepare(
        `INSERT INTO workspace_members (id, display_name, email, role, client_workspace, is_revoked, revoked_at, revoked_reason, updated_at)
         VALUES (?, ?, ?, 'owner', ?, 0, NULL, '', ?)`
      ).run('member-owner-local', 'Workspace Owner', 'owner@local.silent', 'Personal Workspace', now);
    }
  }

  private getConn(): Database.Database {
    if (!this.db) {
      this.initialize();
    }
    if (!this.db) {
      throw new Error('SQLite database connection could not be established.');
    }
    return this.db;
  }

  listBookmarks(): BookmarkRecord[] {
    const rows = this.getConn()
      .prepare(
        `SELECT id, title, url, folder, is_pinned, client_timestamp
         FROM bookmarks
         ORDER BY is_pinned DESC, client_timestamp DESC`
      )
      .all() as Array<{
      id: number;
      title: string;
      url: string;
      folder: string;
      is_pinned: number;
      client_timestamp: number;
    }>;

    return rows.map((row) => ({
      id: row.id,
      title: row.title,
      url: row.url,
      folder: row.folder,
      isPinned: row.is_pinned === 1,
      clientTimestamp: row.client_timestamp,
    }));
  }

  upsertBookmark(
    title: string,
    url: string,
    folder = 'Favorites',
    timestamp = Date.now(),
    isPinned = false
  ): BookmarkRecord {
    const cleanTitle = title.trim().slice(0, 160) || url;
    const cleanUrl = url.trim().slice(0, 512);
    const cleanFolder = folder.trim().slice(0, 64) || 'Favorites';

    this.getConn()
      .prepare(
        `INSERT INTO bookmarks (title, url, folder, is_pinned, client_timestamp)
         VALUES (?, ?, ?, ?, ?)
         ON CONFLICT(url) DO UPDATE SET
           title = excluded.title,
           folder = excluded.folder,
           is_pinned = excluded.is_pinned,
           client_timestamp = excluded.client_timestamp`
      )
      .run(cleanTitle, cleanUrl, cleanFolder, isPinned ? 1 : 0, timestamp);

    const saved = this.getConn()
      .prepare('SELECT id, title, url, folder, is_pinned, client_timestamp FROM bookmarks WHERE url = ?')
      .get(cleanUrl) as {
      id: number;
      title: string;
      url: string;
      folder: string;
      is_pinned: number;
      client_timestamp: number;
    };

    return {
      id: saved.id,
      title: saved.title,
      url: saved.url,
      folder: saved.folder,
      isPinned: saved.is_pinned === 1,
      clientTimestamp: saved.client_timestamp,
    };
  }

  deleteBookmark(id: number): void {
    this.getConn().prepare('DELETE FROM bookmarks WHERE id = ?').run(id);
  }

  listHistory(limit = 150): HistoryRecord[] {
    const safeLimit = Math.max(1, Math.min(limit, 500));
    const rows = this.getConn()
      .prepare(
        `SELECT id, title, url, visit_count, client_timestamp
         FROM history
         ORDER BY client_timestamp DESC
         LIMIT ?`
      )
      .all(safeLimit) as Array<{
      id: number;
      title: string;
      url: string;
      visit_count: number;
      client_timestamp: number;
    }>;

    return rows.map((row) => ({
      id: row.id,
      title: row.title,
      url: row.url,
      visitCount: row.visit_count,
      clientTimestamp: row.client_timestamp,
    }));
  }

  recordVisit(title: string, url: string, timestamp = Date.now()): void {
    if (!/^https?:\/\//i.test(url)) return;
    const cleanTitle = title.trim().slice(0, 160) || url;
    const cleanUrl = url.trim().slice(0, 512);

    this.getConn()
      .prepare(
        `INSERT INTO history (title, url, visit_count, client_timestamp)
         VALUES (?, ?, 1, ?)
         ON CONFLICT(url) DO UPDATE SET
           title = CASE WHEN excluded.title <> '' THEN excluded.title ELSE history.title END,
           visit_count = history.visit_count + 1,
           client_timestamp = MAX(history.client_timestamp, excluded.client_timestamp)`
      )
      .run(cleanTitle, cleanUrl, timestamp);
  }

  upsertSyncedHistory(
    title: string,
    url: string,
    visitCount: number,
    timestamp: number
  ): void {
    if (!/^https?:\/\//i.test(url)) return;
    this.getConn()
      .prepare(
        `INSERT INTO history (title, url, visit_count, client_timestamp)
         VALUES (?, ?, ?, ?)
         ON CONFLICT(url) DO UPDATE SET
           title = excluded.title,
           visit_count = MAX(history.visit_count, excluded.visit_count),
           client_timestamp = excluded.client_timestamp`
      )
      .run(title.slice(0, 160), url.slice(0, 512), Math.max(1, visitCount), timestamp);
  }

  clearHistory(): void {
    this.getConn().prepare('DELETE FROM history').run();
  }

  getVaultStatus(): { configured: boolean; unlocked: boolean } {
    const configured = Boolean(this.getConn().prepare('SELECT 1 FROM vault_settings WHERE id = 1').get());
    return { configured, unlocked: configured && this.vaultUnlocked };
  }

  unlockVault(passphrase: string, confirmation?: string): { configured: boolean; unlocked: boolean; requiresSetup: boolean } {
    if (typeof passphrase !== 'string' || passphrase.length < 8) {
      throw new Error('Vault passphrase must be at least 8 characters.');
    }

    const conn = this.getConn();
    const existing = conn
      .prepare('SELECT passphrase_salt, passphrase_hash FROM vault_settings WHERE id = 1')
      .get() as { passphrase_salt: string; passphrase_hash: string } | undefined;

    if (!existing) {
      if (confirmation !== passphrase) {
        throw new Error('Enter the same passphrase twice to configure the vault.');
      }
      const salt = crypto.randomBytes(16);
      const hash = crypto.scryptSync(passphrase, salt, 32);
      conn
        .prepare(
          `INSERT INTO vault_settings (id, passphrase_salt, passphrase_hash, updated_at)
           VALUES (1, ?, ?, ?)`
        )
        .run(salt.toString('base64'), hash.toString('base64'), Date.now());
    } else {
      const salt = Buffer.from(existing.passphrase_salt, 'base64');
      const expected = Buffer.from(existing.passphrase_hash, 'base64');
      const actual = crypto.scryptSync(passphrase, salt, expected.length);
      if (expected.length !== actual.length || !crypto.timingSafeEqual(expected, actual)) {
        throw new Error('Incorrect vault passphrase.');
      }
    }

    this.vaultUnlocked = true;
    return { configured: true, unlocked: true, requiresSetup: !existing };
  }

  lockVault(): void {
    this.vaultUnlocked = false;
  }

  private requireVaultUnlocked(): void {
    if (!this.vaultUnlocked) {
      throw new Error('Unlock the password vault before managing credentials.');
    }
  }

  listVaultEntries(): VaultDisplayEntry[] {
    const rows = this.getConn()
      .prepare(
        `SELECT id, origin, username, notes, updated_at
         FROM vault_entries
         ORDER BY updated_at DESC`
      )
      .all() as Array<{
      id: number;
      origin: string;
      username: string;
      notes: string;
      updated_at: number;
    }>;

    return rows.map((row) => ({
      id: row.id,
      origin: row.origin,
      username: row.username,
      passwordMasked: '••••••••••••',
      notes: row.notes,
      updatedAt: row.updated_at,
    }));
  }

  saveVaultEntry(
    origin: string,
    username: string,
    plaintextPassword: string,
    notes = ''
  ): VaultDisplayEntry {
    this.requireVaultUnlocked();
    const now = Date.now();
    const cipherPayload = this.encryptSecret(plaintextPassword);
    const res = this.getConn()
      .prepare(
        `INSERT INTO vault_entries (origin, username, encrypted_password, notes, updated_at)
         VALUES (?, ?, ?, ?, ?)`
      )
      .run(origin.trim().slice(0, 200), username.trim().slice(0, 160), cipherPayload, notes.trim().slice(0, 500), now);

    return {
      id: Number(res.lastInsertRowid),
      origin: origin.trim().slice(0, 200),
      username: username.trim().slice(0, 160),
      passwordMasked: '••••••••••••',
      notes: notes.trim().slice(0, 500),
      updatedAt: now,
    };
  }

  revealVaultPassword(id: number): string {
    this.requireVaultUnlocked();
    const row = this.getConn()
      .prepare('SELECT encrypted_password FROM vault_entries WHERE id = ?')
      .get(id) as { encrypted_password: string } | undefined;
    if (!row) {
      throw new Error('Vault entry not found.');
    }
    return this.decryptSecret(row.encrypted_password);
  }

  deleteVaultEntry(id: number): void {
    this.requireVaultUnlocked();
    this.getConn().prepare('DELETE FROM vault_entries WHERE id = ?').run(id);
  }

  getProfileSecuritySettings(profileId = 'default'): ProfileSecuritySettings {
    const cleanProfile = profileId.trim().slice(0, 64) || 'default';
    const row = this.getConn()
      .prepare(
        `SELECT profile_id, adblock_enabled, vt_api_key, updated_at
         FROM profile_security_settings
         WHERE profile_id = ?`
      )
      .get(cleanProfile) as
      | { profile_id: string; adblock_enabled: number; vt_api_key: string; updated_at: number }
      | undefined;

    if (!row) {
      const now = Date.now();
      this.getConn()
        .prepare(
          `INSERT INTO profile_security_settings (profile_id, adblock_enabled, vt_api_key, updated_at)
           VALUES (?, 1, '', ?)`
        )
        .run(cleanProfile, now);
      return {
        profileId: cleanProfile,
        adblockEnabled: true,
        vtApiKey: '',
        hasVtApiKey: false,
        updatedAt: now,
      };
    }

    let plainVtKey = '';
    if (row.vt_api_key) {
      try {
        plainVtKey =
          row.vt_api_key.startsWith('safe:') || row.vt_api_key.startsWith('aes:')
            ? this.decryptSecret(row.vt_api_key)
            : row.vt_api_key;
      } catch {
        plainVtKey = '';
      }
    }

    return {
      profileId: row.profile_id,
      adblockEnabled: row.adblock_enabled === 1,
      vtApiKey: plainVtKey ? `${plainVtKey.slice(0, 4)}••••${plainVtKey.slice(-4)}` : '',
      hasVtApiKey: plainVtKey.length > 0,
      updatedAt: row.updated_at,
    };
  }

  getDecryptedVtApiKey(profileId = 'default'): string {
    const cleanProfile = profileId.trim().slice(0, 64) || 'default';
    const row = this.getConn()
      .prepare('SELECT vt_api_key FROM profile_security_settings WHERE profile_id = ?')
      .get(cleanProfile) as { vt_api_key: string } | undefined;

    if (!row || !row.vt_api_key) return '';
    try {
      if (row.vt_api_key.startsWith('safe:') || row.vt_api_key.startsWith('aes:')) {
        return this.decryptSecret(row.vt_api_key);
      }
      return row.vt_api_key;
    } catch {
      return '';
    }
  }

  setProfileAdblockEnabled(profileId: string, enabled: boolean): ProfileSecuritySettings {
    const cleanProfile = profileId.trim().slice(0, 64) || 'default';
    const now = Date.now();
    this.getConn()
      .prepare(
        `INSERT INTO profile_security_settings (profile_id, adblock_enabled, vt_api_key, updated_at)
         VALUES (?, ?, '', ?)
         ON CONFLICT(profile_id) DO UPDATE SET
           adblock_enabled = excluded.adblock_enabled,
           updated_at = excluded.updated_at`
      )
      .run(cleanProfile, enabled ? 1 : 0, now);

    return this.getProfileSecuritySettings(cleanProfile);
  }

  saveProfileVtApiKey(profileId: string, apiKey: string): ProfileSecuritySettings {
    const cleanProfile = profileId.trim().slice(0, 64) || 'default';
    const trimmed = apiKey.trim().slice(0, 256);
    const stored = trimmed ? this.encryptSecret(trimmed) : '';
    const now = Date.now();

    this.getConn()
      .prepare(
        `INSERT INTO profile_security_settings (profile_id, adblock_enabled, vt_api_key, updated_at)
         VALUES (?, 1, ?, ?)
         ON CONFLICT(profile_id) DO UPDATE SET
           vt_api_key = excluded.vt_api_key,
           updated_at = excluded.updated_at`
      )
      .run(cleanProfile, stored, now);

    return this.getProfileSecuritySettings(cleanProfile);
  }

  saveDownloadScanRecord(record: DownloadScanRecord): void {
    this.getConn()
      .prepare(
        `INSERT INTO download_scans (id, profile_id, filename, file_path, url, sha256, verdict, threat_name, timestamp)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(id) DO UPDATE SET
           file_path = excluded.file_path,
           sha256 = excluded.sha256,
           verdict = excluded.verdict,
           threat_name = excluded.threat_name,
           timestamp = excluded.timestamp`
      )
      .run(
        record.id,
        record.profileId.slice(0, 64) || 'default',
        record.filename.slice(0, 260),
        record.filePath.slice(0, 1024),
        record.url.slice(0, 1024),
        record.sha256,
        record.verdict,
        record.threatName ? record.threatName.slice(0, 200) : null,
        record.timestamp
      );
  }

  listDownloadScans(profileId?: string, limit = 50): DownloadScanRecord[] {
    const safeLimit = Math.max(1, Math.min(limit, 200));
    const conn = this.getConn();

    type ScanRow = {
      id: string;
      profile_id: string;
      filename: string;
      file_path: string;
      url: string;
      sha256: string;
      verdict: string;
      threat_name: string | null;
      timestamp: number;
    };

    const rows = (
      profileId
        ? conn
            .prepare(
              `SELECT id, profile_id, filename, file_path, url, sha256, verdict, threat_name, timestamp
               FROM download_scans
               WHERE profile_id = ?
               ORDER BY timestamp DESC
               LIMIT ?`
            )
            .all(profileId, safeLimit)
        : conn
            .prepare(
              `SELECT id, profile_id, filename, file_path, url, sha256, verdict, threat_name, timestamp
               FROM download_scans
               ORDER BY timestamp DESC
               LIMIT ?`
            )
            .all(safeLimit)
    ) as ScanRow[];

    return rows.map((r) => ({
      id: r.id,
      profileId: r.profile_id,
      filename: r.filename,
      filePath: r.file_path,
      url: r.url,
      sha256: r.sha256,
      verdict: (r.verdict as ScanVerdict) || 'unscanned',
      threatName: r.threat_name,
      timestamp: r.timestamp,
    }));
  }

  recordBackupHistory(payload: RecordBackupHistoryPayload): BackupHistoryRecord {
    const id = crypto.randomUUID();
    const action: BackupActionType = payload.action === 'imported' ? 'imported' : 'generated';
    const fileName = String(payload.fileName || 'silentbrowser-backup.json').trim().slice(0, 260) || 'silentbrowser-backup.json';
    const sha256 = String(payload.sha256 || '').trim().toLowerCase().slice(0, 128);
    const byteSize = Math.max(0, Math.floor(Number(payload.byteSize) || 0));
    const itemCount = Math.max(0, Math.floor(Number(payload.itemCount) || 0));
    const cipher = String(payload.cipher || 'AES-256-GCM').trim().slice(0, 64) || 'AES-256-GCM';
    const source: 'sync-modal' | 'settings-export' =
      payload.source === 'settings-export' ? 'settings-export' : 'sync-modal';
    const timestamp =
      typeof payload.timestamp === 'number' && Number.isFinite(payload.timestamp) && payload.timestamp > 0
        ? Math.floor(payload.timestamp)
        : Date.now();

    this.getConn()
      .prepare(
        `INSERT INTO backup_history (id, action, file_name, sha256, byte_size, item_count, cipher, source, timestamp)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
      )
      .run(id, action, fileName, sha256, byteSize, itemCount, cipher, source, timestamp);

    return {
      id,
      action,
      fileName,
      sha256,
      byteSize,
      itemCount,
      cipher,
      source,
      timestamp,
    };
  }

  listBackupHistory(limit = 100): BackupHistoryRecord[] {
    const safeLimit = Math.max(1, Math.min(limit, 500));
    const rows = this.getConn()
      .prepare(
        `SELECT id, action, file_name, sha256, byte_size, item_count, cipher, source, timestamp
         FROM backup_history
         ORDER BY timestamp DESC
         LIMIT ?`
      )
      .all(safeLimit) as Array<{
      id: string;
      action: string;
      file_name: string;
      sha256: string;
      byte_size: number;
      item_count: number;
      cipher: string;
      source: string;
      timestamp: number;
    }>;

    return rows.map((r) => ({
      id: r.id,
      action: r.action === 'imported' ? 'imported' : 'generated',
      fileName: r.file_name,
      sha256: r.sha256,
      byteSize: r.byte_size,
      itemCount: r.item_count,
      cipher: r.cipher,
      source: r.source === 'settings-export' ? 'settings-export' : 'sync-modal',
      timestamp: r.timestamp,
    }));
  }

  purgeAllBrowsingData(): void {
    const conn = this.getConn();
    const trx = conn.transaction(() => {
      conn.prepare('DELETE FROM history').run();
    });
    trx();
  }

  encryptSecret(plain: string): string {
    if (safeStorage.isEncryptionAvailable()) {
      const buf = safeStorage.encryptString(plain);
      return `safe:${buf.toString('base64')}`;
    }
    const key = crypto.scryptSync(getDatabaseFilePath(), 'silent-browser-local-vault', 32);
    const iv = crypto.randomBytes(12);
    const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
    const encrypted = Buffer.concat([cipher.update(plain, 'utf8'), cipher.final()]);
    const tag = cipher.getAuthTag();
    return `aes:${iv.toString('base64')}:${tag.toString('base64')}:${encrypted.toString('base64')}`;
  }

  decryptSecret(payload: string): string {
    if (payload.startsWith('safe:')) {
      const raw = Buffer.from(payload.slice(5), 'base64');
      return safeStorage.decryptString(raw);
    }
    if (payload.startsWith('aes:')) {
      const parts = payload.slice(4).split(':');
      if (parts.length !== 3) throw new Error('Corrupt encrypted payload.');
      const key = crypto.scryptSync(getDatabaseFilePath(), 'silent-browser-local-vault', 32);
      const iv = Buffer.from(parts[0], 'base64');
      const tag = Buffer.from(parts[1], 'base64');
      const data = Buffer.from(parts[2], 'base64');
      const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
      decipher.setAuthTag(tag);
      return Buffer.concat([decipher.update(data), decipher.final()]).toString('utf8');
    }
    throw new Error('Unsupported encryption envelope.');
  }

  // -------------------------------------------------------------------------
  // Isolated Profiles, Fingerprints, Working Mode & Multi-Store Management
  // -------------------------------------------------------------------------

  private mapProfileRow(row: {
    id: string;
    name: string;
    client_workspace: string;
    partition_name: string;
    device_mode: string;
    fingerprint_json: string;
    proxy_note: string;
    notes: string;
    tags_json: string;
    storage_footprint_kb: number;
    cookie_count: number;
    cache_cleared_at: number | null;
    last_launched_at: number | null;
    access_revoked: number;
    created_at: number;
    updated_at: number;
  }): IsolatedProfile {
    let fp: FingerprintIdentity;
    try {
      fp = JSON.parse(row.fingerprint_json) as FingerprintIdentity;
    } catch {
      fp = buildStableFingerprint('desktop_windows', row.id, row.created_at, 'locked');
    }
    let tags: string[] = [];
    try {
      const parsed = JSON.parse(row.tags_json);
      if (Array.isArray(parsed)) {
        tags = parsed.filter((x): x is string => typeof x === 'string');
      }
    } catch {
      tags = [];
    }
    return {
      id: row.id,
      name: row.name,
      clientWorkspace: row.client_workspace,
      partitionName: row.partition_name,
      deviceMode: (row.device_mode as TabDeviceMode) || 'desktop_windows',
      fingerprint: fp,
      proxyNote: row.proxy_note || '',
      notes: row.notes || '',
      tags,
      storageFootprintKb: row.storage_footprint_kb,
      cookieCount: row.cookie_count,
      cacheClearedAt: row.cache_cleared_at,
      lastLaunchedAt: row.last_launched_at,
      accessRevoked: row.access_revoked === 1,
      createdAt: row.created_at,
      updatedAt: row.updated_at,
    };
  }

  getIsolatedProfile(profileId: string): IsolatedProfile | null {
    const cleanId = String(profileId || 'default').trim().slice(0, 64) || 'default';
    const row = this.getConn()
      .prepare('SELECT * FROM isolated_profiles WHERE id = ?')
      .get(cleanId) as Parameters<DatabaseService['mapProfileRow']>[0] | undefined;
    return row ? this.mapProfileRow(row) : null;
  }

  listIsolatedProfiles(clientWorkspace?: string): IsolatedProfile[] {
    const conn = this.getConn();
    const cleanWs = clientWorkspace?.trim();
    const rows = (
      cleanWs && cleanWs !== 'all'
        ? conn
            .prepare('SELECT * FROM isolated_profiles WHERE client_workspace = ? ORDER BY updated_at DESC')
            .all(cleanWs)
        : conn.prepare('SELECT * FROM isolated_profiles ORDER BY updated_at DESC').all()
    ) as Array<Parameters<DatabaseService['mapProfileRow']>[0]>;
    return rows.map((r) => this.mapProfileRow(r));
  }

  createIsolatedProfile(payload: {
    name: string;
    presetId: DevicePresetId;
    clientWorkspace?: string;
    timezone?: string;
    proxyNote?: string;
    notes?: string;
    tags?: string[];
  }): IsolatedProfile {
    const now = Date.now();
    const id = `prof-${crypto.randomUUID().slice(0, 8)}`;
    const cleanName = String(payload.name || 'Isolated Profile').trim().slice(0, 80) || 'Isolated Profile';
    const workspace = String(payload.clientWorkspace || 'Personal Workspace').trim().slice(0, 80) || 'Personal Workspace';
    const fp = buildStableFingerprint(payload.presetId, `${id}-${now}`, now, 'locked');
    if (payload.timezone?.trim()) {
      fp.timezone = payload.timezone.trim().slice(0, 64);
    }
    const partitionName = `persist:profile-${id}`;
    const tags = Array.isArray(payload.tags) ? payload.tags.slice(0, 10) : [];
    const deviceMode: TabDeviceMode =
      payload.presetId === 'ios_iphone'
        ? 'mobile_ios'
        : payload.presetId === 'android_pixel' || payload.presetId === 'android_galaxy'
          ? 'mobile_android'
          : payload.presetId === 'desktop_macos'
            ? 'desktop_macos'
            : payload.presetId === 'desktop_linux'
              ? 'desktop_linux'
              : 'desktop_windows';

    this.getConn()
      .prepare(
        `INSERT INTO isolated_profiles (
          id, name, client_workspace, partition_name, device_mode, fingerprint_json,
          proxy_note, notes, tags_json, storage_footprint_kb, cookie_count,
          cache_cleared_at, last_launched_at, access_revoked, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, NULL, NULL, 0, ?, ?)`
      )
      .run(
        id,
        cleanName,
        workspace,
        partitionName,
        deviceMode,
        JSON.stringify(fp),
        String(payload.proxyNote || '').trim().slice(0, 200),
        String(payload.notes || '').trim().slice(0, 500),
        JSON.stringify(tags),
        now,
        now
      );

    this.recordAuditLog({
      action: 'profile_created',
      actor: 'Workspace Owner',
      clientWorkspace: workspace,
      targetId: id,
      targetLabel: cleanName,
      detail: `Created isolated ${payload.presetId} container (${partitionName}) · WebGL ${fp.webglHash}`,
    });

    return this.getIsolatedProfile(id)!;
  }

  cloneIsolatedProfile(profileId: string, newName?: string): IsolatedProfile {
    const source = this.getIsolatedProfile(profileId);
    if (!source) {
      throw new Error('Source profile not found.');
    }
    const now = Date.now();
    const id = `prof-${crypto.randomUUID().slice(0, 8)}`;
    const cloneName = (newName?.trim() || `${source.name} (Clone)`).slice(0, 80);
    const clonedFp = buildStableFingerprint(
      source.fingerprint.presetId,
      `${id}-clone-${now}`,
      now,
      'locked'
    );
    clonedFp.timezone = source.fingerprint.timezone;
    const partitionName = `persist:profile-${id}`;

    this.getConn()
      .prepare(
        `INSERT INTO isolated_profiles (
          id, name, client_workspace, partition_name, device_mode, fingerprint_json,
          proxy_note, notes, tags_json, storage_footprint_kb, cookie_count,
          cache_cleared_at, last_launched_at, access_revoked, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, NULL, NULL, 0, ?, ?)`
      )
      .run(
        id,
        cloneName,
        source.clientWorkspace,
        partitionName,
        source.deviceMode,
        JSON.stringify(clonedFp),
        source.proxyNote,
        source.notes,
        JSON.stringify(source.tags),
        now,
        now
      );

    this.recordAuditLog({
      action: 'profile_cloned',
      actor: 'Workspace Owner',
      clientWorkspace: source.clientWorkspace,
      targetId: id,
      targetLabel: cloneName,
      detail: `Cloned isolated container from "${source.name}" with fresh partition ${partitionName}`,
    });

    return this.getIsolatedProfile(id)!;
  }

  recalibrateProfileFingerprint(profileId: string): IsolatedProfile {
    const existing = this.getIsolatedProfile(profileId);
    if (!existing) {
      throw new Error('Profile not found.');
    }
    const now = Date.now();
    const nextFp = buildStableFingerprint(
      existing.fingerprint.presetId,
      `${existing.id}-recal-${now}-${crypto.randomUUID().slice(0, 6)}`,
      now,
      'recalibrated'
    );
    nextFp.timezone = existing.fingerprint.timezone;

    this.getConn()
      .prepare('UPDATE isolated_profiles SET fingerprint_json = ?, updated_at = ? WHERE id = ?')
      .run(JSON.stringify(nextFp), now, existing.id);

    this.recordAuditLog({
      action: 'fingerprint_recalibrated',
      actor: 'Workspace Owner',
      clientWorkspace: existing.clientWorkspace,
      targetId: existing.id,
      targetLabel: existing.name,
      detail: `Recalibrated deterministic fingerprint → Device ${nextFp.deviceId}, WebGL ${nextFp.webglHash}`,
    });

    return this.getIsolatedProfile(existing.id)!;
  }

  updateProfileDeviceMode(profileId: string, deviceMode: TabDeviceMode): IsolatedProfile | null {
    const existing = this.getIsolatedProfile(profileId);
    if (!existing) return null;
    const now = Date.now();
    this.getConn()
      .prepare('UPDATE isolated_profiles SET device_mode = ?, updated_at = ? WHERE id = ?')
      .run(deviceMode, now, existing.id);

    this.recordAuditLog({
      action: 'device_mode_switched',
      actor: 'Workspace Owner',
      clientWorkspace: existing.clientWorkspace,
      targetId: existing.id,
      targetLabel: existing.name,
      detail: `Updated default device emulation ${existing.deviceMode} → ${deviceMode}`,
    });

    return this.getIsolatedProfile(existing.id);
  }

  markProfileLaunched(profileId: string, storageDeltaKb = 12): IsolatedProfile | null {
    const existing = this.getIsolatedProfile(profileId);
    if (!existing) return null;
    const now = Date.now();
    this.getConn()
      .prepare(
        `UPDATE isolated_profiles
         SET last_launched_at = ?, storage_footprint_kb = storage_footprint_kb + ?, updated_at = ?
         WHERE id = ?`
      )
      .run(now, Math.max(0, storageDeltaKb), now, existing.id);

    this.recordAuditLog({
      action: 'profile_launched',
      actor: 'Workspace Owner',
      clientWorkspace: existing.clientWorkspace,
      targetId: existing.id,
      targetLabel: existing.name,
      detail: `Launched isolated partition ${existing.partitionName} (${existing.deviceMode})`,
    });

    return this.getIsolatedProfile(existing.id);
  }

  markProfileCacheCleared(profileId: string): IsolatedProfile {
    const existing = this.getIsolatedProfile(profileId);
    if (!existing) {
      throw new Error('Profile not found.');
    }
    const now = Date.now();
    this.getConn()
      .prepare(
        `UPDATE isolated_profiles
         SET storage_footprint_kb = 0, cookie_count = 0, cache_cleared_at = ?, updated_at = ?
         WHERE id = ?`
      )
      .run(now, now, existing.id);

    this.recordAuditLog({
      action: 'cache_cleared',
      actor: 'Workspace Owner',
      clientWorkspace: existing.clientWorkspace,
      targetId: existing.id,
      targetLabel: existing.name,
      detail: `Cleared cookies, IndexedDB & cache for partition ${existing.partitionName}`,
    });

    return this.getIsolatedProfile(existing.id)!;
  }

  deleteIsolatedProfile(profileId: string): void {
    const cleanId = String(profileId || '').trim();
    if (!cleanId || cleanId === 'default') {
      throw new Error('Primary default profile cannot be deleted.');
    }
    const existing = this.getIsolatedProfile(cleanId);
    if (!existing) return;
    this.getConn().prepare('DELETE FROM isolated_profiles WHERE id = ?').run(cleanId);
    this.recordAuditLog({
      action: 'profile_deleted',
      actor: 'Workspace Owner',
      clientWorkspace: existing.clientWorkspace,
      targetId: existing.id,
      targetLabel: existing.name,
      detail: `Deleted isolated container ${existing.partitionName}`,
    });
  }

  exportSafeProfileBundle(profileId: string): SafeProfileExportBundle {
    const profile = this.getIsolatedProfile(profileId);
    if (!profile) {
      throw new Error('Profile not found for export.');
    }
    const linkedStores = this.listStoreIdentities().filter((s) => s.profileId === profile.id);
    const bundle = serializeSafeProfileBundle(profile, linkedStores);
    this.recordAuditLog({
      action: 'session_exported',
      actor: 'Workspace Owner',
      clientWorkspace: profile.clientWorkspace,
      targetId: profile.id,
      targetLabel: profile.name,
      detail: `Exported safe session & fingerprint bundle (${linkedStores.length} linked store(s))`,
    });
    return bundle;
  }

  importSafeProfileBundle(rawJson: string): IsolatedProfile {
    const bundle = parseSafeProfileBundle(rawJson);
    const now = Date.now();
    const id = `prof-${crypto.randomUUID().slice(0, 8)}`;
    const cleanName = `${bundle.profile.name} (Imported)`.slice(0, 80);
    const workspace = bundle.profile.clientWorkspace || 'Personal Workspace';
    const partitionName = `persist:profile-${id}`;

    this.getConn()
      .prepare(
        `INSERT INTO isolated_profiles (
          id, name, client_workspace, partition_name, device_mode, fingerprint_json,
          proxy_note, notes, tags_json, storage_footprint_kb, cookie_count,
          cache_cleared_at, last_launched_at, access_revoked, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, NULL, NULL, 0, ?, ?)`
      )
      .run(
        id,
        cleanName,
        workspace,
        partitionName,
        bundle.profile.deviceMode || 'desktop_windows',
        JSON.stringify(bundle.profile.fingerprint),
        bundle.profile.proxyNote || '',
        bundle.profile.notes || '',
        JSON.stringify(bundle.profile.tags || []),
        now,
        now
      );

    for (const st of bundle.stores || []) {
      this.saveStoreIdentity({
        storeName: st.storeName,
        marketplace: st.marketplace,
        storeUrl: st.storeUrl,
        clientWorkspace: workspace,
        profileId: id,
        status: st.status,
        tags: st.tags,
        notes: st.notes,
      });
    }

    this.recordAuditLog({
      action: 'session_imported',
      actor: 'Workspace Owner',
      clientWorkspace: workspace,
      targetId: id,
      targetLabel: cleanName,
      detail: `Imported safe profile bundle with preserved fingerprint ${bundle.profile.fingerprint.deviceId}`,
    });

    return this.getIsolatedProfile(id)!;
  }

  isWorkspaceOrProfileRevoked(profileId: string): { revoked: boolean; reason: string } {
    const profile = this.getIsolatedProfile(profileId);
    if (!profile) return { revoked: false, reason: '' };
    if (profile.accessRevoked) {
      return { revoked: true, reason: `Profile "${profile.name}" access has been revoked.` };
    }
    const revokedMember = this.getConn()
      .prepare(
        `SELECT display_name, revoked_reason FROM workspace_members
         WHERE client_workspace = ? AND is_revoked = 1 AND role IN ('owner', 'admin', 'operator')
         LIMIT 1`
      )
      .get(profile.clientWorkspace) as { display_name: string; revoked_reason: string } | undefined;
    if (revokedMember) {
      return {
        revoked: true,
        reason:
          revokedMember.revoked_reason ||
          `Access revoked for ${revokedMember.display_name} in workspace "${profile.clientWorkspace}".`,
      };
    }
    return { revoked: false, reason: '' };
  }

  listWorkspaceMembers(clientWorkspace?: string): WorkspaceMember[] {
    const conn = this.getConn();
    const cleanWs = clientWorkspace?.trim();
    const rows = (
      cleanWs && cleanWs !== 'all'
        ? conn
            .prepare('SELECT * FROM workspace_members WHERE client_workspace = ? ORDER BY updated_at DESC')
            .all(cleanWs)
        : conn.prepare('SELECT * FROM workspace_members ORDER BY updated_at DESC').all()
    ) as Array<{
      id: string;
      display_name: string;
      email: string;
      role: string;
      client_workspace: string;
      is_revoked: number;
      revoked_at: number | null;
      revoked_reason: string;
      updated_at: number;
    }>;

    return rows.map((r) => ({
      id: r.id,
      displayName: r.display_name,
      email: r.email,
      role: (r.role as WorkspaceRole) || 'operator',
      clientWorkspace: r.client_workspace,
      isRevoked: r.is_revoked === 1,
      revokedAt: r.revoked_at,
      revokedReason: r.revoked_reason || '',
      updatedAt: r.updated_at,
    }));
  }

  upsertWorkspaceMember(payload: {
    id?: string;
    displayName: string;
    email: string;
    role: WorkspaceRole;
    clientWorkspace: string;
  }): WorkspaceMember {
    const now = Date.now();
    const id = payload.id?.trim() || `mem-${crypto.randomUUID().slice(0, 8)}`;
    const name = String(payload.displayName || 'Team Operator').trim().slice(0, 80);
    const email = String(payload.email || 'operator@silent.local').trim().slice(0, 160);
    const role: WorkspaceRole = ['owner', 'admin', 'operator', 'viewer'].includes(payload.role)
      ? payload.role
      : 'operator';
    const ws = String(payload.clientWorkspace || 'Personal Workspace').trim().slice(0, 80);

    this.getConn()
      .prepare(
        `INSERT INTO workspace_members (id, display_name, email, role, client_workspace, is_revoked, revoked_at, revoked_reason, updated_at)
         VALUES (?, ?, ?, ?, ?, 0, NULL, '', ?)
         ON CONFLICT(id) DO UPDATE SET
           display_name = excluded.display_name,
           email = excluded.email,
           role = excluded.role,
           client_workspace = excluded.client_workspace,
           updated_at = excluded.updated_at`
      )
      .run(id, name, email, role, ws, now);

    this.recordAuditLog({
      action: 'role_changed',
      actor: 'Workspace Owner',
      clientWorkspace: ws,
      targetId: id,
      targetLabel: name,
      detail: `Assigned role ${role.toUpperCase()} (${email}) in "${ws}"`,
    });

    return this.listWorkspaceMembers().find((m) => m.id === id)!;
  }

  revokeWorkspaceMemberAccess(memberId: string, reason = 'Manual operator revocation'): WorkspaceMember {
    const existing = this.listWorkspaceMembers().find((m) => m.id === memberId);
    if (!existing) {
      throw new Error('Workspace member not found.');
    }
    const now = Date.now();
    const cleanReason = String(reason || 'Manual operator revocation').trim().slice(0, 200);
    this.getConn()
      .prepare(
        `UPDATE workspace_members
         SET is_revoked = 1, revoked_at = ?, revoked_reason = ?, updated_at = ?
         WHERE id = ?`
      )
      .run(now, cleanReason, now, memberId);

    this.getConn()
      .prepare('UPDATE isolated_profiles SET access_revoked = 1, updated_at = ? WHERE client_workspace = ? AND id <> ?')
      .run(now, existing.clientWorkspace, 'default');

    this.recordAuditLog({
      action: 'access_revoked',
      actor: 'Workspace Owner',
      clientWorkspace: existing.clientWorkspace,
      targetId: existing.id,
      targetLabel: existing.displayName,
      detail: `Instant access revocation triggered for ${existing.email} (${cleanReason})`,
    });

    return this.listWorkspaceMembers().find((m) => m.id === memberId)!;
  }

  restoreWorkspaceMemberAccess(memberId: string): WorkspaceMember {
    const existing = this.listWorkspaceMembers().find((m) => m.id === memberId);
    if (!existing) {
      throw new Error('Workspace member not found.');
    }
    const now = Date.now();
    this.getConn()
      .prepare(
        `UPDATE workspace_members
         SET is_revoked = 0, revoked_at = NULL, revoked_reason = '', updated_at = ?
         WHERE id = ?`
      )
      .run(now, memberId);

    this.getConn()
      .prepare('UPDATE isolated_profiles SET access_revoked = 0, updated_at = ? WHERE client_workspace = ?')
      .run(now, existing.clientWorkspace);

    this.recordAuditLog({
      action: 'access_restored',
      actor: 'Workspace Owner',
      clientWorkspace: existing.clientWorkspace,
      targetId: existing.id,
      targetLabel: existing.displayName,
      detail: `Restored workspace access for ${existing.email}`,
    });

    return this.listWorkspaceMembers().find((m) => m.id === memberId)!;
  }

  listStoreIdentities(clientWorkspace?: string): StoreIdentity[] {
    const conn = this.getConn();
    const cleanWs = clientWorkspace?.trim();
    const rows = (
      cleanWs && cleanWs !== 'all'
        ? conn
            .prepare('SELECT * FROM store_identities WHERE client_workspace = ? ORDER BY updated_at DESC')
            .all(cleanWs)
        : conn.prepare('SELECT * FROM store_identities ORDER BY updated_at DESC').all()
    ) as Array<{
      id: string;
      store_name: string;
      marketplace: string;
      store_url: string;
      client_workspace: string;
      profile_id: string;
      status: string;
      tags_json: string;
      notes: string;
      last_launched_at: number | null;
      created_at: number;
      updated_at: number;
    }>;

    return rows.map((r) => {
      let tags: string[] = [];
      try {
        const parsed = JSON.parse(r.tags_json);
        if (Array.isArray(parsed)) tags = parsed.filter((x): x is string => typeof x === 'string');
      } catch {
        tags = [];
      }
      return {
        id: r.id,
        storeName: r.store_name,
        marketplace: (r.marketplace as StoreMarketplace) || 'shopify',
        storeUrl: r.store_url,
        clientWorkspace: r.client_workspace,
        profileId: r.profile_id,
        status: (r.status as StoreStatus) || 'active',
        tags,
        notes: r.notes || '',
        lastLaunchedAt: r.last_launched_at,
        createdAt: r.created_at,
        updatedAt: r.updated_at,
      };
    });
  }

  saveStoreIdentity(payload: {
    id?: string;
    storeName: string;
    marketplace: StoreMarketplace;
    storeUrl: string;
    clientWorkspace: string;
    profileId: string;
    status: StoreStatus;
    tags?: string[];
    notes?: string;
  }): StoreIdentity {
    const now = Date.now();
    const isEdit = Boolean(payload.id?.trim());
    const id = payload.id?.trim() || `store-${crypto.randomUUID().slice(0, 8)}`;
    const storeName = String(payload.storeName || 'Isolated Storefront').trim().slice(0, 80);
    const storeUrl = String(payload.storeUrl || 'https://admin.shopify.com/').trim().slice(0, 512);
    const workspace = String(payload.clientWorkspace || 'Personal Workspace').trim().slice(0, 80);
    const profileId = String(payload.profileId || 'default').trim().slice(0, 64);
    const tags = Array.isArray(payload.tags) ? payload.tags.slice(0, 10) : [];
    const notes = String(payload.notes || '').trim().slice(0, 500);

    this.getConn()
      .prepare(
        `INSERT INTO store_identities (
          id, store_name, marketplace, store_url, client_workspace, profile_id, status,
          tags_json, notes, last_launched_at, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, ?)
        ON CONFLICT(id) DO UPDATE SET
          store_name = excluded.store_name,
          marketplace = excluded.marketplace,
          store_url = excluded.store_url,
          client_workspace = excluded.client_workspace,
          profile_id = excluded.profile_id,
          status = excluded.status,
          tags_json = excluded.tags_json,
          notes = excluded.notes,
          updated_at = excluded.updated_at`
      )
      .run(
        id,
        storeName,
        payload.marketplace,
        storeUrl,
        workspace,
        profileId,
        payload.status,
        JSON.stringify(tags),
        notes,
        now,
        now
      );

    this.recordAuditLog({
      action: isEdit ? 'store_updated' : 'store_created',
      actor: 'Workspace Owner',
      clientWorkspace: workspace,
      targetId: id,
      targetLabel: storeName,
      detail: `${isEdit ? 'Updated' : 'Mapped'} ${payload.marketplace} store → profile "${profileId}" (${payload.status})`,
    });

    return this.listStoreIdentities().find((s) => s.id === id)!;
  }

  markStoreLaunched(storeId: string): StoreIdentity | null {
    const existing = this.listStoreIdentities().find((s) => s.id === storeId);
    if (!existing) return null;
    const now = Date.now();
    this.getConn()
      .prepare('UPDATE store_identities SET last_launched_at = ?, updated_at = ? WHERE id = ?')
      .run(now, now, storeId);

    this.recordAuditLog({
      action: 'store_launched',
      actor: 'Workspace Owner',
      clientWorkspace: existing.clientWorkspace,
      targetId: existing.id,
      targetLabel: existing.storeName,
      detail: `Launched isolated ${existing.marketplace} session via profile "${existing.profileId}"`,
    });

    return this.listStoreIdentities().find((s) => s.id === storeId) ?? null;
  }

  deleteStoreIdentity(storeId: string): void {
    this.getConn().prepare('DELETE FROM store_identities WHERE id = ?').run(storeId);
  }

  recordAuditLog(entry: {
    action: WorkspaceAuditAction;
    actor: string;
    clientWorkspace: string;
    targetId: string;
    targetLabel: string;
    detail: string;
    timestamp?: number;
  }): WorkspaceAuditLogEntry {
    const id = `aud-${crypto.randomUUID().slice(0, 10)}`;
    const timestamp = entry.timestamp && entry.timestamp > 0 ? entry.timestamp : Date.now();
    this.getConn()
      .prepare(
        `INSERT INTO workspace_audit_logs (id, action, actor, client_workspace, target_id, target_label, detail, timestamp)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
      )
      .run(
        id,
        entry.action,
        entry.actor.slice(0, 80),
        entry.clientWorkspace.slice(0, 80),
        entry.targetId.slice(0, 80),
        entry.targetLabel.slice(0, 120),
        entry.detail.slice(0, 400),
        timestamp
      );

    return {
      id,
      action: entry.action,
      actor: entry.actor,
      clientWorkspace: entry.clientWorkspace,
      targetId: entry.targetId,
      targetLabel: entry.targetLabel,
      detail: entry.detail,
      timestamp,
    };
  }

  listWorkspaceAuditLogs(limit = 120, clientWorkspace?: string): WorkspaceAuditLogEntry[] {
    const safeLimit = Math.max(1, Math.min(limit, 500));
    const conn = this.getConn();
    const cleanWs = clientWorkspace?.trim();
    const rows = (
      cleanWs && cleanWs !== 'all'
        ? conn
            .prepare(
              `SELECT id, action, actor, client_workspace, target_id, target_label, detail, timestamp
               FROM workspace_audit_logs
               WHERE client_workspace = ?
               ORDER BY timestamp DESC
               LIMIT ?`
            )
            .all(cleanWs, safeLimit)
        : conn
            .prepare(
              `SELECT id, action, actor, client_workspace, target_id, target_label, detail, timestamp
               FROM workspace_audit_logs
               ORDER BY timestamp DESC
               LIMIT ?`
            )
            .all(safeLimit)
    ) as Array<{
      id: string;
      action: string;
      actor: string;
      client_workspace: string;
      target_id: string;
      target_label: string;
      detail: string;
      timestamp: number;
    }>;

    return rows.map((r) => ({
      id: r.id,
      action: r.action as WorkspaceAuditAction,
      actor: r.actor,
      clientWorkspace: r.client_workspace,
      targetId: r.target_id,
      targetLabel: r.target_label,
      detail: r.detail,
      timestamp: r.timestamp,
    }));
  }

  close(): void {
    if (this.db) {
      try {
        this.db.close();
        log.info('SQLite database closed cleanly.');
      } catch (err) {
        log.error('Error closing SQLite database:', err);
      } finally {
        this.db = null;
      }
    }
  }
}

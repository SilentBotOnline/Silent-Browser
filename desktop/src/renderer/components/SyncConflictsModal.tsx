import React, { useEffect, useState } from 'react';
import { CheckCircle2, Clock, Download, History, MailCheck, RefreshCw, Upload, X } from 'lucide-react';
import {
  AccountSessionState,
  AuthChallengeResult,
  ConflictResolutionStrategy,
  SyncConflictItem,
} from '../../shared/types';
import { computeSha256Hex, decryptConfig, encryptConfig } from '../../shared/encryption';
import { BackupHistoryModal } from './BackupHistoryModal';

interface SyncConflictsModalProps {
  account: AccountSessionState;
  conflicts: SyncConflictItem[];
  syncBusy: boolean;
  statusMessage: string | null;
  onLogin: (email: string, password: string) => Promise<AuthChallengeResult>;
  onRegister: (email: string, password: string, agreeTerms: boolean) => Promise<AuthChallengeResult>;
  onVerifyTwoFactor: (email: string, code: string) => Promise<void>;
  onResendTwoFactor: (email: string) => Promise<void>;
  onLogout: () => Promise<void>;
  onRunSync: () => Promise<void>;
  onResolveConflict: (
    conflict: SyncConflictItem,
    strategy: ConflictResolutionStrategy
  ) => Promise<void>;
  onClose: () => void;
  onRefreshData?: () => Promise<void>;
}

export const SyncConflictsModal: React.FC<SyncConflictsModalProps> = ({
  account,
  conflicts,
  syncBusy,
  statusMessage,
  onLogin,
  onRegister,
  onVerifyTwoFactor,
  onResendTwoFactor,
  onLogout,
  onRunSync,
  onResolveConflict,
  onClose,
  onRefreshData,
}) => {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [termsAccepted, setTermsAccepted] = useState(false);
  const [awaiting2faEmail, setAwaiting2faEmail] = useState<string | null>(null);
  const [twoFactorCode, setTwoFactorCode] = useState('');
  const [showEmailSentModal, setShowEmailSentModal] = useState(false);
  const [emailSentTitle, setEmailSentTitle] = useState('Email Sent!');
  const [emailSentDetail, setEmailSentDetail] = useState('');
  const [resendCooldown, setResendCooldown] = useState(0);
  const [authError, setAuthError] = useState<string | null>(null);
  const [showFullTermsModal, setShowFullTermsModal] = useState(false);
  const [pendingRegisterAfterTerms, setPendingRegisterAfterTerms] = useState(false);

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const timer = window.setInterval(() => {
      setResendCooldown((prev) => (prev <= 1 ? 0 : prev - 1));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [resendCooldown]);

  // Non-Cloud Fallback: Encrypted backup export and import state
  const [backupPassphrase, setBackupPassphrase] = useState('');
  const [backupMode, setBackupMode] = useState<'none' | 'export' | 'import'>('none');
  const [backupFileContent, setBackupFileContent] = useState<string | null>(null);
  const [backupFileName, setBackupFileName] = useState<string | null>(null);
  const [backupStatus, setBackupStatus] = useState<string | null>(null);
  const [backupError, setBackupError] = useState<string | null>(null);
  const [backupBusy, setBackupBusy] = useState(false);
  const [showBackupHistory, setShowBackupHistory] = useState(false);

  const handleExportBackup = async (): Promise<void> => {
    if (!backupPassphrase || backupPassphrase.length < 4) {
      setBackupError('Passphrase must be at least 4 characters.');
      return;
    }
    setBackupBusy(true);
    setBackupError(null);
    try {
      const [bookmarks, settings, history] = await Promise.all([
        window.electronAPI.listBookmarks(),
        window.electronAPI.getSettings(),
        window.electronAPI.listHistory(100),
      ]);

      const payload = {
        version: 1,
        app: 'Silent Browser Desktop',
        exportedAt: new Date().toISOString(),
        accountEmail: account.email,
        settings,
        bookmarks,
        history,
      };

      const encrypted = await encryptConfig(payload, backupPassphrase);
      const sha256 = await computeSha256Hex(encrypted);
      const fileName = `silentbrowser-backup-${new Date().toISOString().slice(0, 10)}.json`;
      const blob = new Blob([encrypted], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = fileName;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);

      try {
        await window.electronAPI?.recordBackupHistory?.({
          action: 'generated',
          fileName,
          sha256,
          byteSize: blob.size,
          itemCount: bookmarks.length,
          cipher: 'AES-256-GCM',
          source: 'sync-modal',
        });
      } catch {
        // Do not fail backup download if audit persistence fails
      }

      setBackupStatus(`✓ Encrypted backup downloaded (${blob.size} bytes · SHA-256 ${sha256.slice(0, 12)}…).`);
      setBackupMode('none');
      setBackupPassphrase('');
    } catch (err) {
      setBackupError(err instanceof Error ? err.message : 'Encryption failed.');
    } finally {
      setBackupBusy(false);
    }
  };

  const handleImportBackup = async (): Promise<void> => {
    if (!backupFileContent) {
      setBackupError('No backup file loaded.');
      return;
    }
    if (!backupPassphrase || backupPassphrase.length < 4) {
      setBackupError('Passphrase must be at least 4 characters.');
      return;
    }
    setBackupBusy(true);
    setBackupError(null);
    try {
      const decrypted = (await decryptConfig(backupFileContent, backupPassphrase)) as {
        settings?: Record<string, unknown>;
        bookmarks?: Array<{ title: string; url: string; folder?: string }>;
      };

      if (decrypted.settings) {
        await window.electronAPI.updateSettings(decrypted.settings);
      }
      let importedCount = 0;
      if (Array.isArray(decrypted.bookmarks)) {
        for (const b of decrypted.bookmarks) {
          if (b.title && b.url) {
            await window.electronAPI.addBookmark(b.title, b.url, b.folder || 'Imported');
            importedCount++;
          }
        }
      }

      if (onRefreshData) {
        await onRefreshData();
      }

      const fileName = backupFileName || 'backup.json';
      const sha256 = await computeSha256Hex(backupFileContent);
      const byteSize = new Blob([backupFileContent]).size;
      try {
        await window.electronAPI?.recordBackupHistory?.({
          action: 'imported',
          fileName,
          sha256,
          byteSize,
          itemCount: importedCount,
          cipher: 'AES-256-GCM',
          source: 'sync-modal',
        });
      } catch {
        // Do not fail backup restore if audit persistence fails
      }

      setBackupStatus(`✓ Successfully restored ${importedCount} bookmark(s) from ${fileName} (SHA-256 ${sha256.slice(0, 12)}…).`);
      setBackupMode('none');
      setBackupPassphrase('');
      setBackupFileContent(null);
      setBackupFileName(null);
    } catch (err) {
      setBackupError(err instanceof Error ? err.message : 'Decryption failed: check passphrase.');
    } finally {
      setBackupBusy(false);
    }
  };

  const handleAuth = async (mode: 'login' | 'register', forceTermsAccepted = false): Promise<void> => {
    setAuthError(null);
    const accepted = forceTermsAccepted || termsAccepted;
    if (mode === 'register' && !accepted) {
      if (!email.trim() || password.length < 6) {
        setAuthError('Please enter a valid email and at least 6 password characters.');
        return;
      }
      setPendingRegisterAfterTerms(true);
      setShowFullTermsModal(true);
      return;
    }
    try {
      const res =
        mode === 'login'
          ? await onLogin(email, password)
          : await onRegister(email, password, accepted);
      setPassword('');
      if (res.status === '2fa_required') {
        const target = res.email ?? email.trim().toLowerCase();
        setAwaiting2faEmail(target);
        setTwoFactorCode('');
        setResendCooldown(60);
        setEmailSentTitle(mode === 'register' ? 'Welcome & 2FA Email Sent!' : '2FA Code Email Sent!');
        setEmailSentDetail(
          res.message ?? `A 6-digit authorization code was sent to ${target} via Hostinger SSL SMTP.`
        );
        setShowEmailSentModal(true);
      } else {
        setAwaiting2faEmail(null);
      }
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Authentication failed.');
    }
  };

  const handleVerify2fa = async (): Promise<void> => {
    if (!awaiting2faEmail) return;
    setAuthError(null);
    try {
      await onVerifyTwoFactor(awaiting2faEmail, twoFactorCode);
      setAwaiting2faEmail(null);
      setTwoFactorCode('');
      setShowEmailSentModal(false);
      setResendCooldown(0);
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : '2FA verification failed.');
    }
  };

  const handleResend2fa = async (): Promise<void> => {
    if (!awaiting2faEmail || resendCooldown > 0) return;
    setAuthError(null);
    try {
      await onResendTwoFactor(awaiting2faEmail);
      setResendCooldown(60);
      setEmailSentTitle('Fresh 2FA Code Sent!');
      setEmailSentDetail(
        `A fresh 6-digit authorization code was dispatched to ${awaiting2faEmail}. Check your inbox or spam folder.`
      );
      setShowEmailSentModal(true);
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Unable to resend 2FA code.');
    }
  };

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Cloud Sync and Conflicts">
      <div className="modal-card">
        <div className={`modal-header ${conflicts.length > 0 ? 'pulse-warn' : ''}`}>
          <div>
            <h2 style={{ fontSize: 17, fontWeight: 800 }}>Silent Sync &amp; Conflict Resolver</h2>
            <p style={{ fontSize: 12, color: 'var(--muted)' }}>
              Endpoint: {account.portalUrl}api.php
            </p>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <span
              className={`badge-pill sync-status-indicator ${syncBusy ? 'sync-pill-pulsing' : ''}`}
              style={{ marginBottom: 0 }}
            >
              {syncBusy ? 'Syncing…' : account.isSignedIn ? 'Synced' : 'Local Only'}
            </span>
            <button type="button" className="icon-btn" aria-label="Close sync modal" onClick={onClose}>
              <X size={18} />
            </button>
          </div>
        </div>

        <div className="modal-body">
          {!account.isSignedIn ? (
            awaiting2faEmail ? (
              <div
                style={{
                  display: 'grid',
                  gap: 10,
                  padding: 14,
                  borderRadius: 12,
                  border: '1px solid var(--brand-soft-border)',
                  background: 'var(--brand-soft)',
                }}
              >
                <div
                  style={{
                    display: 'grid',
                    gridTemplateColumns: 'repeat(3, 1fr)',
                    gap: 6,
                    padding: 6,
                    borderRadius: 10,
                    background: 'var(--surface)',
                    border: '1px solid var(--border)',
                  }}
                >
                  {['1. Account & Terms', '2. Email & 2FA OTP', '3. Cloud Synced'].map((label, idx) => {
                    const active = idx === 1;
                    const done = idx === 0;
                    return (
                      <div
                        key={label}
                        style={{
                          textAlign: 'center',
                          padding: '6px 8px',
                          borderRadius: 8,
                          fontSize: 11,
                          fontWeight: 700,
                          background: active ? 'var(--brand)' : done ? 'var(--brand-soft)' : 'transparent',
                          color: active ? '#fff' : done ? 'var(--brand)' : 'var(--muted)',
                        }}
                      >
                        {label}
                      </div>
                    );
                  })}
                </div>
                <div style={{ fontSize: 13, fontWeight: 700 }}>
                  2FA Email Verification Required
                </div>
                <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                  Enter the 6-digit authorization code sent to <strong>{awaiting2faEmail}</strong>.
                </div>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  className="field-input"
                  style={{ textAlign: 'center', letterSpacing: 6, fontSize: 18, fontWeight: 700 }}
                  placeholder="000000"
                  value={twoFactorCode}
                  onChange={(e) => setTwoFactorCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                />
                {resendCooldown > 0 && (
                  <div style={{ width: '100%', height: 4, borderRadius: 999, background: 'var(--border)', overflow: 'hidden' }}>
                    <div
                      style={{
                        width: `${Math.round((resendCooldown / 60) * 100)}%`,
                        height: '100%',
                        background: 'var(--brand)',
                        transition: 'width 0.9s linear',
                      }}
                    />
                  </div>
                )}
                {authError && (
                  <div style={{ fontSize: 12, color: 'var(--danger)', fontWeight: 600 }}>
                    {authError}
                  </div>
                )}
                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={syncBusy || twoFactorCode.length !== 6}
                    onClick={() => void handleVerify2fa()}
                  >
                    Verify 2FA Code
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    disabled={syncBusy || resendCooldown > 0}
                    onClick={() => void handleResend2fa()}
                  >
                    {resendCooldown > 0 ? `Resend Code (${resendCooldown}s)` : 'Resend Code'}
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    disabled={syncBusy}
                    onClick={() => {
                      setAwaiting2faEmail(null);
                      setTwoFactorCode('');
                      setResendCooldown(0);
                      setShowEmailSentModal(false);
                      setAuthError(null);
                    }}
                  >
                    Back
                  </button>
                </div>
              </div>
            ) : (
              <div style={{ display: 'grid', gap: 10 }}>
                <div style={{ fontSize: 13, fontWeight: 700 }}>Sign In or Create Sync Account</div>
                <input
                  type="email"
                  className="field-input"
                  placeholder="Email address"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                />
                <input
                  type="password"
                  className="field-input"
                  placeholder="Password (minimum 6 characters)"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                />
                <label
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: 8,
                    fontSize: 12.5,
                    color: 'var(--text)',
                    cursor: 'pointer',
                    padding: '4px 2px',
                  }}
                >
                  <input
                    type="checkbox"
                    checked={termsAccepted}
                    disabled={syncBusy}
                    onChange={(e) => {
                      setTermsAccepted(e.target.checked);
                      setAuthError(null);
                    }}
                    style={{ width: 16, height: 16, accentColor: 'var(--brand)', cursor: 'pointer' }}
                  />
                  <span>
                    I agree to the{' '}
                    <button
                      type="button"
                      onClick={(e) => {
                        e.preventDefault();
                        setPendingRegisterAfterTerms(false);
                        setShowFullTermsModal(true);
                      }}
                      style={{
                        border: 'none',
                        background: 'transparent',
                        padding: 0,
                        color: 'var(--brand)',
                        fontSize: 'inherit',
                        fontWeight: 700,
                        textDecoration: 'underline',
                        cursor: 'pointer',
                      }}
                    >
                      Terms &amp; Conditions
                    </button>
                  </span>
                </label>
                {authError && (
                  <div style={{ fontSize: 12, color: 'var(--danger)', fontWeight: 600 }}>
                    {authError}
                  </div>
                )}
                <div style={{ display: 'flex', gap: 8 }}>
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={syncBusy}
                    onClick={() => void handleAuth('login')}
                  >
                    Sign In
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    disabled={syncBusy}
                    onClick={() => void handleAuth('register')}
                  >
                    Create Account
                  </button>
                </div>
              </div>
            )
          ) : (
            <div className="setting-row">
              <div>
                <div style={{ fontWeight: 700, fontSize: 13 }}>{account.email}</div>
                <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                  {account.lastSyncedAt
                    ? `Last synced: ${new Date(account.lastSyncedAt).toLocaleString()}`
                    : 'Not synced yet on this desktop'}
                </div>
              </div>
              <div style={{ display: 'flex', gap: 8 }}>
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={syncBusy}
                  onClick={() => void onRunSync()}
                >
                  <RefreshCw size={14} />
                  <span>{syncBusy ? 'Syncing…' : 'Sync Now'}</span>
                </button>
                <button
                  type="button"
                  className="btn btn-secondary"
                  disabled={syncBusy}
                  onClick={() => void onLogout()}
                >
                  Sign Out
                </button>
              </div>
            </div>
          )}

          {statusMessage && (
            <div
              style={{
                padding: '10px 12px',
                borderRadius: 10,
                background: 'var(--brand-soft)',
                border: '1px solid var(--brand-soft-border)',
                color: 'var(--brand)',
                fontSize: 12,
                fontWeight: 600,
              }}
            >
              {statusMessage}
            </div>
          )}

          <div>
            <h3 style={{ fontSize: 14, fontWeight: 700, marginBottom: 8 }}>
              Timestamp-Mismatched Sync Conflicts ({conflicts.length})
            </h3>
            {conflicts.length === 0 ? (
              <div
                style={{
                  padding: 16,
                  borderRadius: 12,
                  border: '1px solid var(--border)',
                  background: 'var(--surface)',
                  fontSize: 13,
                  color: 'var(--muted)',
                }}
              >
                No unresolved sync conflicts. All local bookmarks and history match server state.
              </div>
            ) : (
              <div style={{ display: 'grid', gap: 10 }}>
                {conflicts.map((conflict) => (
                  <div
                    key={conflict.id}
                    style={{
                      padding: 14,
                      borderRadius: 12,
                      border: '1px solid var(--warn)',
                      background: 'var(--surface)',
                      display: 'grid',
                      gap: 8,
                    }}
                  >
                    <div style={{ fontWeight: 700, fontSize: 13 }}>{conflict.url}</div>
                    <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                      Local ({new Date(conflict.localTimestamp).toLocaleTimeString()}): {conflict.localTitle}
                      <br />
                      Remote ({new Date(conflict.remoteTimestamp).toLocaleTimeString()}): {conflict.remoteTitle}
                    </div>
                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      <button
                        type="button"
                        className="btn btn-primary"
                        disabled={syncBusy}
                        onClick={() => void onResolveConflict(conflict, 'KEEP_LOCAL')}
                      >
                        Keep Local
                      </button>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        disabled={syncBusy}
                        onClick={() => void onResolveConflict(conflict, 'USE_REMOTE')}
                      >
                        Use Remote
                      </button>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        disabled={syncBusy}
                        onClick={() => void onResolveConflict(conflict, 'MERGE')}
                      >
                        Merge
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Non-Cloud Fallback: Encrypted Configuration Backup & Restore */}
          <div
            style={{
              padding: 16,
              borderRadius: 12,
              border: '1px solid var(--border)',
              background: 'var(--surface-2, rgba(255,255,255,0.03))',
              display: 'grid',
              gap: 10,
            }}
          >
            <div>
              <div style={{ fontSize: 13, fontWeight: 700 }}>
                Non-Cloud Data Portability: Encrypted Backup &amp; Restore
              </div>
              <div style={{ fontSize: 12, color: 'var(--muted)', marginTop: 2 }}>
                Export your bookmarks, history, and preferences to a password-encrypted JSON file (AES-256-GCM + PBKDF2), or restore a backup from another machine without cloud sync.
              </div>
            </div>

            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
              <button
                type="button"
                className="btn btn-primary"
                disabled={backupBusy}
                onClick={() => {
                  setBackupMode('export');
                  setBackupError(null);
                  setBackupStatus(null);
                }}
              >
                <Download size={14} />
                <span>Export Encrypted Backup</span>
              </button>

              <label
                className="btn btn-secondary"
                style={{ cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6, margin: 0 }}
              >
                <Upload size={14} />
                <span>Import Encrypted Backup</span>
                <input
                  type="file"
                  accept=".json,application/json"
                  style={{ display: 'none' }}
                  onChange={(e) => {
                    const file = e.target.files?.[0];
                    if (!file) return;
                    setBackupFileName(file.name);
                    const reader = new FileReader();
                    reader.onload = (evt) => {
                      setBackupFileContent(evt.target?.result as string);
                      setBackupMode('import');
                      setBackupError(null);
                      setBackupStatus(null);
                    };
                    reader.readAsText(file);
                    e.target.value = '';
                  }}
                />
              </label>

              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => setShowBackupHistory(true)}
              >
                <History size={14} />
                <span>Backup History</span>
              </button>
            </div>

            {backupMode !== 'none' && (
              <div
                style={{
                  padding: 12,
                  borderRadius: 8,
                  border: '1px solid var(--border)',
                  background: 'var(--surface)',
                  display: 'grid',
                  gap: 8,
                  marginTop: 4,
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <span style={{ fontSize: 12, fontWeight: 700 }}>
                    {backupMode === 'export'
                      ? 'Set Passphrase for Encrypted Export'
                      : `Enter Passphrase to Decrypt (${backupFileName || 'backup.json'})`}
                  </span>
                  <button
                    type="button"
                    className="icon-btn"
                    style={{ padding: 2 }}
                    onClick={() => {
                      setBackupMode('none');
                      setBackupPassphrase('');
                      setBackupFileContent(null);
                    }}
                  >
                    <X size={14} />
                  </button>
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  <input
                    type="password"
                    className="field-input"
                    style={{ flex: 1 }}
                    placeholder="Enter encryption/decryption passphrase…"
                    value={backupPassphrase}
                    onChange={(e) => setBackupPassphrase(e.target.value)}
                  />
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={backupBusy}
                    onClick={() => {
                      if (backupMode === 'export') {
                        void handleExportBackup();
                      } else {
                        void handleImportBackup();
                      }
                    }}
                  >
                    {backupBusy
                      ? 'Processing…'
                      : backupMode === 'export'
                        ? 'Download File'
                        : 'Decrypt & Restore'}
                  </button>
                </div>
                <div style={{ fontSize: 11, color: 'var(--muted)' }}>
                  Derived with PBKDF2 (SHA-256, 100,000 iterations) into AES-256-GCM. Passphrases never leave this device.
                </div>
              </div>
            )}

            {backupStatus && (
              <div style={{ fontSize: 12, color: 'var(--brand)', fontWeight: 600 }}>
                {backupStatus}
              </div>
            )}
            {backupError && (
              <div style={{ fontSize: 12, color: 'var(--danger)', fontWeight: 600 }}>
                {backupError}
              </div>
            )}
          </div>
        </div>
      </div>

      {showEmailSentModal && awaiting2faEmail && (
        <div
          className="modal-backdrop"
          role="dialog"
          aria-modal="true"
          aria-label="Email Sent Confirmation"
          style={{ zIndex: 1200, backdropFilter: 'blur(6px)' }}
        >
          <div
            className="modal-card"
            style={{
              maxWidth: 420,
              padding: 24,
              textAlign: 'center',
              display: 'grid',
              gap: 12,
              borderColor: 'var(--brand)',
            }}
          >
            <div
              style={{
                width: 60,
                height: 60,
                borderRadius: '50%',
                background: 'var(--brand-soft)',
                border: '1px solid var(--brand-soft-border)',
                color: 'var(--brand)',
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'center',
                margin: '0 auto',
              }}
            >
              <MailCheck size={28} />
            </div>
            <div
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: 6,
                margin: '0 auto',
                padding: '4px 10px',
                borderRadius: 999,
                background: 'var(--brand-soft)',
                color: 'var(--brand)',
                fontSize: 11,
                fontWeight: 700,
              }}
            >
              <CheckCircle2 size={13} />
              <span>HOSTINGER SSL SMTP DELIVERED</span>
            </div>
            <h3 style={{ fontSize: 18, fontWeight: 800, margin: 0 }}>{emailSentTitle}</h3>
            <div
              style={{
                padding: '8px 12px',
                borderRadius: 10,
                background: 'var(--surface)',
                border: '1px solid var(--border)',
                fontSize: 13,
                fontWeight: 700,
                color: 'var(--brand)',
              }}
            >
              {awaiting2faEmail}
            </div>
            <p style={{ fontSize: 12.5, color: 'var(--muted)', margin: 0, lineHeight: 1.5 }}>
              {emailSentDetail}
            </p>
            <div
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'center',
                gap: 6,
                fontSize: 11,
                color: 'var(--muted)',
              }}
            >
              <Clock size={13} />
              <span>
                {resendCooldown > 0
                  ? `Code expires in 15m · Resend unlocks in ${resendCooldown}s`
                  : 'Code expires in 15m · Resend unlocked'}
              </span>
            </div>
            <button
              type="button"
              className="btn btn-primary"
              style={{ width: '100%', justifyContent: 'center' }}
              onClick={() => setShowEmailSentModal(false)}
            >
              Enter 2FA Code
            </button>
          </div>
        </div>
      )}

      {showBackupHistory && (
        <BackupHistoryModal onClose={() => setShowBackupHistory(false)} />
      )}

      {showFullTermsModal && (
        <div
          className="modal-backdrop"
          role="dialog"
          aria-modal="true"
          aria-label="Full Terms and Conditions"
          style={{ zIndex: 1250, backdropFilter: 'blur(6px)' }}
        >
          <div className="modal-card vault-fade-in" style={{ maxWidth: 660, maxHeight: '86vh' }}>
            <div className="modal-header">
              <div>
                <span className="badge-pill" style={{ marginBottom: 4 }}>SILENT BOT LLC · LEGAL AGREEMENT</span>
                <h2 style={{ fontSize: 17, fontWeight: 800, margin: 0 }}>Full Terms &amp; Conditions</h2>
                <p style={{ fontSize: 11.5, color: 'var(--muted)', margin: '2px 0 0' }}>
                  Effective November 28, 2026 · Version 8.0 · support@silentbrowser.silentbot.online
                </p>
              </div>
              <button
                type="button"
                className="icon-btn"
                aria-label="Close Full Terms and Conditions"
                onClick={() => {
                  setPendingRegisterAfterTerms(false);
                  setShowFullTermsModal(false);
                }}
              >
                <X size={18} />
              </button>
            </div>
            <div className="modal-body" style={{ display: 'grid', gap: 10 }}>
              {[
                {
                  num: '01',
                  title: 'Acceptance of Terms & Account Agreement',
                  body: 'By agreeing to these Terms & Conditions during account creation, you confirm your binding acceptance of these Terms and the Privacy Policy published by Silent Bot LLC. Declining prevents account registration and automated onboarding/2FA email dispatch.',
                },
                {
                  num: '02',
                  title: 'License Grant & Open Distribution',
                  body: 'Silent Browser is distributed by Silent Bot LLC under applicable open-source terms (GPL-3.0 where applicable). You are granted a non-exclusive license to run and inspect the software across Windows Desktop, Android, and official web portals.',
                },
                {
                  num: '03',
                  title: '2FA Email Verification & Security Notifications',
                  body: 'Accepting these Terms authorizes Silent Bot LLC to transmit 6-digit Two-Factor Authentication login codes (15-minute expiry, 60-second resend cooldown), registration confirmations, and security/release updates from support@silentbrowser.silentbot.online via Hostinger SSL/TLS SMTP.',
                },
                {
                  num: '04',
                  title: 'Local-First Privacy & AES-256-GCM Vault',
                  body: 'Silent Browser collects zero behavioral advertising telemetry and sends Sec-GPC: 1 and DNT: 1 headers. Saved Password Vault secrets remain encrypted on-device with AES-256-GCM + OS DPAPI/Keystore and are excluded from plaintext cloud sync.',
                },
                {
                  num: '05',
                  title: 'Cross-Device Sync & Encrypted Backup Portability',
                  body: 'Bookmarks and non-sensitive settings synchronize using timestamp-based local-first conflict resolution (Keep Local, Use Remote, Merge). Offline AES-256-GCM encrypted backup files are audited locally with SHA-256 file hashes.',
                },
                {
                  num: '06',
                  title: 'Acceptable & Lawful Use',
                  body: 'Users must comply with applicable laws and third-party site terms. Defensive tracker blocking, Punycode phishing checks, and HTTPS upgrades execute locally.',
                },
                {
                  num: '07',
                  title: 'Disclaimer of Warranties & Limitation of Liability',
                  body: 'The software is provided "AS IS" without warranty of any kind. Silent Bot LLC is not liable for third-party feed/search outages or lost encryption passphrases.',
                },
                {
                  num: '08',
                  title: 'Support Desk & Contact',
                  body: 'Contact Silent Bot LLC for support or security disclosures at silentbrowser@silentbot.online, support@silentbrowser.silentbot.online, or +1 (530) 481-6886.',
                },
              ].map((clause) => (
                <div
                  key={clause.num}
                  style={{
                    padding: 12,
                    borderRadius: 10,
                    border: '1px solid var(--border)',
                    background: 'var(--surface)',
                    display: 'grid',
                    gap: 4,
                  }}
                >
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                    <span style={{ fontSize: 11, fontWeight: 700, color: 'var(--brand)', fontFamily: 'monospace' }}>
                      {clause.num}
                    </span>
                    <strong style={{ fontSize: 13 }}>{clause.title}</strong>
                  </div>
                  <p style={{ fontSize: 12, color: 'var(--muted)', margin: 0, lineHeight: 1.5 }}>{clause.body}</p>
                </div>
              ))}
            </div>
            <div
              style={{
                padding: '12px 20px',
                borderTop: '1px solid var(--border)',
                background: 'var(--surface)',
                display: 'flex',
                justifyContent: 'flex-end',
                gap: 8,
                flexWrap: 'wrap',
              }}
            >
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => {
                  setTermsAccepted(false);
                  setPendingRegisterAfterTerms(false);
                  setShowFullTermsModal(false);
                }}
              >
                Decline
              </button>
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => {
                  const shouldContinue = pendingRegisterAfterTerms;
                  setTermsAccepted(true);
                  setAuthError(null);
                  setPendingRegisterAfterTerms(false);
                  setShowFullTermsModal(false);
                  if (shouldContinue) {
                    void handleAuth('register', true);
                  }
                }}
              >
                {pendingRegisterAfterTerms ? 'Accept & Create Account' : 'Accept Terms'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

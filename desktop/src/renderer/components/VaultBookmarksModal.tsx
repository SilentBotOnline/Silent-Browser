import React, { useRef, useState } from 'react';
import { Eye, KeyRound, Search, Trash2, Upload, X } from 'lucide-react';
import {
  BookmarkRecord,
  HistoryRecord,
  VaultDisplayEntry,
} from '../../shared/types';
import { parsePasswordFileContent } from '../../shared/passwordImporter';

interface VaultBookmarksModalProps {
  bookmarks: BookmarkRecord[];
  history: HistoryRecord[];
  vaultEntries: VaultDisplayEntry[];
  vaultConfigured: boolean;
  lastSyncedAt?: number | null;
  onOpenUrl: (url: string) => void;
  onDeleteBookmark: (id: number) => Promise<void>;
  onClearHistory: () => Promise<void>;
  onSaveVaultEntry: (origin: string, username: string, password: string) => Promise<void>;
  onUnlockVault: (passphrase: string, confirmation?: string) => Promise<void>;
  onLockVault: () => Promise<void>;
  onRevealVaultPassword: (id: number) => Promise<string>;
  onDeleteVaultEntry: (id: number) => Promise<void>;
  onClose: () => void;
  onRefreshData?: () => Promise<void>;
}

export const VaultBookmarksModal: React.FC<VaultBookmarksModalProps> = ({
  bookmarks,
  history,
  vaultEntries,
  vaultConfigured,
  lastSyncedAt,
  onOpenUrl,
  onDeleteBookmark,
  onClearHistory,
  onSaveVaultEntry,
  onUnlockVault,
  onLockVault,
  onRevealVaultPassword,
  onDeleteVaultEntry,
  onClose,
  onRefreshData,
}) => {
  const [tab, setTab] = useState<'bookmarks' | 'history' | 'vault'>('bookmarks');
  const [searchQuery, setSearchQuery] = useState('');
  const [origin, setOrigin] = useState('');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [revealedPasswords, setRevealedPasswords] = useState<Record<number, string>>({});
  const [importStatus, setImportStatus] = useState<string | null>(null);
  const [importBusy, setImportBusy] = useState(false);

  // Vault Master Password Lock & Fade-in Animation State
  const [isVaultLocked, setIsVaultLocked] = useState(true);
  const [masterPassInput, setMasterPassInput] = useState('');
  const [masterPassConfirmation, setMasterPassConfirmation] = useState('');
  const [masterPassError, setMasterPassError] = useState<string | null>(null);

  const fileInputRef = useRef<HTMLInputElement>(null);

  const handleUnlockVault = async (e: React.FormEvent): Promise<void> => {
    e.preventDefault();
    if (!masterPassInput || masterPassInput.length < 8) {
      setMasterPassError('Passphrase must be at least 8 characters.');
      return;
    }
    if (!vaultConfigured && masterPassInput !== masterPassConfirmation) {
      setMasterPassError('Passphrases do not match.');
      return;
    }
    try {
      await onUnlockVault(masterPassInput, vaultConfigured ? undefined : masterPassConfirmation);
      setMasterPassError(null);
      setIsVaultLocked(false);
      setMasterPassInput('');
      setMasterPassConfirmation('');
    } catch (err) {
      setMasterPassError(err instanceof Error ? err.message : 'Unable to unlock the vault.');
    }
  };

  const handleSaveVault = async (e: React.FormEvent): Promise<void> => {
    e.preventDefault();
    if (!origin.trim() || !username.trim() || !password) return;
    await onSaveVaultEntry(origin.trim(), username.trim(), password);
    setOrigin('');
    setUsername('');
    setPassword('');
    if (onRefreshData) await onRefreshData();
  };

  const handleReveal = async (id: number): Promise<void> => {
    if (revealedPasswords[id]) {
      setRevealedPasswords((prev) => {
        const next = { ...prev };
        delete next[id];
        return next;
      });
      return;
    }
    const secret = await onRevealVaultPassword(id);
    setRevealedPasswords((prev) => ({ ...prev, [id]: secret }));
  };

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>): Promise<void> => {
    const file = e.target.files?.[0];
    if (!file) return;
    setImportBusy(true);
    setImportStatus(null);
    try {
      const text = await file.text();
      const credentials = parsePasswordFileContent(text, file.name);
      if (credentials.length === 0) {
        setImportStatus('No valid credentials found in selected CSV/JSON file.');
        setImportBusy(false);
        return;
      }
      let count = 0;
      for (const cred of credentials) {
        await onSaveVaultEntry(cred.origin, cred.username, cred.password);
        count++;
      }
      if (onRefreshData) {
        await onRefreshData();
      }
      setImportStatus(`✓ Successfully imported ${count} password(s) into encrypted vault.`);
    } catch (err) {
      setImportStatus(err instanceof Error ? err.message : 'Failed to import password file.');
    } finally {
      setImportBusy(false);
      if (fileInputRef.current) fileInputRef.current.value = '';
    }
  };

  const query = searchQuery.trim().toLowerCase();

  const filteredBookmarks = bookmarks.filter(
    (bm) => !query || bm.title.toLowerCase().includes(query) || bm.url.toLowerCase().includes(query)
  );

  const filteredHistory = history.filter(
    (item) => !query || item.title.toLowerCase().includes(query) || item.url.toLowerCase().includes(query)
  );

  const filteredVault = vaultEntries.filter(
    (entry) => !query || entry.origin.toLowerCase().includes(query) || entry.username.toLowerCase().includes(query)
  );

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Library and Password Vault">
      <div className="modal-card">
        <div className="modal-header" style={{ flexDirection: 'column', alignItems: 'flex-start', gap: 10 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', alignItems: 'center' }}>
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              <button
                type="button"
                className={`filter-tab ${tab === 'bookmarks' ? 'active' : ''}`}
                onClick={() => setTab('bookmarks')}
              >
                Bookmarks ({bookmarks.length})
              </button>
              <button
                type="button"
                className={`filter-tab ${tab === 'history' ? 'active' : ''}`}
                onClick={() => setTab('history')}
              >
                History ({history.length})
              </button>
              <button
                type="button"
                className={`filter-tab ${tab === 'vault' ? 'active' : ''}`}
                onClick={() => setTab('vault')}
              >
                Password Vault ({vaultEntries.length})
              </button>
            </div>
            <button type="button" className="icon-btn" aria-label="Close library" onClick={onClose}>
              <X size={18} />
            </button>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 11, color: 'var(--muted)' }}>
            <span
              style={{
                width: 8,
                height: 8,
                borderRadius: '50%',
                background: lastSyncedAt ? 'var(--brand)' : 'var(--muted)',
                display: 'inline-block',
              }}
            />
            <span>
              {lastSyncedAt
                ? `Cloud Sync Verified · Last synced: ${new Date(lastSyncedAt).toLocaleTimeString()}`
                : 'Local Vault · Cloud sync unlinked'}
            </span>
          </div>
        </div>

        <div className="modal-body" style={{ display: 'grid', gap: 12 }}>
          {/* Real-time search filter */}
          <div style={{ position: 'relative' }}>
            <Search size={15} style={{ position: 'absolute', left: 12, top: '50%', transform: 'translateY(-50%)', color: 'var(--muted)' }} />
            <input
              type="text"
              className="search-box"
              style={{ width: '100%', paddingLeft: 36, paddingRight: 12, fontSize: 13 }}
              placeholder={`Search ${tab} by title, origin, or URL…`}
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
            />
          </div>

          {tab === 'bookmarks' && (
            <>
              {filteredBookmarks.length === 0 ? (
                <p style={{ fontSize: 13, color: 'var(--muted)' }}>
                  {bookmarks.length === 0 ? 'No bookmarks saved yet.' : 'No matching bookmarks found.'}
                </p>
              ) : (
                filteredBookmarks.map((bm) => (
                  <div key={bm.id} className="list-item-row">
                    <div style={{ minWidth: 0, flex: 1 }}>
                      <div style={{ fontWeight: 700, fontSize: 13 }}>{bm.title}</div>
                      <div
                        style={{
                          fontSize: 11,
                          color: 'var(--muted)',
                          overflow: 'hidden',
                          textOverflow: 'ellipsis',
                          whiteSpace: 'nowrap',
                        }}
                      >
                        {bm.url}
                      </div>
                    </div>
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button
                        type="button"
                        className="btn btn-secondary"
                        onClick={() => {
                          onOpenUrl(bm.url);
                          onClose();
                        }}
                      >
                        Open
                      </button>
                      <button
                        type="button"
                        className="icon-btn"
                        aria-label="Delete bookmark"
                        onClick={() => void onDeleteBookmark(bm.id)}
                      >
                        <Trash2 size={15} />
                      </button>
                    </div>
                  </div>
                ))
              )}
            </>
          )}

          {tab === 'history' && (
            <>
              <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                <button
                  type="button"
                  className="btn btn-danger"
                  disabled={history.length === 0}
                  onClick={() => void onClearHistory()}
                >
                  Clear Local History
                </button>
              </div>
              {filteredHistory.length === 0 ? (
                <p style={{ fontSize: 13, color: 'var(--muted)' }}>
                  {history.length === 0 ? 'Browsing history is empty.' : 'No matching history items found.'}
                </p>
              ) : (
                filteredHistory.map((item) => (
                  <div key={item.id} className="list-item-row">
                    <div style={{ minWidth: 0, flex: 1 }}>
                      <div style={{ fontWeight: 700, fontSize: 13 }}>{item.title}</div>
                      <div
                        style={{
                          fontSize: 11,
                          color: 'var(--muted)',
                          overflow: 'hidden',
                          textOverflow: 'ellipsis',
                          whiteSpace: 'nowrap',
                        }}
                      >
                        {item.url} · {item.visitCount} visit(s)
                      </div>
                    </div>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      onClick={() => {
                        onOpenUrl(item.url);
                        onClose();
                      }}
                    >
                      Open
                    </button>
                  </div>
                ))
              )}
            </>
          )}

          {tab === 'vault' && (
            isVaultLocked ? (
              <form onSubmit={(e) => void handleUnlockVault(e)} style={{ display: 'grid', gap: 12, padding: '24px 12px', textAlign: 'center' }}>
                <div style={{ display: 'flex', justifyContent: 'center', marginBottom: 4 }}>
                  <KeyRound size={32} color="var(--brand)" />
                </div>
                <h3 style={{ fontSize: 15, fontWeight: 700 }}>Unlock Password Vault</h3>
                <p style={{ fontSize: 12, color: 'var(--muted)', maxWidth: 360, margin: '0 auto' }}>
                  {vaultConfigured
                    ? 'Enter the vault passphrase to authorize credential access in the protected main process.'
                    : 'Create a vault passphrase. It will be required before any credential can be saved, revealed, or deleted.'}
                </p>
                <div style={{ maxWidth: 320, width: '100%', margin: '0 auto', display: 'grid', gap: 8 }}>
                  <input
                    type="password"
                    className="field-input"
                    placeholder="Master Passphrase…"
                    value={masterPassInput}
                    onChange={(e) => setMasterPassInput(e.target.value)}
                    autoFocus
                    required
                  />
                  {!vaultConfigured && (
                    <input
                      type="password"
                      className="field-input"
                      placeholder="Confirm Passphrase…"
                      value={masterPassConfirmation}
                      onChange={(e) => setMasterPassConfirmation(e.target.value)}
                      required
                    />
                  )}
                  {masterPassError && (
                    <div style={{ fontSize: 12, color: 'var(--danger)', fontWeight: 600 }}>
                      {masterPassError}
                    </div>
                  )}
                  <button type="submit" className="btn btn-primary" style={{ width: '100%', justifyContent: 'center' }}>
                    {vaultConfigured ? 'Unlock Vault' : 'Configure Vault'}
                  </button>
                </div>
              </form>
            ) : (
              <div className="vault-fade-in" style={{ display: 'grid', gap: 12 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                  <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                    Vault encrypted via AES-256-GCM. Import standard browser CSV/JSON exports below.
                  </div>
                  <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => {
                        void onLockVault();
                        setIsVaultLocked(true);
                        setMasterPassInput('');
                        setMasterPassConfirmation('');
                        setRevealedPasswords({});
                      }}
                    >
                      Lock Vault
                    </button>
                    <input
                      ref={fileInputRef}
                      type="file"
                      accept=".csv,.json,text/csv,application/json"
                      style={{ display: 'none' }}
                      onChange={handleFileChange}
                    />
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={importBusy}
                      onClick={() => fileInputRef.current?.click()}
                      style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}
                    >
                      <Upload size={14} />
                      <span>{importBusy ? 'Importing…' : 'Import Passwords'}</span>
                    </button>
                  </div>
                </div>

                {importStatus && (
                  <div style={{ fontSize: 12, color: 'var(--brand)', fontWeight: 600 }}>
                    {importStatus}
                  </div>
                )}

                <form
                  onSubmit={(e) => void handleSaveVault(e)}
                  style={{
                    display: 'grid',
                    gridTemplateColumns: '1fr 1fr 1fr auto',
                    gap: 8,
                  }}
                >
                  <input
                    type="text"
                    className="field-input"
                    placeholder="Domain (e.g. github.com)"
                    value={origin}
                    onChange={(e) => setOrigin(e.target.value)}
                    required
                  />
                  <input
                    type="text"
                    className="field-input"
                    placeholder="Username"
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                    required
                  />
                  <input
                    type="password"
                    className="field-input"
                    placeholder="Password"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    required
                  />
                  <button type="submit" className="btn btn-primary">
                    <KeyRound size={14} />
                    <span>Save</span>
                  </button>
                </form>

                {filteredVault.length === 0 ? (
                  <p style={{ fontSize: 13, color: 'var(--muted)' }}>
                    {vaultEntries.length === 0
                      ? 'Vault credentials are encrypted locally using AES-256-GCM and excluded from cloud sync.'
                      : 'No matching vault credentials found.'}
                  </p>
                ) : (
                  filteredVault.map((entry) => (
                    <div key={entry.id} className="list-item-row">
                      <div style={{ minWidth: 0, flex: 1 }}>
                        <div style={{ fontWeight: 700, fontSize: 13 }}>
                          {entry.origin} — {entry.username}
                        </div>
                        <div style={{ fontSize: 12, color: 'var(--brand)' }}>
                          {revealedPasswords[entry.id] ?? entry.passwordMasked}
                        </div>
                      </div>
                      <div style={{ display: 'flex', gap: 6 }}>
                        <button
                          type="button"
                          className="icon-btn"
                          aria-label="Reveal password"
                          onClick={() => void handleReveal(entry.id)}
                        >
                          <Eye size={15} />
                        </button>
                        <button
                          type="button"
                          className="icon-btn"
                          aria-label="Delete vault entry"
                          onClick={() => void onDeleteVaultEntry(entry.id)}
                        >
                          <Trash2 size={15} />
                        </button>
                      </div>
                    </div>
                  ))
                )}
              </div>
            )
          )}
        </div>
      </div>
    </div>
  );
};

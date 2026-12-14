import React, { useEffect, useMemo, useState } from 'react';
import {
  Check,
  Clock,
  Copy,
  Download,
  FileCheck2,
  Lock,
  Search,
  ShieldCheck,
  Upload,
  X,
} from 'lucide-react';
import { BackupActionType, BackupHistoryRecord } from '../../shared/types';

interface BackupHistoryModalProps {
  onClose: () => void;
}

function formatByteSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function getBackupDescriptiveLabel(rec: BackupHistoryRecord): string {
  const originLabel = rec.source === 'settings-export' ? 'Settings Export' : 'Sync Backup';
  const actionLabel =
    rec.action === 'imported'
      ? 'Encrypted Backup Imported'
      : rec.source === 'settings-export'
        ? 'Encrypted Configuration Export'
        : 'Encrypted Backup Generated';
  return `${actionLabel} (${originLabel})`;
}

export const BackupHistoryModal: React.FC<BackupHistoryModalProps> = ({ onClose }) => {
  const [records, setRecords] = useState<BackupHistoryRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [filterAction, setFilterAction] = useState<'all' | BackupActionType>('all');
  const [searchQuery, setSearchQuery] = useState('');
  const [copiedId, setCopiedId] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    const loadHistory = async (): Promise<void> => {
      setLoading(true);
      setLoadError(null);
      try {
        const list = window.electronAPI?.listBackupHistory
          ? await window.electronAPI.listBackupHistory(200)
          : [];
        if (!active) return;
        setRecords(Array.isArray(list) ? list : []);
      } catch (err) {
        if (!active) return;
        setLoadError(err instanceof Error ? err.message : 'Unable to load backup audit history.');
      } finally {
        if (active) setLoading(false);
      }
    };
    void loadHistory();
    return () => {
      active = false;
    };
  }, []);

  const counts = useMemo(() => {
    let generated = 0;
    let imported = 0;
    for (const rec of records) {
      if (rec.action === 'imported') imported++;
      else generated++;
    }
    return { total: records.length, generated, imported };
  }, [records]);

  const filteredRecords = useMemo(() => {
    const terms = searchQuery
      .trim()
      .toLowerCase()
      .split(/\s+/)
      .filter(Boolean);

    return records.filter((rec) => {
      if (filterAction !== 'all' && rec.action !== filterAction) return false;
      if (terms.length === 0) return true;

      const dateObj = new Date(rec.timestamp);
      const localTimestamp = Number.isNaN(dateObj.getTime()) ? '' : dateObj.toLocaleString();
      const isoTimestamp = Number.isNaN(dateObj.getTime()) ? '' : dateObj.toISOString();
      const descriptiveLabel = getBackupDescriptiveLabel(rec);

      const searchableText = [
        rec.fileName,
        rec.sha256,
        rec.cipher,
        rec.action,
        rec.source,
        descriptiveLabel,
        localTimestamp,
        isoTimestamp,
        String(rec.timestamp),
      ]
        .join(' ')
        .toLowerCase();

      return terms.every((term) => searchableText.includes(term));
    });
  }, [records, filterAction, searchQuery]);

  const handleCopyHash = async (id: string, sha256: string): Promise<void> => {
    if (!sha256) return;
    try {
      await navigator.clipboard.writeText(sha256);
      setCopiedId(id);
      window.setTimeout(() => {
        setCopiedId((curr) => (curr === id ? null : curr));
      }, 2000);
    } catch {
      // Clipboard may be unavailable in restricted contexts
    }
  };

  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Backup History Security Audit"
      style={{ zIndex: 1200, backdropFilter: 'blur(6px)' }}
    >
      <div
        className="modal-card vault-fade-in"
        style={{ maxWidth: 740, maxHeight: '86vh' }}
      >
        <div className="modal-header" style={{ flexDirection: 'column', alignItems: 'flex-start', gap: 10 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', width: '100%', gap: 12 }}>
            <div style={{ display: 'grid', gap: 4 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                <ShieldCheck size={18} color="var(--brand)" />
                <h2 style={{ fontSize: 17, fontWeight: 800, margin: 0 }}>Backup History</h2>
                <span
                  className="badge-pill"
                  style={{
                    marginBottom: 0,
                    fontSize: 10,
                    padding: '3px 8px',
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 4,
                  }}
                >
                  <Lock size={11} />
                  <span>READ-ONLY AUDIT LOG</span>
                </span>
              </div>
              <p style={{ fontSize: 12, color: 'var(--muted)', margin: 0 }}>
                Security audit log of encrypted backup files generated or imported on this device, including UTC/local timestamps and SHA-256 file hashes.
              </p>
            </div>
            <button
              type="button"
              className="icon-btn"
              aria-label="Close backup history"
              onClick={onClose}
            >
              <X size={18} />
            </button>
          </div>

          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              width: '100%',
              gap: 10,
              flexWrap: 'wrap',
            }}
          >
            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
              <button
                type="button"
                className={`filter-tab ${filterAction === 'all' ? 'active' : ''}`}
                onClick={() => setFilterAction('all')}
              >
                All ({counts.total})
              </button>
              <button
                type="button"
                className={`filter-tab ${filterAction === 'generated' ? 'active' : ''}`}
                onClick={() => setFilterAction('generated')}
              >
                Generated ({counts.generated})
              </button>
              <button
                type="button"
                className={`filter-tab ${filterAction === 'imported' ? 'active' : ''}`}
                onClick={() => setFilterAction('imported')}
              >
                Imported ({counts.imported})
              </button>
            </div>

            <div style={{ position: 'relative', flex: 1, minWidth: 230, maxWidth: 320 }}>
              <Search
                size={14}
                style={{
                  position: 'absolute',
                  left: 10,
                  top: '50%',
                  transform: 'translateY(-50%)',
                  color: 'var(--muted)',
                }}
              />
              <input
                type="text"
                className="field-input"
                style={{
                  paddingLeft: 32,
                  paddingRight: searchQuery ? 30 : 10,
                  height: 32,
                  fontSize: 12,
                }}
                placeholder="Search by timestamp, label, file, or hash…"
                aria-label="Filter backup history by timestamp or descriptive label"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
              />
              {searchQuery && (
                <button
                  type="button"
                  className="icon-btn"
                  aria-label="Clear search filter"
                  onClick={() => setSearchQuery('')}
                  style={{
                    position: 'absolute',
                    right: 4,
                    top: '50%',
                    transform: 'translateY(-50%)',
                    width: 24,
                    height: 24,
                  }}
                >
                  <X size={13} />
                </button>
              )}
            </div>
          </div>
        </div>

        <div className="modal-body" style={{ display: 'grid', gap: 10 }}>
          {loading ? (
            <div
              style={{
                padding: 24,
                borderRadius: 12,
                border: '1px solid var(--border)',
                background: 'var(--surface)',
                textAlign: 'center',
                fontSize: 13,
                color: 'var(--muted)',
              }}
            >
              Loading encrypted backup audit history…
            </div>
          ) : loadError ? (
            <div
              style={{
                padding: 16,
                borderRadius: 12,
                border: '1px solid var(--danger)',
                background: 'var(--danger-soft)',
                color: 'var(--danger)',
                fontSize: 12,
                fontWeight: 600,
              }}
            >
              {loadError}
            </div>
          ) : filteredRecords.length === 0 ? (
            <div
              style={{
                padding: 28,
                borderRadius: 12,
                border: '1px solid var(--border)',
                background: 'var(--surface)',
                textAlign: 'center',
                display: 'grid',
                gap: 8,
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'center' }}>
                <FileCheck2 size={28} color="var(--brand)" />
              </div>
              <div style={{ fontSize: 14, fontWeight: 700 }}>
                {records.length === 0
                  ? 'No Encrypted Backups Audited Yet'
                  : 'No Matching Backup Records'}
              </div>
              <div style={{ fontSize: 12, color: 'var(--muted)', maxWidth: 420, margin: '0 auto', lineHeight: 1.5 }}>
                {records.length === 0
                  ? 'Every time you generate or import an AES-256-GCM encrypted backup file, its timestamp and SHA-256 checksum are logged here for security verification.'
                  : 'Try clearing your search filter or switching tabs to view all recorded backup operations.'}
              </div>
            </div>
          ) : (
            filteredRecords.map((rec) => {
              const isImported = rec.action === 'imported';
              const dateObj = new Date(rec.timestamp);
              const localStr = dateObj.toLocaleString();
              const isoStr = dateObj.toISOString();

              return (
                <div
                  key={rec.id}
                  style={{
                    padding: 14,
                    borderRadius: 12,
                    border: '1px solid var(--border)',
                    background: 'var(--surface)',
                    display: 'grid',
                    gap: 8,
                  }}
                >
                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 10,
                      flexWrap: 'wrap',
                    }}
                  >
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8, minWidth: 0 }}>
                      <span
                        className="badge-pill"
                        style={{
                          marginBottom: 0,
                          fontSize: 10,
                          padding: '3px 8px',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 4,
                          color: isImported ? 'var(--warn)' : 'var(--brand)',
                          background: isImported ? 'var(--warn-soft)' : 'var(--brand-soft)',
                          borderColor: isImported ? 'var(--warn)' : 'var(--brand-soft-border)',
                        }}
                      >
                        {isImported ? <Upload size={11} /> : <Download size={11} />}
                        <span>{isImported ? 'IMPORTED' : 'GENERATED'}</span>
                      </span>
                      <div style={{ minWidth: 0 }}>
                        <strong
                          style={{
                            display: 'block',
                            fontSize: 13,
                            overflow: 'hidden',
                            textOverflow: 'ellipsis',
                            whiteSpace: 'nowrap',
                          }}
                          title={rec.fileName}
                        >
                          {rec.fileName}
                        </strong>
                        <span style={{ display: 'block', fontSize: 11, color: 'var(--muted)' }}>
                          {getBackupDescriptiveLabel(rec)}
                        </span>
                      </div>
                    </div>

                    <div
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5,
                        fontSize: 11,
                        color: 'var(--muted)',
                        fontWeight: 600,
                      }}
                      title={`UTC: ${isoStr}`}
                    >
                      <Clock size={12} />
                      <span>{localStr}</span>
                    </div>
                  </div>

                  <div
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      gap: 8,
                      padding: '8px 10px',
                      borderRadius: 8,
                      border: '1px solid var(--border)',
                      background: 'var(--surface-elevated)',
                    }}
                  >
                    <div style={{ minWidth: 0, flex: 1 }}>
                      <div style={{ fontSize: 10, fontWeight: 700, color: 'var(--muted)', marginBottom: 2 }}>
                        SHA-256 FILE HASH
                      </div>
                      <code
                        style={{
                          display: 'block',
                          fontSize: 11,
                          fontFamily: 'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace',
                          color: 'var(--text)',
                          wordBreak: 'break-all',
                          userSelect: 'all',
                        }}
                      >
                        {rec.sha256 || 'unavailable'}
                      </code>
                    </div>
                    {rec.sha256 && (
                      <button
                        type="button"
                        className="btn btn-secondary"
                        style={{ height: 30, padding: '0 10px', fontSize: 11, flexShrink: 0 }}
                        aria-label={`Copy SHA-256 hash for ${rec.fileName}`}
                        onClick={() => void handleCopyHash(rec.id, rec.sha256)}
                      >
                        {copiedId === rec.id ? <Check size={12} color="var(--brand)" /> : <Copy size={12} />}
                        <span>{copiedId === rec.id ? 'Copied' : 'Copy Hash'}</span>
                      </button>
                    )}
                  </div>

                  <div
                    style={{
                      display: 'flex',
                      flexWrap: 'wrap',
                      gap: 10,
                      fontSize: 11,
                      color: 'var(--muted)',
                    }}
                  >
                    <span>UTC: {isoStr}</span>
                    <span>·</span>
                    <span>Cipher: {rec.cipher}</span>
                    <span>·</span>
                    <span>Size: {formatByteSize(rec.byteSize)}</span>
                    <span>·</span>
                    <span>Items: {rec.itemCount}</span>
                    <span>·</span>
                    <span>
                      Origin: {rec.source === 'settings-export' ? 'Settings Export' : 'Sync Backup'}
                    </span>
                  </div>
                </div>
              );
            })
          )}
        </div>

        <div
          style={{
            padding: '12px 20px',
            borderTop: '1px solid var(--border)',
            background: 'var(--surface)',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            gap: 12,
            flexWrap: 'wrap',
          }}
        >
          <div style={{ display: 'inline-flex', alignItems: 'center', gap: 6, fontSize: 11, color: 'var(--muted)' }}>
            <Lock size={12} />
            <span>Read-only audit view · History entries cannot be modified or deleted</span>
          </div>
          <button type="button" className="btn btn-secondary" onClick={onClose}>
            Close
          </button>
        </div>
      </div>
    </div>
  );
};

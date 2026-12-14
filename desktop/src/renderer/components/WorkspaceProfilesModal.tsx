import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Copy,
  Cpu,
  Download,
  Layers,
  Lock,
  Monitor,
  Play,
  Plus,
  RefreshCw,
  RotateCcw,
  Shield,
  Smartphone,
  Store,
  Trash2,
  Upload,
  Users,
  UserX,
  X,
} from 'lucide-react';
import {
  DEVICE_PRESET_CATALOG,
  DevicePresetId,
  IsolatedProfile,
  STANDARD_MAX_THREADS,
  StoreIdentity,
  StoreMarketplace,
  StoreStatus,
  ThreadPoolSnapshot,
  WorkspaceAuditLogEntry,
  WorkspaceMember,
  WorkspaceRole,
} from '../../shared/types';

type WorkspaceStudioTab = 'profiles' | 'working_mode' | 'multistore';

interface WorkspaceProfilesModalProps {
  onClose: () => void;
  onShowToast: (msg: string) => void;
}

const MARKETPLACES: Array<{ id: StoreMarketplace; label: string; defaultUrl: string }> = [
  { id: 'shopify', label: 'Shopify Admin', defaultUrl: 'https://admin.shopify.com/' },
  { id: 'amazon', label: 'Amazon Seller Central', defaultUrl: 'https://sellercentral.amazon.com/' },
  { id: 'ebay', label: 'eBay Seller Hub', defaultUrl: 'https://www.ebay.com/sh/ovw' },
  { id: 'etsy', label: 'Etsy Shop Manager', defaultUrl: 'https://www.etsy.com/your/shops/me/dashboard' },
  { id: 'tiktok_shop', label: 'TikTok Shop Seller', defaultUrl: 'https://seller-us.tiktok.com/' },
  { id: 'stripe', label: 'Stripe Dashboard', defaultUrl: 'https://dashboard.stripe.com/' },
  { id: 'custom', label: 'Custom Storefront', defaultUrl: 'https://duckduckgo.com/' },
];

export const WorkspaceProfilesModal: React.FC<WorkspaceProfilesModalProps> = ({
  onClose,
  onShowToast,
}) => {
  const [activeTab, setActiveTab] = useState<WorkspaceStudioTab>('profiles');
  const [clientFilter, setClientFilter] = useState<string>('all');
  const [profiles, setProfiles] = useState<IsolatedProfile[]>([]);
  const [members, setMembers] = useState<WorkspaceMember[]>([]);
  const [stores, setStores] = useState<StoreIdentity[]>([]);
  const [auditLogs, setAuditLogs] = useState<WorkspaceAuditLogEntry[]>([]);
  const [threadPool, setThreadPool] = useState<ThreadPoolSnapshot>({
    standardMaxThreads: STANDARD_MAX_THREADS,
    activeThreads: 0,
    queuedJobs: 0,
  });
  const [selectedBatchIds, setSelectedBatchIds] = useState<string[]>([]);
  const [confirmRecalibrateId, setConfirmRecalibrateId] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  // Create Profile form
  const [newProfileName, setNewProfileName] = useState('');
  const [newProfilePreset, setNewProfilePreset] = useState<DevicePresetId>('android_pixel');
  const [newProfileWorkspace, setNewProfileWorkspace] = useState('Personal Workspace');
  const [newProfileProxyNote, setNewProfileProxyNote] = useState('');

  // Team Member form
  const [memberName, setMemberName] = useState('');
  const [memberEmail, setMemberEmail] = useState('');
  const [memberRole, setMemberRole] = useState<WorkspaceRole>('operator');
  const [memberWorkspace, setMemberWorkspace] = useState('Personal Workspace');

  // Store form
  const [storeName, setStoreName] = useState('');
  const [storeMarketplace, setStoreMarketplace] = useState<StoreMarketplace>('shopify');
  const [storeUrl, setStoreUrl] = useState('https://admin.shopify.com/');
  const [storeWorkspace, setStoreWorkspace] = useState('Personal Workspace');
  const [storeProfileId, setStoreProfileId] = useState('default');
  const [storeStatus, setStoreStatus] = useState<StoreStatus>('active');
  const [storeNotes, setStoreNotes] = useState('');

  const importInputRef = useRef<HTMLInputElement | null>(null);

  const loadWorkspaceData = useCallback(async (): Promise<void> => {
    const [p, m, s, a, tp] = await Promise.all([
      window.electronAPI.listIsolatedProfiles(clientFilter),
      window.electronAPI.listWorkspaceMembers(clientFilter),
      window.electronAPI.listStoreIdentities(clientFilter),
      window.electronAPI.listWorkspaceAuditLogs(100, clientFilter),
      window.electronAPI.getThreadPoolSnapshot(),
    ]);
    setProfiles(p);
    setMembers(m);
    setStores(s);
    setAuditLogs(a);
    setThreadPool(tp);
  }, [clientFilter]);

  useEffect(() => {
    void loadWorkspaceData();
  }, [loadWorkspaceData]);

  const knownWorkspaces = useMemo(() => {
    const set = new Set<string>(['Personal Workspace']);
    profiles.forEach((p) => p.clientWorkspace && set.add(p.clientWorkspace));
    members.forEach((m) => m.clientWorkspace && set.add(m.clientWorkspace));
    stores.forEach((s) => s.clientWorkspace && set.add(s.clientWorkspace));
    return Array.from(set);
  }, [profiles, members, stores]);

  const handleCreateProfile = async (e: React.FormEvent): Promise<void> => {
    e.preventDefault();
    if (!newProfileName.trim()) {
      onShowToast('Enter a profile name to isolate this identity.');
      return;
    }
    setBusy(true);
    try {
      const created = await window.electronAPI.createIsolatedProfile({
        name: newProfileName.trim(),
        presetId: newProfilePreset,
        clientWorkspace: newProfileWorkspace.trim() || 'Personal Workspace',
        proxyNote: newProfileProxyNote.trim(),
      });
      setNewProfileName('');
      setNewProfileProxyNote('');
      await loadWorkspaceData();
      onShowToast(`Created isolated container "${created.name}" (${created.fingerprint.deviceId}).`);
    } finally {
      setBusy(false);
    }
  };

  const handleLaunchProfile = async (profileId: string): Promise<void> => {
    const res = await window.electronAPI.launchProfileTab(profileId, 'https://duckduckgo.com', false);
    if (!res.ok) {
      onShowToast(res.error || 'Access denied: workspace or profile revoked.');
      await loadWorkspaceData();
      return;
    }
    onShowToast('Launched isolated browser tab.');
    onClose();
  };

  const handleBatchLaunch = async (): Promise<void> => {
    const targets = selectedBatchIds.length > 0 ? selectedBatchIds : profiles.map((p) => p.id).slice(0, 5);
    if (targets.length === 0) return;
    setBusy(true);
    try {
      const res = await window.electronAPI.launchProfilesBatch(targets, 'https://duckduckgo.com');
      setThreadPool(res.threadPool);
      onShowToast(
        `Batch launched ${res.launched} isolated profile(s) via ${STANDARD_MAX_THREADS}-thread pool` +
          (res.skippedRevoked > 0 ? ` (${res.skippedRevoked} revoked skipped)` : '.')
      );
      await loadWorkspaceData();
    } finally {
      setBusy(false);
    }
  };

  const handleExportBundle = async (profile: IsolatedProfile): Promise<void> => {
    const bundle = await window.electronAPI.exportSafeProfileBundle(profile.id);
    const json = JSON.stringify(bundle, null, 2);
    const blob = new Blob([json], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = `silent-profile-${profile.id}.json`;
    anchor.click();
    URL.revokeObjectURL(url);
    await loadWorkspaceData();
    onShowToast(`Exported safe session & fingerprint bundle for "${profile.name}".`);
  };

  const handleImportFile = async (e: React.ChangeEvent<HTMLInputElement>): Promise<void> => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const raw = await file.text();
      const imported = await window.electronAPI.importSafeProfileBundle(raw);
      await loadWorkspaceData();
      onShowToast(`Imported "${imported.name}" with preserved fingerprint ${imported.fingerprint.deviceId}.`);
    } catch (err) {
      onShowToast(err instanceof Error ? err.message : 'Unable to import profile bundle.');
    }
  };

  const handleSaveMember = async (e: React.FormEvent): Promise<void> => {
    e.preventDefault();
    if (!memberName.trim() || !memberEmail.trim()) {
      onShowToast('Operator name and email are required.');
      return;
    }
    setBusy(true);
    try {
      await window.electronAPI.upsertWorkspaceMember({
        displayName: memberName.trim(),
        email: memberEmail.trim(),
        role: memberRole,
        clientWorkspace: memberWorkspace.trim() || 'Personal Workspace',
      });
      setMemberName('');
      setMemberEmail('');
      await loadWorkspaceData();
      onShowToast(`Saved ${memberRole.toUpperCase()} governance access.`);
    } finally {
      setBusy(false);
    }
  };

  const handleSaveStore = async (e: React.FormEvent): Promise<void> => {
    e.preventDefault();
    if (!storeName.trim() || !storeUrl.trim()) {
      onShowToast('Storefront name and URL are required.');
      return;
    }
    setBusy(true);
    try {
      await window.electronAPI.saveStoreIdentity({
        storeName: storeName.trim(),
        marketplace: storeMarketplace,
        storeUrl: storeUrl.trim(),
        clientWorkspace: storeWorkspace.trim() || 'Personal Workspace',
        profileId: storeProfileId || 'default',
        status: storeStatus,
        notes: storeNotes.trim(),
      });
      setStoreName('');
      setStoreNotes('');
      await loadWorkspaceData();
      onShowToast('Saved isolated storefront identity.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Workspace & Identity Studio">
      <div className="modal-card workspace-studio-modal">
        <div className="modal-head">
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <div className="studio-logo-badge">
              <Layers size={17} />
            </div>
            <div>
              <h2 style={{ fontSize: 16, fontWeight: 800, margin: 0 }}>
                Silent Identity, Isolation &amp; Workspace Studio
              </h2>
              <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>
                Zero-drift deterministic fingerprints · Per-profile cookie/IndexedDB sandboxes · Optional proxy ·{' '}
                <strong>{threadPool.standardMaxThreads} Threads</strong> Standard Tier
              </div>
            </div>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <select
              aria-label="Filter by client workspace"
              value={clientFilter}
              onChange={(e) => setClientFilter(e.target.value)}
              className="studio-workspace-select"
            >
              <option value="all">All Client Workspaces</option>
              {knownWorkspaces.map((ws) => (
                <option key={ws} value={ws}>
                  Workspace: {ws}
                </option>
              ))}
            </select>
            <button type="button" className="icon-btn" onClick={onClose} aria-label="Close studio">
              <X size={16} />
            </button>
          </div>
        </div>

        <div className="studio-tab-bar" role="tablist" aria-label="Workspace studio sections">
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'profiles'}
            className={`studio-tab-btn ${activeTab === 'profiles' ? 'active' : ''}`}
            onClick={() => setActiveTab('profiles')}
          >
            <Shield size={14} />
            <span>Mobile Identity &amp; Isolation ({profiles.length})</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'working_mode'}
            className={`studio-tab-btn ${activeTab === 'working_mode' ? 'active' : ''}`}
            onClick={() => setActiveTab('working_mode')}
          >
            <Users size={14} />
            <span>Working Mode · Team &amp; Audit ({members.length})</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'multistore'}
            className={`studio-tab-btn ${activeTab === 'multistore' ? 'active' : ''}`}
            onClick={() => setActiveTab('multistore')}
          >
            <Store size={14} />
            <span>Multi-Store Identities ({stores.length})</span>
          </button>
        </div>

        <div className="modal-body studio-scroll-body">
          {activeTab === 'profiles' && (
            <div className="studio-section-stack">
              <div className="studio-cyber-banner">
                <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                  <Cpu size={16} color="#00F2FE" />
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 13 }}>
                      Standard Concurrency Pool: {threadPool.activeThreads}/{threadPool.standardMaxThreads} Threads Active
                    </div>
                    <div style={{ fontSize: 11.5, color: '#94A3B8' }}>
                      Deterministic Canvas/WebGL/Sensor lock prevents drift bans. Proxy configuration remains 100% optional.
                    </div>
                  </div>
                </div>
                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  <input
                    ref={importInputRef}
                    type="file"
                    accept="application/json"
                    style={{ display: 'none' }}
                    onChange={(e) => void handleImportFile(e)}
                  />
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => importInputRef.current?.click()}
                  >
                    <Upload size={13} />
                    <span>Import Bundle</span>
                  </button>
                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={busy || profiles.length === 0}
                    onClick={() => void handleBatchLaunch()}
                  >
                    <Play size={13} />
                    <span>
                      Batch Launch ({selectedBatchIds.length > 0 ? selectedBatchIds.length : Math.min(profiles.length, 5)})
                    </span>
                  </button>
                </div>
              </div>

              <form className="studio-form-card" onSubmit={(e) => void handleCreateProfile(e)}>
                <div style={{ fontWeight: 700, fontSize: 13, marginBottom: 8 }}>
                  Create Isolated Device Identity Container
                </div>
                <div className="studio-form-grid">
                  <input
                    type="text"
                    placeholder="Profile Name (e.g. Pixel US Seller 01)"
                    value={newProfileName}
                    onChange={(e) => setNewProfileName(e.target.value)}
                  />
                  <select
                    value={newProfilePreset}
                    onChange={(e) => setNewProfilePreset(e.target.value as DevicePresetId)}
                    aria-label="Device identity preset"
                  >
                    {Object.values(DEVICE_PRESET_CATALOG).map((spec) => (
                      <option key={spec.id} value={spec.id}>
                        {spec.label}
                      </option>
                    ))}
                  </select>
                  <input
                    type="text"
                    placeholder="Client Workspace"
                    value={newProfileWorkspace}
                    onChange={(e) => setNewProfileWorkspace(e.target.value)}
                  />
                  <input
                    type="text"
                    placeholder="Optional Proxy Note (user-provided only)"
                    value={newProfileProxyNote}
                    onChange={(e) => setNewProfileProxyNote(e.target.value)}
                  />
                  <button type="submit" className="btn btn-primary" disabled={busy}>
                    <Plus size={14} />
                    <span>Create Container</span>
                  </button>
                </div>
              </form>

              <div className="studio-cards-grid">
                {profiles.map((profile) => {
                  const isMobile =
                    profile.deviceMode === 'mobile_android' || profile.deviceMode === 'mobile_ios';
                  const checked = selectedBatchIds.includes(profile.id);
                  return (
                    <div
                      key={profile.id}
                      className={`studio-profile-card ${profile.accessRevoked ? 'revoked' : ''}`}
                    >
                      <div className="studio-card-top">
                        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                          <input
                            type="checkbox"
                            checked={checked}
                            aria-label={`Select ${profile.name} for batch launch`}
                            onChange={(e) =>
                              setSelectedBatchIds((prev) =>
                                e.target.checked
                                  ? [...prev, profile.id]
                                  : prev.filter((id) => id !== profile.id)
                              )
                            }
                          />
                          {isMobile ? (
                            <Smartphone size={15} color="#00F2FE" />
                          ) : (
                            <Monitor size={15} color="#3B82F6" />
                          )}
                          <div>
                            <div style={{ fontWeight: 800, fontSize: 13.5 }}>{profile.name}</div>
                            <div style={{ fontSize: 11, color: '#94A3B8' }}>
                              {profile.clientWorkspace} · <code>{profile.partitionName}</code>
                            </div>
                          </div>
                        </div>

                        <span className={`studio-pill ${profile.accessRevoked ? 'danger' : 'ok'}`}>
                          {profile.accessRevoked ? (
                            <>
                              <Lock size={11} /> REVOKED
                            </>
                          ) : (
                            <>
                              <CheckCircle2 size={11} /> LOCKED · NO DRIFT
                            </>
                          )}
                        </span>
                      </div>

                      <div className="studio-telemetry-grid">
                        <div>
                          <span>Device ID</span>
                          <strong>{profile.fingerprint.deviceId}</strong>
                        </div>
                        <div>
                          <span>WebGL Hash</span>
                          <strong>{profile.fingerprint.webglHash}</strong>
                        </div>
                        <div>
                          <span>Canvas Hash</span>
                          <strong>{profile.fingerprint.canvasHash}</strong>
                        </div>
                        <div>
                          <span>Viewport / DPR</span>
                          <strong>
                            {profile.fingerprint.screenWidth}x{profile.fingerprint.screenHeight} @{' '}
                            {profile.fingerprint.deviceScaleFactor}x
                          </strong>
                        </div>
                        <div>
                          <span>Timezone</span>
                          <strong>{profile.fingerprint.timezone}</strong>
                        </div>
                        <div>
                          <span>Footprint</span>
                          <strong>{profile.storageFootprintKb} KB isolated</strong>
                        </div>
                      </div>

                      <div style={{ fontSize: 11, color: '#94A3B8' }}>
                        Sensor: {profile.fingerprint.sensorProfile}
                        {profile.proxyNote ? ` · Proxy Note: ${profile.proxyNote}` : ' · Proxy: Direct / Optional'}
                      </div>

                      <div className="studio-actions-row">
                        <button
                          type="button"
                          className="btn btn-primary"
                          disabled={profile.accessRevoked}
                          onClick={() => void handleLaunchProfile(profile.id)}
                        >
                          <Play size={12} />
                          <span>Launch</span>
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary"
                          onClick={async () => {
                            await window.electronAPI.cloneIsolatedProfile(profile.id);
                            await loadWorkspaceData();
                            onShowToast(`Cloned isolated container from "${profile.name}".`);
                          }}
                        >
                          <Copy size={12} />
                          <span>Clone</span>
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary"
                          onClick={async () => {
                            await window.electronAPI.clearProfileStorage(profile.id);
                            await loadWorkspaceData();
                            onShowToast(`Cleared cookies & storage in ${profile.partitionName}.`);
                          }}
                        >
                          <Trash2 size={12} />
                          <span>Clear Cache</span>
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary"
                          onClick={() => void handleExportBundle(profile)}
                        >
                          <Download size={12} />
                          <span>Export</span>
                        </button>
                        {confirmRecalibrateId === profile.id ? (
                          <button
                            type="button"
                            className="btn btn-danger"
                            onClick={async () => {
                              await window.electronAPI.recalibrateProfileFingerprint(profile.id);
                              setConfirmRecalibrateId(null);
                              await loadWorkspaceData();
                              onShowToast(`Recalibrated hardware hashes for "${profile.name}".`);
                            }}
                          >
                            <AlertTriangle size={12} />
                            <span>Confirm Recalibrate</span>
                          </button>
                        ) : (
                          <button
                            type="button"
                            className="btn btn-secondary"
                            onClick={() => setConfirmRecalibrateId(profile.id)}
                          >
                            <RefreshCw size={12} />
                            <span>Recalibrate</span>
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {activeTab === 'working_mode' && (
            <div className="studio-section-stack">
              <form className="studio-form-card" onSubmit={(e) => void handleSaveMember(e)}>
                <div style={{ fontWeight: 700, fontSize: 13, marginBottom: 8 }}>
                  Client &amp; Team Governance (RBAC + Instant Revoke)
                </div>
                <div className="studio-form-grid">
                  <input
                    type="text"
                    placeholder="Operator Display Name"
                    value={memberName}
                    onChange={(e) => setMemberName(e.target.value)}
                  />
                  <input
                    type="email"
                    placeholder="operator@client-team.com"
                    value={memberEmail}
                    onChange={(e) => setMemberEmail(e.target.value)}
                  />
                  <select
                    value={memberRole}
                    onChange={(e) => setMemberRole(e.target.value as WorkspaceRole)}
                    aria-label="Member role"
                  >
                    <option value="owner">Owner</option>
                    <option value="admin">Admin</option>
                    <option value="operator">Operator</option>
                    <option value="viewer">Viewer</option>
                  </select>
                  <input
                    type="text"
                    placeholder="Client Workspace"
                    value={memberWorkspace}
                    onChange={(e) => setMemberWorkspace(e.target.value)}
                  />
                  <button type="submit" className="btn btn-primary" disabled={busy}>
                    <Plus size={14} />
                    <span>Assign Role</span>
                  </button>
                </div>
              </form>

              <div className="studio-two-col">
                <div className="studio-panel">
                  <h3 className="studio-panel-title">Team Members &amp; Instant Revocation</h3>
                  {members.map((m) => (
                    <div key={m.id} className="studio-list-row">
                      <div>
                        <div style={{ fontWeight: 700, fontSize: 13 }}>
                          {m.displayName}{' '}
                          <span className="studio-role-chip">{m.role.toUpperCase()}</span>
                        </div>
                        <div style={{ fontSize: 11.5, color: '#94A3B8' }}>
                          {m.email} · {m.clientWorkspace}
                        </div>
                      </div>
                      <div>
                        {m.isRevoked ? (
                          <button
                            type="button"
                            className="btn btn-secondary"
                            onClick={async () => {
                              await window.electronAPI.restoreWorkspaceMemberAccess(m.id);
                              await loadWorkspaceData();
                              onShowToast(`Restored access for ${m.displayName}.`);
                            }}
                          >
                            <RotateCcw size={12} />
                            <span>Restore</span>
                          </button>
                        ) : (
                          <button
                            type="button"
                            className="btn btn-danger"
                            onClick={async () => {
                              await window.electronAPI.revokeWorkspaceMemberAccess(
                                m.id,
                                'Instant operator revocation from Working Mode'
                              );
                              await loadWorkspaceData();
                              onShowToast(`Instantly revoked workspace access for ${m.displayName}.`);
                            }}
                          >
                            <UserX size={12} />
                            <span>Instant Revoke</span>
                          </button>
                        )}
                      </div>
                    </div>
                  ))}
                </div>

                <div className="studio-panel">
                  <h3 className="studio-panel-title">Immutable Governance Audit Log</h3>
                  <div className="studio-audit-scroll">
                    {auditLogs.map((entry) => (
                      <div key={entry.id} className="studio-audit-item">
                        <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 11.5 }}>
                          <strong style={{ color: '#00F2FE' }}>{entry.action}</strong>
                          <span style={{ color: '#94A3B8' }}>
                            {new Date(entry.timestamp).toLocaleTimeString()}
                          </span>
                        </div>
                        <div style={{ fontSize: 12, fontWeight: 600 }}>
                          {entry.targetLabel} ({entry.clientWorkspace})
                        </div>
                        <div style={{ fontSize: 11, color: '#94A3B8' }}>{entry.detail}</div>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            </div>
          )}

          {activeTab === 'multistore' && (
            <div className="studio-section-stack">
              <form className="studio-form-card" onSubmit={(e) => void handleSaveStore(e)}>
                <div style={{ fontWeight: 700, fontSize: 13, marginBottom: 8 }}>
                  Map Storefront to Dedicated Anti-Chain-Ban Profile
                </div>
                <div className="studio-form-grid">
                  <input
                    type="text"
                    placeholder="Store Name (e.g. EU Electronics Flagship)"
                    value={storeName}
                    onChange={(e) => setStoreName(e.target.value)}
                  />
                  <select
                    value={storeMarketplace}
                    onChange={(e) => {
                      const nextMarket = e.target.value as StoreMarketplace;
                      setStoreMarketplace(nextMarket);
                      const matched = MARKETPLACES.find((m) => m.id === nextMarket);
                      if (matched) setStoreUrl(matched.defaultUrl);
                    }}
                    aria-label="Marketplace"
                  >
                    {MARKETPLACES.map((m) => (
                      <option key={m.id} value={m.id}>
                        {m.label}
                      </option>
                    ))}
                  </select>
                  <input
                    type="url"
                    placeholder="https://admin.shopify.com/"
                    value={storeUrl}
                    onChange={(e) => setStoreUrl(e.target.value)}
                  />
                  <select
                    value={storeProfileId}
                    onChange={(e) => setStoreProfileId(e.target.value)}
                    aria-label="Assigned isolated profile"
                  >
                    {profiles.map((p) => (
                      <option key={p.id} value={p.id}>
                        Profile: {p.name}
                      </option>
                    ))}
                  </select>
                  <select
                    value={storeStatus}
                    onChange={(e) => setStoreStatus(e.target.value as StoreStatus)}
                    aria-label="Store status"
                  >
                    <option value="active">Active</option>
                    <option value="warmup">Warmup</option>
                    <option value="flagged">Flagged</option>
                    <option value="paused">Paused</option>
                  </select>
                  <input
                    type="text"
                    placeholder="Client Workspace"
                    value={storeWorkspace}
                    onChange={(e) => setStoreWorkspace(e.target.value)}
                  />
                  <button type="submit" className="btn btn-primary" disabled={busy}>
                    <Plus size={14} />
                    <span>Bind Store Identity</span>
                  </button>
                </div>
              </form>

              <div className="studio-cards-grid">
                {stores.map((store) => {
                  const linkedProfile = profiles.find((p) => p.id === store.profileId);
                  return (
                    <div key={store.id} className="studio-profile-card">
                      <div className="studio-card-top">
                        <div>
                          <div style={{ fontWeight: 800, fontSize: 13.5 }}>{store.storeName}</div>
                          <div style={{ fontSize: 11, color: '#94A3B8' }}>
                            {store.marketplace.toUpperCase()} · {store.clientWorkspace}
                          </div>
                        </div>
                        <span
                          className={`studio-pill ${
                            store.status === 'flagged'
                              ? 'danger'
                              : store.status === 'active'
                                ? 'ok'
                                : 'warn'
                          }`}
                        >
                          {store.status.toUpperCase()}
                        </span>
                      </div>

                      <div style={{ fontSize: 11.5, color: '#94A3B8' }}>
                        URL: <code>{store.storeUrl}</code>
                        <br />
                        Isolated Profile: <strong>{linkedProfile?.name || store.profileId}</strong>
                      </div>

                      <div className="studio-actions-row">
                        <button
                          type="button"
                          className="btn btn-primary"
                          onClick={async () => {
                            const res = await window.electronAPI.launchStoreIdentity(store.id);
                            if (!res.ok) {
                              onShowToast(res.error || 'Cannot launch revoked store profile.');
                              return;
                            }
                            onShowToast(`Launched "${store.storeName}" inside isolated sandbox.`);
                            onClose();
                          }}
                        >
                          <Play size={12} />
                          <span>Launch Isolated Store</span>
                        </button>
                        <button
                          type="button"
                          className="btn btn-danger"
                          onClick={async () => {
                            await window.electronAPI.deleteStoreIdentity(store.id);
                            await loadWorkspaceData();
                          }}
                        >
                          <Trash2 size={12} />
                          <span>Remove</span>
                        </button>
                      </div>
                    </div>
                  );
                })}
                {stores.length === 0 && (
                  <div className="studio-panel" style={{ gridColumn: '1 / -1', textAlign: 'center', color: '#94A3B8' }}>
                    No Multi-Store storefront mappings yet. Bind a Shopify, Amazon, eBay, Etsy, or TikTok Shop account above.
                  </div>
                )}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

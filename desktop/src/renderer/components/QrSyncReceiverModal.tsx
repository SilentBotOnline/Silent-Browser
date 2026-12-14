import React, { useCallback, useEffect, useRef, useState } from 'react';
import jsQR from 'jsqr';
import QRCode from 'qrcode';
import {
  Camera,
  CheckCircle2,
  Copy,
  Eye,
  EyeOff,
  Flame,
  Lock,
  QrCode,
  RefreshCw,
  ShieldCheck,
  Upload,
  X,
} from 'lucide-react';
import {
  burnRelaySession,
  decryptEnvelope,
  decryptSyncUri,
  formatPairingCodeInput,
  generateDesktopSyncSession,
  mapQrPrivacyToDesktopPatch,
  parseSyncQrInput,
  pullRelayEnvelope,
  pushRelayEnvelope,
  QrSyncGeneratedSession,
  QrSyncPayload,
} from '../../shared/syncCrypto';
import { BookmarkRecord, BrowserSettings, BrowserTabState } from '../../shared/types';

interface QrSyncReceiverModalProps {
  bookmarks: BookmarkRecord[];
  settings: BrowserSettings;
  tabs: BrowserTabState[];
  onApplyImportedSettings: (patch: Partial<BrowserSettings>) => Promise<void> | void;
  onImportBookmarks: (items: Array<{ title: string; url: string; folder: string }>) => Promise<number>;
  onOpenTabs: (urls: string[]) => Promise<number>;
  onShowToast: (msg: string) => void;
  onClose: () => void;
}

export const QrSyncReceiverModal: React.FC<QrSyncReceiverModalProps> = ({
  bookmarks,
  settings,
  tabs,
  onApplyImportedSettings,
  onImportBookmarks,
  onOpenTabs,
  onShowToast,
  onClose,
}) => {
  const [mode, setMode] = useState<'receive' | 'send'>('receive');

  // Receive mode state
  const [qrUriInput, setQrUriInput] = useState('');
  const [pairingCodeInput, setPairingCodeInput] = useState('');
  const [cameraActive, setCameraActive] = useState(false);
  const [cameraError, setCameraError] = useState<string | null>(null);
  const [decryptBusy, setDecryptBusy] = useState(false);
  const [receiveError, setReceiveError] = useState<string | null>(null);
  const [decryptedPreview, setDecryptedPreview] = useState<QrSyncPayload | null>(null);
  const [importBusy, setImportBusy] = useState(false);

  // Send mode state
  const [includeBookmarks, setIncludeBookmarks] = useState(true);
  const [includeSettings, setIncludeSettings] = useState(true);
  const [includeTabs, setIncludeTabs] = useState(true);
  const [sendSession, setSendSession] = useState<QrSyncGeneratedSession | null>(null);
  const [qrDataUrl, setQrDataUrl] = useState<string | null>(null);
  const [sendBusy, setSendBusy] = useState(false);
  const [sendError, setSendError] = useState<string | null>(null);
  const [revealCode, setRevealCode] = useState(true);
  const [relayArmed, setRelayArmed] = useState<'idle' | 'arming' | 'armed' | 'offline'>('idle');
  const [nowMs, setNowMs] = useState(() => Date.now());

  const videoRef = useRef<HTMLVideoElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const rafRef = useRef<number | null>(null);

  const stopCamera = useCallback((): void => {
    if (rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    if (videoRef.current) {
      videoRef.current.srcObject = null;
    }
    setCameraActive(false);
  }, []);

  useEffect(() => {
    return () => {
      stopCamera();
      if (sendSession) {
        void burnRelaySession(sendSession.sessionId);
      }
    };
  }, [stopCamera, sendSession]);

  useEffect(() => {
    if (!sendSession) return;
    const timer = window.setInterval(() => {
      const curr = Date.now();
      setNowMs(curr);
      if (curr >= sendSession.expiresAtMs) {
        void burnRelaySession(sendSession.sessionId);
        setSendSession(null);
        setQrDataUrl(null);
        setRelayArmed('idle');
      }
    }, 1000);
    return () => window.clearInterval(timer);
  }, [sendSession]);

  const startCameraScan = async (): Promise<void> => {
    setCameraError(null);
    setReceiveError(null);
    try {
      if (!navigator.mediaDevices?.getUserMedia) {
        setCameraError('Webcam capture API is unavailable. Upload a QR screenshot or paste the URI below.');
        return;
      }
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment' },
        audio: false,
      });
      streamRef.current = stream;
      setCameraActive(true);

      const scanFrame = (): void => {
        const video = videoRef.current;
        const canvas = canvasRef.current;
        if (video && canvas && video.readyState >= 2) {
          const w = video.videoWidth || 640;
          const h = video.videoHeight || 480;
          canvas.width = w;
          canvas.height = h;
          const ctx = canvas.getContext('2d', { willReadFrequently: true });
          if (ctx) {
            ctx.drawImage(video, 0, 0, w, h);
            const imgData = ctx.getImageData(0, 0, w, h);
            const result = jsQR(imgData.data, w, h);
            if (result?.data) {
              setQrUriInput(result.data.trim());
              stopCamera();
              onShowToast('QR payload captured! Enter the 12-char pairing code to decrypt.');
              return;
            }
          }
        }
        rafRef.current = requestAnimationFrame(scanFrame);
      };
      window.setTimeout(() => {
        if (videoRef.current && streamRef.current) {
          videoRef.current.srcObject = streamRef.current;
          void videoRef.current.play().catch(() => {});
          rafRef.current = requestAnimationFrame(scanFrame);
        }
      }, 60);
    } catch (err) {
      setCameraError(
        err instanceof Error ? err.message : 'Camera permission denied. Upload a QR image or paste URI.'
      );
      stopCamera();
    }
  };

  const handleImageUpload = async (e: React.ChangeEvent<HTMLInputElement>): Promise<void> => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setReceiveError(null);
    setCameraError(null);
    try {
      const bitmap = await createImageBitmap(file);
      const canvas = document.createElement('canvas');
      canvas.width = bitmap.width;
      canvas.height = bitmap.height;
      const ctx = canvas.getContext('2d');
      if (!ctx) throw new Error('Canvas 2D context unavailable.');
      ctx.drawImage(bitmap, 0, 0);
      const imgData = ctx.getImageData(0, 0, bitmap.width, bitmap.height);
      const decoded = jsQR(imgData.data, bitmap.width, bitmap.height);
      bitmap.close();
      if (!decoded?.data) {
        setReceiveError('No readable Silent Browser QR code found in the selected image.');
        return;
      }
      setQrUriInput(decoded.data.trim());
      onShowToast('Decoded QR image! Enter the one-time pairing code to decrypt.');
    } catch (err) {
      setReceiveError(err instanceof Error ? err.message : 'Unable to decode uploaded QR image.');
    }
  };

  const handleDecrypt = async (e: React.FormEvent): Promise<void> => {
    e.preventDefault();
    setReceiveError(null);
    setDecryptedPreview(null);
    setDecryptBusy(true);
    try {
      const meta = parseSyncQrInput(qrUriInput);
      const payload = meta.isRelayOnly
        ? await decryptEnvelope(await pullRelayEnvelope(meta.sessionId), pairingCodeInput)
        : await decryptSyncUri(qrUriInput, pairingCodeInput);
      setDecryptedPreview(payload);
    } catch (err) {
      setReceiveError(err instanceof Error ? err.message : 'Decryption failed. Verify pairing code.');
    } finally {
      setDecryptBusy(false);
    }
  };

  const handleApplyImport = async (): Promise<void> => {
    if (!decryptedPreview) return;
    setImportBusy(true);
    try {
      let addedBm = 0;
      let openedTabs = 0;
      if (decryptedPreview.bookmarksIncluded && decryptedPreview.bookmarks.length > 0) {
        addedBm = await onImportBookmarks(
          decryptedPreview.bookmarks.map((bm) => ({
            title: bm.title,
            url: bm.url,
            folder: bm.folder || 'Synced',
          }))
        );
      }
      if (decryptedPreview.settingsIncluded && decryptedPreview.privacySettings) {
        await onApplyImportedSettings(mapQrPrivacyToDesktopPatch(decryptedPreview.privacySettings));
      }
      if (decryptedPreview.tabsIncluded && decryptedPreview.openTabs && decryptedPreview.openTabs.length > 0) {
        openedTabs = await onOpenTabs(decryptedPreview.openTabs.map((t) => t.url));
      }
      setDecryptedPreview(null);
      setQrUriInput('');
      setPairingCodeInput('');
      onShowToast(
        `Synced ${addedBm} new bookmark${addedBm === 1 ? '' : 's'}${openedTabs > 0 ? `, ${openedTabs} tab${openedTabs === 1 ? '' : 's'}` : ''}.`
      );
      onClose();
    } catch (err) {
      setReceiveError(err instanceof Error ? err.message : 'Failed to apply imported sync bundle.');
    } finally {
      setImportBusy(false);
    }
  };

  const handleGenerateSendSession = useCallback(async (): Promise<void> => {
    if (!includeBookmarks && !includeSettings && !includeTabs) {
      setSendError('Select Bookmarks, Privacy Settings, or Open Tabs.');
      return;
    }
    setSendBusy(true);
    setSendError(null);
    try {
      if (sendSession) {
        void burnRelaySession(sendSession.sessionId);
      }
      const next = await generateDesktopSyncSession({
        bookmarks,
        settings,
        tabs,
        includeBookmarks,
        includeSettings,
        includeTabs,
      });
      const dataUrl = await QRCode.toDataURL(next.qrPayload, {
        width: 240,
        margin: 2,
        errorCorrectionLevel: 'M',
        color: { dark: '#000000', light: '#FFFFFF' },
      });
      setSendSession(next);
      setQrDataUrl(dataUrl);
      setNowMs(Date.now());
      setRelayArmed('arming');
      void pushRelayEnvelope(next).then((ok) => {
        setRelayArmed(ok ? 'armed' : 'offline');
      });
    } catch (err) {
      setSendError(err instanceof Error ? err.message : 'Failed to generate encrypted QR bundle.');
    } finally {
      setSendBusy(false);
    }
  }, [bookmarks, includeBookmarks, includeSettings, includeTabs, sendSession, settings, tabs]);

  const handleBurnSend = (): void => {
    if (sendSession) {
      void burnRelaySession(sendSession.sessionId);
    }
    setSendSession(null);
    setQrDataUrl(null);
    setRelayArmed('idle');
    onShowToast('Ephemeral QR key burned from memory.');
  };

  const syncableTabCount = tabs.filter(
    (t) => !t.isIncognito && !t.isHome && /^https?:\/\//i.test(t.url || '')
  ).length;
  const remainingSec = sendSession ? Math.max(0, Math.floor((sendSession.expiresAtMs - nowMs) / 1000)) : 0;
  const countdownText = `${String(Math.floor(remainingSec / 60)).padStart(2, '0')}:${String(remainingSec % 60).padStart(2, '0')}`;

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Desktop QR Sync">
      <div className="modal-card" style={{ maxWidth: 640 }}>
        <div className="modal-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <QrCode size={20} color="var(--brand)" />
            <div>
              <h2 style={{ fontSize: 16, fontWeight: 800 }}>Desktop QR Sync (AES-256-GCM)</h2>
              <p style={{ fontSize: 12, color: 'var(--muted)' }}>
                Zero-plaintext encrypted handoff between Silent Browser Android &amp; Desktop.
              </p>
            </div>
          </div>
          <button type="button" className="icon-btn" aria-label="Close QR Sync" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        <div className="modal-body" style={{ display: 'grid', gap: 14 }}>
          <div style={{ display: 'flex', gap: 8 }}>
            <button
              type="button"
              data-testid="qr_receive_tab"
              className={`btn ${mode === 'receive' ? 'btn-primary' : 'btn-secondary'}`}
              style={{ flex: 1 }}
              onClick={() => setMode('receive')}
            >
              Receive from Mobile
            </button>
            <button
              type="button"
              data-testid="qr_send_tab"
              className={`btn ${mode === 'send' ? 'btn-primary' : 'btn-secondary'}`}
              style={{ flex: 1 }}
              onClick={() => {
                stopCamera();
                setMode('send');
                if (!sendSession && !sendBusy) {
                  void handleGenerateSendSession();
                }
              }}
            >
              Send to Mobile (QR)
            </button>
          </div>

          {mode === 'receive' ? (
            <>
              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={() => (cameraActive ? stopCamera() : void startCameraScan())}
                >
                  <Camera size={14} />
                  <span>{cameraActive ? 'Stop Camera' : 'Scan with Webcam'}</span>
                </button>
                <label className="btn btn-secondary" style={{ cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                  <Upload size={14} />
                  <span>Upload QR Image</span>
                  <input
                    type="file"
                    accept="image/*"
                    style={{ display: 'none' }}
                    onChange={(e) => void handleImageUpload(e)}
                  />
                </label>
              </div>

              {cameraActive && (
                <div style={{ borderRadius: 12, overflow: 'hidden', border: '1px solid var(--brand)', background: '#000' }}>
                  <video ref={videoRef} playsInline muted style={{ width: '100%', maxHeight: 220, objectFit: 'cover', display: 'block' }} />
                  <canvas ref={canvasRef} style={{ display: 'none' }} />
                </div>
              )}

              {cameraError && (
                <span style={{ fontSize: 12, color: 'var(--warn)' }}>{cameraError}</span>
              )}

              <form onSubmit={(e) => void handleDecrypt(e)} style={{ display: 'grid', gap: 10 }}>
                <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 700 }}>
                  <span>Encrypted Sync URI or Session ID</span>
                  <input
                    type="text"
                    className="field-input"
                    placeholder="silentbrowser://sync?v=1... or session ID"
                    value={qrUriInput}
                    onChange={(e) => setQrUriInput(e.target.value)}
                  />
                </label>

                <label style={{ display: 'grid', gap: 4, fontSize: 12, fontWeight: 700 }}>
                  <span>One-Time Pairing Code (shown on mobile)</span>
                  <input
                    type="text"
                    className="field-input"
                    style={{ fontFamily: 'monospace', fontSize: 16, letterSpacing: 1.5 }}
                    placeholder="XXXX-XXXX-XXXX"
                    value={pairingCodeInput}
                    onChange={(e) => setPairingCodeInput(formatPairingCodeInput(e.target.value))}
                  />
                </label>

                {receiveError && (
                  <div style={{ padding: 10, borderRadius: 8, background: 'var(--danger-soft)', color: 'var(--danger)', fontSize: 12 }}>
                    {receiveError}
                  </div>
                )}

                {!decryptedPreview && (
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={decryptBusy || !qrUriInput.trim() || !pairingCodeInput.trim()}
                  >
                    <Lock size={14} />
                    <span>{decryptBusy ? 'Decrypting AES-256-GCM…' : 'Decrypt & Preview Sync Bundle'}</span>
                  </button>
                )}
              </form>

              {decryptedPreview && (
                <div
                  style={{
                    padding: 14,
                    borderRadius: 12,
                    border: '1px solid var(--brand)',
                    background: 'var(--surface-elevated)',
                    display: 'grid',
                    gap: 8,
                  }}
                >
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8, color: 'var(--brand)', fontWeight: 700, fontSize: 13 }}>
                    <CheckCircle2 size={16} />
                    <span>Verified &amp; Decrypted ({decryptedPreview.origin})</span>
                  </div>
                  <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                    {decryptedPreview.bookmarks.length} bookmarks · {decryptedPreview.openTabs?.length ?? 0} tabs ·{' '}
                    Privacy Settings: {decryptedPreview.settingsIncluded && decryptedPreview.privacySettings ? 'Included' : 'Skipped'}
                  </div>
                  <div style={{ display: 'flex', gap: 8 }}>
                    <button
                      type="button"
                      className="btn btn-secondary"
                      style={{ flex: 1 }}
                      onClick={() => setDecryptedPreview(null)}
                    >
                      Discard
                    </button>
                    <button
                      type="button"
                      className="btn btn-primary"
                      style={{ flex: 1.5 }}
                      disabled={importBusy}
                      onClick={() => void handleApplyImport()}
                    >
                      {importBusy ? 'Merging…' : 'Merge into Silent Browser'}
                    </button>
                  </div>
                </div>
              )}
            </>
          ) : (
            <>
              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <label className="badge-pill" style={{ cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                  <input
                    type="checkbox"
                    checked={includeBookmarks}
                    onChange={(e) => setIncludeBookmarks(e.target.checked)}
                  />
                  <span>Bookmarks ({bookmarks.length})</span>
                </label>
                <label className="badge-pill" style={{ cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                  <input
                    type="checkbox"
                    checked={includeSettings}
                    onChange={(e) => setIncludeSettings(e.target.checked)}
                  />
                  <span>Privacy Settings</span>
                </label>
                <label className="badge-pill" style={{ cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                  <input
                    type="checkbox"
                    checked={includeTabs}
                    onChange={(e) => setIncludeTabs(e.target.checked)}
                  />
                  <span>Open Tabs ({syncableTabCount})</span>
                </label>
              </div>

              {sendError && (
                <div style={{ padding: 10, borderRadius: 8, background: 'var(--danger-soft)', color: 'var(--danger)', fontSize: 12 }}>
                  {sendError}
                </div>
              )}

              {sendSession && qrDataUrl && (
                <div style={{ display: 'grid', gap: 12, justifyItems: 'center' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', alignItems: 'center', fontSize: 12 }}>
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6, fontWeight: 700 }}>
                      <ShieldCheck size={14} color="var(--brand)" />
                      <span>
                        {relayArmed === 'armed'
                          ? 'Burn-on-Read Relay Armed'
                          : relayArmed === 'arming'
                            ? 'Arming Ephemeral Relay…'
                            : 'Offline QR Mode'}
                      </span>
                    </span>
                    <span className="badge-pill" style={{ marginBottom: 0 }}>
                      Expires {countdownText}
                    </span>
                  </div>

                  <div style={{ padding: 14, borderRadius: 16, background: '#FFFFFF', border: '2px solid var(--brand)' }}>
                    <img src={qrDataUrl} alt="Encrypted Silent Browser Sync QR Code" width={220} height={220} />
                  </div>

                  <div
                    style={{
                      width: '100%',
                      padding: 12,
                      borderRadius: 10,
                      border: '1px solid var(--border)',
                      background: 'var(--surface-elevated)',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      gap: 10,
                    }}
                  >
                    <div>
                      <div style={{ fontSize: 11, color: 'var(--muted)', fontWeight: 700 }}>One-Time Pairing Code</div>
                      <div style={{ fontFamily: 'monospace', fontSize: 18, fontWeight: 800, letterSpacing: 1.5 }}>
                        {revealCode ? sendSession.pairingCode : '••••-••••-••••'}
                      </div>
                    </div>
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button type="button" className="icon-btn" aria-label="Toggle code visibility" onClick={() => setRevealCode((v) => !v)}>
                        {revealCode ? <EyeOff size={15} /> : <Eye size={15} />}
                      </button>
                      <button
                        type="button"
                        className="icon-btn"
                        aria-label="Copy pairing code"
                        onClick={() => {
                          void navigator.clipboard.writeText(sendSession.pairingCode);
                          onShowToast('Pairing code copied');
                        }}
                      >
                        <Copy size={15} />
                      </button>
                    </div>
                  </div>
                </div>
              )}

              <div style={{ display: 'flex', gap: 8 }}>
                <button
                  type="button"
                  className="btn btn-danger"
                  style={{ flex: 1 }}
                  disabled={!sendSession || sendBusy}
                  onClick={handleBurnSend}
                >
                  <Flame size={14} />
                  <span>Burn QR</span>
                </button>
                <button
                  type="button"
                  className="btn btn-primary"
                  style={{ flex: 1 }}
                  disabled={sendBusy}
                  onClick={() => void handleGenerateSendSession()}
                >
                  <RefreshCw size={14} />
                  <span>{sendBusy ? 'Encrypting…' : 'Regenerate'}</span>
                </button>
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
};

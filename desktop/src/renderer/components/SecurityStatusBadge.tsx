import React, { useEffect, useState } from 'react';
import { AlertTriangle, Download, ShieldAlert, ShieldCheck, X } from 'lucide-react';
import {
  AdblockStats,
  DownloadProgressEvent,
  DownloadScanRecord,
} from '../../shared/types';

interface SecurityStatusBadgeProps {
  onOpenSecuritySettings?: () => void;
  onThreatVisibilityChange?: (visible: boolean) => void;
}

export const SecurityStatusBadge: React.FC<SecurityStatusBadgeProps> = ({
  onOpenSecuritySettings,
  onThreatVisibilityChange,
}) => {
  const [adblockStats, setAdblockStats] = useState<AdblockStats>({
    profileId: 'default',
    enabled: true,
    engineLoaded: false,
    blockedCount: 0,
    lastBlockedUrl: null,
  });
  const [activeDownload, setActiveDownload] = useState<DownloadProgressEvent | null>(null);
  const [latestScan, setLatestScan] = useState<DownloadScanRecord | null>(null);
  const [threatAlert, setThreatAlert] = useState<DownloadScanRecord | null>(null);
  const [toggling, setToggling] = useState(false);

  useEffect(() => {
    let active = true;
    void window.silentSecurity?.getAdblockStats('default').then((stats) => {
      if (active && stats) {
        setAdblockStats(stats);
      }
    });

    const unsubStats = window.silentSecurity?.onAdblockStats((stats) => {
      if (stats.profileId === 'default') {
        setAdblockStats(stats);
      }
    });

    const unsubProgress = window.silentSecurity?.onDownloadProgress((ev) => {
      if (ev.state === 'completed' || ev.state === 'interrupted') {
        window.setTimeout(() => {
          setActiveDownload((curr) => (curr?.id === ev.id ? null : curr));
        }, 1200);
      } else {
        setActiveDownload(ev);
      }
    });

    const unsubComplete = window.silentSecurity?.onDownloadComplete((rec) => {
      setLatestScan(rec);
      window.setTimeout(() => {
        setLatestScan((curr) => (curr?.id === rec.id ? null : curr));
      }, 4500);
    });

    const unsubThreat = window.silentSecurity?.onDownloadThreat((rec) => {
      setThreatAlert(rec);
      onThreatVisibilityChange?.(true);
    });

    return () => {
      active = false;
      unsubStats?.();
      unsubProgress?.();
      unsubComplete?.();
      unsubThreat?.();
    };
  }, [onThreatVisibilityChange]);

  const handleToggleAdblock = async (): Promise<void> => {
    if (toggling || !window.silentSecurity) return;
    setToggling(true);
    try {
      const updated = await window.silentSecurity.toggleAdblock('default', !adblockStats.enabled);
      setAdblockStats((prev) => ({
        ...prev,
        enabled: updated.adblockEnabled,
      }));
    } finally {
      setToggling(false);
    }
  };

  const dismissThreat = (): void => {
    setThreatAlert(null);
    onThreatVisibilityChange?.(false);
  };

  return (
    <>
      <div className="security-badge-cluster">
        <button
          type="button"
          className={`shield-chip ${adblockStats.enabled ? '' : 'paused'}`}
          title={
            adblockStats.enabled
              ? `Native EasyList/EasyPrivacy Shield active (${adblockStats.blockedCount} blocked). Click to pause.`
              : 'Ad & Tracker Shield paused. Click to re-enable.'
          }
          disabled={toggling}
          onClick={() => void handleToggleAdblock()}
        >
          {adblockStats.enabled ? <ShieldCheck size={14} /> : <ShieldAlert size={14} />}
          <span>{adblockStats.enabled ? `${adblockStats.blockedCount} Shielded` : 'Shield Paused'}</span>
        </button>

        {activeDownload && (
          <button
            type="button"
            className="shield-chip scanning"
            title={`Scanning ${activeDownload.filename} (${activeDownload.state})`}
            onClick={onOpenSecuritySettings}
          >
            <Download size={13} />
            <span>
              {activeDownload.state === 'scanning'
                ? 'SHA-256 Scanning…'
                : `${activeDownload.percent}%`}
            </span>
          </button>
        )}

        {!activeDownload && latestScan && (
          <button
            type="button"
            className="shield-chip"
            title={`${latestScan.filename} (${latestScan.verdict.toUpperCase()})`}
            onClick={onOpenSecuritySettings}
          >
            <ShieldCheck size={13} />
            <span>{latestScan.verdict === 'clean' ? 'Download Clean' : 'Scan Logged'}</span>
          </button>
        )}
      </div>

      {threatAlert && (
        <div className="threat-quarantine-banner" role="alert">
          <AlertTriangle size={16} />
          <div style={{ flex: 1 }}>
            <strong>Download Quarantined:</strong> {threatAlert.filename} matched{' '}
            <span>{threatAlert.threatName || 'malware intelligence'}</span> (SHA-256:{' '}
            <code>{threatAlert.sha256.slice(0, 14)}…</code>)
          </div>
          <button
            type="button"
            className="icon-btn"
            style={{ width: 26, height: 26, color: 'inherit' }}
            aria-label="Dismiss threat alert"
            onClick={dismissThreat}
          >
            <X size={14} />
          </button>
        </div>
      )}
    </>
  );
};

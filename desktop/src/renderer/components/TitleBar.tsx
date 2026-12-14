import React from 'react';
import { EyeOff, Monitor, Plus, RotateCw, Smartphone, X } from 'lucide-react';
import { BrowserTabState } from '../../shared/types';
import brandLogo from '../assets/brand-logo.png';

interface TitleBarProps {
  tabs: BrowserTabState[];
  activeTabId: string;
  onSelectTab: (tabId: string) => void;
  onCloseTab: (tabId: string) => void;
  onNewTab: (incognito: boolean) => void;
  syncBusy?: boolean;
  onOpenSync?: () => void;
  conflictCount?: number;
}

export const TitleBar: React.FC<TitleBarProps> = ({
  tabs,
  activeTabId,
  onSelectTab,
  onCloseTab,
  onNewTab,
  syncBusy = false,
  onOpenSync,
  conflictCount = 0,
}) => {
  return (
    <header className="titlebar">
      <div className="titlebar-brand">
        <img src={brandLogo} alt="Silent Browser" />
        <span>SILENT</span>
      </div>

      <div className="tab-strip" role="tablist" aria-label="Browser tabs">
        {tabs.map((tab) => {
          const isActive = tab.id === activeTabId;
          return (
            <div
              key={tab.id}
              role="tab"
              aria-selected={isActive}
              tabIndex={0}
              className={`tab-pill ${isActive ? 'active' : ''}`}
              onClick={() => onSelectTab(tab.id)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === ' ') {
                  e.preventDefault();
                  onSelectTab(tab.id);
                }
              }}
              title={tab.url}
            >
              {tab.isIncognito && <EyeOff size={13} color="var(--brand)" />}
              {!tab.isHome && (tab.deviceMode === 'mobile_android' || tab.deviceMode === 'mobile_ios') && (
                <Smartphone size={12} color="#00F2FE" />
              )}
              {!tab.isHome && tab.profileId && tab.profileId !== 'default' && (
                <Monitor size={12} color="#3B82F6" />
              )}
              <span className="tab-title">
                {tab.isLoading ? 'Loading… ' : ''}
                {tab.title || 'Silent Home'}
              </span>
              {tab.profileId && tab.profileId !== 'default' && (
                <span className="tab-profile-mini" title={`Isolated Profile: ${tab.profileName || tab.profileId}`}>
                  {tab.profileName?.slice(0, 12) || tab.profileId}
                </span>
              )}
              <button
                type="button"
                className="tab-close-btn"
                aria-label={`Close ${tab.title}`}
                onClick={(e) => {
                  e.stopPropagation();
                  onCloseTab(tab.id);
                }}
              >
                <X size={12} />
              </button>
            </div>
          );
        })}
      </div>

      <div className="titlebar-actions">
        {onOpenSync && (
          <button
            type="button"
            className={`icon-btn titlebar-sync-btn ${syncBusy ? 'sync-busy-rotating sync-pill-pulsing' : ''}`}
            title={
              syncBusy
                ? 'Cloud Sync in progress…'
                : conflictCount > 0
                ? `Sync (${conflictCount} conflict${conflictCount > 1 ? 's' : ''})`
                : 'Cloud Sync Status'
            }
            aria-label="Cloud Sync Status"
            onClick={onOpenSync}
            style={{
              color: conflictCount > 0 ? 'var(--warn)' : 'var(--brand)',
            }}
          >
            <RotateCw
              size={14}
              className={syncBusy ? 'spin-subtle' : ''}
              style={{
                display: 'inline-block',
                transition: 'transform 0.3s ease',
              }}
            />
          </button>
        )}
        <button
          type="button"
          className="icon-btn"
          title="New Tab"
          aria-label="New Tab"
          onClick={() => onNewTab(false)}
        >
          <Plus size={16} />
        </button>
        <button
          type="button"
          className="icon-btn"
          title="New Private Incognito Tab"
          aria-label="New Incognito Tab"
          onClick={() => onNewTab(true)}
        >
          <EyeOff size={15} />
        </button>
      </div>
    </header>
  );
};

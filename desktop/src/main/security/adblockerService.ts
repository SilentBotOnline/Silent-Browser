import { app, ipcMain, Session } from 'electron';
import { ElectronBlocker, fromElectronDetails } from '@cliqz/adblocker-electron';
import fetch from 'cross-fetch';
import fs from 'node:fs';
import path from 'node:path';
import { URL } from 'node:url';
import { AdblockStats } from '../../shared/types';
import { log } from '../utils/logger';

const TRACKING_QUERY_PARAMS = new Set([
  'fbclid',
  'gclid',
  'msclkid',
  'mc_eid',
  'yclid',
  'igshid',
]);

const AUTO_DENY_PERMISSIONS = new Set([
  'notifications',
  'geolocation',
  'media',
  'mediaKeySystem',
  'midi',
  'midiSysex',
  'pointerLock',
  'openExternal',
  'idle-detection',
  'speaker-selection',
  'clipboard-read',
]);

export class AdblockerService {
  private blocker: ElectronBlocker | null = null;
  private engineLoaded = false;
  private initPromise: Promise<void> | null = null;

  private readonly profileEnabled = new Map<string, boolean>();
  private readonly blockedCounts = new Map<string, number>();
  private readonly lastBlockedByProfile = new Map<string, string | null>();
  private readonly attachedCosmeticsSessions = new WeakSet<Session>();
  private cosmeticIpcRegistered = false;

  private statsListener: ((stats: AdblockStats) => void) | null = null;

  async initialize(): Promise<void> {
    if (this.blocker) return;
    if (this.initPromise) {
      await this.initPromise;
      return;
    }

    this.initPromise = this.loadEngineInternal();
    await this.initPromise;
  }

  private async loadEngineInternal(): Promise<void> {
    const cacheDir = app.getPath('userData');
    const engineCachePath = path.join(cacheDir, 'adblocker-engine.bin');

    try {
      this.blocker = await ElectronBlocker.fromPrebuiltAdsAndTracking(
        (url: string) => fetch(url),
        {
          path: engineCachePath,
          read: (p: string) => fs.promises.readFile(p),
          write: (p: string, buffer: Uint8Array) => fs.promises.writeFile(p, buffer),
        }
      );
      this.engineLoaded = true;
      log.info('AdblockerService initialized from prebuilt EasyList/EasyPrivacy cache:', engineCachePath);
    } catch (err) {
      log.warn('Failed to fetch/load prebuilt adblocker lists; initializing empty fallback engine:', err);
      this.blocker = ElectronBlocker.empty();
      this.engineLoaded = false;
    }
  }

  setStatsListener(listener: (stats: AdblockStats) => void): void {
    this.statsListener = listener;
  }

  setProfileEnabled(profileId: string, enabled: boolean): void {
    const clean = profileId || 'default';
    this.profileEnabled.set(clean, enabled);
    this.emitStats(clean);
  }

  isProfileEnabled(profileId: string): boolean {
    const clean = profileId || 'default';
    return this.profileEnabled.get(clean) ?? true;
  }

  resetCounts(profileId?: string): void {
    if (profileId) {
      this.blockedCounts.set(profileId, 0);
      this.lastBlockedByProfile.set(profileId, null);
      this.emitStats(profileId);
      return;
    }
    this.blockedCounts.clear();
    this.lastBlockedByProfile.clear();
    this.emitStats('default');
  }

  getStats(profileId = 'default'): AdblockStats {
    const clean = profileId || 'default';
    return {
      profileId: clean,
      enabled: this.isProfileEnabled(clean),
      engineLoaded: this.engineLoaded,
      blockedCount: this.blockedCounts.get(clean) ?? 0,
      lastBlockedUrl: this.lastBlockedByProfile.get(clean) ?? null,
    };
  }

  stripTrackingParams(rawUrl: string): string | null {
    try {
      const parsed = new URL(rawUrl);
      if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
        return null;
      }

      const keysToDelete: string[] = [];
      parsed.searchParams.forEach((_val, key) => {
        const lower = key.toLowerCase();
        if (lower.startsWith('utm_') || TRACKING_QUERY_PARAMS.has(lower)) {
          keysToDelete.push(key);
        }
      });

      if (keysToDelete.length === 0) {
        return null;
      }

      for (const key of keysToDelete) {
        parsed.searchParams.delete(key);
      }

      const cleaned = parsed.toString();
      return cleaned !== rawUrl ? cleaned : null;
    } catch {
      return null;
    }
  }

  shouldBlockRequest(
    details: Electron.OnBeforeRequestListenerDetails,
    profileId = 'default'
  ): { cancel?: boolean; redirectURL?: string; matchedDomain?: string } {
    const clean = profileId || 'default';
    if (!this.isProfileEnabled(clean) || !this.blocker) {
      return {};
    }

    const request = fromElectronDetails(details);
    if (this.blocker.config.guessRequestTypeFromUrl && request.type === 'other') {
      request.guessTypeOfRequest();
    }

    if (request.isMainFrame()) {
      return {};
    }

    const { redirect, match } = this.blocker.match(request);
    if (redirect) {
      this.recordBlock(clean, details.url);
      return { redirectURL: redirect.dataUrl, matchedDomain: this.extractHost(details.url) };
    }

    if (match) {
      this.recordBlock(clean, details.url);
      return { cancel: true, matchedDomain: this.extractHost(details.url) };
    }

    return {};
  }

  recordExternalBlock(profileId: string, blockedUrl: string): void {
    this.recordBlock(profileId || 'default', blockedUrl);
  }

  attachSessionPermissionsAndCosmetics(targetSession: Session, profileId: string): void {
    if (this.attachedCosmeticsSessions.has(targetSession)) {
      return;
    }
    this.attachedCosmeticsSessions.add(targetSession);

    targetSession.setPermissionRequestHandler((_webContents, permission, callback) => {
      if (AUTO_DENY_PERMISSIONS.has(permission)) {
        callback(false);
        return;
      }
      callback(false);
    });

    if (this.blocker) {
      if (!this.cosmeticIpcRegistered && this.blocker.config.loadCosmeticFilters) {
        this.cosmeticIpcRegistered = true;
        ipcMain.on('get-cosmetic-filters-first', this.blocker.onGetCosmeticFiltersFirst);
        ipcMain.on('get-cosmetic-filters', this.blocker.onGetCosmeticFiltersUpdated);
        ipcMain.on('is-mutation-observer-enabled', this.blocker.onIsMutationObserverEnabled);
      }

      if (this.blocker.config.loadNetworkFilters) {
        targetSession.webRequest.onHeadersReceived(
          { urls: ['http://*/*', 'https://*/*'] },
          (details, callback) => {
            if (!this.isProfileEnabled(profileId) || !this.blocker) {
              callback({});
              return;
            }
            this.blocker.onHeadersReceived(details, callback);
          }
        );
      }
    }
  }

  private recordBlock(profileId: string, rawUrl: string): void {
    const next = (this.blockedCounts.get(profileId) ?? 0) + 1;
    this.blockedCounts.set(profileId, next);
    this.lastBlockedByProfile.set(profileId, this.extractHost(rawUrl));
    this.emitStats(profileId);
  }

  private extractHost(rawUrl: string): string {
    try {
      return new URL(rawUrl).hostname || rawUrl.slice(0, 80);
    } catch {
      return rawUrl.slice(0, 80);
    }
  }

  private emitStats(profileId: string): void {
    if (this.statsListener) {
      this.statsListener(this.getStats(profileId));
    }
  }
}

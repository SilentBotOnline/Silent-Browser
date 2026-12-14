import { app, DownloadItem, Session } from 'electron';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import {
  DownloadProgressEvent,
  DownloadScanRecord,
  ScanVerdict,
} from '../../shared/types';
import { log } from '../utils/logger';

export interface DownloadScannerCallbacks {
  getProfileForSession: (targetSession: Session) => string;
  getVtApiKey: (profileId: string) => string;
  persistScanRecord: (record: DownloadScanRecord) => void;
  onProgress: (ev: DownloadProgressEvent) => void;
  onComplete: (rec: DownloadScanRecord) => void;
  onThreat: (rec: DownloadScanRecord) => void;
}

export class DownloadScanner {
  private readonly attachedSessions = new WeakSet<Session>();
  private callbacks: DownloadScannerCallbacks | null = null;

  configure(callbacks: DownloadScannerCallbacks): void {
    this.callbacks = callbacks;
  }

  attachToSession(targetSession: Session): void {
    if (this.attachedSessions.has(targetSession)) {
      return;
    }
    this.attachedSessions.add(targetSession);

    targetSession.on('will-download', (_event, item) => {
      const profileId = this.callbacks?.getProfileForSession(targetSession) ?? 'default';
      this.handleDownloadItem(item, profileId);
    });
  }

  private handleDownloadItem(item: DownloadItem, profileId: string): void {
    const downloadId = crypto.randomUUID();
    const rawFilename = path.basename(item.getFilename() || `download-${Date.now()}`);
    const safeFilename = rawFilename.replace(/[<>:"/\\|?*\x00-\x1F]/g, '_') || `file-${Date.now()}`;
    const downloadUrl = item.getURL();

    const downloadsDir = app.getPath('downloads');
    const finalPath = this.resolveUniquePath(downloadsDir, safeFilename);
    const stagingPath = `${finalPath}.unverified`;

    item.setSavePath(stagingPath);

    item.on('updated', (_ev, state) => {
      const receivedBytes = item.getReceivedBytes();
      const totalBytes = item.getTotalBytes();
      const percent =
        totalBytes > 0 ? Math.min(100, Math.round((receivedBytes / totalBytes) * 100)) : 0;

      this.callbacks?.onProgress({
        id: downloadId,
        profileId,
        filename: safeFilename,
        receivedBytes,
        totalBytes,
        percent,
        state: state === 'interrupted' ? 'interrupted' : 'progressing',
      });
    });

    item.once('done', (_ev, state) => {
      void this.finalizeDownload({
        downloadId,
        profileId,
        filename: safeFilename,
        url: downloadUrl,
        stagingPath,
        finalPath,
        state,
        receivedBytes: item.getReceivedBytes(),
        totalBytes: item.getTotalBytes(),
      });
    });
  }

  private async finalizeDownload(params: {
    downloadId: string;
    profileId: string;
    filename: string;
    url: string;
    stagingPath: string;
    finalPath: string;
    state: 'completed' | 'cancelled' | 'interrupted';
    receivedBytes: number;
    totalBytes: number;
  }): Promise<void> {
    const {
      downloadId,
      profileId,
      filename,
      url,
      stagingPath,
      finalPath,
      state,
      receivedBytes,
      totalBytes,
    } = params;

    if (state !== 'completed') {
      await fs.promises.rm(stagingPath, { force: true }).catch(() => undefined);
      this.callbacks?.onProgress({
        id: downloadId,
        profileId,
        filename,
        receivedBytes,
        totalBytes,
        percent: 0,
        state: 'interrupted',
      });
      return;
    }

    this.callbacks?.onProgress({
      id: downloadId,
      profileId,
      filename,
      receivedBytes,
      totalBytes,
      percent: 100,
      state: 'scanning',
    });

    let sha256 = '';
    try {
      sha256 = await this.computeFileSha256(stagingPath);
    } catch (err) {
      log.error('Download SHA-256 hashing failed:', err);
      await fs.promises.rename(stagingPath, finalPath).catch(() => undefined);
      const record: DownloadScanRecord = {
        id: downloadId,
        profileId,
        filename,
        filePath: finalPath,
        url,
        sha256: 'hash-error',
        verdict: 'unscanned',
        threatName: null,
        timestamp: Date.now(),
      };
      this.callbacks?.persistScanRecord(record);
      this.callbacks?.onComplete(record);
      return;
    }

    const scanResult = await this.evaluateSha256Reputation(sha256, profileId);
    const now = Date.now();

    if (scanResult.verdict === 'malicious') {
      const quarantinedPath = `${finalPath}.quarantined`;
      await fs.promises.rename(stagingPath, quarantinedPath).catch(() => undefined);
      const threatRecord: DownloadScanRecord = {
        id: downloadId,
        profileId,
        filename,
        filePath: quarantinedPath,
        url,
        sha256,
        verdict: 'malicious',
        threatName: scanResult.threatName ?? 'Known Malware Hash Match',
        timestamp: now,
      };
      this.callbacks?.persistScanRecord(threatRecord);
      this.callbacks?.onProgress({
        id: downloadId,
        profileId,
        filename,
        receivedBytes,
        totalBytes,
        percent: 100,
        state: 'completed',
      });
      this.callbacks?.onThreat(threatRecord);
      log.warn('Quarantined malicious download:', filename, sha256, threatRecord.threatName);
      return;
    }

    await fs.promises.rename(stagingPath, finalPath).catch(() => undefined);
    const completedRecord: DownloadScanRecord = {
      id: downloadId,
      profileId,
      filename,
      filePath: finalPath,
      url,
      sha256,
      verdict: scanResult.verdict,
      threatName: null,
      timestamp: now,
    };

    this.callbacks?.persistScanRecord(completedRecord);
    this.callbacks?.onProgress({
      id: downloadId,
      profileId,
      filename,
      receivedBytes,
      totalBytes,
      percent: 100,
      state: 'completed',
    });
    this.callbacks?.onComplete(completedRecord);
  }

  private computeFileSha256(filePath: string): Promise<string> {
    return new Promise((resolve, reject) => {
      const hash = crypto.createHash('sha256');
      const stream = fs.createReadStream(filePath);
      stream.on('data', (chunk) => hash.update(chunk));
      stream.on('end', () => resolve(hash.digest('hex')));
      stream.on('error', (err) => reject(err));
    });
  }

  private async evaluateSha256Reputation(
    sha256: string,
    profileId: string
  ): Promise<{ verdict: ScanVerdict; threatName: string | null }> {
    const vtKey = this.callbacks?.getVtApiKey(profileId)?.trim() ?? '';

    if (vtKey.length > 0) {
      try {
        const vtResp = await fetch(`https://www.virustotal.com/api/v3/files/${sha256}`, {
          headers: {
            'x-apikey': vtKey,
            Accept: 'application/json',
          },
          signal: AbortSignal.timeout(8000),
        });

        if (vtResp.status === 404) {
          // Hash unknown to VirusTotal -> double-check MalwareBazaar or treat clean/unscanned
        } else if (vtResp.ok) {
          const payload = (await vtResp.json()) as {
            data?: {
              attributes?: {
                last_analysis_stats?: { malicious?: number; suspicious?: number };
                popular_threat_classification?: { suggested_threat_label?: string };
              };
            };
          };
          const stats = payload.data?.attributes?.last_analysis_stats;
          const maliciousCount = Number(stats?.malicious ?? 0);
          if (maliciousCount > 0) {
            const label =
              payload.data?.attributes?.popular_threat_classification?.suggested_threat_label ??
              `VirusTotal (${maliciousCount} engines)`;
            return { verdict: 'malicious', threatName: label };
          }
          return { verdict: 'clean', threatName: null };
        }
      } catch (err) {
        log.warn('VirusTotal hash query failed; falling back to MalwareBazaar:', err);
      }
    }

    try {
      const body = new URLSearchParams({
        query: 'get_info',
        hash: sha256,
      });

      const mbResp = await fetch('https://mb-api.abuse.ch/api/v1/', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
          Accept: 'application/json',
          'User-Agent': 'SilentBrowserDesktop/0.0.8',
        },
        body: body.toString(),
        signal: AbortSignal.timeout(8000),
      });

      if (!mbResp.ok) {
        return { verdict: 'unscanned', threatName: null };
      }

      const data = (await mbResp.json()) as {
        query_status?: string;
        data?: Array<{ signature?: string; file_type?: string }>;
      };

      if (data.query_status === 'ok' && Array.isArray(data.data) && data.data.length > 0) {
        const signature = data.data[0]?.signature || 'MalwareBazaar Threat Match';
        return { verdict: 'malicious', threatName: signature };
      }

      if (data.query_status === 'hash_not_found') {
        return { verdict: 'clean', threatName: null };
      }
    } catch (err) {
      log.warn('MalwareBazaar lookup unavailable (offline or timeout):', err);
    }

    return { verdict: 'unscanned', threatName: null };
  }

  private resolveUniquePath(dir: string, filename: string): string {
    const ext = path.extname(filename);
    const stem = ext ? filename.slice(0, -ext.length) : filename;
    let candidate = path.join(dir, filename);
    let counter = 1;

    while (
      fs.existsSync(candidate) ||
      fs.existsSync(`${candidate}.unverified`) ||
      fs.existsSync(`${candidate}.quarantined`)
    ) {
      candidate = path.join(dir, `${stem} (${counter})${ext}`);
      counter += 1;
    }

    return candidate;
  }
}

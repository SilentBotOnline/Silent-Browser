import { Session, session } from 'electron';
import { AdblockerService } from './adblockerService';
import { DownloadScanner } from './downloadScanner';
import { PrivacyNetworkService } from '../services/PrivacyNetworkService';

export interface AttachSecurityOptions {
  profileId: string;
  targetSession?: Session;
  adblockEnabled: boolean;
  privacyService: PrivacyNetworkService;
  adblockerService: AdblockerService;
  downloadScanner: DownloadScanner;
}

const sessionToProfile = new WeakMap<Session, string>();

export function getProfileIdForSession(targetSession: Session): string {
  return sessionToProfile.get(targetSession) ?? 'default';
}

export function attachSecurityToProfile(options: AttachSecurityOptions): Session {
  const {
    profileId,
    targetSession,
    adblockEnabled,
    privacyService,
    adblockerService,
    downloadScanner,
  } = options;

  const resolvedSession = targetSession ?? session.fromPartition(`persist:${profileId}`);
  const cleanProfile = profileId || 'default';

  sessionToProfile.set(resolvedSession, cleanProfile);
  adblockerService.setProfileEnabled(cleanProfile, adblockEnabled);
  adblockerService.attachSessionPermissionsAndCosmetics(resolvedSession, cleanProfile);
  privacyService.attachToSession(resolvedSession, cleanProfile);
  downloadScanner.attachToSession(resolvedSession);

  return resolvedSession;
}

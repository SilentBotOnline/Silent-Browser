/// <reference types="vite/client" />
import { ElectronAPI, SilentSecurityBridge } from '../shared/types';

declare global {
  interface Window {
    electronAPI: ElectronAPI;
    silentSecurity: SilentSecurityBridge;
  }
}

export {};

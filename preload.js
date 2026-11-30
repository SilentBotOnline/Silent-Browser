const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('electronUpdater', {
  // Listen for update lifecycle events from main.js
  onUpdateStatus: (callback) => {
    const handler = (_event, data) => callback(data);
    ipcRenderer.on('updater:status', handler);
    // Return cleanup function for React useEffect
    return () => ipcRenderer.removeListener('updater:status', handler);
  },

  // Trigger manual update check from a Settings button
  checkForUpdates: () => ipcRenderer.invoke('updater:check'),

  // Restart and install once download completes
  installUpdate: () => ipcRenderer.send('updater:install')
});

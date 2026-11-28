const { app, BrowserWindow, dialog } = require('electron');
const { autoUpdater } = require('electron-updater');

// Optional: Configure background download and install-on-quit behavior
autoUpdater.autoDownload = true;
autoUpdater.autoInstallOnAppQuit = true;

function setupAutoUpdater(mainWindow) {
  // Skip update checks when running via `npm start` in development
  if (!app.isPackaged) {
    return;
  }

  autoUpdater.on('update-available', (info) => {
    console.log(`Update available: v${info.version}. Downloading in background...`);
  });

  autoUpdater.on('download-progress', (progress) => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.setProgressBar(progress.percent / 100);
    }
  });

  autoUpdater.on('update-downloaded', (info) => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.setProgressBar(-1); // Clear taskbar progress bar
    }

    dialog
      .showMessageBox(mainWindow, {
        type: 'info',
        title: 'Update Ready',
        message: `Silent Browser v${info.version} has been downloaded.`,
        detail: 'Restart the browser now to apply the latest update.',
        buttons: ['Restart Now', 'Later'],
        defaultId: 0,
        cancelId: 1
      })
      .then(({ response }) => {
        if (response === 0) {
          autoUpdater.quitAndInstall();
        }
      });
  });

  autoUpdater.on('error', (err) => {
    console.error('Auto-updater error:', err == null ? 'unknown' : err.message);
  });

  // Initial check 5 seconds after startup, then every 4 hours
  setTimeout(() => {
    autoUpdater.checkForUpdatesAndNotify();
  }, 5000);

  setInterval(() => {
    autoUpdater.checkForUpdatesAndNotify();
  }, 4 * 60 * 60 * 1000);
}

app.whenReady().then(() => {
  const mainWindow = new BrowserWindow({
    width: 1280,
    height: 800,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false
    }
  });

  mainWindow.loadFile('dist/index.html'); // Or your production URL
  setupAutoUpdater(mainWindow);
});

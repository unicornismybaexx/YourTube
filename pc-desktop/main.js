const { app, BrowserWindow, Menu, session } = require('electron');
const path = require('path');

/**
 * YourTube PC is a completely offline studio: channels, videos, thumbnails and comments live in
 * IndexedDB on this machine, and every http/https request is refused by the session below.
 */
function createWindow() {
  const window = new BrowserWindow({
    width: 1440,
    height: 900,
    minWidth: 960,
    minHeight: 620,
    show: false,
    backgroundColor: '#0f0f0f',
    title: 'YourTube',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      spellcheck: false
    }
  });

  window.setMenuBarVisibility(false);
  window.once('ready-to-show', () => window.show());
  window.loadFile(path.join(__dirname, 'src', 'index.html'));
  window.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
}

app.whenReady().then(() => {
  Menu.setApplicationMenu(null);

  // Belt and braces: even if any markup tried to reach the network, it cannot.
  session.defaultSession.webRequest.onBeforeRequest({ urls: ['http://*/*', 'https://*/*'] },
    (_details, callback) => callback({ cancel: true }));

  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});

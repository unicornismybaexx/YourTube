const { contextBridge } = require('electron');

contextBridge.exposeInMainWorld('yourtube', {
  offline: true,
  platform: process.platform
});

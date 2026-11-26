/*
 * YourTube PC storage: everything is kept in IndexedDB on this machine.
 * Stores:
 *   channels  { id, name, handle, subscribers, description, avatarBlob, bannerBlob, createdAt }
 *   videos    { id, channelId, title, description, views, uploadDate, likeCount, liked,
 *               durationMs, createdAt, fileBlob, fileName, thumbBlob }
 *   comments  { id, videoId, parentId, author, handle, text, timestamp, likeCount, liked,
 *               avatarBlob, createdAt }
 *   history   { videoId, watchedAt }
 */
(function () {
  'use strict';

  const DB_NAME = 'yourtube-pc';
  const DB_VERSION = 1;
  let dbPromise = null;

  function openDatabase() {
    if (dbPromise) return dbPromise;
    dbPromise = new Promise(function (resolve, reject) {
      const request = indexedDB.open(DB_NAME, DB_VERSION);
      request.onupgradeneeded = function () {
        const database = request.result;
        if (!database.objectStoreNames.contains('channels')) {
          const channels = database.createObjectStore('channels', { keyPath: 'id', autoIncrement: true });
          channels.createIndex('name', 'name', { unique: false });
        }
        if (!database.objectStoreNames.contains('videos')) {
          const videos = database.createObjectStore('videos', { keyPath: 'id', autoIncrement: true });
          videos.createIndex('channelId', 'channelId', { unique: false });
        }
        if (!database.objectStoreNames.contains('comments')) {
          const comments = database.createObjectStore('comments', { keyPath: 'id', autoIncrement: true });
          comments.createIndex('videoId', 'videoId', { unique: false });
          comments.createIndex('parentId', 'parentId', { unique: false });
        }
        if (!database.objectStoreNames.contains('history')) {
          database.createObjectStore('history', { keyPath: 'videoId' });
        }
      };
      request.onsuccess = function () { resolve(request.result); };
      request.onerror = function () { reject(request.error); };
    });
    return dbPromise;
  }

  function store(database, name, mode) {
    return database.transaction(name, mode).objectStore(name);
  }

  function wrap(request) {
    return new Promise(function (resolve, reject) {
      request.onsuccess = function () { resolve(request.result); };
      request.onerror = function () { reject(request.error); };
    });
  }

  window.YourTubeDB = {
    open: openDatabase,

    async all(name) {
      const database = await openDatabase();
      return wrap(store(database, name, 'readonly').getAll());
    },

    async get(name, key) {
      const database = await openDatabase();
      return wrap(store(database, name, 'readonly').get(key));
    },

    async add(name, value) {
      const database = await openDatabase();
      return wrap(store(database, name, 'readwrite').add(value));
    },

    async put(name, value) {
      const database = await openDatabase();
      return wrap(store(database, name, 'readwrite').put(value));
    },

    async remove(name, key) {
      const database = await openDatabase();
      return wrap(store(database, name, 'readwrite').delete(key));
    },

    async clear(name) {
      const database = await openDatabase();
      return wrap(store(database, name, 'readwrite').clear());
    },

    async byIndex(name, index, value) {
      const database = await openDatabase();
      return wrap(store(database, name, 'readonly').index(index).getAll(IDBKeyRange.only(value)));
    }
  };
})();

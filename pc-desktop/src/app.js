/*
 * YourTube PC — standard YouTube website layout, 100% offline.
 * All state lives in IndexedDB (see db.js); media blobs never leave this machine.
 */
(function () {
  'use strict';

  const DB = window.YourTubeDB;

  const state = {
    channels: [],
    videos: [],
    comments: [],
    history: [],
    route: { name: 'home', params: new URLSearchParams() },
    playback: null,
    subscribed: new Set(),
    descriptionExpanded: false
  };

  const urlCache = new Map();
  const ambientCache = new Map();

  /* ------------------------------------------------------------------ utils */

  function escapeHtml(value) {
    return String(value == null ? '' : value).replace(/[&<>"']/g, function (character) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[character];
    });
  }

  function formatDuration(durationMs) {
    if (!durationMs || durationMs <= 0) return '';
    const total = Math.round(durationMs / 1000);
    const hours = Math.floor(total / 3600);
    const minutes = Math.floor((total % 3600) / 60);
    const seconds = total % 60;
    const pad = function (value) { return String(value).padStart(2, '0'); };
    return hours > 0 ? hours + ':' + pad(minutes) + ':' + pad(seconds) : minutes + ':' + pad(seconds);
  }

  function viewsLabel(count) {
    return (count && String(count).trim() ? String(count).trim() : '0') + ' views';
  }

  function subscriberLabel(count) {
    const value = count && String(count).trim() ? String(count).trim() : '0';
    return /subscriber/i.test(value) ? value : value + ' subscribers';
  }

  function initials(name) {
    return String(name || '?')
      .trim()
      .split(/\s+/)
      .slice(0, 2)
      .map(function (part) { return part.charAt(0); })
      .join('')
      .toUpperCase() || '?';
  }

  function shuffle(list) {
    const copy = list.slice();
    for (let index = copy.length - 1; index > 0; index -= 1) {
      const swap = Math.floor(Math.random() * (index + 1));
      const temporary = copy[index];
      copy[index] = copy[swap];
      copy[swap] = temporary;
    }
    return copy;
  }

  function formatBytes(bytes) {
    if (!bytes) return '0 MB';
    const units = ['B', 'KB', 'MB', 'GB', 'TB'];
    let value = bytes;
    let unit = 0;
    while (value >= 1024 && unit < units.length - 1) {
      value /= 1024;
      unit += 1;
    }
    return value.toFixed(value >= 10 || unit === 0 ? 0 : 1) + ' ' + units[unit];
  }

  function normalizeHandle(handle, fallback) {
    const cleaned = String(handle || '').trim().replace(/^@+/, '') || String(fallback || 'channel').replace(/\s+/g, '').toLowerCase();
    return '@' + cleaned;
  }

  function blobUrl(kind, id, blob) {
    if (!blob) return '';
    const key = kind + '-' + id + '-' + (blob.size || 0) + '-' + (blob.lastModified || 0);
    if (!urlCache.has(key)) urlCache.set(key, URL.createObjectURL(blob));
    return urlCache.get(key);
  }

  function avatarHtml(person, size) {
    const name = (person && (person.name || person.channelName)) || '?';
    const blob = person && (person.avatarBlob || person.channelAvatarBlob);
    const key = person && (person.id || person.channelId || 0);
    const classes = 'avatar ' + (size || 'md');
    if (blob) {
      return '<span class="' + classes + '"><img src="' + blobUrl('avatar', key, blob) + '" alt=""></span>';
    }
    return '<span class="' + classes + '">' + escapeHtml(initials(name)) + '</span>';
  }

  function emptyState(title, message) {
    return '<div class="empty-state"><h2>' + escapeHtml(title) + '</h2><p>' + escapeHtml(message) + '</p></div>';
  }

  function findVideo(id) {
    return state.videos.find(function (video) { return video.id === Number(id); });
  }

  function channelOf(video) {
    return video && video.channel ? video.channel : null;
  }

  /* ------------------------------------------------------------------- data */

  async function loadAll() {
    const results = await Promise.all([
      DB.all('channels'),
      DB.all('videos'),
      DB.all('comments'),
      DB.all('history')
    ]);
    const channels = results[0];
    const videos = results[1];
    const comments = results[2];
    const history = results[3];

    const channelById = new Map(channels.map(function (channel) { return [channel.id, channel]; }));
    state.channels = channels.slice().sort(function (a, b) { return a.name.localeCompare(b.name); });
    state.videos = videos
      .map(function (video) {
        return Object.assign({}, video, { channel: channelById.get(video.channelId) || null });
      })
      .sort(function (a, b) { return b.createdAt - a.createdAt; });
    state.comments = comments;
    state.history = history;
  }

  /* ----------------------------------------------------------------- router */

  function parseRoute() {
    const raw = (location.hash || '#/home').replace(/^#/, '');
    const split = raw.split('?');
    const segments = split[0].split('/').filter(Boolean);
    const params = new URLSearchParams(split[1] || '');
    return {
      name: segments[0] || 'home',
      id: segments[1] ? Number(segments[1]) : null,
      segment: segments[1] || '',
      params: params,
      query: params.get('q') || ''
    };
  }

  async function render() {
    snapshotPlayback();
    state.route = parseRoute();
    state.descriptionExpanded = false;
    const route = state.route;
    let html = '';

    switch (route.name) {
      case 'watch':
        html = renderWatch(route.id);
        break;
      case 'channel':
        html = renderChannel(route.id);
        break;
      case 'search':
        html = renderSearch(route.query);
        break;
      case 'library':
        html = renderLibrary(route.segment || 'channels');
        break;
      case 'subscriptions':
        html = renderSubscriptions();
        break;
      case 'settings':
        html = renderSettings();
        break;
      default:
        html = renderHome();
    }

    document.getElementById('view').innerHTML = html;
    renderSidebar();
    updateSearchInput();
    attachPreviewHovers();

    if (route.name === 'watch') {
      restorePlayback(route.id);
      void updateAmbient(route.id);
    }
    if (route.name === 'settings') {
      void updateStorageEstimate();
    }
  }

  function renderSidebar() {
    const active = state.route.name;
    const items = [
      {
        key: 'home',
        label: 'Home',
        href: '#/home',
        icon: '<path fill="currentColor" d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/>'
      },
      {
        key: 'subscriptions',
        label: 'Subscriptions',
        href: '#/subscriptions',
        icon: '<path fill="currentColor" d="M4 6h16v2H4V6zm2 5h12v2H6v-2zm3 5h6v2H9v-2z"/>'
      },
      {
        key: 'library',
        label: 'You',
        href: '#/library/channels',
        icon: '<path fill="currentColor" d="M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z"/>'
      }
    ];

    let html = items
      .map(function (item) {
        return (
          '<a class="nav-item ' + (active === item.key ? 'active' : '') + '" href="' + item.href + '">' +
          '<span class="nav-icon"><svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true">' + item.icon + '</svg></span>' +
          '<span class="nav-label">' + item.label + '</span></a>'
        );
      })
      .join('');

    html += '<div class="sidebar-section"><p class="sidebar-section-title">Subscriptions</p>';
    if (state.channels.length) {
      html += state.channels
        .map(function (channel) {
          return (
            '<a class="sidebar-channel" href="#/channel/' + channel.id + '">' +
            avatarHtml(channel, 'sm') +
            '<span class="sidebar-channel-text"><span class="sidebar-channel-name">' + escapeHtml(channel.name) + '</span>' +
            '<span class="sidebar-channel-handle">' + escapeHtml(channel.handle) + '</span></span></a>'
          );
        })
        .join('');
    } else {
      html += '<p class="sidebar-channel-handle" style="padding:0 12px">No channels yet</p>';
    }
    html += '</div>';

    document.getElementById('sidebarNav').innerHTML = html;

    const settingsButton = document.querySelector('.sidebar-footer .nav-item');
    if (settingsButton) settingsButton.classList.toggle('active', active === 'settings');
  }

  function updateSearchInput() {
    const input = document.getElementById('searchInput');
    if (!input) return;
    if (state.route.name === 'search' && document.activeElement !== input) {
      input.value = state.route.query;
    }
  }

  /* ------------------------------------------------------------------ cards */

  function videoCard(video) {
    const thumbnail = video.thumbBlob
      ? '<img src="' + blobUrl('thumb', video.id, video.thumbBlob) + '" alt="">'
      : '<div class="thumb-fallback">' + escapeHtml(video.title) + '</div>';
    const duration = formatDuration(video.durationMs);
    const channel = channelOf(video);
    return (
      '<article class="video-card" data-route="#/watch/' + video.id + '">' +
        '<div class="thumb" data-preview="' + video.id + '">' + thumbnail +
          (duration ? '<span class="duration">' + duration + '</span>' : '') +
        '</div>' +
        '<div class="card-body">' +
          avatarHtml(channel ? { id: channel.id, name: channel.name, avatarBlob: channel.avatarBlob } : { id: video.channelId, name: '?' }, 'md') +
          '<div class="card-meta">' +
            '<h3 class="card-title">' + escapeHtml(video.title) + '</h3>' +
            '<a class="card-channel" href="#/channel/' + video.channelId + '">' + escapeHtml(channel ? channel.name : 'Unknown channel') + '</a>' +
            '<p class="card-stats">' + viewsLabel(video.views) + ' • ' + escapeHtml(video.uploadDate) + '</p>' +
          '</div>' +
          '<button class="icon-btn card-more" data-action="edit-video" data-id="' + video.id + '" title="Edit video">⋮</button>' +
        '</div>' +
      '</article>'
    );
  }

  function nextItem(video) {
    const thumbnail = video.thumbBlob
      ? '<img src="' + blobUrl('thumb', video.id, video.thumbBlob) + '" alt="">'
      : '<div class="thumb-fallback" style="font-size:13px">' + escapeHtml(video.title) + '</div>';
    const duration = formatDuration(video.durationMs);
    const channel = channelOf(video);
    return (
      '<a class="next-item" href="#/watch/' + video.id + '">' +
        '<div class="next-thumb">' + thumbnail + (duration ? '<span class="duration">' + duration + '</span>' : '') + '</div>' +
        '<div class="next-meta">' +
          '<p class="next-title">' + escapeHtml(video.title) + '</p>' +
          '<p class="next-sub">' + escapeHtml(channel ? channel.name : '') + '</p>' +
          '<p class="next-sub">' + viewsLabel(video.views) + ' • ' + escapeHtml(video.uploadDate) + '</p>' +
        '</div>' +
      '</a>'
    );
  }

  function attachPreviewHovers() {
    const thumbs = document.querySelectorAll('[data-preview]');
    Array.prototype.forEach.call(thumbs, function (thumb) {
      const video = findVideo(thumb.dataset.preview);
      if (!video || !video.fileBlob) return;
      let preview = null;

      function stop() {
        if (!preview) return;
        preview.pause();
        preview.remove();
        preview = null;
      }

      thumb.addEventListener('mouseenter', function () {
        if (preview) return;
        preview = document.createElement('video');
        preview.src = blobUrl('video', video.id, video.fileBlob);
        preview.muted = true;
        preview.loop = true;
        preview.playsInline = true;
        preview.preload = 'metadata';
        thumb.appendChild(preview);
        const playing = preview.play();
        if (playing && typeof playing.catch === 'function') playing.catch(function () {});
      });
      thumb.addEventListener('mouseleave', stop);
    });
  }

  /* ------------------------------------------------------------------- home */

  function renderHome() {
    const filter = state.route.params.get('filter') || 'all';
    const chips =
      '<div class="chips">' +
        '<a class="chip ' + (filter === 'all' ? 'active' : '') + '" href="#/home">All</a>' +
        '<a class="chip" href="#/subscriptions">Subscriptions</a>' +
        '<a class="chip ' + (filter === 'recent' ? 'active' : '') + '" href="#/home?filter=recent">Recently added</a>' +
      '</div>';

    if (!state.videos.length) {
      return chips + emptyState('Your studio is empty', 'Create a channel, then upload a local video. Everything stays on this PC.');
    }

    const videos = filter === 'recent'
      ? state.videos.slice().sort(function (a, b) { return b.createdAt - a.createdAt; })
      : shuffle(state.videos);

    return chips + '<div class="video-grid">' + videos.map(videoCard).join('') + '</div>';
  }

  /* ------------------------------------------------------------------ watch */

  function renderWatch(id) {
    const video = findVideo(id);
    if (!video) return emptyState('Video not found', 'This local video no longer exists.');

    const channel = channelOf(video);
    const comments = state.comments.filter(function (comment) { return comment.videoId === video.id; });
    const upNext = shuffle(state.videos.filter(function (candidate) { return candidate.id !== video.id; })).slice(0, 10);
    const ambient = ambientCache.get(video.id) || 'rgba(255, 0, 51, 0.30)';
    const subscribed = state.subscribed.has(video.channelId);

    void DB.put('history', { videoId: video.id, watchedAt: Date.now() });

    const player = video.fileBlob
      ? '<video id="player" class="player" src="' + blobUrl('video', video.id, video.fileBlob) + '" controls playsinline autoplay></video>'
      : '<div class="player" style="display:flex;align-items:center;justify-content:center;color:#aaaaaa;padding:24px;text-align:center">This video\'s media file is not available on this PC (metadata-only backup).</div>';

    return (
      '<div class="watch-page" style="--ambient:' + ambient + '">' +
        '<div class="watch-grid">' +
          '<div class="watch-main">' +
            '<div class="player-shell"><div class="ambient"></div>' + player + '</div>' +
            '<h1 class="watch-title">' + escapeHtml(video.title) + '</h1>' +
            '<div class="watch-sub">' + viewsLabel(video.views) + ' • ' + escapeHtml(video.uploadDate) + '</div>' +

            '<div class="channel-bar">' +
              '<a class="channel-info" href="#/channel/' + video.channelId + '">' +
                avatarHtml(channel ? { id: channel.id, name: channel.name, avatarBlob: channel.avatarBlob } : { id: video.channelId, name: '?' }, 'md') +
                '<span class="channel-text">' +
                  '<span class="channel-name">' + escapeHtml(channel ? channel.name : 'Unknown channel') + '</span>' +
                  '<span class="channel-subs">' + escapeHtml(channel ? channel.handle : '') + ' • ' +
                    escapeHtml(channel ? subscriberLabel(channel.subscribers) : '') + '</span>' +
                '</span>' +
              '</a>' +
              '<button class="btn ' + (subscribed ? 'btn-ghost' : 'btn-white') + '" data-action="toggle-subscribe" data-channel="' + video.channelId + '">' +
                (subscribed ? 'Subscribed' : 'Subscribe') + '</button>' +
              '<button class="btn btn-ghost" data-action="edit-channel" data-id="' + video.channelId + '">Edit Channel</button>' +
            '</div>' +

            '<div class="action-row">' +
              '<button class="pill ' + (video.liked ? 'liked' : '') + '" data-action="toggle-like" data-id="' + video.id + '">' +
                (video.liked ? '♥ ' : '♡ ') + escapeHtml(video.likeCount || '0') + '</button>' +
              '<button class="pill" data-action="edit-video" data-id="' + video.id + '">Edit Video</button>' +
              '<button class="pill" data-action="toggle-theater">Theater mode</button>' +
            '</div>' +

            '<div class="description collapsed" data-action="toggle-description">' +
              escapeHtml(video.description || 'No description.') +
              '<span class="description-hint">…more</span>' +
            '</div>' +

            '<section class="comments" id="commentsSection">' + commentsHtml(video.id) + '</section>' +
          '</div>' +

          '<aside class="up-next">' +
            '<h3>Up next</h3>' +
            (upNext.length ? upNext.map(nextItem).join('') : '<p class="muted">No other local videos yet.</p>') +
          '</aside>' +
        '</div>' +
      '</div>'
    );
  }

  function commentsHtml(videoId) {
    const comments = state.comments
      .filter(function (comment) { return comment.videoId === videoId; })
      .sort(function (a, b) { return a.createdAt - b.createdAt; });

    const head =
      '<div class="comments-head"><h3>' + comments.length + ' Comments</h3>' +
      '<button class="btn btn-soft" data-action="add-comment" data-video="' + videoId + '">Add a comment</button></div>';

    if (!comments.length) {
      return head + '<p class="muted">No comments yet. Start the conversation.</p>';
    }

    const ids = new Set(comments.map(function (comment) { return comment.id; }));
    const children = new Map();
    comments.forEach(function (comment) {
      if (comment.parentId && ids.has(comment.parentId)) {
        if (!children.has(comment.parentId)) children.set(comment.parentId, []);
        children.get(comment.parentId).push(comment);
      }
    });

    const rows = [];
    function walk(comment, depth) {
      rows.push({ comment: comment, depth: Math.min(depth, 4) });
      const replies = children.get(comment.id) || [];
      replies
        .slice()
        .sort(function (a, b) { return a.createdAt - b.createdAt; })
        .forEach(function (reply) { walk(reply, depth + 1); });
    }
    comments
      .filter(function (comment) { return !comment.parentId || !ids.has(comment.parentId); })
      .forEach(function (comment) { walk(comment, 0); });

    return head + rows.map(commentRow).join('');
  }

  function commentRow(row) {
    const comment = row.comment;
    const indent = row.depth * 42;
    return (
      '<div class="comment" style="margin-left:' + indent + 'px">' +
        avatarHtml({ id: comment.id, name: comment.author, avatarBlob: comment.avatarBlob }, row.depth ? 'sm' : 'md') +
        '<div class="comment-body">' +
          '<div class="comment-head">' +
            (row.depth ? '<span class="reply-chip">↳ reply</span>' : '') +
            '<span class="comment-author">' + escapeHtml(comment.author) + '</span>' +
            '<span class="comment-time">' + escapeHtml(comment.handle) + ' • ' + escapeHtml(comment.timestamp) + '</span>' +
          '</div>' +
          '<p class="comment-text">' + escapeHtml(comment.text) + '</p>' +
          '<div class="comment-actions">' +
            '<button class="link-btn ' + (comment.liked ? 'liked' : '') + '" data-action="like-comment" data-id="' + comment.id + '">' +
              (comment.liked ? '♥' : '♡') + ' ' + escapeHtml(comment.likeCount || '0') + '</button>' +
            '<button class="link-btn" data-action="reply-comment" data-id="' + comment.id + '" data-video="' + comment.videoId + '">Reply</button>' +
            '<button class="link-btn" data-action="edit-comment" data-id="' + comment.id + '" data-video="' + comment.videoId + '">Edit</button>' +
            '<button class="link-btn" data-action="delete-comment" data-id="' + comment.id + '">Delete</button>' +
          '</div>' +
        '</div>' +
      '</div>'
    );
  }

  function refreshComments(videoId) {
    const section = document.getElementById('commentsSection');
    if (section) section.innerHTML = commentsHtml(videoId);
  }

  async function updateAmbient(videoId) {
    const video = findVideo(videoId);
    if (!video) return;
    const cached = ambientCache.get(video.id);
    if (cached) {
      applyAmbient(cached);
      return;
    }
    const color = await paletteFromBlob(video.thumbBlob);
    if (!color) return;
    ambientCache.set(video.id, color);
    applyAmbient(color);
  }

  function applyAmbient(color) {
    const page = document.querySelector('.watch-page');
    if (page) page.style.setProperty('--ambient', color);
  }

  function paletteFromBlob(blob) {
    return new Promise(function (resolve) {
      if (!blob) { resolve(null); return; }
      const url = URL.createObjectURL(blob);
      const image = new Image();
      image.onload = function () {
        try {
          const canvas = document.createElement('canvas');
          canvas.width = 64;
          canvas.height = 36;
          const context = canvas.getContext('2d');
          context.drawImage(image, 0, 0, canvas.width, canvas.height);
          const pixels = context.getImageData(0, 0, canvas.width, canvas.height).data;
          let red = 0;
          let green = 0;
          let blue = 0;
          let weight = 0;
          for (let index = 0; index < pixels.length; index += 4) {
            const r = pixels[index];
            const g = pixels[index + 1];
            const b = pixels[index + 2];
            const max = Math.max(r, g, b);
            const min = Math.min(r, g, b);
            const saturation = max === 0 ? 0 : (max - min) / max;
            const brightness = max / 255;
            const score = 0.25 + saturation * (1 - Math.abs(brightness - 0.6));
            red += r * score;
            green += g * score;
            blue += b * score;
            weight += score;
          }
          if (!weight) { resolve(null); return; }
          resolve('rgba(' + Math.round(red / weight) + ',' + Math.round(green / weight) + ',' + Math.round(blue / weight) + ',0.42)');
        } catch (error) {
          resolve(null);
        } finally {
          URL.revokeObjectURL(url);
        }
      };
      image.onerror = function () {
        URL.revokeObjectURL(url);
        resolve(null);
      };
      image.src = url;
    });
  }

  /* ---------------------------------------------------------------- channel */

  function renderChannel(id) {
    const channel = state.channels.find(function (candidate) { return candidate.id === Number(id); });
    if (!channel) return emptyState('Channel not found', 'This channel no longer exists.');

    const videos = state.videos.filter(function (video) { return video.channelId === channel.id; });
    const banner = channel.bannerBlob
      ? '<div class="channel-banner"><img src="' + blobUrl('banner', channel.id, channel.bannerBlob) + '" alt=""></div>'
      : '<div class="channel-banner"></div>';

    return (
      '<div class="channel-page">' +
        banner +
        '<div class="channel-header">' +
          avatarHtml(channel, 'xl') +
          '<div class="channel-headline">' +
            '<h1 class="channel-title">' + escapeHtml(channel.name) + '</h1>' +
            '<p class="channel-meta-line">' + escapeHtml(channel.handle) + ' • ' + escapeHtml(subscriberLabel(channel.subscribers)) +
              ' • ' + videos.length + ' videos</p>' +
            (channel.description ? '<p class="channel-bio">' + escapeHtml(channel.description) + '</p>' : '') +
          '</div>' +
          '<button class="btn btn-ghost" data-action="edit-channel" data-id="' + channel.id + '">Edit Channel</button>' +
        '</div>' +
        '<div class="channel-tabs"><span class="channel-tab active">Videos</span></div>' +
        (videos.length
          ? '<div class="video-grid">' + videos.map(videoCard).join('') + '</div>'
          : emptyState('No videos yet', 'Upload a video to this channel with Create → Upload video.')) +
      '</div>'
    );
  }

  function renderSubscriptions() {
    const channels = state.channels;
    return (
      '<div class="page-head"><h1 class="page-title">Subscriptions</h1>' +
      '<button class="btn btn-ghost" data-action="new-channel">Create channel</button></div>' +
      (channels.length
        ? '<div class="channel-grid">' + channels.map(function (channel) {
            const count = state.videos.filter(function (video) { return video.channelId === channel.id; }).length;
            return (
              '<a class="channel-card" href="#/channel/' + channel.id + '">' +
                avatarHtml(channel, 'lg') +
                '<div><h3>' + escapeHtml(channel.name) + '</h3>' +
                '<p>' + escapeHtml(channel.handle) + ' • ' + escapeHtml(subscriberLabel(channel.subscribers)) + '</p>' +
                '<p>' + count + ' videos</p></div>' +
              '</a>'
            );
          }).join('') + '</div>'
        : emptyState('No subscriptions yet', 'All of your local channels appear here.'))
    );
  }

  /* ----------------------------------------------------------------- search */

  function renderSearch(query) {
    const trimmed = (query || '').trim();
    if (!trimmed) {
      return (
        '<div class="page-head"><h1 class="page-title">Search</h1></div>' +
        '<p class="muted">Search titles, descriptions, channel names and @handles. Everything is offline.</p>'
      );
    }

    const needle = trimmed.toLowerCase();
    const results = state.videos.filter(function (video) {
      const channel = channelOf(video) || {};
      return [video.title, video.description, channel.name, channel.handle].some(function (value) {
        return String(value || '').toLowerCase().indexOf(needle) !== -1;
      });
    });

    return (
      '<div class="page-head"><h1 class="page-title">Results for “' + escapeHtml(trimmed) + '”</h1>' +
      '<span class="muted">' + results.length + ' videos</span></div>' +
      (results.length
        ? '<div class="video-grid">' + results.map(videoCard).join('') + '</div>'
        : emptyState('No results', 'No local videos match that search.'))
    );
  }

  /* ---------------------------------------------------------------- library */

  function renderLibrary(tab) {
    const tabs = [
      ['channels', 'Channels'],
      ['videos', 'All videos'],
      ['history', 'History'],
      ['liked', 'Liked']
    ];

    const tabBar = '<div class="tabs">' + tabs.map(function (entry) {
      return '<a class="chip ' + (tab === entry[0] ? 'active' : '') + '" href="#/library/' + entry[0] + '">' + entry[1] + '</a>';
    }).join('') + '</div>';

    let body = '';

    if (tab === 'channels') {
      body = state.channels.length
        ? '<div class="channel-grid">' + state.channels.map(function (channel) {
            const count = state.videos.filter(function (video) { return video.channelId === channel.id; }).length;
            return (
              '<a class="channel-card" href="#/channel/' + channel.id + '">' +
                avatarHtml(channel, 'lg') +
                '<div><h3>' + escapeHtml(channel.name) + '</h3>' +
                '<p>' + escapeHtml(channel.handle) + ' • ' + escapeHtml(subscriberLabel(channel.subscribers)) + '</p>' +
                '<p>' + count + ' videos</p></div>' +
              '</a>'
            );
          }).join('') + '</div>'
        : emptyState('No channels yet', 'Create a channel with the Create button.');
    } else if (tab === 'history') {
      const byId = new Map(state.videos.map(function (video) { return [video.id, video]; }));
      const history = state.history
        .slice()
        .sort(function (a, b) { return b.watchedAt - a.watchedAt; })
        .map(function (entry) { return byId.get(entry.videoId); })
        .filter(Boolean);
      body = history.length
        ? '<div class="video-grid">' + history.map(videoCard).join('') + '</div>'
        : emptyState('No watch history', 'Videos you watch appear here.');
    } else if (tab === 'liked') {
      const liked = state.videos.filter(function (video) { return video.liked; });
      body = liked.length
        ? '<div class="video-grid">' + liked.map(videoCard).join('') + '</div>'
        : emptyState('No liked videos', 'Tap the like button on a video to save it here.');
    } else {
      body = state.videos.length
        ? '<div class="video-grid">' + state.videos.map(videoCard).join('') + '</div>'
        : emptyState('No videos yet', 'Upload a local video with the Create button.');
    }

    return '<div class="page-head"><h1 class="page-title">You</h1>' +
      '<button class="btn btn-ghost" data-action="upload-video">Upload video</button></div>' + tabBar + body;
  }

  /* --------------------------------------------------------------- settings */

  function renderSettings() {
    return (
      '<div class="settings">' +
        '<h2>Settings</h2>' +
        '<p class="lead">YourTube PC is a completely offline studio. Channels, videos, thumbnails and comments live in this app\'s local database on this PC — nothing is uploaded anywhere.</p>' +

        '<div class="settings-card">' +
          '<h3>Backup &amp; transfer</h3>' +
          '<p>Export your channels, video metadata, comments and watch history as a JSON file, or import a backup on another PC. Video files themselves stay on the machine they were imported on.</p>' +
          '<div class="settings-actions">' +
            '<button class="btn btn-white" data-action="export-backup">Export JSON backup</button>' +
            '<button class="btn btn-ghost" data-action="import-backup">Import JSON backup</button>' +
            '<input id="backupFile" type="file" accept="application/json,.json" class="hidden">' +
          '</div>' +
        '</div>' +

        '<div class="settings-card">' +
          '<h3>Local library</h3>' +
          '<div class="stat-row"><span>Channels</span><span>' + state.channels.length + '</span></div>' +
          '<div class="stat-row"><span>Videos</span><span>' + state.videos.length + '</span></div>' +
          '<div class="stat-row"><span>Comments</span><span>' + state.comments.length + '</span></div>' +
          '<div class="stat-row"><span>Watch history</span><span>' + state.history.length + '</span></div>' +
          '<div class="stat-row"><span>Storage used</span><span id="storageEstimate">calculating…</span></div>' +
          '<div class="settings-actions" style="margin-top:16px">' +
            '<button class="btn btn-ghost btn-danger" data-action="clear-library">Delete all local data</button>' +
          '</div>' +
        '</div>' +

        '<div class="settings-card">' +
          '<h3>About</h3>' +
          '<p>YourTube 1.0.0 for Windows · offline only. Display headings use YouTube Sans-style Poppins; body, metadata and search use Roboto.</p>' +
        '</div>' +
      '</div>'
    );
  }

  async function updateStorageEstimate() {
    const element = document.getElementById('storageEstimate');
    if (!element) return;
    try {
      if (navigator.storage && navigator.storage.estimate) {
        const estimate = await navigator.storage.estimate();
        element.textContent = formatBytes(estimate.usage || 0);
      } else {
        element.textContent = 'unavailable';
      }
    } catch (error) {
      element.textContent = 'unavailable';
    }
  }

  /* ----------------------------------------------------------------- modals */

  function openModal(title, bodyHtml, footerHtml) {
    const root = document.getElementById('modalRoot');
    root.innerHTML =
      '<div class="modal" role="dialog" aria-modal="true">' +
        '<div class="modal-head"><h2>' + escapeHtml(title) + '</h2>' +
          '<button class="icon-btn" data-action="close-modal" aria-label="Close">✕</button></div>' +
        '<div class="modal-body">' + bodyHtml + '</div>' +
        '<div class="modal-foot">' + footerHtml + '</div>' +
      '</div>';
    root.classList.remove('hidden');
    const firstInput = root.querySelector('input, textarea, select');
    if (firstInput) firstInput.focus();
  }

  function closeModal() {
    const root = document.getElementById('modalRoot');
    root.classList.add('hidden');
    root.innerHTML = '';
  }

  function footerButtons(saveLabel) {
    return (
      '<button class="btn btn-ghost" data-action="close-modal">Cancel</button>' +
      '<button class="btn btn-white" type="submit" form="modalForm">' + escapeHtml(saveLabel) + '</button>'
    );
  }

  function previewUrl(file) {
    return file ? URL.createObjectURL(file) : '';
  }

  function openChannelModal(channel) {
    const avatarPreview = channel && channel.avatarBlob ? blobUrl('avatar', channel.id, channel.avatarBlob) : '';
    const bannerPreview = channel && channel.bannerBlob ? blobUrl('banner', channel.id, channel.bannerBlob) : '';

    openModal(
      channel ? 'Edit channel' : 'Create channel',
      '<form id="modalForm">' +
        '<div class="field"><label for="fieldName">Channel name</label>' +
          '<input id="fieldName" value="' + escapeHtml(channel ? channel.name : '') + '" placeholder="Studio name" required></div>' +
        '<div class="field"><label for="fieldHandle">Handle</label>' +
          '<input id="fieldHandle" value="' + escapeHtml(channel ? channel.handle : '') + '" placeholder="@yourhandle"></div>' +
        '<div class="field"><label for="fieldSubs">Subscriber count</label>' +
          '<input id="fieldSubs" value="' + escapeHtml(channel ? channel.subscribers : '') + '" placeholder="125K subscribers"></div>' +
        '<div class="field"><label for="fieldBio">Bio / description</label>' +
          '<textarea id="fieldBio" placeholder="Tell viewers about this channel">' + escapeHtml(channel ? channel.description : '') + '</textarea></div>' +
        '<div class="field-row">' +
          '<div class="field"><label>Profile picture</label>' +
            '<div class="file-row">' +
              '<img class="file-preview round" id="avatarPreview" alt="" src="' + avatarPreview + '">' +
              '<input type="file" id="avatarFile" accept="image/*" data-preview="avatarPreview">' +
            '</div>' +
          '</div>' +
          '<div class="field"><label>Channel banner</label>' +
            '<div class="file-row">' +
              '<img class="file-preview" id="bannerPreview" alt="" src="' + bannerPreview + '">' +
              '<input type="file" id="bannerFile" accept="image/*" data-preview="bannerPreview">' +
            '</div>' +
          '</div>' +
        '</div>' +
      '</form>',
      footerButtons('Save channel')
    );

    document.getElementById('modalForm').addEventListener('submit', async function (event) {
      event.preventDefault();
      const name = document.getElementById('fieldName').value.trim();
      if (!name) { toast('Enter a channel name'); return; }
      const avatarFile = document.getElementById('avatarFile').files[0];
      const bannerFile = document.getElementById('bannerFile').files[0];
      const record = {
        name: name,
        handle: normalizeHandle(document.getElementById('fieldHandle').value, name),
        subscribers: document.getElementById('fieldSubs').value.trim() || '0',
        description: document.getElementById('fieldBio').value.trim(),
        avatarBlob: avatarFile || (channel ? channel.avatarBlob : null),
        bannerBlob: bannerFile || (channel ? channel.bannerBlob : null),
        createdAt: channel ? channel.createdAt : Date.now()
      };
      if (channel) {
        record.id = channel.id;
        await DB.put('channels', record);
      } else {
        await DB.add('channels', record);
      }
      closeModal();
      await loadAll();
      await render();
      toast(channel ? 'Channel updated' : 'Channel created');
    });
  }

  function probeDuration(file) {
    return new Promise(function (resolve) {
      const url = URL.createObjectURL(file);
      const video = document.createElement('video');
      video.preload = 'metadata';
      video.onloadedmetadata = function () {
        const duration = Number.isFinite(video.duration) ? Math.round(video.duration * 1000) : 0;
        URL.revokeObjectURL(url);
        resolve(duration);
      };
      video.onerror = function () {
        URL.revokeObjectURL(url);
        resolve(0);
      };
      video.src = url;
    });
  }

  function captureThumbnail(file) {
    return new Promise(function (resolve) {
      const url = URL.createObjectURL(file);
      const video = document.createElement('video');
      video.muted = true;
      video.playsInline = true;
      video.preload = 'auto';
      video.onloadeddata = function () {
        try {
          const target = Number.isFinite(video.duration) ? Math.min(1.2, video.duration / 4) : 0;
          video.currentTime = target;
        } catch (error) {
          URL.revokeObjectURL(url);
          resolve(null);
        }
      };
      video.onseeked = function () {
        try {
          const canvas = document.createElement('canvas');
          canvas.width = 640;
          canvas.height = 360;
          canvas.getContext('2d').drawImage(video, 0, 0, canvas.width, canvas.height);
          URL.revokeObjectURL(url);
          canvas.toBlob(function (blob) { resolve(blob); }, 'image/jpeg', 0.82);
        } catch (error) {
          URL.revokeObjectURL(url);
          resolve(null);
        }
      };
      video.onerror = function () {
        URL.revokeObjectURL(url);
        resolve(null);
      };
      video.src = url;
    });
  }

  async function openVideoModal(video) {
    await loadAll();
    if (!state.channels.length) {
      toast('Create a channel before uploading');
      return;
    }
    const options = state.channels.map(function (channel) {
      return '<option value="' + channel.id + '"' +
        (video && video.channelId === channel.id ? ' selected' : '') + '>' + escapeHtml(channel.name) + '</option>';
    }).join('');
    const thumbPreview = video && video.thumbBlob ? blobUrl('thumb', video.id, video.thumbBlob) : '';

    const deleteButton = video
      ? '<button class="btn btn-ghost btn-danger" data-action="delete-video" data-id="' + video.id + '">Delete video</button>'
      : '';

    openModal(
      video ? 'Edit video' : 'Upload video',
      '<form id="modalForm">' +
        '<div class="field"><label>Video file</label>' +
          '<div class="file-row">' +
            '<input type="file" id="videoFile" accept="video/*">' +
          '</div>' +
          (video ? '<span class="file-name">Current: ' + escapeHtml(video.fileName || 'local video') + '</span>' : '') +
        '</div>' +
        '<div class="field"><label for="videoChannel">Channel</label>' +
          '<select id="videoChannel">' + options + '</select></div>' +
        '<div class="field"><label for="videoTitle">Title</label>' +
          '<input id="videoTitle" value="' + escapeHtml(video ? video.title : '') + '" placeholder="Video title" required></div>' +
        '<div class="field"><label for="videoDesc">Description</label>' +
          '<textarea id="videoDesc" placeholder="Describe your video">' + escapeHtml(video ? video.description : '') + '</textarea></div>' +
        '<div class="field"><label>Thumbnail</label>' +
          '<div class="file-row">' +
            '<img class="file-preview" id="thumbPreview" alt="" src="' + thumbPreview + '">' +
            '<input type="file" id="thumbFile" accept="image/*" data-preview="thumbPreview">' +
          '</div>' +
          '<span class="file-name">Leave empty to grab a frame from the video automatically.</span>' +
        '</div>' +
        '<div class="field-row">' +
          '<div class="field"><label for="videoViews">View count</label>' +
            '<input id="videoViews" value="' + escapeHtml(video ? video.views : '0') + '" placeholder="1.2M"></div>' +
          '<div class="field"><label for="videoDate">Upload date</label>' +
            '<input id="videoDate" value="' + escapeHtml(video ? video.uploadDate : 'Just now') + '" placeholder="2 hours ago"></div>' +
        '</div>' +
        '<div class="field"><label for="videoLikes">Like count</label>' +
          '<input id="videoLikes" value="' + escapeHtml(video ? video.likeCount : '0') + '" placeholder="12K"></div>' +
      '</form>',
      deleteButton + footerButtons(video ? 'Save video' : 'Upload')
    );

    document.getElementById('modalForm').addEventListener('submit', async function (event) {
      event.preventDefault();
      const title = document.getElementById('videoTitle').value.trim();
      if (!title) { toast('Enter a title'); return; }
      const channelId = Number(document.getElementById('videoChannel').value);
      const file = document.getElementById('videoFile').files[0];
      if (!video && !file) { toast('Choose a local video file'); return; }

      let fileBlob = video ? video.fileBlob : null;
      let fileName = video ? video.fileName : '';
      let durationMs = video ? video.durationMs : 0;

      if (file) {
        fileBlob = file;
        fileName = file.name;
        durationMs = await probeDuration(file);
      }

      const thumbnailFile = document.getElementById('thumbFile').files[0];
      let thumbBlob = video ? video.thumbBlob : null;
      if (thumbnailFile) {
        thumbBlob = thumbnailFile;
      } else if (!thumbBlob && fileBlob) {
        thumbBlob = await captureThumbnail(fileBlob);
      }

      const record = {
        channelId: channelId,
        title: title,
        description: document.getElementById('videoDesc').value.trim(),
        views: document.getElementById('videoViews').value.trim() || '0',
        uploadDate: document.getElementById('videoDate').value.trim() || 'Just now',
        likeCount: document.getElementById('videoLikes').value.trim() || '0',
        liked: video ? !!video.liked : false,
        durationMs: durationMs,
        createdAt: video ? video.createdAt : Date.now(),
        fileBlob: fileBlob,
        fileName: fileName,
        thumbBlob: thumbBlob
      };

      if (video) {
        record.id = video.id;
        await DB.put('videos', record);
      } else {
        await DB.add('videos', record);
      }
      closeModal();
      await loadAll();
      await render();
      toast(video ? 'Video updated' : 'Video uploaded');
    });
  }

  async function openCommentModal(options) {
    const comment = options.commentId ? await DB.get('comments', options.commentId) : null;
    const avatarPreview = comment && comment.avatarBlob ? blobUrl('avatar', comment.id, comment.avatarBlob) : '';
    const title = comment ? 'Edit comment' : options.parentId ? 'Reply to comment' : 'Add comment';

    openModal(
      title,
      '<form id="modalForm">' +
        '<div class="field"><label>Avatar (optional)</label>' +
          '<div class="file-row">' +
            '<img class="file-preview round" id="commentAvatarPreview" alt="" src="' + avatarPreview + '">' +
            '<input type="file" id="commentAvatar" accept="image/*" data-preview="commentAvatarPreview">' +
          '</div>' +
        '</div>' +
        '<div class="field-row">' +
          '<div class="field"><label for="commentAuthor">Name</label>' +
            '<input id="commentAuthor" value="' + escapeHtml(comment ? comment.author : '') + '" placeholder="Viewer name"></div>' +
          '<div class="field"><label for="commentHandle">Handle</label>' +
            '<input id="commentHandle" value="' + escapeHtml(comment ? comment.handle : '') + '" placeholder="@viewer"></div>' +
        '</div>' +
        '<div class="field"><label for="commentText">Comment</label>' +
          '<textarea id="commentText" placeholder="Add a comment…">' + escapeHtml(comment ? comment.text : '') + '</textarea></div>' +
        '<div class="field-row">' +
          '<div class="field"><label for="commentTime">Timestamp</label>' +
            '<input id="commentTime" value="' + escapeHtml(comment ? comment.timestamp : 'now') + '"></div>' +
          '<div class="field"><label for="commentLikes">Like count</label>' +
            '<input id="commentLikes" value="' + escapeHtml(comment ? comment.likeCount : '0') + '"></div>' +
        '</div>' +
      '</form>',
      footerButtons('Save comment')
    );

    document.getElementById('modalForm').addEventListener('submit', async function (event) {
      event.preventDefault();
      const text = document.getElementById('commentText').value.trim();
      if (!text) { toast('Write a comment'); return; }
      const avatarFile = document.getElementById('commentAvatar').files[0];
      const record = {
        videoId: comment ? comment.videoId : options.videoId,
        parentId: comment ? comment.parentId : (options.parentId || null),
        author: document.getElementById('commentAuthor').value.trim() || 'You',
        handle: normalizeHandle(document.getElementById('commentHandle').value, 'you'),
        text: text,
        timestamp: document.getElementById('commentTime').value.trim() || 'now',
        likeCount: document.getElementById('commentLikes').value.trim() || '0',
        liked: comment ? !!comment.liked : false,
        avatarBlob: avatarFile || (comment ? comment.avatarBlob : null),
        createdAt: comment ? comment.createdAt : Date.now()
      };
      if (comment) {
        record.id = comment.id;
        await DB.put('comments', record);
      } else {
        await DB.add('comments', record);
      }
      closeModal();
      await loadAll();
      refreshComments(record.videoId);
      toast('Comment saved');
    });
  }

  /* ---------------------------------------------------------------- actions */

  async function handleAction(action, element) {
    switch (action) {
      case 'new-channel':
        closeCreateMenu();
        openChannelModal(null);
        break;

      case 'upload-video':
        closeCreateMenu();
        await openVideoModal(null);
        break;

      case 'edit-channel': {
        const channel = await DB.get('channels', Number(element.dataset.id));
        if (channel) openChannelModal(channel);
        break;
      }

      case 'edit-video': {
        const video = await DB.get('videos', Number(element.dataset.id));
        if (video) await openVideoModal(video);
        break;
      }

      case 'toggle-subscribe': {
        const channelId = Number(element.dataset.channel);
        if (state.subscribed.has(channelId)) state.subscribed.delete(channelId);
        else state.subscribed.add(channelId);
        const subscribed = state.subscribed.has(channelId);
        element.textContent = subscribed ? 'Subscribed' : 'Subscribe';
        element.classList.toggle('btn-white', !subscribed);
        element.classList.toggle('btn-ghost', subscribed);
        break;
      }

      case 'toggle-like': {
        const video = await DB.get('videos', Number(element.dataset.id));
        if (!video) break;
        video.liked = !video.liked;
        await DB.put('videos', video);
        element.classList.toggle('liked', video.liked);
        element.textContent = (video.liked ? '♥ ' : '♡ ') + (video.likeCount || '0');
        const stateVideo = findVideo(video.id);
        if (stateVideo) stateVideo.liked = video.liked;
        break;
      }

      case 'toggle-theater': {
        const page = document.querySelector('.watch-page');
        if (page) page.classList.toggle('theater');
        break;
      }

      case 'toggle-description': {
        const expanded = element.classList.toggle('collapsed') === false;
        const hint = element.querySelector('.description-hint');
        if (hint) hint.textContent = expanded ? 'Show less' : '…more';
        break;
      }

      case 'add-comment':
        await openCommentModal({ videoId: Number(element.dataset.video) });
        break;

      case 'reply-comment':
        await openCommentModal({
          videoId: Number(element.dataset.video),
          parentId: Number(element.dataset.id)
        });
        break;

      case 'edit-comment':
        await openCommentModal({ commentId: Number(element.dataset.id) });
        break;

      case 'like-comment': {
        const comment = await DB.get('comments', Number(element.dataset.id));
        if (!comment) break;
        comment.liked = !comment.liked;
        await DB.put('comments', comment);
        await loadAll();
        refreshComments(comment.videoId);
        break;
      }

      case 'delete-comment': {
        const comment = await DB.get('comments', Number(element.dataset.id));
        if (!comment) break;
        if (!window.confirm('Delete this comment and its replies?')) break;
        await deleteCommentTree(comment.id);
        await loadAll();
        refreshComments(comment.videoId);
        toast('Comment deleted');
        break;
      }

      case 'delete-video':
        await deleteVideo(Number(element.dataset.id));
        break;

      case 'export-backup':
        exportBackup();
        break;

      case 'import-backup': {
        const input = document.getElementById('backupFile');
        if (input) input.click();
        break;
      }

      case 'clear-library':
        await clearLibrary();
        break;

      case 'close-modal':
        closeModal();
        break;

      default:
        break;
    }
  }

  async function deleteCommentTree(rootId) {
    const children = state.comments.filter(function (comment) { return comment.parentId === rootId; });
    for (const child of children) {
      await deleteCommentTree(child.id);
    }
    await DB.remove('comments', rootId);
  }

  async function deleteVideo(videoId) {
    const video = await DB.get('videos', videoId);
    if (!video) return;
    if (!window.confirm('Delete this video from YourTube?')) return;
    const comments = state.comments.filter(function (comment) { return comment.videoId === videoId; });
    for (const comment of comments) {
      await DB.remove('comments', comment.id);
    }
    await DB.remove('history', videoId);
    await DB.remove('videos', videoId);
    closeModal();
    await loadAll();
    await render();
    toast('Video deleted');
  }

  async function clearLibrary() {
    if (!window.confirm('Delete every channel, video, comment and history entry stored on this PC?')) return;
    await DB.clear('comments');
    await DB.clear('history');
    await DB.clear('videos');
    await DB.clear('channels');
    ambientCache.clear();
    await loadAll();
    location.hash = '#/home';
    await render();
    toast('Local library cleared');
  }

  /* ---------------------------------------------------------------- backup */

  function exportBackup() {
    const payload = {
      app: 'YourTube',
      kind: 'yourtube-backup',
      version: 1,
      exportedAt: new Date().toISOString(),
      channels: state.channels.map(function (channel) {
        return {
          name: channel.name,
          handle: channel.handle,
          subscribers: channel.subscribers,
          description: channel.description,
          createdAt: channel.createdAt
        };
      }),
      videos: state.videos.map(function (video) {
        const channel = channelOf(video) || {};
        return {
          channelName: channel.name || '',
          title: video.title,
          description: video.description,
          views: video.views,
          uploadDate: video.uploadDate,
          likeCount: video.likeCount,
          liked: !!video.liked,
          durationMs: video.durationMs,
          createdAt: video.createdAt
        };
      }),
      comments: state.comments.map(function (comment) {
        const video = state.videos.find(function (candidate) { return candidate.id === comment.videoId; });
        const parent = comment.parentId
          ? state.comments.find(function (candidate) { return candidate.id === comment.parentId; })
          : null;
        return {
          videoTitle: video ? video.title : '',
          parentAuthor: parent ? parent.author : '',
          parentText: parent ? parent.text : '',
          author: comment.author,
          handle: comment.handle,
          text: comment.text,
          timestamp: comment.timestamp,
          likeCount: comment.likeCount,
          liked: !!comment.liked,
          createdAt: comment.createdAt
        };
      }),
      history: state.history.map(function (entry) {
        const video = state.videos.find(function (candidate) { return candidate.id === entry.videoId; });
        return { videoTitle: video ? video.title : '', watchedAt: entry.watchedAt };
      })
    };

    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'yourtube-backup-' + new Date().toISOString().slice(0, 10) + '.json';
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(function () { URL.revokeObjectURL(url); }, 5000);
    toast('Backup exported');
  }

  async function importBackup(file) {
    let data;
    try {
      data = JSON.parse(await file.text());
    } catch (error) {
      toast('That file is not a YourTube backup');
      return;
    }
    if (!data || data.kind !== 'yourtube-backup') {
      toast('That file is not a YourTube backup');
      return;
    }

    const channelIds = new Map();
    for (const channel of data.channels || []) {
      const id = await DB.add('channels', {
        name: channel.name || 'Channel',
        handle: channel.handle || '@channel',
        subscribers: channel.subscribers || '0',
        description: channel.description || '',
        avatarBlob: null,
        bannerBlob: null,
        createdAt: channel.createdAt || Date.now()
      });
      channelIds.set(channel.name, id);
    }

    const fallbackChannel = channelIds.size ? Array.from(channelIds.values())[0] : null;
    const videoIds = new Map();
    for (const video of data.videos || []) {
      const channelId = channelIds.get(video.channelName) || fallbackChannel;
      if (!channelId) continue;
      const id = await DB.add('videos', {
        channelId: channelId,
        title: video.title || 'Untitled',
        description: video.description || '',
        views: video.views || '0',
        uploadDate: video.uploadDate || 'Just now',
        likeCount: video.likeCount || '0',
        liked: !!video.liked,
        durationMs: video.durationMs || 0,
        createdAt: video.createdAt || Date.now(),
        fileBlob: null,
        fileName: '',
        thumbBlob: null
      });
      videoIds.set(video.title, id);
    }

    const commentIds = new Map();
    for (const comment of data.comments || []) {
      const videoId = videoIds.get(comment.videoTitle);
      if (!videoId) continue;
      const parentId = comment.parentAuthor
        ? commentIds.get(videoId + '|' + comment.parentAuthor + '|' + (comment.parentText || '')) || null
        : null;
      const id = await DB.add('comments', {
        videoId: videoId,
        parentId: parentId,
        author: comment.author || 'You',
        handle: comment.handle || '@you',
        text: comment.text || '',
        timestamp: comment.timestamp || 'now',
        likeCount: comment.likeCount || '0',
        liked: !!comment.liked,
        avatarBlob: null,
        createdAt: comment.createdAt || Date.now()
      });
      commentIds.set(videoId + '|' + (comment.author || 'You') + '|' + (comment.text || ''), id);
    }

    for (const entry of data.history || []) {
      const videoId = videoIds.get(entry.videoTitle);
      if (!videoId) continue;
      await DB.put('history', { videoId: videoId, watchedAt: entry.watchedAt || Date.now() });
    }

    await loadAll();
    await render();
    toast('Backup imported');
  }

  /* -------------------------------------------------------------- playback */

  function snapshotPlayback() {
    if (state.route.name !== 'watch') return;
    const player = document.getElementById('player');
    if (!player) return;
    state.playback = {
      id: Number(state.route.id),
      time: player.currentTime || 0,
      paused: player.paused
    };
  }

  function restorePlayback(videoId) {
    const player = document.getElementById('player');
    if (!player) return;
    const playback = state.playback;
    if (!playback || playback.id !== Number(videoId)) {
      const playing = player.play();
      if (playing && typeof playing.catch === 'function') playing.catch(function () {});
      return;
    }
    player.addEventListener('loadedmetadata', function () {
      player.currentTime = playback.time;
      if (playback.paused) player.pause();
      else player.play().catch(function () {});
    }, { once: true });
  }

  /* ------------------------------------------------------------- chrome/UI */

  function toast(message) {
    const element = document.getElementById('toast');
    element.textContent = message;
    element.classList.remove('hidden');
    clearTimeout(toast.timer);
    toast.timer = setTimeout(function () { element.classList.add('hidden'); }, 2600);
  }

  function closeCreateMenu() {
    document.getElementById('createMenu').classList.add('hidden');
  }

  function wireChrome() {
    document.getElementById('menuToggle').addEventListener('click', function () {
      document.body.classList.toggle('sidebar-collapsed');
    });

    document.getElementById('createBtn').addEventListener('click', function (event) {
      event.stopPropagation();
      document.getElementById('createMenu').classList.toggle('hidden');
    });

    document.getElementById('searchForm').addEventListener('submit', function (event) {
      event.preventDefault();
      const value = document.getElementById('searchInput').value.trim();
      location.hash = value ? '#/search?q=' + encodeURIComponent(value) : '#/search';
    });

    document.addEventListener('click', function (event) {
      const actionElement = event.target.closest('[data-action]');
      if (actionElement) {
        event.preventDefault();
        void handleAction(actionElement.dataset.action, actionElement);
        return;
      }

      if (!event.target.closest('#createBtn')) closeCreateMenu();

      const routeElement = event.target.closest('[data-route]');
      if (routeElement) {
        if (event.target.closest('a, button, input, select, textarea')) return;
        location.hash = routeElement.dataset.route;
      }
    });

    document.addEventListener('change', function (event) {
      const target = event.target;
      if (target && target.id === 'backupFile' && target.files && target.files[0]) {
        const file = target.files[0];
        target.value = '';
        void importBackup(file);
        return;
      }
      if (target && target.dataset && target.dataset.preview && target.files && target.files[0]) {
        const image = document.getElementById(target.dataset.preview);
        if (image) image.src = previewUrl(target.files[0]);
      }
    });

    document.getElementById('modalRoot').addEventListener('click', function (event) {
      if (event.target.id === 'modalRoot') closeModal();
    });

    document.addEventListener('keydown', function (event) {
      if (event.key === 'Escape') {
        closeModal();
        closeCreateMenu();
      }
    });

    window.addEventListener('hashchange', function () { void render(); });
  }

  async function init() {
    wireChrome();
    try {
      await loadAll();
    } catch (error) {
      console.error('YourTube could not open its local database', error);
      toast('Local database unavailable');
    }
    await render();
  }

  document.addEventListener('DOMContentLoaded', function () { void init(); });
})();

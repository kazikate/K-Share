(function (global) {
  'use strict';

  var $ = function (id) { return document.getElementById(id); };
  var t = function (k, v) { return global.KShareI18n.t(k, v); };

  var THEMES = ['light', 'dark', 'amoled'];
  var THEME_COLORS = { light: '#f7f4fc', dark: '#0f0e13', amoled: '#000000' };
  var HISTORY_KEY = 'kshare_web_history';
  var NAME_KEY = 'kshare_device_name';
  var AUTO_ACCEPT_KEY = 'kshare_auto_accept';

  var activeTab = 'send';
  var fabOpen = false;
  var transferBusy = false;
  var toastTimer = null;
  var toastEl = null;

  function buildCookiePath() {
    var pathEl = $('cookiePath');
    if (!pathEl) return;
    var lobes = 9;
    var cx = 50, cy = 50, rBase = 41, amp = 5.2, steps = 180;
    var pts = [];
    for (var i = 0; i < steps; i++) {
      var a = (i / steps) * Math.PI * 2;
      var r = rBase + Math.cos(a * lobes) * amp;
      var x = (cx + Math.cos(a) * r).toFixed(2);
      var y = (cy + Math.sin(a) * r).toFixed(2);
      pts.push((i === 0 ? 'M' : 'L') + x + ' ' + y);
    }
    pathEl.setAttribute('d', pts.join(' ') + ' Z');
  }

  function formatSize(bytes) {
    if (bytes == null || bytes < 0 || isNaN(bytes)) return '';
    if (bytes < 1024) return bytes + ' B';
    var units = ['KB', 'MB', 'GB', 'TB'];
    var val = bytes / 1024;
    var idx = 0;
    while (val >= 1024 && idx < units.length - 1) {
      val /= 1024;
      idx++;
    }
    return (val >= 100 ? val.toFixed(0) : val.toFixed(1)) + ' ' + units[idx];
  }

  function escapeHtml(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function detectExt(name) {
    var idx = String(name || '').lastIndexOf('.');
    if (idx <= 0 || idx === name.length - 1) return 'FILE';
    return name.slice(idx + 1, idx + 5).toUpperCase();
  }

  function defaultDeviceName() {
    var ua = (navigator.userAgent || '').toLowerCase();
    var os = 'Web';
    if (ua.indexOf('iphone') >= 0) os = 'iPhone';
    else if (ua.indexOf('ipad') >= 0) os = 'iPad';
    else if (ua.indexOf('android') >= 0) os = 'Android';
    else if (ua.indexOf('windows') >= 0) os = 'Windows';
    else if (ua.indexOf('mac os') >= 0 || ua.indexOf('macintosh') >= 0) os = 'macOS';
    else if (ua.indexOf('linux') >= 0) os = 'Linux';

    var br = '';
    if (ua.indexOf('edg/') >= 0) br = 'Edge';
    else if (ua.indexOf('opr/') >= 0 || ua.indexOf('opera') >= 0) br = 'Opera';
    else if (ua.indexOf('firefox') >= 0) br = 'Firefox';
    else if (ua.indexOf('chrome') >= 0 || ua.indexOf('crios') >= 0) br = 'Chrome';
    else if (ua.indexOf('safari') >= 0) br = 'Safari';

    return br ? (os + ' · ' + br) : os;
  }

  function getDeviceName() {
    try {
      var saved = localStorage.getItem(NAME_KEY);
      if (saved && saved.trim()) return saved.trim().slice(0, 32);
    } catch (e) {}
    return defaultDeviceName();
  }

  function setDeviceName(name) {
    var clean = String(name || '').trim().slice(0, 32) || defaultDeviceName();
    try { localStorage.setItem(NAME_KEY, clean); } catch (e) {}
    updateIdentityLabel(clean);
    return clean;
  }

  function updateIdentityLabel(name) {
    var el = $('recvVisibleText');
    if (el) el.textContent = t('visibleAs', { name: name || getDeviceName() });
  }

  function getAutoAccept() {
    try { return localStorage.getItem(AUTO_ACCEPT_KEY) === '1'; } catch (e) { return false; }
  }

  function setAutoAccept(val) {
    try { localStorage.setItem(AUTO_ACCEPT_KEY, val ? '1' : '0'); } catch (e) {}
    var cb = $('autoAcceptToggle');
    if (cb) cb.checked = !!val;
  }

  function applyTheme(theme) {
    var valid = THEMES.indexOf(theme) >= 0 ? theme : 'dark';
    document.documentElement.setAttribute('data-theme', valid);
    try { localStorage.setItem('kshare_theme', valid); } catch (e) {}
    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', THEME_COLORS[valid] || '#0f0e13');
  }

  function cycleTheme() {
    var cur = document.documentElement.getAttribute('data-theme') || 'dark';
    var next = THEMES[(THEMES.indexOf(cur) + 1) % THEMES.length];
    applyTheme(next);
    var labelKey = next === 'light' ? 'themeLight' : (next === 'amoled' ? 'themeAmoled' : 'themeDark');
    toast(t(labelKey));
  }

  function toast(msg) {
    if (!toastEl) {
      toastEl = document.createElement('div');
      toastEl.style.cssText =
        'position:fixed;left:50%;bottom:calc(154px + env(safe-area-inset-bottom,0px));' +
        'transform:translateX(-50%) translateY(12px);z-index:130;' +
        'background:var(--surface-highest);color:var(--text);border:1px solid var(--outline-strong);' +
        'padding:10px 18px;border-radius:999px;font-size:13px;font-weight:600;' +
        'box-shadow:var(--shadow);opacity:0;pointer-events:none;' +
        'transition:opacity 180ms ease,transform 220ms cubic-bezier(0.22,1,0.36,1);max-width:90vw;text-align:center;';
      document.body.appendChild(toastEl);
    }
    toastEl.textContent = msg;
    toastEl.style.opacity = '1';
    toastEl.style.transform = 'translateX(-50%) translateY(0)';
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () {
      toastEl.style.opacity = '0';
      toastEl.style.transform = 'translateX(-50%) translateY(12px)';
    }, 2400);
  }

  function setTab(tab) {
    activeTab = tab === 'receive' ? 'receive' : 'send';
    $('panelSend').classList.toggle('active', activeTab === 'send');
    $('panelReceive').classList.toggle('active', activeTab === 'receive');
    $('tabSendBtn').classList.toggle('active', activeTab === 'send');
    $('tabReceiveBtn').classList.toggle('active', activeTab === 'receive');
    $('subtitleText').textContent = t(activeTab === 'send' ? 'subtitleSend' : 'subtitleReceive');
    setFabMenuOpen(false);
    updateSelectedBarVisibility();
  }

  function setFabMenuOpen(open) {
    if (transferBusy && open) return;
    fabOpen = !!open;
    $('dockScrim').classList.toggle('open', fabOpen);
    $('fabMenu').classList.toggle('open', fabOpen);
    $('fabMenu').setAttribute('aria-hidden', fabOpen ? 'false' : 'true');
    syncFabState();
    updateSelectedBarVisibility();
  }

  function setTransferBusy(busy) {
    transferBusy = !!busy;
    if (transferBusy && fabOpen) setFabMenuOpen(false);
    syncFabState();
  }

  function syncFabState() {
    var expanded = fabOpen || transferBusy;
    $('dockFab').classList.toggle('expanded', expanded);
  }

  var lastSelectedCount = 0;
  function updateSelectedBarVisibility() {
    var bar = $('selectedBar');
    if (!bar) return;
    var show = activeTab === 'send' && lastSelectedCount > 0 && !fabOpen && !transferBusy;
    bar.style.display = show ? 'flex' : 'none';
  }

  function setModeBadge(mode, labelText, clickable) {
    var btn = $('roomBtn');
    var lbl = $('modeLabel');
    if (!btn || !lbl) return;
    btn.style.display = 'inline-flex';
    lbl.textContent = labelText || (mode === 'lan' ? t('modeLan') : t('modeP2p'));
    btn.disabled = !clickable;
    btn.style.cursor = clickable ? 'pointer' : 'default';
    var recvHint = $('recvHintText');
    if (recvHint) recvHint.textContent = t(mode === 'lan' ? 'recvHintLan' : 'recvHintP2p');
  }

  function showGate(which) {
    $('pinCard').style.display = which === 'pin' ? 'block' : 'none';
    $('waitCard').style.display = which === 'wait' ? 'block' : 'none';
    $('mainStage').style.display = which === 'main' ? 'flex' : 'none';
    $('bottomDock').style.display = which === 'main' ? 'flex' : 'none';
    if (which !== 'main') {
      $('selectedBar').style.display = 'none';
      setFabMenuOpen(false);
    } else {
      updateSelectedBarVisibility();
    }
  }

  function setWaitState(status) {
    showGate('wait');
    var spinner = $('waitSpinner');
    var title = $('waitTitle');
    var hint = $('waitHint');
    var retry = $('retryReqBtn');
    if (status === 'denied') {
      spinner.style.display = 'none';
      title.textContent = t('deniedTitle');
      hint.textContent = t('deniedHint');
      retry.style.display = 'inline-flex';
    } else if (status === 'rate_limited') {
      spinner.style.display = 'none';
      title.textContent = t('waitTitle');
      hint.textContent = t('rateLimitHint');
      retry.style.display = 'inline-flex';
    } else {
      spinner.style.display = 'block';
      title.textContent = t('waitTitle');
      hint.textContent = t('waitHint');
      retry.style.display = 'none';
    }
  }

  function renderPeers(peers, selectedCount, onPeerClick) {
    var grid = $('peerGrid');
    var title = $('stageTitle');
    var sub = $('stageSub');
    if (!grid) return;

    if (!peers || peers.length === 0) {
      grid.innerHTML = '';
      title.textContent = t('searching');
      sub.textContent = selectedCount > 0 ? t('readyToSend', { n: selectedCount }) : t('selectFilesHint');
      return;
    }

    title.textContent = t('foundPeers');
    sub.textContent = selectedCount > 0 ? t('readyToSend', { n: selectedCount }) : t('selectFilesHint');

    grid.innerHTML = '';
    peers.forEach(function (peer) {
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'peer-tile';
      var initial = (peer.name || 'K').trim().charAt(0).toUpperCase();
      btn.innerHTML =
        '<div class="peer-avatar">' + escapeHtml(initial) + '</div>' +
        '<div class="peer-name">' + escapeHtml(peer.name) + '</div>' +
        '<div class="peer-badge">' + escapeHtml(peer.badge || '') + '</div>';
      btn.addEventListener('click', function () {
        if (onPeerClick) onPeerClick(peer);
      });
      grid.appendChild(btn);
    });
  }

  function renderSelected(items, onRemove) {
    lastSelectedCount = items ? items.length : 0;
    var wrap = $('selectedChips');
    if (!wrap) return;
    wrap.innerHTML = '';
    (items || []).forEach(function (item, idx) {
      var chip = document.createElement('span');
      chip.className = 'sel-chip';
      var label = item.name.length > 22 ? item.name.slice(0, 19) + '…' : item.name;
      chip.innerHTML = '<span>' + escapeHtml(label) + '</span><button type="button" aria-label="Remove">✕</button>';
      chip.querySelector('button').addEventListener('click', function () {
        if (onRemove) onRemove(idx);
      });
      wrap.appendChild(chip);
    });
    updateSelectedBarVisibility();
  }

  function renderSendQueue(queue) {
    var sec = $('sendQueueSection');
    var list = $('sendQueueList');
    var meta = $('sendQueueMeta');
    if (!sec || !list) return;

    if (!queue || queue.length === 0) {
      sec.style.display = 'none';
      list.innerHTML = '';
      return;
    }

    sec.style.display = 'flex';
    var doneCount = queue.filter(function (q) { return q.status === 'done'; }).length;
    meta.textContent = doneCount + ' / ' + queue.length;

    list.innerHTML = '';
    queue.forEach(function (item) {
      var pct = Math.max(0, Math.min(100, Math.round((item.progress || 0) * 100)));
      var statusText = '';
      if (item.status === 'done') statusText = t('sent') + ' · ' + formatSize(item.size);
      else if (item.status === 'failed') statusText = t('failed');
      else if (item.status === 'queued') statusText = t('queued') + ' · ' + formatSize(item.size);
      else {
        statusText = formatSize(item.done || 0) + ' / ' + formatSize(item.size) + ' · %' + pct;
        if (item.speedText) statusText += ' · ' + item.speedText;
      }

      var card = document.createElement('div');
      card.className = 'file-row-card';
      card.innerHTML =
        '<div class="file-row-top">' +
          '<div class="ext-badge">' + escapeHtml(item.status === 'done' ? '✓' : detectExt(item.name)) + '</div>' +
          '<div class="file-meta">' +
            '<div class="file-name">' + escapeHtml(item.name) + '</div>' +
            '<div class="file-sub">' + escapeHtml(statusText) + '</div>' +
          '</div>' +
        '</div>' +
        (item.status === 'active'
          ? '<div class="wavy-track"><div class="wavy-fill" style="width:' + pct + '%"></div></div>'
          : '');
      list.appendChild(card);
    });
  }

  function renderReceived(items, opts) {
    opts = opts || {};
    var list = $('recvList');
    var zipBtn = $('zipBtn');
    if (!list) return;

    if (zipBtn) {
      if (opts.zipUrl && items && items.length > 1) {
        zipBtn.href = opts.zipUrl;
        zipBtn.style.display = 'inline-flex';
      } else {
        zipBtn.style.display = 'none';
      }
    }

    if (!items || items.length === 0) {
      list.innerHTML = '<div class="empty-state">' + escapeHtml(t('emptyReceived')) + '</div>';
      return;
    }

    list.innerHTML = '';
    items.forEach(function (item) {
      var card = document.createElement('div');
      card.className = 'file-row-card';

      var isMedia = item.media === 'image' || item.media === 'video' || item.media === 'audio';
      var isProgress = item.inProgress;
      var pct = Math.max(0, Math.min(100, Math.round((item.progress || 0) * 100)));
      var subText = isProgress
        ? (t('receiving') + ' · %' + pct + (item.speedText ? ' · ' + item.speedText : ''))
        : (item.sizeText || formatSize(item.rawSize || item.size));

      var top = document.createElement('div');
      top.className = 'file-row-top';
      top.innerHTML =
        '<div class="ext-badge' + (isMedia ? ' media' : '') + '">' + escapeHtml(detectExt(item.name)) + '</div>' +
        '<div class="file-meta">' +
          '<div class="file-name">' + escapeHtml(item.name) + '</div>' +
          '<div class="file-sub">' + escapeHtml(subText) + '</div>' +
        '</div>';

      if (!isProgress && item.downloadUrl) {
        var dl = document.createElement('a');
        dl.className = 'btn sm';
        dl.href = item.downloadUrl;
        dl.download = item.name;
        dl.textContent = t('download');
        top.appendChild(dl);
      }
      card.appendChild(top);

      if (isProgress) {
        var track = document.createElement('div');
        track.className = 'wavy-track';
        track.innerHTML = '<div class="wavy-fill" style="width:' + pct + '%"></div>';
        card.appendChild(track);
      } else {
        if (item.media === 'image' && item.previewUrl) {
          var img = document.createElement('img');
          img.className = 'media-img';
          img.loading = 'lazy';
          img.src = item.previewUrl;
          img.alt = item.name;
          img.addEventListener('click', function () { openLightbox(item.previewUrl); });
          card.appendChild(img);
        } else if (item.media === 'video' && item.previewUrl) {
          var vid = document.createElement('video');
          vid.className = 'media-vid';
          vid.controls = true;
          vid.preload = 'metadata';
          vid.src = item.previewUrl;
          card.appendChild(vid);
        } else if (item.media === 'audio' && item.previewUrl) {
          var aud = document.createElement('audio');
          aud.className = 'media-aud';
          aud.controls = true;
          aud.preload = 'metadata';
          aud.src = item.previewUrl;
          card.appendChild(aud);
        }

        if (item.previewText) {
          var pbox = document.createElement('div');
          pbox.className = 'preview-box';
          var ptext = document.createElement('div');
          ptext.className = 'preview-text';
          ptext.textContent = item.previewText;
          pbox.appendChild(ptext);

          var actions = document.createElement('div');
          actions.className = 'row-gap';

          var copyBtn = document.createElement('button');
          copyBtn.type = 'button';
          copyBtn.className = 'btn sm tonal';
          copyBtn.textContent = t('copy');
          copyBtn.addEventListener('click', function () {
            copyToClipboard(item.previewText);
          });
          actions.appendChild(copyBtn);

          var urlMatch = item.previewText.match(/https?:\/\/[^\s]+/i);
          if (urlMatch) {
            var linkBtn = document.createElement('a');
            linkBtn.className = 'btn sm';
            linkBtn.href = urlMatch[0];
            linkBtn.target = '_blank';
            linkBtn.rel = 'noopener noreferrer';
            linkBtn.textContent = t('openLink');
            actions.appendChild(linkBtn);
          }
          pbox.appendChild(actions);
          card.appendChild(pbox);
        }
      }

      list.appendChild(card);
    });
  }

  function copyToClipboard(text) {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(function () { toast(t('copied')); }).catch(function () {});
    } else {
      var ta = document.createElement('textarea');
      ta.value = text;
      document.body.appendChild(ta);
      ta.select();
      try { document.execCommand('copy'); toast(t('copied')); } catch (e) {}
      document.body.removeChild(ta);
    }
  }

  function openLightbox(src) {
    $('lightboxImg').src = src;
    $('lightbox').classList.add('open');
  }

  function showIncomingModal(info) {
    return new Promise(function (resolve) {
      var modal = $('incomingModal');
      $('incomingTitle').textContent = t('incomingTitle', { name: info.senderName || 'K-Share' });
      $('incomingCode').textContent = t('codePrefix', { code: info.code || '----' });
      $('incomingMeta').textContent = t('incomingMeta', {
        count: info.fileCount || 1,
        size: formatSize(info.totalSize || 0)
      });
      modal.style.display = 'flex';

      var acceptBtn = $('acceptIncomingBtn');
      var declineBtn = $('declineIncomingBtn');

      function finish(val) {
        modal.style.display = 'none';
        acceptBtn.removeEventListener('click', onAccept);
        declineBtn.removeEventListener('click', onDecline);
        resolve(val);
      }
      function onAccept() { finish(true); }
      function onDecline() { finish(false); }

      acceptBtn.addEventListener('click', onAccept);
      declineBtn.addEventListener('click', onDecline);
    });
  }

  function loadHistory() {
    try {
      var raw = localStorage.getItem(HISTORY_KEY);
      return raw ? JSON.parse(raw) : [];
    } catch (e) {
      return [];
    }
  }

  function recordHistory(entry) {
    var list = loadHistory();
    list.unshift({
      name: entry.name || 'file',
      size: entry.size || 0,
      direction: entry.direction || 'sent',
      peer: entry.peer || '',
      at: Date.now()
    });
    if (list.length > 40) list.length = 40;
    try { localStorage.setItem(HISTORY_KEY, JSON.stringify(list)); } catch (e) {}
  }

  function renderHistoryModal() {
    var listEl = $('historyList');
    var items = loadHistory();
    if (!items.length) {
      listEl.innerHTML = '<div class="empty-state">' + escapeHtml(t('emptyHistory')) + '</div>';
      return;
    }
    listEl.innerHTML = '';
    items.forEach(function (h) {
      var row = document.createElement('div');
      row.className = 'seg-row';
      var dirLabel = h.direction === 'received' ? t('received') : t('sent');
      var timeStr = new Date(h.at).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
      row.innerHTML =
        '<div class="file-meta">' +
          '<div class="seg-title">' + escapeHtml(h.name) + '</div>' +
          '<div class="seg-sub">' + escapeHtml(dirLabel + ' · ' + formatSize(h.size) + (h.peer ? ' · ' + h.peer : '') + ' · ' + timeStr) + '</div>' +
        '</div>';
      listEl.appendChild(row);
    });
  }

  function clearHistory() {
    try { localStorage.removeItem(HISTORY_KEY); } catch (e) {}
    renderHistoryModal();
  }

  function initBaseChrome() {
    buildCookiePath();
    global.KShareI18n.applyStaticLabels();
    updateIdentityLabel(getDeviceName());
    setAutoAccept(getAutoAccept());

    $('themeBtn').addEventListener('click', cycleTheme);
    $('lightbox').addEventListener('click', function () {
      $('lightbox').classList.remove('open');
      $('lightboxImg').src = '';
    });

    $('historyBtn').addEventListener('click', function () {
      renderHistoryModal();
      $('historyModal').style.display = 'flex';
    });
    $('closeHistoryBtn').addEventListener('click', function () {
      $('historyModal').style.display = 'none';
    });
    $('clearHistoryBtn').addEventListener('click', clearHistory);

    $('autoAcceptRow').addEventListener('click', function (ev) {
      if (ev.target.id === 'autoAcceptToggle') return;
      setAutoAccept(!getAutoAccept());
    });
    $('autoAcceptToggle').addEventListener('change', function (ev) {
      setAutoAccept(ev.target.checked);
    });

    $('dockScrim').addEventListener('click', function () {
      setFabMenuOpen(false);
    });
  }

  global.KShareUI = {
    $: $,
    initBaseChrome: initBaseChrome,
    formatSize: formatSize,
    escapeHtml: escapeHtml,
    detectExt: detectExt,
    getDeviceName: getDeviceName,
    setDeviceName: setDeviceName,
    getAutoAccept: getAutoAccept,
    setAutoAccept: setAutoAccept,
    toast: toast,
    copyToClipboard: copyToClipboard,
    setTab: setTab,
    getTab: function () { return activeTab; },
    setFabMenuOpen: setFabMenuOpen,
    isFabMenuOpen: function () { return fabOpen; },
    setTransferBusy: setTransferBusy,
    isTransferBusy: function () { return transferBusy; },
    setModeBadge: setModeBadge,
    showGate: showGate,
    setWaitState: setWaitState,
    renderPeers: renderPeers,
    renderSelected: renderSelected,
    renderSendQueue: renderSendQueue,
    renderReceived: renderReceived,
    showIncomingModal: showIncomingModal,
    recordHistory: recordHistory
  };
})(window);

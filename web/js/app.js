(function (global) {
  'use strict';

  var UI = global.KShareUI;
  var $ = UI.$;
  var t = function (k, v) { return global.KShareI18n.t(k, v); };

  var transport = null;
  var peers = [];
  var selectedItems = [];
  var pendingPeer = null;
  var dragDepth = 0;

  function isLanEnvironment() {
    var params = new URLSearchParams(window.location.search || '');
    var forced = params.get('mode');
    if (forced === 'lan') return true;
    if (forced === 'p2p') return false;

    var host = window.location.hostname || '';
    var path = (window.location.pathname || '').replace(/\/+$/, '');
    var hasSessionToken = /^\/[a-z0-9]{8,16}$/i.test(path);
    var isLocalHost =
      host === 'localhost' ||
      host === '127.0.0.1' ||
      /^192\.168\.\d+\.\d+$/.test(host) ||
      /^10\.\d+\.\d+\.\d+$/.test(host) ||
      /^172\.(1[6-9]|2\d|3[0-1])\.\d+\.\d+$/.test(host);

    return isLocalHost && hasSessionToken;
  }

  function renderPeerStage() {
    UI.renderPeers(peers, selectedItems.length, function (peer) {
      if (UI.isTransferBusy()) return;
      if (selectedItems.length === 0) {
        pendingPeer = peer;
        UI.setFabMenuOpen(true);
        return;
      }
      sendToPeer(peer);
    });
  }

  function renderSelectedBar() {
    UI.renderSelected(selectedItems, function (idx) {
      selectedItems.splice(idx, 1);
      renderSelectedBar();
      renderPeerStage();
    });
  }

  function addSelectedItems(newItems) {
    if (!newItems || !newItems.length) return;
    newItems.forEach(function (it) {
      selectedItems.push(it);
    });
    UI.setTab('send');
    renderSelectedBar();
    renderPeerStage();

    if (pendingPeer) {
      var target = peers.find(function (p) { return p.id === pendingPeer.id; });
      pendingPeer = null;
      if (target) {
        sendToPeer(target);
      }
    }
  }

  function filesToItems(fileList) {
    var out = [];
    for (var i = 0; i < fileList.length; i++) {
      var f = fileList[i];
      if (!f) continue;
      out.push({
        name: f.webkitRelativePath || f.name || ('file_' + i),
        size: f.size || 0,
        file: f,
        isText: false
      });
    }
    return out;
  }

  function createTextItem(text) {
    var clean = String(text || '').trim();
    if (!clean) return null;
    var stamp = new Date().toTimeString().slice(0, 8).replace(/:/g, '');
    var name = t('noteFilePrefix') + '_' + stamp + '.txt';
    var byteLen = typeof Blob !== 'undefined' ? new Blob([clean]).size : clean.length;
    return {
      name: name,
      size: byteLen,
      isText: true,
      text: clean
    };
  }

  function sendToPeer(peer) {
    if (!transport || !selectedItems.length) return;
    var batch = selectedItems.slice();
    transport.sendFiles(peer, batch).then(function (ok) {
      if (ok) {
        selectedItems = [];
        renderSelectedBar();
        renderPeerStage();
      }
    });
  }

  function setupAppBanner() {
    if (!isLanEnvironment()) return;
    var ua = (navigator.userAgent || '').toLowerCase();
    if (ua.indexOf('android') < 0) return;
    var banner = $('appBanner');
    var btn = $('openAppBtn');
    if (!banner || !btn) return;
    var currentUrl = window.location.href;
    btn.href = 'intent://' + currentUrl.replace(/^https?:\/\//i, '') +
      '#Intent;scheme=' + window.location.protocol.replace(':', '') +
      ';package=com.kshare.phone;end';
    banner.style.display = 'flex';
  }

  function setupInputsAndModals() {
    // Alt dock sekmeleri
    $('tabSendBtn').addEventListener('click', function () { UI.setTab('send'); });
    $('tabReceiveBtn').addEventListener('click', function () { UI.setTab('receive'); });

    // FAB (+ / İptal)
    $('dockFab').addEventListener('click', function () {
      if (UI.isTransferBusy()) {
        if (transport) transport.cancelTransfer();
        return;
      }
      pendingPeer = null;
      UI.setFabMenuOpen(!UI.isFabMenuOpen());
    });

    // FAB menü öğeleri
    document.querySelectorAll('#fabMenu .fab-pill').forEach(function (btn) {
      btn.addEventListener('click', function () {
        var action = btn.getAttribute('data-action');
        UI.setFabMenuOpen(false);
        if (action === 'files') $('fileInput').click();
        else if (action === 'folder') $('folderInput').click();
        else if (action === 'images') $('imageInput').click();
        else if (action === 'text') {
          $('textModalInput').value = '';
          $('textModal').style.display = 'flex';
          setTimeout(function () { $('textModalInput').focus(); }, 60);
        }
      });
    });

    // Dosya / Klasör / Görsel seçiciler
    ['fileInput', 'folderInput', 'imageInput'].forEach(function (id) {
      var input = $(id);
      if (!input) return;
      input.addEventListener('change', function () {
        if (input.files && input.files.length) {
          addSelectedItems(filesToItems(input.files));
        }
        input.value = '';
      });
    });

    // Seçili dosya çubuğu temizle
    $('clearSelectedBtn').addEventListener('click', function () {
      selectedItems = [];
      pendingPeer = null;
      renderSelectedBar();
      renderPeerStage();
    });

    // Metin / Pano modalı
    $('closeTextBtn').addEventListener('click', function () {
      pendingPeer = null;
      $('textModal').style.display = 'none';
    });
    $('pasteClipboardBtn').addEventListener('click', function () {
      if (navigator.clipboard && navigator.clipboard.readText) {
        navigator.clipboard.readText().then(function (txt) {
          if (txt && txt.trim()) $('textModalInput').value = txt;
          else UI.toast(t('clipboardEmpty'));
        }).catch(function () {
          UI.toast(t('clipboardEmpty'));
        });
      } else {
        UI.toast(t('clipboardEmpty'));
      }
    });
    $('sendTextModalBtn').addEventListener('click', function () {
      var item = createTextItem($('textModalInput').value);
      if (!item) return;
      $('textModal').style.display = 'none';
      addSelectedItems([item]);
    });

    // Cihaz adını düzenle
    $('editNameBtn').addEventListener('click', function () {
      var current = UI.getDeviceName();
      var next = window.prompt(t('promptDeviceName'), current);
      if (next === null) return;
      var saved = UI.setDeviceName(next);
      if (transport && transport.updateDeviceName) {
        transport.updateDeviceName(saved);
      }
    });

    // P2P Oda modalı
    $('roomBtn').addEventListener('click', function () {
      if (!transport || transport.mode !== 'p2p') return;
      $('roomCodeDisplay').textContent = transport.getRoomCode() || '------';
      $('joinRoomInput').value = '';
      $('roomModal').style.display = 'flex';
    });
    $('closeRoomBtn').addEventListener('click', function () {
      $('roomModal').style.display = 'none';
    });
    $('copyRoomBtn').addEventListener('click', function () {
      if (!transport || transport.mode !== 'p2p') return;
      var code = transport.getRoomCode();
      if (code) UI.copyToClipboard(code);
    });
    $('joinRoomBtn').addEventListener('click', function () {
      if (!transport || transport.mode !== 'p2p') return;
      var code = ($('joinRoomInput').value || '').trim().toUpperCase();
      if (!code) return;
      $('roomModal').style.display = 'none';
      window.location.hash = code;
      transport.joinRoom(code).then(function () {
        UI.toast(t('roomJoined', { code: code }));
      });
    });

    // LAN PIN & Onay kapısı butonları
    $('pinBtn').addEventListener('click', function () {
      if (transport && transport.submitPin) {
        transport.submitPin($('pinInput').value);
      }
    });
    $('pinInput').addEventListener('keydown', function (ev) {
      if (ev.key === 'Enter' && transport && transport.submitPin) {
        transport.submitPin($('pinInput').value);
      }
    });
    $('retryReqBtn').addEventListener('click', function () {
      if (transport && transport.requestAccess) {
        transport.requestAccess();
      }
    });

    // Modal dışına tıklayınca kapat
    ['roomModal', 'textModal', 'historyModal'].forEach(function (id) {
      var el = $(id);
      if (!el) return;
      el.addEventListener('click', function (ev) {
        if (ev.target === el) {
          el.style.display = 'none';
          if (id === 'textModal') pendingPeer = null;
        }
      });
    });

    // Masaüstü klavye kısayolu: Esc
    document.addEventListener('keydown', function (ev) {
      if (ev.key !== 'Escape') return;
      $('lightbox').classList.remove('open');
      $('roomModal').style.display = 'none';
      $('textModal').style.display = 'none';
      $('historyModal').style.display = 'none';
      pendingPeer = null;
      if (UI.isFabMenuOpen()) UI.setFabMenuOpen(false);
    });
  }

  function setupDragAndPaste() {
    var overlay = $('dropOverlay');

    window.addEventListener('dragenter', function (ev) {
      if (!ev.dataTransfer || ev.dataTransfer.types.indexOf('Files') < 0) return;
      ev.preventDefault();
      dragDepth++;
      overlay.classList.add('open');
    });

    window.addEventListener('dragover', function (ev) {
      if (!ev.dataTransfer || ev.dataTransfer.types.indexOf('Files') < 0) return;
      ev.preventDefault();
      ev.dataTransfer.dropEffect = 'copy';
    });

    window.addEventListener('dragleave', function (ev) {
      if (!ev.dataTransfer || ev.dataTransfer.types.indexOf('Files') < 0) return;
      dragDepth = Math.max(0, dragDepth - 1);
      if (dragDepth === 0) overlay.classList.remove('open');
    });

    window.addEventListener('drop', function (ev) {
      ev.preventDefault();
      dragDepth = 0;
      overlay.classList.remove('open');
      if (ev.dataTransfer && ev.dataTransfer.files && ev.dataTransfer.files.length) {
        addSelectedItems(filesToItems(ev.dataTransfer.files));
      }
    });

    // Masaüstü Ctrl+V / Cmd+V: ekran görüntüsü, dosya veya metin yapıştır
    window.addEventListener('paste', function (ev) {
      var tag = (ev.target && ev.target.tagName) ? ev.target.tagName.toLowerCase() : '';
      if (tag === 'input' || tag === 'textarea') return;
      if ($('mainStage').style.display === 'none') return;

      var cd = ev.clipboardData;
      if (!cd) return;

      if (cd.files && cd.files.length) {
        ev.preventDefault();
        addSelectedItems(filesToItems(cd.files));
        return;
      }

      var text = cd.getData('text/plain');
      if (text && text.trim()) {
        var item = createTextItem(text);
        if (item) {
          ev.preventDefault();
          addSelectedItems([item]);
        }
      }
    });
  }

  function boot() {
    UI.initBaseChrome();
    setupAppBanner();
    setupInputsAndModals();
    setupDragAndPaste();

    var callbacks = {
      onPeers: function (list) {
        peers = list || [];
        renderPeerStage();
      },
      onReceived: function (items, opts) {
        UI.renderReceived(items, opts);
      },
      onQueueUpdate: function (queue) {
        UI.renderSendQueue(queue);
      },
      onBusyChange: function (busy) {
        UI.setTransferBusy(busy);
      },
      onReady: function () {
        renderPeerStage();
      }
    };

    transport = isLanEnvironment()
      ? global.KShareLanTransport.create(callbacks)
      : global.KShareP2PTransport.create(callbacks);

    UI.setTab('send');
    transport.start();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot);
  } else {
    boot();
  }
})(window);

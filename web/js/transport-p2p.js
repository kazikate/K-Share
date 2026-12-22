(function (global) {
  'use strict';

  var UI = global.KShareUI;
  var t = function (k, v) { return global.KShareI18n.t(k, v); };

  var TRACKERS = [
    'wss://tracker.openwebtorrent.com',
    'wss://tracker.webtorrent.dev',
    'wss://tracker.files.fm:7073/announce'
  ];

  var ICE_SERVERS = [
    { urls: 'stun:stun.cloudflare.com:3478' },
    { urls: 'stun:stun.l.google.com:19302' },
    { urls: 'stun:stun1.l.google.com:19302' }
  ];

  var CHUNK_SIZE = 32 * 1024;
  var HIGH_WATER = 1024 * 1024;
  var LOW_WATER = 256 * 1024;

  function randomId(len) {
    var chars = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789';
    var out = '';
    var arr = new Uint8Array(len);
    if (window.crypto && crypto.getRandomValues) crypto.getRandomValues(arr);
    else for (var i = 0; i < len; i++) arr[i] = Math.floor(Math.random() * 256);
    for (var j = 0; j < len; j++) out += chars[arr[j] % chars.length];
    return out;
  }

  function hashTo20Ascii(input) {
    if (window.crypto && crypto.subtle && typeof TextEncoder !== 'undefined') {
      var data = new TextEncoder().encode(input);
      return crypto.subtle.digest('SHA-256', data).then(function (buf) {
        var bytes = new Uint8Array(buf);
        var hex = '';
        for (var i = 0; i < 10; i++) {
          hex += ('0' + bytes[i].toString(16)).slice(-2);
        }
        return hex;
      });
    }
    var h1 = 0x811c9dc5, h2 = 0x1000193;
    for (var k = 0; k < input.length; k++) {
      var c = input.charCodeAt(k);
      h1 = Math.imul(h1 ^ c, 16777619) >>> 0;
      h2 = Math.imul(h2 ^ (c + k), 2246822519) >>> 0;
    }
    var s = ('00000000' + h1.toString(16)).slice(-8) +
            ('00000000' + h2.toString(16)).slice(-8) +
            'ks01';
    return Promise.resolve(s.slice(0, 20));
  }

  function detectPublicIp() {
    return new Promise(function (resolve) {
      if (typeof RTCPeerConnection === 'undefined') {
        resolve(null);
        return;
      }
      var done = false;
      var pc = new RTCPeerConnection({ iceServers: ICE_SERVERS });
      pc.createDataChannel('probe');

      function finish(ip) {
        if (done) return;
        done = true;
        try { pc.close(); } catch (e) {}
        resolve(ip);
      }

      var timer = setTimeout(function () { finish(null); }, 2500);

      pc.onicecandidate = function (ev) {
        if (!ev.candidate || !ev.candidate.candidate) {
          if (!ev.candidate) {
            clearTimeout(timer);
            finish(null);
          }
          return;
        }
        var cand = ev.candidate.candidate;
        if (cand.indexOf('typ srflx') < 0) return;
        var parts = cand.split(' ');
        var ip = parts[4];
        if (!ip) return;
        if (ip.indexOf(':') >= 0) {
          ip = ip.split(':').slice(0, 4).join(':');
        }
        clearTimeout(timer);
        finish(ip);
      };

      pc.createOffer()
        .then(function (offer) { return pc.setLocalDescription(offer); })
        .catch(function () { clearTimeout(timer); finish(null); });
    });
  }

  function waitIceComplete(pc, timeoutMs) {
    return new Promise(function (resolve) {
      if (pc.iceGatheringState === 'complete') {
        resolve();
        return;
      }
      var settled = false;
      function done() {
        if (settled) return;
        settled = true;
        pc.removeEventListener('icegatheringstatechange', onState);
        resolve();
      }
      function onState() {
        if (pc.iceGatheringState === 'complete') done();
      }
      pc.addEventListener('icegatheringstatechange', onState);
      setTimeout(done, timeoutMs || 1800);
    });
  }

  function detectMediaType(name) {
    var ext = String(name || '').split('.').pop().toLowerCase();
    if (['jpg', 'jpeg', 'png', 'webp', 'gif', 'bmp', 'svg'].indexOf(ext) >= 0) return 'image';
    if (['mp4', 'm4v', 'webm', 'mov', 'mkv', '3gp'].indexOf(ext) >= 0) return 'video';
    if (['mp3', 'm4a', 'wav', 'ogg', 'opus', 'flac'].indexOf(ext) >= 0) return 'audio';
    if (['txt', 'md', 'log', 'json', 'csv'].indexOf(ext) >= 0) return 'text';
    return 'other';
  }

  function create(cb) {
    var myPeerId = '-KS0001-' + randomId(12);
    var myDeviceName = UI.getDeviceName();
    var roomCode = '';
    var infoHash = '';
    var sockets = [];
    var pendingOffers = {};
    var peers = {};
    var receivedItems = [];
    var announceTimer = null;
    var destroyed = false;
    var activeSendCancel = null;

    function emitPeers() {
      var list = Object.keys(peers)
        .filter(function (id) { return peers[id].dc && peers[id].dc.readyState === 'open'; })
        .map(function (id) {
          return {
            id: id,
            name: peers[id].name || 'K-Share',
            badge: t('p2pPeerBadge')
          };
        });
      cb.onPeers(list);
    }

    function emitReceived() {
      cb.onReceived(receivedItems.slice(), { zipUrl: null });
    }

    function sendJson(dc, obj) {
      if (dc && dc.readyState === 'open') {
        dc.send(JSON.stringify(obj));
      }
    }

    function setupDataChannel(remoteId, pc, dc) {
      dc.binaryType = 'arraybuffer';
      dc.bufferedAmountLowThreshold = LOW_WATER;

      var peerObj = peers[remoteId] || {
        id: remoteId,
        name: 'K-Share',
        pc: pc,
        dc: dc,
        incoming: null,
        pendingApproval: {}
      };
      peerObj.pc = pc;
      peerObj.dc = dc;
      peers[remoteId] = peerObj;

      dc.onopen = function () {
        sendJson(dc, { type: 'hello', name: myDeviceName });
        emitPeers();
      };

      dc.onclose = function () {
        if (peers[remoteId] && peers[remoteId].dc === dc) {
          delete peers[remoteId];
          emitPeers();
        }
      };

      dc.onmessage = function (ev) {
        if (typeof ev.data === 'string') {
          var msg = null;
          try { msg = JSON.parse(ev.data); } catch (e) { return; }
          handleControlMessage(peerObj, msg);
        } else if (ev.data instanceof ArrayBuffer) {
          handleBinaryChunk(peerObj, ev.data);
        }
      };
    }

    function handleControlMessage(peerObj, msg) {
      if (msg.type === 'hello') {
        peerObj.name = String(msg.name || 'K-Share').slice(0, 32);
        emitPeers();
        return;
      }

      if (msg.type === 'offer-files') {
        var totalSize = (msg.files || []).reduce(function (acc, f) { return acc + (f.size || 0); }, 0);
        var auto = UI.getAutoAccept();
        var decision = auto
          ? Promise.resolve(true)
          : UI.showIncomingModal({
              senderName: peerObj.name,
              code: msg.code,
              fileCount: (msg.files || []).length,
              totalSize: totalSize
            });

        decision.then(function (accepted) {
          if (accepted) {
            peerObj.incoming = {
              transferId: msg.transferId,
              current: null
            };
            UI.setTab('receive');
            sendJson(peerObj.dc, { type: 'accept-files', transferId: msg.transferId });
          } else {
            sendJson(peerObj.dc, { type: 'decline-files', transferId: msg.transferId });
          }
        });
        return;
      }

      if (msg.type === 'accept-files' || msg.type === 'decline-files') {
        var resolver = peerObj.pendingApproval[msg.transferId];
        if (resolver) {
          delete peerObj.pendingApproval[msg.transferId];
          resolver(msg.type === 'accept-files');
        }
        return;
      }

      if (msg.type === 'file-start') {
        if (!peerObj.incoming || peerObj.incoming.transferId !== msg.transferId) return;
        var itemId = 'p2p-' + Date.now() + '-' + Math.random().toString(36).slice(2, 6);
        var entry = {
          id: itemId,
          name: msg.name || 'file',
          size: msg.size || 0,
          rawSize: msg.size || 0,
          media: detectMediaType(msg.name),
          inProgress: true,
          progress: 0,
          speedText: ''
        };
        receivedItems.unshift(entry);
        peerObj.incoming.current = {
          entry: entry,
          mime: msg.mime || 'application/octet-stream',
          isText: !!msg.isText,
          chunks: [],
          receivedBytes: 0,
          lastBytes: 0,
          lastTime: Date.now(),
          smoothBps: 0
        };
        emitReceived();
        return;
      }

      if (msg.type === 'file-end') {
        if (!peerObj.incoming || !peerObj.incoming.current) return;
        var cur = peerObj.incoming.current;
        peerObj.incoming.current = null;
        var blob = new Blob(cur.chunks, { type: cur.mime });
        var url = URL.createObjectURL(blob);
        cur.entry.inProgress = false;
        cur.entry.progress = 1;
        cur.entry.sizeText = UI.formatSize(blob.size);
        cur.entry.downloadUrl = url;
        cur.entry.previewUrl = url;

        UI.recordHistory({
          name: cur.entry.name,
          size: blob.size,
          direction: 'received',
          peer: peerObj.name
        });

        if (cur.entry.media === 'text' && blob.size <= 65536) {
          blob.text().then(function (txt) {
            cur.entry.previewText = txt.trim();
            emitReceived();
          }).catch(function () { emitReceived(); });
        } else {
          emitReceived();
        }
        return;
      }

      if (msg.type === 'cancel') {
        if (peerObj.incoming && peerObj.incoming.current) {
          var deadId = peerObj.incoming.current.entry.id;
          receivedItems = receivedItems.filter(function (x) { return x.id !== deadId; });
          peerObj.incoming.current = null;
          emitReceived();
        }
      }
    }

    function handleBinaryChunk(peerObj, buffer) {
      if (!peerObj.incoming || !peerObj.incoming.current) return;
      var cur = peerObj.incoming.current;
      cur.chunks.push(buffer);
      cur.receivedBytes += buffer.byteLength;

      var now = Date.now();
      var dt = now - cur.lastTime;
      if (dt >= 250) {
        var inst = ((cur.receivedBytes - cur.lastBytes) * 1000) / dt;
        cur.smoothBps = cur.smoothBps <= 0 ? inst : (cur.smoothBps * 0.6 + inst * 0.4);
        cur.lastBytes = cur.receivedBytes;
        cur.lastTime = now;
        cur.entry.progress = cur.entry.size > 0 ? Math.min(1, cur.receivedBytes / cur.entry.size) : 0;
        cur.entry.speedText = cur.smoothBps >= 1024 ? (UI.formatSize(Math.round(cur.smoothBps)) + '/s') : '';
        emitReceived();
      }
    }

    function createOfferBatch(count) {
      var list = [];
      for (var i = 0; i < count; i++) {
        list.push((function () {
          var offerId = randomId(16);
          var pc = new RTCPeerConnection({ iceServers: ICE_SERVERS });
          var dc = pc.createDataChannel('kshare', { ordered: true });
          pendingOffers[offerId] = { pc: pc, dc: dc, createdAt: Date.now() };

          return pc.createOffer()
            .then(function (offer) { return pc.setLocalDescription(offer); })
            .then(function () { return waitIceComplete(pc, 1500); })
            .then(function () {
              return {
                offer_id: offerId,
                offer: { type: pc.localDescription.type, sdp: pc.localDescription.sdp }
              };
            })
            .catch(function () {
              delete pendingOffers[offerId];
              try { pc.close(); } catch (e) {}
              return null;
            });
        })());
      }
      return Promise.all(list).then(function (arr) {
        return arr.filter(Boolean);
      });
    }

    function announceOnSocket(ws) {
      if (destroyed || !infoHash || ws.readyState !== WebSocket.OPEN) return;
      createOfferBatch(3).then(function (offers) {
        if (destroyed || ws.readyState !== WebSocket.OPEN) return;
        ws.send(JSON.stringify({
          action: 'announce',
          info_hash: infoHash,
          peer_id: myPeerId,
          numwant: 10,
          uploaded: 0,
          downloaded: 0,
          left: 1,
          offers: offers
        }));
      });
    }

    function handleTrackerMessage(ws, raw) {
      var msg = null;
      try { msg = JSON.parse(raw); } catch (e) { return; }
      if (!msg || msg.info_hash !== infoHash) return;

      if (msg.offer && msg.peer_id && msg.peer_id !== myPeerId) {
        if (peers[msg.peer_id] && peers[msg.peer_id].dc && peers[msg.peer_id].dc.readyState === 'open') {
          return;
        }
        var pc = new RTCPeerConnection({ iceServers: ICE_SERVERS });
        pc.ondatachannel = function (ev) {
          setupDataChannel(msg.peer_id, pc, ev.channel);
        };
        pc.setRemoteDescription(new RTCSessionDescription(msg.offer))
          .then(function () { return pc.createAnswer(); })
          .then(function (ans) { return pc.setLocalDescription(ans); })
          .then(function () { return waitIceComplete(pc, 1500); })
          .then(function () {
            if (ws.readyState !== WebSocket.OPEN) return;
            ws.send(JSON.stringify({
              action: 'announce',
              info_hash: infoHash,
              peer_id: myPeerId,
              to_peer_id: msg.peer_id,
              offer_id: msg.offer_id,
              answer: { type: pc.localDescription.type, sdp: pc.localDescription.sdp }
            }));
          })
          .catch(function () {
            try { pc.close(); } catch (e) {}
          });
        return;
      }

      if (msg.answer && msg.offer_id && msg.peer_id && msg.peer_id !== myPeerId) {
        var pending = pendingOffers[msg.offer_id];
        if (!pending) return;
        delete pendingOffers[msg.offer_id];
        if (peers[msg.peer_id] && peers[msg.peer_id].dc && peers[msg.peer_id].dc.readyState === 'open') {
          try { pending.pc.close(); } catch (e) {}
          return;
        }
        setupDataChannel(msg.peer_id, pending.pc, pending.dc);
        pending.pc.setRemoteDescription(new RTCSessionDescription(msg.answer)).catch(function () {});
      }
    }

    function closeTrackers() {
      if (announceTimer) {
        clearInterval(announceTimer);
        announceTimer = null;
      }
      sockets.forEach(function (ws) {
        try { ws.close(); } catch (e) {}
      });
      sockets = [];
      Object.keys(pendingOffers).forEach(function (k) {
        try { pendingOffers[k].pc.close(); } catch (e) {}
      });
      pendingOffers = {};
    }

    function closePeers() {
      Object.keys(peers).forEach(function (id) {
        try { peers[id].pc.close(); } catch (e) {}
      });
      peers = {};
      emitPeers();
    }

    function connectTrackers() {
      closeTrackers();
      TRACKERS.forEach(function (url) {
        try {
          var ws = new WebSocket(url);
          ws.onopen = function () { announceOnSocket(ws); };
          ws.onmessage = function (ev) { handleTrackerMessage(ws, ev.data); };
          sockets.push(ws);
        } catch (e) {}
      });

      announceTimer = setInterval(function () {
        var now = Date.now();
        Object.keys(pendingOffers).forEach(function (k) {
          if (now - pendingOffers[k].createdAt > 40000) {
            try { pendingOffers[k].pc.close(); } catch (e) {}
            delete pendingOffers[k];
          }
        });
        sockets.forEach(function (ws) {
          if (ws.readyState === WebSocket.OPEN) announceOnSocket(ws);
        });
      }, 25000);
    }

    function joinRoom(code) {
      var clean = String(code || '').trim().toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 12);
      if (!clean) return Promise.resolve();
      roomCode = clean;
      closePeers();
      return hashTo20Ascii('kshare-room-v1:' + clean).then(function (h) {
        infoHash = h;
        UI.setModeBadge('p2p', t('modeP2p') + ' · ' + roomCode, true);
        var codeDisp = UI.$('roomCodeDisplay');
        if (codeDisp) codeDisp.textContent = roomCode;
        connectTrackers();
      });
    }

    function waitBufferDrain(dc) {
      return new Promise(function (resolve) {
        if (dc.bufferedAmount <= LOW_WATER || dc.readyState !== 'open') {
          resolve();
          return;
        }
        function onLow() {
          dc.removeEventListener('bufferedamountlow', onLow);
          resolve();
        }
        dc.addEventListener('bufferedamountlow', onLow);
        setTimeout(function () {
          dc.removeEventListener('bufferedamountlow', onLow);
          resolve();
        }, 500);
      });
    }

    function sendBlobOverChannel(dc, blob, onProgress, isCancelled) {
      var offset = 0;
      var total = blob.size;
      var lastBytes = 0;
      var lastTime = Date.now();
      var smoothBps = 0;

      function pump() {
        if (isCancelled() || dc.readyState !== 'open') {
          return Promise.reject(new Error('Cancelled'));
        }
        if (offset >= total) return Promise.resolve();

        var end = Math.min(offset + CHUNK_SIZE, total);
        return blob.slice(offset, end).arrayBuffer().then(function (buf) {
          if (isCancelled() || dc.readyState !== 'open') {
            return Promise.reject(new Error('Cancelled'));
          }
          dc.send(buf);
          offset = end;

          var now = Date.now();
          var dt = now - lastTime;
          if (dt >= 250 || offset >= total) {
            var inst = dt > 0 ? ((offset - lastBytes) * 1000) / dt : 0;
            smoothBps = smoothBps <= 0 ? inst : (smoothBps * 0.6 + inst * 0.4);
            lastBytes = offset;
            lastTime = now;
            var speedText = smoothBps >= 1024 ? (UI.formatSize(Math.round(smoothBps)) + '/s') : '';
            onProgress(offset, total, speedText);
          }

          if (dc.bufferedAmount >= HIGH_WATER) {
            return waitBufferDrain(dc).then(pump);
          }
          return pump();
        });
      }

      return pump();
    }

    function sendFiles(peer, items) {
      var peerObj = peers[peer.id];
      if (!peerObj || !peerObj.dc || peerObj.dc.readyState !== 'open') {
        return Promise.resolve(false);
      }
      if (!items || !items.length) return Promise.resolve(false);

      var cancelled = false;
      var transferId = randomId(12);
      var code = String(Math.floor(1000 + Math.random() * 9000));
      cb.onBusyChange(true);

      activeSendCancel = function () {
        cancelled = true;
        sendJson(peerObj.dc, { type: 'cancel', transferId: transferId });
        cb.onBusyChange(false);
      };

      var queue = items.map(function (it) {
        return {
          name: it.name,
          size: it.size,
          done: 0,
          progress: 0,
          speedText: '',
          status: 'queued'
        };
      });
      cb.onQueueUpdate(queue);

      var approvalPromise = new Promise(function (resolve) {
        peerObj.pendingApproval[transferId] = resolve;
        sendJson(peerObj.dc, {
          type: 'offer-files',
          transferId: transferId,
          code: code,
          files: items.map(function (it) {
            return {
              name: it.name,
              size: it.size,
              mime: it.file ? it.file.type : 'text/plain; charset=utf-8',
              isText: !!it.isText
            };
          })
        });
        setTimeout(function () {
          if (peerObj.pendingApproval[transferId]) {
            delete peerObj.pendingApproval[transferId];
            resolve(false);
          }
        }, 45000);
      });

      return approvalPromise.then(function (accepted) {
        if (!accepted || cancelled) {
          cb.onBusyChange(false);
          cb.onQueueUpdate([]);
          return false;
        }

        var idx = 0;
        function next() {
          if (cancelled || idx >= items.length) {
            activeSendCancel = null;
            cb.onBusyChange(false);
            return Promise.resolve(!cancelled);
          }
          var i = idx++;
          var it = items[i];
          var blob = it.isText ? new Blob([it.text], { type: 'text/plain; charset=utf-8' }) : it.file;

          queue[i].status = 'active';
          cb.onQueueUpdate(queue);

          sendJson(peerObj.dc, {
            type: 'file-start',
            transferId: transferId,
            index: i,
            name: it.name,
            size: blob.size,
            mime: blob.type || 'application/octet-stream',
            isText: !!it.isText
          });

          return sendBlobOverChannel(
            peerObj.dc,
            blob,
            function (loaded, total, speedText) {
              queue[i].done = loaded;
              queue[i].progress = total > 0 ? loaded / total : 0;
              queue[i].speedText = speedText;
              cb.onQueueUpdate(queue);
            },
            function () { return cancelled; }
          )
            .then(function () {
              sendJson(peerObj.dc, { type: 'file-end', transferId: transferId, index: i });
              queue[i].done = blob.size;
              queue[i].progress = 1;
              queue[i].status = 'done';
              cb.onQueueUpdate(queue);
              UI.recordHistory({
                name: it.name,
                size: blob.size,
                direction: 'sent',
                peer: peerObj.name
              });
              return next();
            })
            .catch(function () {
              queue[i].status = 'failed';
              cb.onQueueUpdate(queue);
              activeSendCancel = null;
              cb.onBusyChange(false);
              return false;
            });
        }

        return next();
      });
    }

    function cancelTransfer() {
      if (activeSendCancel) {
        activeSendCancel();
        activeSendCancel = null;
      }
    }

    function updateDeviceName(name) {
      myDeviceName = name;
      Object.keys(peers).forEach(function (id) {
        sendJson(peers[id].dc, { type: 'hello', name: myDeviceName });
      });
    }

    function start() {
      destroyed = false;
      UI.showGate('main');
      emitReceived();

      var hashRoom = (window.location.hash || '').replace(/^#/, '');
      if (/^[A-Za-z0-9]{4,12}$/.test(hashRoom)) {
        joinRoom(hashRoom);
        return;
      }

      UI.setModeBadge('p2p', t('modeP2p') + '…', true);
      detectPublicIp().then(function (ip) {
        if (destroyed) return;
        var seed = ip ? ('kshare-lan-v1:' + ip) : ('kshare-lan-v1:fallback-' + randomId(6));
        return hashTo20Ascii(seed).then(function (h) {
          if (destroyed) return;
          roomCode = h.slice(0, 6).toUpperCase();
          infoHash = h;
          UI.setModeBadge('p2p', t('modeP2p') + ' · ' + roomCode, true);
          var codeDisp = UI.$('roomCodeDisplay');
          if (codeDisp) codeDisp.textContent = roomCode;
          connectTrackers();
        });
      });
    }

    function stop() {
      destroyed = true;
      cancelTransfer();
      closeTrackers();
      closePeers();
    }

    return {
      mode: 'p2p',
      start: start,
      stop: stop,
      joinRoom: joinRoom,
      getRoomCode: function () { return roomCode; },
      sendFiles: sendFiles,
      cancelTransfer: cancelTransfer,
      updateDeviceName: updateDeviceName
    };
  }

  global.KShareP2PTransport = { create: create };
})(window);

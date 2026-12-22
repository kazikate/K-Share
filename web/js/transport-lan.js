(function (global) {
  'use strict';

  var UI = global.KShareUI;
  var t = function (k, v) { return global.KShareI18n.t(k, v); };

  function create(cb) {
    var basePath = window.location.pathname.replace(/\/+$/, '');
    var eventSource = null;
    var approvalTimer = null;
    var activeXhr = null;
    var cancelled = false;
    var allowUpload = true;
    var hostName = 'K-Share';
    var destroyed = false;

    function apiUrl(sub) {
      return basePath + sub;
    }

    function stopTimers() {
      if (approvalTimer) {
        clearInterval(approvalTimer);
        approvalTimer = null;
      }
      if (eventSource) {
        try { eventSource.close(); } catch (e) {}
        eventSource = null;
      }
    }

    function mapServerFiles(data) {
      hostName = data.deviceName || 'K-Share';
      allowUpload = data.allowUpload !== false;

      var peers = allowUpload ? [{
        id: 'lan-host',
        name: hostName,
        badge: t('lanHostBadge')
      }] : [];
      cb.onPeers(peers);

      var items = (data.files || []).map(function (f) {
        return {
          id: 'lan-' + f.index,
          name: f.name,
          sizeText: f.size,
          rawSize: f.rawSize,
          media: f.media || 'other',
          downloadUrl: apiUrl('/file/' + f.index),
          previewUrl: apiUrl('/raw/' + f.index),
          previewText: f.preview || null
        };
      });
      cb.onReceived(items, { zipUrl: apiUrl('/all.zip') });
    }

    function connectSse() {
      if (destroyed || eventSource || typeof EventSource === 'undefined') return;
      try {
        eventSource = new EventSource(apiUrl('/api/events'));
        eventSource.addEventListener('files', function (ev) {
          try {
            var data = JSON.parse(ev.data);
            mapServerFiles(data);
          } catch (e) {}
        });
        eventSource.onerror = function () {
          if (eventSource && eventSource.readyState === EventSource.CLOSED) {
            eventSource = null;
            if (!destroyed) setTimeout(connectSse, 3000);
          }
        };
      } catch (e) {}
    }

    function loadFiles() {
      return fetch(apiUrl('/api/files'), { credentials: 'same-origin' })
        .then(function (res) {
          if (res.status === 401) {
            UI.showGate('pin');
            return null;
          }
          if (res.status === 403) {
            return res.json().then(function (j) {
              if (j && j.approvalRequired) {
                if (j.status === 'none') {
                  return requestAccess();
                }
                UI.setWaitState(j.status || 'pending');
                startApprovalPoll();
              }
              return null;
            }).catch(function () { return null; });
          }
          if (!res.ok) return null;
          return res.json().then(function (data) {
            UI.showGate('main');
            mapServerFiles(data);
            connectSse();
            if (cb.onReady) cb.onReady();
            return data;
          });
        })
        .catch(function () { return null; });
    }

    function startApprovalPoll() {
      if (approvalTimer || destroyed) return;
      approvalTimer = setInterval(function () {
        if (destroyed) {
          stopTimers();
          return;
        }
        fetch(apiUrl('/api/approval-status'), { credentials: 'same-origin' })
          .then(function (r) { return r.ok ? r.json() : null; })
          .then(function (j) {
            if (!j) return;
            if (j.status === 'approved') {
              clearInterval(approvalTimer);
              approvalTimer = null;
              loadFiles();
            } else if (j.status === 'denied') {
              clearInterval(approvalTimer);
              approvalTimer = null;
              UI.setWaitState('denied');
            }
          })
          .catch(function () {});
      }, 1500);
    }

    function requestAccess() {
      UI.setWaitState('pending');
      return fetch(apiUrl('/api/request-access'), {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'X-KShare-Client': UI.getDeviceName() }
      })
        .then(function (res) {
          if (res.status === 429) {
            UI.setWaitState('rate_limited');
            return;
          }
          return res.json().then(function (j) {
            if (j && j.status === 'approved') {
              loadFiles();
            } else {
              UI.setWaitState((j && j.status) || 'pending');
              startApprovalPoll();
            }
          });
        })
        .catch(function () {
          UI.setWaitState('pending');
          startApprovalPoll();
        });
    }

    function submitPin(pin) {
      var errEl = UI.$('pinErr');
      if (errEl) errEl.textContent = '';
      return fetch(apiUrl('/api/auth'), {
        method: 'POST',
        credentials: 'same-origin',
        body: String(pin || '').trim()
      })
        .then(function (res) {
          if (res.status === 429) {
            if (errEl) errEl.textContent = t('pinLocked');
            return false;
          }
          if (!res.ok) {
            if (errEl) errEl.textContent = t('pinWrong');
            return false;
          }
          return loadFiles().then(function () { return true; });
        })
        .catch(function () {
          if (errEl) errEl.textContent = t('pinWrong');
          return false;
        });
    }

    function uploadOne(item, onProgress) {
      return new Promise(function (resolve, reject) {
        var xhr = new XMLHttpRequest();
        activeXhr = xhr;
        var startedAt = Date.now();
        var lastLoaded = 0;
        var lastTime = startedAt;
        var smoothBps = 0;

        if (item.isText && typeof item.text === 'string') {
          xhr.open('POST', apiUrl('/text'), true);
          xhr.withCredentials = true;
          xhr.setRequestHeader('Content-Type', 'text/plain; charset=utf-8');
        } else {
          xhr.open('POST', apiUrl('/upload'), true);
          xhr.withCredentials = true;
          xhr.setRequestHeader('X-File-Name', encodeURIComponent(item.name));
        }

        xhr.upload.onprogress = function (ev) {
          if (!ev.lengthComputable) return;
          var now = Date.now();
          var dt = now - lastTime;
          if (dt >= 300) {
            var inst = ((ev.loaded - lastLoaded) * 1000) / dt;
            smoothBps = smoothBps <= 0 ? inst : (smoothBps * 0.6 + inst * 0.4);
            lastLoaded = ev.loaded;
            lastTime = now;
          }
          var speedText = smoothBps >= 1024 ? (UI.formatSize(Math.round(smoothBps)) + '/s') : '';
          onProgress(ev.loaded, ev.total, speedText);
        };

        xhr.onload = function () {
          activeXhr = null;
          if (xhr.status >= 200 && xhr.status < 300) resolve();
          else reject(new Error('HTTP ' + xhr.status));
        };
        xhr.onerror = function () {
          activeXhr = null;
          reject(new Error('Network error'));
        };
        xhr.onabort = function () {
          activeXhr = null;
          reject(new Error('Aborted'));
        };

        xhr.send(item.isText ? item.text : item.file);
      });
    }

    function sendFiles(peer, items) {
      if (!allowUpload) {
        UI.toast(t('uploadsDisabled'));
        return Promise.resolve(false);
      }
      if (!items || !items.length) return Promise.resolve(false);

      cancelled = false;
      cb.onBusyChange(true);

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

      var idx = 0;
      function next() {
        if (cancelled || idx >= items.length) {
          cb.onBusyChange(false);
          return Promise.resolve(!cancelled);
        }
        var currentIdx = idx++;
        var item = items[currentIdx];
        queue[currentIdx].status = 'active';
        cb.onQueueUpdate(queue);

        return uploadOne(item, function (loaded, total, speedText) {
          queue[currentIdx].done = loaded;
          queue[currentIdx].progress = total > 0 ? loaded / total : 0;
          queue[currentIdx].speedText = speedText;
          cb.onQueueUpdate(queue);
        })
          .then(function () {
            queue[currentIdx].done = item.size;
            queue[currentIdx].progress = 1;
            queue[currentIdx].status = 'done';
            cb.onQueueUpdate(queue);
            UI.recordHistory({
              name: item.name,
              size: item.size,
              direction: 'sent',
              peer: hostName
            });
            return next();
          })
          .catch(function () {
            queue[currentIdx].status = 'failed';
            cb.onQueueUpdate(queue);
            if (cancelled) {
              cb.onBusyChange(false);
              return false;
            }
            return next();
          });
      }

      return next();
    }

    function cancelTransfer() {
      cancelled = true;
      if (activeXhr) {
        try { activeXhr.abort(); } catch (e) {}
        activeXhr = null;
      }
      cb.onBusyChange(false);
    }

    function start() {
      destroyed = false;
      UI.setModeBadge('lan', t('modeLan'), false);
      loadFiles();
    }

    function stop() {
      destroyed = true;
      cancelTransfer();
      stopTimers();
    }

    return {
      mode: 'lan',
      start: start,
      stop: stop,
      submitPin: submitPin,
      requestAccess: requestAccess,
      sendFiles: sendFiles,
      cancelTransfer: cancelTransfer,
      updateDeviceName: function () {}
    };
  }

  global.KShareLanTransport = { create: create };
})(window);

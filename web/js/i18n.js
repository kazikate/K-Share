(function (global) {
  'use strict';

  var isTr = (navigator.language || 'tr').toLowerCase().startsWith('tr');

  var dict = {
    tr: {
      subtitleSend: 'Yakındaki cihazlara gönder',
      subtitleReceive: 'Bu cihaza dosya al',
      searching: 'Cihazlar aranıyor…',
      foundPeers: 'Göndermek için bir cihaza dokun',
      selectFilesHint: 'Dosya seçmek için alttaki + butonuna dokun',
      readyToSend: '{n} öğe hazır · Cihaz seç',
      visibleAs: 'Şu adla görünüyorsun: {name}',
      recvHintLan: 'Telefondan paylaşılan dosyalar aşağıda canlı görünür',
      recvHintP2p: 'Aynı ağdaki veya aynı odadaki cihazlar sana dosya gönderebilir',
      emptyReceived: 'Henüz gelen dosya yok',
      emptyHistory: 'Henüz aktarım geçmişi yok',
      sendTab: 'Gönder',
      receiveTab: 'Al',
      cancel: 'İptal',
      download: 'İndir',
      copy: 'Kopyala',
      copied: 'Kopyalandı',
      openLink: 'Linki Aç',
      sent: 'Gönderildi',
      received: 'Alındı',
      queued: 'Sırada',
      sending: 'Gönderiliyor',
      receiving: 'Alınıyor',
      failed: 'Başarısız',
      pinWrong: 'Hatalı PIN kodu',
      pinLocked: 'Çok fazla deneme. 30 sn sonra tekrar dene.',
      waitTitle: 'Onay Bekleniyor',
      waitHint: 'Karşı cihazdaki K-Share isteğini kabul ettiğinde açılacak.',
      deniedTitle: 'Erişim Reddedildi',
      deniedHint: 'Karşı cihaz bağlantı isteğini reddetti.',
      rateLimitHint: 'Çok sık istek gönderildi. Biraz bekleyip tekrar dene.',
      incomingTitle: '{name} dosya göndermek istiyor',
      incomingMeta: '{count} dosya · {size}',
      codePrefix: 'Kod: {code}',
      promptDeviceName: 'Cihaz adını gir (en fazla 32 karakter):',
      lanHostBadge: 'Ana Cihaz · LAN',
      p2pPeerBadge: 'P2P · Doğrudan',
      modeLan: 'LAN',
      modeP2p: 'P2P',
      roomJoined: 'Odaya bağlandı: {code}',
      clipboardEmpty: 'Panoda metin bulunamadı',
      dropHint: 'Göndermek için bırak',
      themeLight: 'Açık tema',
      themeDark: 'Koyu tema',
      themeAmoled: 'AMOLED siyah',
      uploadsDisabled: 'Karşı cihaz dosya yüklemeyi kapattı',
      noteFilePrefix: 'KShare_Not',
      filesAction: 'Dosyalar',
      folderAction: 'Klasör',
      imagesAction: 'Görseller',
      textAction: 'Metin / Pano'
    },
    en: {
      subtitleSend: 'Send to nearby devices',
      subtitleReceive: 'Receive files on this device',
      searching: 'Searching for devices…',
      foundPeers: 'Tap a device to send',
      selectFilesHint: 'Tap + below to choose files',
      readyToSend: '{n} item(s) ready · Pick a device',
      visibleAs: 'Visible as: {name}',
      recvHintLan: 'Files shared from the host device appear live below',
      recvHintP2p: 'Devices on the same network or room can send you files',
      emptyReceived: 'No received files yet',
      emptyHistory: 'No transfer history yet',
      sendTab: 'Send',
      receiveTab: 'Receive',
      cancel: 'Cancel',
      download: 'Download',
      copy: 'Copy',
      copied: 'Copied',
      openLink: 'Open Link',
      sent: 'Sent',
      received: 'Received',
      queued: 'Queued',
      sending: 'Sending',
      receiving: 'Receiving',
      failed: 'Failed',
      pinWrong: 'Incorrect PIN code',
      pinLocked: 'Too many attempts. Try again in 30s.',
      waitTitle: 'Waiting for Approval',
      waitHint: 'This page will open once the host accepts your request.',
      deniedTitle: 'Access Denied',
      deniedHint: 'The host device declined your connection request.',
      rateLimitHint: 'Too many requests. Please wait a moment and retry.',
      incomingTitle: '{name} wants to send files',
      incomingMeta: '{count} file(s) · {size}',
      codePrefix: 'Code: {code}',
      promptDeviceName: 'Enter device name (max 32 chars):',
      lanHostBadge: 'Host · LAN',
      p2pPeerBadge: 'P2P · Direct',
      modeLan: 'LAN',
      modeP2p: 'P2P',
      roomJoined: 'Joined room: {code}',
      clipboardEmpty: 'Clipboard is empty',
      dropHint: 'Drop files to send',
      themeLight: 'Light theme',
      themeDark: 'Dark theme',
      themeAmoled: 'AMOLED black',
      uploadsDisabled: 'Host disabled file uploads',
      noteFilePrefix: 'KShare_Note',
      filesAction: 'Files',
      folderAction: 'Folder',
      imagesAction: 'Images',
      textAction: 'Text / Clipboard'
    }
  };

  var table = isTr ? dict.tr : dict.en;

  function t(key, vars) {
    var str = table[key] || dict.en[key] || key;
    if (vars) {
      Object.keys(vars).forEach(function (k) {
        str = str.replace(new RegExp('\\{' + k + '\\}', 'g'), String(vars[k]));
      });
    }
    return str;
  }

  function applyStaticLabels() {
    var set = function (id, key) {
      var el = document.getElementById(id);
      if (el) el.textContent = t(key);
    };
    set('stageTitle', 'searching');
    set('stageSub', 'selectFilesHint');
    set('dockFabLabel', 'cancel');
    set('dropOverlayText', 'dropHint');

    var sendSpan = document.querySelector('#tabSendBtn span');
    var recvSpan = document.querySelector('#tabReceiveBtn span');
    if (sendSpan) sendSpan.textContent = t('sendTab');
    if (recvSpan) recvSpan.textContent = t('receiveTab');

    var pills = document.querySelectorAll('#fabMenu .fab-pill');
    var map = {
      files: 'filesAction',
      folder: 'folderAction',
      images: 'imagesAction',
      text: 'textAction'
    };
    pills.forEach(function (p) {
      var k = map[p.getAttribute('data-action')];
      if (k) p.textContent = t(k);
    });
  }

  global.KShareI18n = {
    lang: isTr ? 'tr' : 'en',
    t: t,
    applyStaticLabels: applyStaticLabels
  };
})(window);

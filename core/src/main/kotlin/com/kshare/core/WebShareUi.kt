package com.kshare.core

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val COOKIE_BADGE_PATH: String by lazy { buildCookieBadgePath(lobes = 9, rMax = 48.5, rMin = 41.0) }

private fun buildCookieBadgePath(
    lobes: Int,
    rMax: Double,
    rMin: Double,
): String {
    val cx = 50.0
    val cy = 50.0
    val halfStep = PI / lobes
    val handleMax = rMax * halfStep * 0.44
    val handleMin = rMin * halfStep * 0.44

    fun pt(r: Double, a: Double): Pair<Double, Double> = (cx + r * cos(a)) to (cy + r * sin(a))
    fun tan(a: Double): Pair<Double, Double> = -sin(a) to cos(a)
    fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)

    val sb = StringBuilder()
    for (i in 0 until lobes) {
        val a0 = -PI / 2.0 + i * 2.0 * halfStep
        val a1 = a0 + halfStep
        val a2 = a0 + 2.0 * halfStep

        val (x0, y0) = pt(rMax, a0)
        val (tx0, ty0) = tan(a0)
        val (x1, y1) = pt(rMin, a1)
        val (tx1, ty1) = tan(a1)
        val (x2, y2) = pt(rMax, a2)
        val (tx2, ty2) = tan(a2)

        if (i == 0) {
            sb.append("M ").append(fmt(x0)).append(' ').append(fmt(y0))
        }
        sb.append(" C ")
            .append(fmt(x0 + tx0 * handleMax)).append(' ').append(fmt(y0 + ty0 * handleMax)).append(", ")
            .append(fmt(x1 - tx1 * handleMin)).append(' ').append(fmt(y1 - ty1 * handleMin)).append(", ")
            .append(fmt(x1)).append(' ').append(fmt(y1))
        sb.append(" C ")
            .append(fmt(x1 + tx1 * handleMin)).append(' ').append(fmt(y1 + ty1 * handleMin)).append(", ")
            .append(fmt(x2 - tx2 * handleMax)).append(' ').append(fmt(y2 - ty2 * handleMax)).append(", ")
            .append(fmt(x2)).append(' ').append(fmt(y2))
    }
    sb.append(" Z")
    return sb.toString()
}

internal fun buildWebShareHtml(httpsEnabled: Boolean): String {
    val isTr = Locale.getDefault().language == "tr"
    val lang = if (isTr) "tr" else "en"
    val subtitle = if (httpsEnabled) "Local Wi-Fi · TLS" else "Local Wi-Fi"
    val titleFiles = if (isTr) "Paylaşılan Dosyalar" else "Shared Files"
    val btnZip = if (isTr) "Tümünü ZIP İndir" else "Download All (ZIP)"
    val btnRefresh = if (isTr) "Yenile" else "Refresh"
    val btnDownload = if (isTr) "İndir" else "Download"
    val btnCopy = if (isTr) "Kopyala" else "Copy"
    val btnCopied = if (isTr) "Kopyalandı ✓" else "Copied ✓"
    val btnOpenLink = if (isTr) "Linki Aç" else "Open Link"
    val titleUpload = if (isTr) "Cihaza Gönder" else "Send to Device"
    val dropTitle = if (isTr) "Dosyaları buraya sürükle" else "Drop files anywhere here"
    val dropHint = if (isTr) "veya seç · Ctrl+V ile ekran görüntüsü yapıştırabilirsin" else "or browse · press Ctrl+V to paste screenshots"
    val dropOverlayText = if (isTr) "Göndermek için bırak" else "Drop to send to device"
    val btnChooseFiles = if (isTr) "Dosya Seç" else "Choose Files"
    val textTitle = if (isTr) "Metin / Bağlantı" else "Text / Link"
    val textPlaceholder = if (isTr) "Bağlantı, şifre veya not yaz…" else "Type a link, password, or note…"
    val btnSendText = if (isTr) "Gönder" else "Send"
    val emptyMsg = if (isTr) "Henüz dosya paylaşılmadı. Karşı cihaza buradan dosya veya metin gönderebilirsin." else "No files shared yet. You can send files or text to the device from here."
    val doneMsg = if (isTr) "Cihaza gönderildi (Download/K-Share)" else "Sent to device (Download/K-Share)"
    val uploadErrMsg = if (isTr) "Yükleme tamamlanamadı, tekrar dene." else "Upload failed, please try again."
    val textDoneMsg = if (isTr) "Metin cihaza gönderildi!" else "Text sent to device!"
    val pinTitle = if (isTr) "PIN Gerekli" else "PIN Required"
    val pinHint = if (isTr) "Cihaz ekranındaki 6 haneli PIN kodunu gir" else "Enter the 6-digit PIN shown on the device"
    val pinBtn = if (isTr) "Giriş" else "Unlock"
    val pinWrong = if (isTr) "PIN hatalı, tekrar dene." else "Incorrect PIN, try again."
    val pinLocked = if (isTr) "Çok fazla hatalı deneme. 30 saniye bekle." else "Too many attempts. Wait 30 seconds."
    val waitTitle = if (isTr) "Onay Bekleniyor" else "Waiting for Approval"
    val waitHint = if (isTr) "Karşı cihazdaki K-Share isteğini kabul ettiğinde dosyalar burada açılacak." else "Files will appear here once you accept the request on the device."
    val deniedTitle = if (isTr) "Erişim Reddedildi" else "Access Denied"
    val deniedHint = if (isTr) "Karşı cihaz erişim isteğini reddetti." else "The device declined your access request."
    val rateLimitHint = if (isTr) "Çok fazla istek gönderildi. Bir dakika sonra tekrar dene." else "Too many requests. Please try again in a minute."
    val btnRetryReq = if (isTr) "Tekrar İstek Gönder" else "Request Again"
    val appBannerText = if (isTr) "K-Share uygulaması yüklü mü?" else "Have K-Share installed?"
    val appBannerBtn = if (isTr) "Uygulamada Aç" else "Open in App"
    val themeToggleTitle = if (isTr) "Temayı değiştir" else "Toggle theme"
    val filesCountLabel = if (isTr) "dosya" else "files"
    val fileCountSingle = if (isTr) "dosya" else "file"
    val cookiePath = COOKIE_BADGE_PATH

    return """
<!doctype html>
<html lang="$lang">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#0f0e13">
<title>K-Share Web</title>
<script>
(function() {
  try {
    var saved = localStorage.getItem('kshare_theme');
    var dark = saved ? (saved === 'dark') : window.matchMedia('(prefers-color-scheme: dark)').matches;
    document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
  } catch (e) {
    document.documentElement.setAttribute('data-theme', 'dark');
  }
})();
</script>
<style>
  :root,
  [data-theme="light"] {
    color-scheme: light;
    /* Eşmerkezli (Concentric) Köşe Sistemi: R_iç = R_dış - padding */
    --r-card: 36px;
    --pad-card: 14px;
    --r-inner: calc(var(--r-card) - var(--pad-card)); /* 22px */
    --pad-item: 10px;
    --r-deep: calc(var(--r-inner) - var(--pad-item)); /* 12px */
    --r-mid: 8px;

    --bg: #f7f4fc;
    --surface-low: #f1ecf9;
    --surface: #ffffff;
    --surface-high: #ebe4f5;
    --surface-highest: #e1d8ef;
    --primary: #6750a4;
    --on-primary: #ffffff;
    --primary-container: #eaddff;
    --on-primary-container: #21005d;
    --secondary-container: #e8def8;
    --on-secondary-container: #1d192b;
    --tertiary-container: #ffd8e4;
    --on-tertiary-container: #31111d;
    --error: #b3261e;
    --error-container: #f9dedc;
    --on-error-container: #410e0b;
    --text: #1c1b1f;
    --muted: #5b5665;
    --outline: rgba(103, 80, 164, 0.16);
    --outline-strong: rgba(103, 80, 164, 0.34);
    --shadow: 0 2px 10px rgba(33, 0, 93, 0.05), 0 12px 32px rgba(33, 0, 93, 0.04);
    --scrim: rgba(247, 244, 252, 0.82);
  }

  [data-theme="dark"] {
    color-scheme: dark;
    --bg: #0f0e13;
    --surface-low: #17151e;
    --surface: #1d1a26;
    --surface-high: #272334;
    --surface-highest: #322d42;
    --primary: #d0bcff;
    --on-primary: #381e72;
    --primary-container: #4f378b;
    --on-primary-container: #eaddff;
    --secondary-container: #3a334a;
    --on-secondary-container: #e8def8;
    --tertiary-container: #633b48;
    --on-tertiary-container: #ffd8e4;
    --error: #f2b8b5;
    --error-container: #8c1d18;
    --on-error-container: #f9dedc;
    --text: #ece7f4;
    --muted: #b0a8be;
    --outline: rgba(208, 188, 255, 0.14);
    --outline-strong: rgba(208, 188, 255, 0.34);
    --shadow: 0 4px 18px rgba(0, 0, 0, 0.30);
    --scrim: rgba(15, 14, 19, 0.82);
  }

  * {
    box-sizing: border-box;
    font-family: system-ui, -apple-system, "Segoe UI", Roboto, "Helvetica Neue", sans-serif;
    -webkit-tap-highlight-color: transparent;
  }

  html, body {
    margin: 0;
    padding: 0;
    background: var(--bg);
    color: var(--text);
    min-height: 100vh;
    transition: background-color 220ms ease, color 220ms ease;
  }

  body {
    display: flex;
    justify-content: center;
    padding: 20px 16px 56px;
  }

  .shell {
    width: 100%;
    max-width: 1040px;
    display: flex;
    flex-direction: column;
    gap: 18px;
  }

  /* Üst Bar */
  .topbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 6px 4px;
  }

  .brand-group {
    display: flex;
    align-items: center;
    gap: 13px;
    min-width: 0;
  }

  .brand-badge {
    position: relative;
    width: 48px;
    height: 48px;
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: center;
  }

  .brand-cookie {
    position: absolute;
    inset: 0;
    color: var(--primary-container);
    animation: slowSpin 14s linear infinite;
    will-change: transform;
  }

  .brand-glyph {
    position: relative;
    z-index: 1;
    color: var(--on-primary-container);
  }

  @keyframes slowSpin {
    to { transform: rotate(360deg); }
  }

  .brand-text {
    display: flex;
    flex-direction: column;
    min-width: 0;
  }

  .brand-title {
    font-size: 24px;
    font-weight: 700;
    letter-spacing: -0.5px;
    line-height: 1.1;
  }

  .brand-sub {
    font-size: 12px;
    color: var(--muted);
    margin-top: 2px;
  }

  .topbar-actions {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-shrink: 0;
  }

  .status-pill {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    background: var(--surface);
    border: 1px solid var(--outline);
    color: var(--muted);
    padding: 7px 13px;
    border-radius: 999px;
    font-size: 12px;
    font-weight: 600;
  }

  .status-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: var(--primary);
    box-shadow: 0 0 0 3px var(--primary-container);
  }

  .icon-btn {
    width: 40px;
    height: 40px;
    border-radius: 999px;
    border: 1px solid var(--outline);
    background: var(--surface);
    color: var(--text);
    display: inline-flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
    transition: transform 240ms cubic-bezier(0.34, 1.56, 0.64, 1), background-color 180ms ease, border-radius 220ms ease;
  }

  .icon-btn:hover {
    background: var(--surface-high);
    border-radius: 14px;
  }

  .icon-btn:active {
    transform: scale(0.90);
  }

  [data-theme="dark"] .icon-moon { display: none; }
  [data-theme="light"] .icon-sun { display: none; }

  /* Uygulamada Aç Banner (26px dış - 10px padding = 16px iç buton yarıçapı) */
  .app-banner {
    background: var(--primary-container);
    color: var(--on-primary-container);
    border-radius: 26px;
    padding: 10px 10px 10px 18px;
    display: none;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
  }

  .app-banner span {
    font-size: 13px;
    font-weight: 600;
  }

  /* Ana Grid (Masaüstü 2 Sütun / Mobil 1 Sütun) */
  .workspace {
    display: grid;
    grid-template-columns: minmax(0, 1fr);
    gap: 18px;
    align-items: start;
  }

  .workspace.single-center {
    max-width: 680px;
    width: 100%;
    margin: 0 auto;
  }

  @media (min-width: 860px) {
    body { padding: 32px 28px 64px; }
    .brand-title { font-size: 28px; }
    .workspace.two-col {
      grid-template-columns: minmax(0, 1.25fr) minmax(0, 0.95fr);
      gap: 22px;
    }
    .workspace.two-col .upload-col {
      position: sticky;
      top: 24px;
    }
  }

  /* Merkezdeki PIN / Onay Kartları */
  .gate-wrap {
    width: 100%;
    max-width: 460px;
    margin: 24px auto 0;
  }

  /* M3 Expressive Ana Kartlar */
  .card {
    background: var(--surface);
    border: 1px solid var(--outline);
    border-radius: var(--r-card);
    padding: var(--pad-card);
    box-shadow: var(--shadow);
    display: flex;
    flex-direction: column;
    gap: 12px;
    transition: background-color 220ms ease, border-color 220ms ease;
  }

  .card-hdr {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    flex-wrap: wrap;
    padding: 4px 6px 2px;
  }

  .card-title-group {
    display: flex;
    align-items: center;
    gap: 10px;
    min-width: 0;
  }

  .card-title {
    font-size: 16px;
    font-weight: 700;
    color: var(--text);
    letter-spacing: -0.2px;
  }

  .count-chip {
    background: var(--secondary-container);
    color: var(--on-secondary-container);
    padding: 3px 10px;
    border-radius: 999px;
    font-size: 12px;
    font-weight: 600;
  }

  .card-actions {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  /* M3 Expressive Butonlar */
  .btn {
    background: var(--primary);
    color: var(--on-primary);
    border: none;
    border-radius: 999px;
    padding: 10px 18px;
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    text-decoration: none;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 7px;
    white-space: nowrap;
    transition: transform 260ms cubic-bezier(0.34, 1.56, 0.64, 1), border-radius 220ms ease, filter 160ms ease, background-color 180ms ease;
  }

  .btn:hover {
    filter: brightness(1.06);
    border-radius: 16px;
  }

  .btn:active {
    transform: scale(0.94);
    border-radius: 14px;
  }

  .btn.tonal {
    background: var(--secondary-container);
    color: var(--on-secondary-container);
  }

  .btn.sm {
    padding: 8px 14px;
    font-size: 12px;
  }

  /* Gruplanmış (Segmented) Dosya Listesi - Tam Eşmerkezli */
  .files-list {
    display: flex;
    flex-direction: column;
    gap: 4px;
  }

  .file-item {
    background: var(--surface-low);
    border: 1px solid var(--outline);
    border-radius: var(--r-mid);
    padding: var(--pad-item);
    display: flex;
    flex-direction: column;
    gap: 10px;
    transition: background-color 180ms ease, border-radius 240ms cubic-bezier(0.34, 1.56, 0.64, 1);
  }

  .file-item:first-child {
    border-top-left-radius: var(--r-inner);
    border-top-right-radius: var(--r-inner);
  }

  .file-item:last-child {
    border-bottom-left-radius: var(--r-inner);
    border-bottom-right-radius: var(--r-inner);
  }

  .file-item:hover {
    background: var(--surface-high);
  }

  .file-row {
    display: flex;
    align-items: center;
    gap: 12px;
  }

  .ext-badge {
    width: 42px;
    height: 42px;
    border-radius: var(--r-deep);
    background: var(--primary-container);
    color: var(--on-primary-container);
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 11px;
    font-weight: 800;
    letter-spacing: 0.3px;
    flex-shrink: 0;
  }

  .ext-badge.media {
    background: var(--tertiary-container);
    color: var(--on-tertiary-container);
  }

  .file-meta {
    flex: 1;
    min-width: 0;
  }

  .file-name {
    font-size: 14px;
    font-weight: 600;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    color: var(--text);
  }

  .file-size {
    font-size: 12px;
    color: var(--muted);
    margin-top: 2px;
  }

  /* Medya Önizlemeleri - .file-item içinde 10px padding -> 12px köşe */
  .media-img {
    width: 100%;
    max-height: 360px;
    object-fit: contain;
    border-radius: var(--r-deep);
    background: rgba(0, 0, 0, 0.25);
    cursor: zoom-in;
    display: block;
  }

  .media-vid {
    width: 100%;
    max-height: 360px;
    border-radius: var(--r-deep);
    background: #000;
    display: block;
  }

  .media-aud {
    width: 100%;
    height: 42px;
    border-radius: var(--r-deep);
  }

  .preview-box {
    background: var(--surface);
    border: 1px solid var(--outline);
    border-radius: var(--r-deep);
    padding: 10px 12px;
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  .preview-text {
    font-size: 13px;
    line-height: 1.5;
    white-space: pre-wrap;
    word-break: break-word;
    max-height: 180px;
    overflow-y: auto;
    color: var(--text);
  }

  .preview-actions {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
  }

  /* Boş Durum */
  .empty-box {
    background: var(--surface-low);
    border-radius: var(--r-inner);
    padding: 32px 20px;
    text-align: center;
    color: var(--muted);
    font-size: 13px;
    line-height: 1.5;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 10px;
  }

  .empty-icon {
    width: 52px;
    height: 52px;
    border-radius: 16px;
    background: var(--secondary-container);
    color: var(--on-secondary-container);
    display: flex;
    align-items: center;
    justify-content: center;
  }

  /* Yükleme Alanı - .card içinde 14px padding -> 22px köşe */
  .drop-zone {
    background: var(--surface-low);
    border: 2px dashed var(--outline-strong);
    border-radius: var(--r-inner);
    padding: 26px 18px;
    text-align: center;
    cursor: pointer;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 10px;
    transition: background-color 180ms ease, border-color 180ms ease, transform 240ms cubic-bezier(0.34, 1.56, 0.64, 1);
  }

  .drop-zone:hover,
  .drop-zone.over {
    background: var(--primary-container);
    border-color: var(--primary);
    transform: scale(1.01);
  }

  .drop-zone:hover .drop-sub,
  .drop-zone.over .drop-sub {
    color: var(--on-primary-container);
  }

  .drop-icon {
    width: 48px;
    height: 48px;
    border-radius: 14px;
    background: var(--primary-container);
    color: var(--on-primary-container);
    display: flex;
    align-items: center;
    justify-content: center;
  }

  .drop-title {
    font-size: 15px;
    font-weight: 700;
    color: var(--text);
  }

  .drop-sub {
    font-size: 12px;
    color: var(--muted);
    max-width: 280px;
    line-height: 1.4;
  }

  /* İlerleme Çubuğu - .card içinde 14px padding -> 22px köşe */
  .prog-card {
    background: var(--surface-low);
    border: 1px solid var(--outline);
    border-radius: var(--r-inner);
    padding: 12px 14px;
    display: none;
    flex-direction: column;
    gap: 8px;
  }

  .prog-meta {
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: 8px;
    font-size: 12px;
    font-weight: 600;
  }

  .prog-name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    color: var(--text);
  }

  .prog-stats {
    color: var(--primary);
    white-space: nowrap;
  }

  .prog-track {
    height: 10px;
    background: var(--surface-highest);
    border-radius: 999px;
    overflow: hidden;
  }

  .prog-fill {
    height: 100%;
    width: 0%;
    background: var(--primary);
    border-radius: 999px;
    transition: width 120ms linear;
  }

  /* Metin Gönderme */
  .divider-label {
    font-size: 12px;
    font-weight: 700;
    color: var(--muted);
    padding-left: 6px;
    margin-top: 2px;
  }

  .txt-box {
    display: flex;
    gap: 8px;
    align-items: stretch;
  }

  input[type="text"],
  input[type="tel"] {
    flex: 1;
    min-width: 0;
    background: var(--surface-low);
    border: 1.5px solid var(--outline);
    border-radius: var(--r-inner);
    padding: 11px 16px;
    color: var(--text);
    font-size: 14px;
    outline: none;
    transition: border-color 180ms ease, background-color 180ms ease;
  }

  input:focus {
    border-color: var(--primary);
    background: var(--surface);
  }

  .pin-in {
    text-align: center;
    font-size: 20px !important;
    letter-spacing: 6px;
    font-weight: 700;
  }

  .status-msg {
    font-size: 13px;
    font-weight: 500;
    color: var(--primary);
    min-height: 18px;
    padding-left: 6px;
  }

  .err-msg {
    font-size: 13px;
    font-weight: 500;
    color: var(--error);
    min-height: 18px;
    padding-left: 6px;
  }

  /* Yükleniyor Halkası */
  .spinner {
    width: 40px;
    height: 40px;
    border: 3.5px solid var(--surface-highest);
    border-top-color: var(--primary);
    border-radius: 50%;
    animation: spin 0.85s linear infinite;
    margin: 6px auto;
  }

  @keyframes spin {
    to { transform: rotate(360deg); }
  }

  /* Tam Ekran Sürükle-Bırak Katmanı */
  .drop-overlay {
    position: fixed;
    inset: 0;
    z-index: 900;
    background: var(--scrim);
    backdrop-filter: blur(14px);
    -webkit-backdrop-filter: blur(14px);
    display: none;
    align-items: center;
    justify-content: center;
    padding: 24px;
  }

  .drop-overlay.open {
    display: flex;
  }

  .drop-overlay-inner {
    border: 2.5px dashed var(--primary);
    background: var(--surface);
    border-radius: var(--r-card);
    padding: 40px 32px;
    text-align: center;
    max-width: 420px;
    width: 100%;
    box-shadow: var(--shadow);
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 14px;
  }

  .drop-overlay-title {
    font-size: 20px;
    font-weight: 700;
    color: var(--text);
  }

  /* Lightbox */
  .lightbox {
    position: fixed;
    inset: 0;
    background: rgba(0, 0, 0, 0.90);
    backdrop-filter: blur(10px);
    -webkit-backdrop-filter: blur(10px);
    display: none;
    align-items: center;
    justify-content: center;
    padding: 24px;
    z-index: 999;
    cursor: zoom-out;
  }

  .lightbox.open {
    display: flex;
  }

  .lightbox img {
    max-width: 100%;
    max-height: 100%;
    border-radius: var(--r-inner);
    object-fit: contain;
    box-shadow: 0 12px 48px rgba(0, 0, 0, 0.55);
  }
</style>
</head>
<body>
<div class="shell">
  <header class="topbar">
    <div class="brand-group">
      <div class="brand-badge" aria-hidden="true">
        <svg class="brand-cookie" viewBox="0 0 100 100" width="48" height="48">
          <path fill="currentColor" d="$cookiePath"/>
        </svg>
        <svg class="brand-glyph" viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" stroke-width="3.35" stroke-linecap="round">
          <path d="M 4.56 9.29 A 7.92 7.92 0 0 1 15.96 5.14"/>
          <path d="M 19.44 14.71 A 7.92 7.92 0 0 1 8.04 18.86"/>
          <circle cx="12" cy="12" r="2.35" fill="currentColor" stroke="none"/>
        </svg>
      </div>
      <div class="brand-text">
        <div class="brand-title">K-Share</div>
        <div class="brand-sub">$subtitle</div>
      </div>
    </div>

    <div class="topbar-actions">
      <div class="status-pill">
        <span class="status-dot"></span>
        <span>${if (httpsEnabled) "HTTPS" else "LAN"}</span>
      </div>
      <button class="icon-btn" id="themeToggle" type="button" title="$themeToggleTitle" aria-label="$themeToggleTitle">
        <svg class="icon-sun" viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="12" r="4"/>
          <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/>
        </svg>
        <svg class="icon-moon" viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/>
        </svg>
      </button>
    </div>
  </header>

  <div class="app-banner" id="appBanner">
    <span>$appBannerText</span>
    <a class="btn sm" id="openAppBtn" href="#">$appBannerBtn</a>
  </div>

  <div class="gate-wrap" id="pinCard" style="display:none">
    <div class="card">
      <div class="card-hdr">
        <div class="card-title">$pinTitle</div>
      </div>
      <div style="color:var(--muted);font-size:13px;line-height:1.45;padding:0 6px">$pinHint</div>
      <div class="txt-box">
        <input type="tel" inputmode="numeric" maxlength="6" id="pinInput" class="pin-in" placeholder="••••••" autocomplete="one-time-code">
        <button class="btn" id="pinBtn" type="button">$pinBtn</button>
      </div>
      <div class="err-msg" id="pinErr"></div>
    </div>
  </div>

  <div class="gate-wrap" id="waitCard" style="display:none">
    <div class="card" style="text-align:center;padding:28px 22px">
      <div class="spinner" id="waitSpinner"></div>
      <div style="font-size:18px;font-weight:700" id="waitTitle">$waitTitle</div>
      <div style="color:var(--muted);font-size:13px;line-height:1.5" id="waitHint">$waitHint</div>
      <div style="margin-top:6px">
        <button class="btn" id="retryReqBtn" type="button" style="display:none">$btnRetryReq</button>
      </div>
    </div>
  </div>

  <main class="workspace single-center" id="workspace" style="display:none">
    <section class="card" id="filesCard">
      <div class="card-hdr">
        <div class="card-title-group">
          <span class="card-title">$titleFiles</span>
          <span class="count-chip" id="fileCountChip" style="display:none">0</span>
        </div>
        <div class="card-actions">
          <button class="icon-btn" id="refreshBtn" type="button" title="$btnRefresh" aria-label="$btnRefresh" style="width:36px;height:36px">
            <svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">
              <path d="M21 12a9 9 0 1 1-2.64-6.36L21 8"/>
              <path d="M21 3v5h-5"/>
            </svg>
          </button>
          <a class="btn sm" id="zipBtn" style="display:none" download="K-Share_Files.zip" href="all.zip">$btnZip</a>
        </div>
      </div>
      <div class="files-list" id="filesList"></div>
    </section>

    <aside class="card upload-col" id="uploadCard" style="display:none">
      <div class="card-hdr">
        <div class="card-title">$titleUpload</div>
      </div>
      <div class="drop-zone" id="dropZone" role="button" tabindex="0">
        <div class="drop-icon">
          <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 16V4"/>
            <path d="m7 9 5-5 5 5"/>
            <path d="M4 16v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2"/>
          </svg>
        </div>
        <div class="drop-title">$dropTitle</div>
        <div class="drop-sub">$dropHint</div>
        <span class="btn sm" style="margin-top:4px">$btnChooseFiles</span>
      </div>
      <input type="file" id="fileInput" multiple style="display:none">

      <div class="prog-card" id="progCard">
        <div class="prog-meta">
          <span class="prog-name" id="progName"></span>
          <span class="prog-stats" id="progStats">0%</span>
        </div>
        <div class="prog-track">
          <div class="prog-fill" id="progBar"></div>
        </div>
      </div>

      <div class="divider-label">$textTitle</div>
      <div class="txt-box">
        <input type="text" id="textInput" placeholder="$textPlaceholder">
        <button class="btn" id="sendTextBtn" type="button">$btnSendText</button>
      </div>
      <div class="status-msg" id="statusMsg"></div>
    </aside>
  </main>
</div>

<div class="drop-overlay" id="dropOverlay">
  <div class="drop-overlay-inner">
    <div class="drop-icon" style="width:64px;height:64px;border-radius:20px">
      <svg viewBox="0 0 24 24" width="32" height="32" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">
        <path d="M12 16V4"/>
        <path d="m7 9 5-5 5 5"/>
        <path d="M4 16v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2"/>
      </svg>
    </div>
    <div class="drop-overlay-title">$dropOverlayText</div>
  </div>
</div>

<div class="lightbox" id="lightbox"><img id="lightboxImg" alt=""></div>

<script>
const BASE = location.pathname.endsWith('/') ? location.pathname : (location.pathname + '/');
document.getElementById('zipBtn').href = BASE + 'all.zip';

function applyTheme(theme) {
  document.documentElement.setAttribute('data-theme', theme);
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', theme === 'dark' ? '#0f0e13' : '#f7f4fc');
}
applyTheme(document.documentElement.getAttribute('data-theme') || 'dark');

document.getElementById('themeToggle').onclick = function() {
  const cur = document.documentElement.getAttribute('data-theme') || 'dark';
  const next = cur === 'dark' ? 'light' : 'dark';
  applyTheme(next);
  try { localStorage.setItem('kshare_theme', next); } catch (e) {}
};

if (/Android/i.test(navigator.userAgent)) {
  const params = new URLSearchParams(location.search);
  const cleanUrl = location.origin + location.pathname + location.hash;
  const fallbackUrl = location.origin + location.pathname + '?web=1' + location.hash;
  const intentUrl = 'intent://join?url=' + encodeURIComponent(cleanUrl) +
    '#Intent;scheme=kshare;package=com.kshare.app;S.browser_fallback_url=' + encodeURIComponent(fallbackUrl) + ';end';
  document.getElementById('openAppBtn').href = intentUrl;
  document.getElementById('appBanner').style.display = 'flex';
  if (!params.has('web')) {
    location.replace(intentUrl);
  }
}

const lightbox = document.getElementById('lightbox');
const lightboxImg = document.getElementById('lightboxImg');
function closeLightbox() {
  lightbox.classList.remove('open');
  lightboxImg.src = '';
}
lightbox.onclick = closeLightbox;
document.addEventListener('keydown', function(e) {
  if (e.key === 'Escape' && lightbox.classList.contains('open')) closeLightbox();
});

let pollTimer = null;
let uploadAllowed = false;

function stopPolling() {
  if (pollTimer) { clearInterval(pollTimer); pollTimer = null; }
}

function showWaiting(isDenied, customHint) {
  document.getElementById('pinCard').style.display = 'none';
  document.getElementById('workspace').style.display = 'none';
  document.getElementById('waitCard').style.display = 'block';
  document.getElementById('waitSpinner').style.display = isDenied ? 'none' : 'block';
  document.getElementById('waitTitle').textContent = isDenied ? '$deniedTitle' : '$waitTitle';
  document.getElementById('waitHint').textContent = customHint || (isDenied ? '$deniedHint' : '$waitHint');
  document.getElementById('retryReqBtn').style.display = isDenied ? 'inline-flex' : 'none';
}

async function requestAccessAndPoll() {
  stopPolling();
  showWaiting(false);
  const res = await fetch(BASE + 'api/request-access', { method: 'POST' });
  if (res.status === 401) {
    document.getElementById('waitCard').style.display = 'none';
    document.getElementById('pinCard').style.display = 'block';
    return;
  }
  if (res.status === 429) {
    showWaiting(true, '$rateLimitHint');
    return;
  }
  const data = await res.json();
  if (data.status === 'approved') {
    loadState();
    return;
  }
  pollTimer = setInterval(async function() {
    try {
      const r = await fetch(BASE + 'api/approval-status');
      if (r.status === 401) { stopPolling(); loadState(); return; }
      const st = await r.json();
      if (st.status === 'approved') {
        stopPolling();
        loadState();
      } else if (st.status === 'denied') {
        stopPolling();
        showWaiting(true);
      }
    } catch (e) {}
  }, 1500);
}

document.getElementById('retryReqBtn').onclick = function() {
  requestAccessAndPoll();
};

function copyToClipboard(text, btn) {
  function markDone() {
    const old = btn.textContent;
    btn.textContent = '$btnCopied';
    setTimeout(function() { btn.textContent = old; }, 1600);
  }
  if (navigator.clipboard && window.isSecureContext) {
    navigator.clipboard.writeText(text).then(markDone).catch(function() { fallbackCopy(text, markDone); });
  } else {
    fallbackCopy(text, markDone);
  }
}

function fallbackCopy(text, cb) {
  const ta = document.createElement('textarea');
  ta.value = text;
  ta.style.position = 'fixed';
  ta.style.opacity = '0';
  document.body.appendChild(ta);
  ta.focus();
  ta.select();
  try { document.execCommand('copy'); } catch (e) {}
  document.body.removeChild(ta);
  cb();
}

function fileExtLabel(name) {
  const idx = name.lastIndexOf('.');
  if (idx <= 0 || idx === name.length - 1) return 'FILE';
  return name.slice(idx + 1).slice(0, 4).toUpperCase();
}

function formatSpeed(bps) {
  if (bps >= 1048576) return (bps / 1048576).toFixed(1) + ' MB/s';
  if (bps >= 1024) return Math.round(bps / 1024) + ' KB/s';
  return Math.round(bps) + ' B/s';
}

async function loadState() {
  const res = await fetch(BASE + 'api/files');
  if (res.status === 401) {
    stopPolling();
    document.getElementById('pinCard').style.display = 'block';
    document.getElementById('waitCard').style.display = 'none';
    document.getElementById('workspace').style.display = 'none';
    return;
  }
  if (res.status === 403) {
    const info = await res.json().catch(function() { return {}; });
    if (info.approvalRequired) {
      if (info.status === 'denied') {
        stopPolling();
        showWaiting(true);
      } else {
        requestAccessAndPoll();
      }
      return;
    }
  }
  stopPolling();
  const data = await res.json();
  uploadAllowed = !!data.allowUpload;

  document.getElementById('pinCard').style.display = 'none';
  document.getElementById('waitCard').style.display = 'none';

  const ws = document.getElementById('workspace');
  ws.style.display = 'grid';
  ws.classList.toggle('two-col', uploadAllowed);
  ws.classList.toggle('single-center', !uploadAllowed);
  document.getElementById('uploadCard').style.display = uploadAllowed ? 'flex' : 'none';

  const countChip = document.getElementById('fileCountChip');
  if (data.files.length > 0) {
    countChip.textContent = data.files.length + ' ' + (data.files.length === 1 ? '$fileCountSingle' : '$filesCountLabel');
    countChip.style.display = 'inline-flex';
  } else {
    countChip.style.display = 'none';
  }

  const list = document.getElementById('filesList');
  list.innerHTML = '';
  if (data.files.length === 0) {
    list.innerHTML = '<div class="empty-box"><div class="empty-icon"><svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/></svg></div><div>$emptyMsg</div></div>';
    document.getElementById('zipBtn').style.display = 'none';
  } else {
    document.getElementById('zipBtn').style.display = data.files.length > 1 ? 'inline-flex' : 'none';
    data.files.forEach(function(f) {
      const card = document.createElement('div');
      card.className = 'file-item';

      const row = document.createElement('div');
      row.className = 'file-row';

      const badge = document.createElement('div');
      badge.className = 'ext-badge' + ((f.media === 'image' || f.media === 'video' || f.media === 'audio') ? ' media' : '');
      badge.textContent = fileExtLabel(f.name);
      row.appendChild(badge);

      const meta = document.createElement('div');
      meta.className = 'file-meta';
      const nameEl = document.createElement('div');
      nameEl.className = 'file-name';
      nameEl.textContent = f.name;
      nameEl.title = f.name;
      const sizeEl = document.createElement('div');
      sizeEl.className = 'file-size';
      sizeEl.textContent = f.size;
      meta.appendChild(nameEl);
      meta.appendChild(sizeEl);
      row.appendChild(meta);

      const dlUrl = BASE + 'file/' + f.index + '/' + encodeURIComponent(f.name);
      const rawUrl = BASE + 'raw/' + f.index + '/' + encodeURIComponent(f.name);
      const a = document.createElement('a');
      a.className = 'btn sm';
      a.textContent = '$btnDownload';
      a.href = dlUrl;
      a.setAttribute('download', f.name);
      row.appendChild(a);
      card.appendChild(row);

      if (f.media === 'image') {
        const img = document.createElement('img');
        img.className = 'media-img';
        img.loading = 'lazy';
        img.src = rawUrl;
        img.alt = f.name;
        img.onclick = function() {
          lightboxImg.src = rawUrl;
          lightbox.classList.add('open');
        };
        card.appendChild(img);
      } else if (f.media === 'video') {
        const vid = document.createElement('video');
        vid.className = 'media-vid';
        vid.controls = true;
        vid.playsInline = true;
        vid.preload = 'metadata';
        vid.src = rawUrl;
        card.appendChild(vid);
      } else if (f.media === 'audio') {
        const aud = document.createElement('audio');
        aud.className = 'media-aud';
        aud.controls = true;
        aud.preload = 'metadata';
        aud.src = rawUrl;
        card.appendChild(aud);
      }

      if (f.preview) {
        const box = document.createElement('div');
        box.className = 'preview-box';
        const txt = document.createElement('div');
        txt.className = 'preview-text';
        txt.textContent = f.preview;
        box.appendChild(txt);

        const acts = document.createElement('div');
        acts.className = 'preview-actions';
        const copyBtn = document.createElement('button');
        copyBtn.type = 'button';
        copyBtn.className = 'btn sm tonal';
        copyBtn.textContent = '$btnCopy';
        copyBtn.onclick = function() { copyToClipboard(f.preview, copyBtn); };
        acts.appendChild(copyBtn);

        const m = f.preview.match(/https?:\/\/[^\s]+/i);
        if (m) {
          const linkBtn = document.createElement('a');
          linkBtn.className = 'btn sm tonal';
          linkBtn.textContent = '$btnOpenLink';
          linkBtn.href = m[0];
          linkBtn.target = '_blank';
          linkBtn.rel = 'noopener noreferrer';
          acts.appendChild(linkBtn);
        }
        box.appendChild(acts);
        card.appendChild(box);
      }

      list.appendChild(card);
    });
  }
}

document.getElementById('refreshBtn').onclick = function() {
  loadState();
};

document.getElementById('pinBtn').onclick = async function() {
  const pin = document.getElementById('pinInput').value.trim();
  const res = await fetch(BASE + 'api/auth', { method: 'POST', body: pin });
  if (res.ok) {
    document.getElementById('pinErr').textContent = '';
    loadState();
  } else if (res.status === 429) {
    document.getElementById('pinErr').textContent = '$pinLocked';
  } else {
    document.getElementById('pinErr').textContent = '$pinWrong';
  }
};

document.getElementById('pinInput').onkeydown = function(e) {
  if (e.key === 'Enter') document.getElementById('pinBtn').click();
};

const dropZone = document.getElementById('dropZone');
const dropOverlay = document.getElementById('dropOverlay');
const fileInput = document.getElementById('fileInput');
const progCard = document.getElementById('progCard');
const progName = document.getElementById('progName');
const progStats = document.getElementById('progStats');
const progBar = document.getElementById('progBar');
const statusMsg = document.getElementById('statusMsg');

dropZone.onclick = function() { fileInput.click(); };
dropZone.onkeydown = function(e) {
  if (e.key === 'Enter' || e.key === ' ') {
    e.preventDefault();
    fileInput.click();
  }
};
dropZone.ondragover = function(e) { e.preventDefault(); dropZone.classList.add('over'); };
dropZone.ondragleave = function() { dropZone.classList.remove('over'); };
dropZone.ondrop = function(e) {
  e.preventDefault();
  dropZone.classList.remove('over');
  if (uploadAllowed && e.dataTransfer.files.length) uploadFiles(e.dataTransfer.files);
};

let dragDepth = 0;
window.addEventListener('dragenter', function(e) {
  if (!uploadAllowed) return;
  if (e.dataTransfer && Array.from(e.dataTransfer.types || []).indexOf('Files') >= 0) {
    e.preventDefault();
    dragDepth++;
    dropOverlay.classList.add('open');
  }
});
window.addEventListener('dragover', function(e) {
  if (!uploadAllowed) return;
  if (dropOverlay.classList.contains('open')) e.preventDefault();
});
window.addEventListener('dragleave', function() {
  if (!uploadAllowed) return;
  dragDepth = Math.max(0, dragDepth - 1);
  if (dragDepth === 0) dropOverlay.classList.remove('open');
});
window.addEventListener('drop', function(e) {
  if (!uploadAllowed) return;
  e.preventDefault();
  dragDepth = 0;
  dropOverlay.classList.remove('open');
  dropZone.classList.remove('over');
  if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files.length) {
    uploadFiles(e.dataTransfer.files);
  }
});

window.addEventListener('paste', function(e) {
  if (!uploadAllowed) return;
  const tag = (document.activeElement && document.activeElement.tagName || '').toLowerCase();
  if (tag === 'input' || tag === 'textarea') return;
  const items = e.clipboardData && e.clipboardData.files;
  if (items && items.length > 0) {
    e.preventDefault();
    uploadFiles(items);
  }
});

fileInput.onchange = function() {
  if (fileInput.files.length) uploadFiles(fileInput.files);
  fileInput.value = '';
};

async function uploadFiles(files) {
  progCard.style.display = 'flex';
  statusMsg.textContent = '';
  let allOk = true;
  for (let i = 0; i < files.length; i++) {
    const file = files[i];
    progName.textContent = file.name + (files.length > 1 ? ' (' + (i + 1) + '/' + files.length + ')' : '');
    progStats.textContent = '0%';
    progBar.style.width = '0%';
    const ok = await uploadSingle(file);
    if (!ok) allOk = false;
  }
  progCard.style.display = 'none';
  progBar.style.width = '0%';
  statusMsg.textContent = allOk ? '$doneMsg' : '$uploadErrMsg';
  statusMsg.style.color = allOk ? 'var(--primary)' : 'var(--error)';
}

function uploadSingle(file) {
  return new Promise(function(resolve) {
    const xhr = new XMLHttpRequest();
    const startTs = Date.now();
    xhr.open('POST', BASE + 'upload?name=' + encodeURIComponent(file.name || ('pasted_' + startTs + '.png')));
    xhr.setRequestHeader('X-File-Name', encodeURIComponent(file.name || ('pasted_' + startTs + '.png')));
    xhr.upload.onprogress = function(e) {
      if (e.lengthComputable && e.total > 0) {
        const pct = Math.round((e.loaded / e.total) * 100);
        const elapsed = Math.max(0.2, (Date.now() - startTs) / 1000);
        const speed = formatSpeed(e.loaded / elapsed);
        progBar.style.width = pct + '%';
        progStats.textContent = pct + '% · ' + speed;
      }
    };
    xhr.onload = function() { resolve(xhr.status >= 200 && xhr.status < 300); };
    xhr.onerror = function() { resolve(false); };
    xhr.send(file);
  });
}

document.getElementById('sendTextBtn').onclick = async function() {
  const input = document.getElementById('textInput');
  const val = input.value.trim();
  if (!val) return;
  const res = await fetch(BASE + 'text', { method: 'POST', body: val });
  if (res.ok) {
    input.value = '';
    statusMsg.textContent = '$textDoneMsg';
    statusMsg.style.color = 'var(--primary)';
  } else {
    statusMsg.textContent = '$uploadErrMsg';
    statusMsg.style.color = 'var(--error)';
  }
};

document.getElementById('textInput').onkeydown = function(e) {
  if (e.key === 'Enter') document.getElementById('sendTextBtn').click();
};

loadState();
</script>
</body>
</html>
    """.trimIndent()
}

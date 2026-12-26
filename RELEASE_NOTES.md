## 🌱 K-Share v3.0.1 — FOSS Build & F-Droid Readiness

K-Share v3.0.1 introduces a dedicated **100% FOSS** build alongside the standard release, preparing K-Share for F-Droid and de-Googled Android devices while keeping the standard and Wear OS builds unchanged.

---

### 🔓 New: 100% FOSS Variant (`com.kshare.app.foss`)
* **Zero Proprietary Dependencies:** Built completely without Google Play Services (`play-services-nearby` / `play-services-wearable`), running purely on encrypted LAN (mDNS/UDP + ECDH/AES) and Web/QR sharing.
* **Side-by-Side Install:** Uses a separate package ID (`com.kshare.app.foss`) and appears as **K-Share (FOSS)** in the launcher and About screen, allowing installation alongside the standard build.
* **F-Droid Compliance:** Automatic update checks are opt-in (disabled by default) in the FOSS variant, while manual Wear OS APK download and Wi-Fi transfer remain available in the Updates sheet.

---

### 📦 Downloads
* **Android (Phones, Tablets & Android TV / Google TV — Standard):** `K-Share-3.0.1.apk`
* **Android (Phones, Tablets & Android TV / Google TV — 100% FOSS):** `K-Share-foss-3.0.1.apk`
* **Wear OS Watch:** `K-Share-watch-3.0.1.apk`
* **Checksums:** `SHA256SUMS.txt`

> **Note on Google Play Protect:** Because K-Share is distributed outside Google Play and uses local file access and package-installer permissions, Play Protect may show an "Unrecognized app" or scan prompt on first install. You can safely choose **Scan app** or **More details → Install anyway**.

# K-Share v2.5.0 — LAN Discovery, Resumable Transfers & Watch QR Share

**v2.5.0** is the biggest architectural and performance update since v2.0. It introduces direct **LAN Discovery** (mDNS + UDP Broadcast), **V3E resumable transfers with Pause/Resume**, **Web / QR Share on Wear OS**, a built-in **QR scanner with smart app/browser routing**, **Transfer Statistics**, and **R8 + Baseline Profile** optimizations for significantly smaller APKs and faster startup.

> [!WARNING]
> **Security Advisory for `v2.0.x` and Earlier**
> If you are upgrading from `v2.0.x` or below, a clean install may be required due to the cryptographic identity and signature verification architecture introduced in `v2.1.0`.

---

## ⚡ Transfer Engine & Networking

* **Direct LAN Discovery (`mDNS` + `UDP Broadcast`):** Devices on the same Wi-Fi network now discover each other directly over LAN using mDNS/DNS-SD with an automatic UDP Broadcast fallback for routers that block multicast, paired with an **ECDH-encrypted LAN control channel**.
* **V3E Protocol — Pause & Resume:** Active transfers can now be paused and resumed on demand. Interrupted transfers are tracked by `ResumeStore` using session fingerprints so large files pick up where they left off instead of restarting from scratch.
* **Faster Local Throughput:** Increased the default encrypted transfer chunk size to **256 KB** (`TransferCrypto`) for noticeably higher sustained Wi-Fi speeds.
* **Smarter Radio & Connection Recovery:** Added generation-based advertising/discovery, automatic retry logic on Bluetooth/Wi-Fi radio errors, Wi-Fi multicast locking, and cleaner socket/session teardown (`savingCount` & deferred disconnect handling).

---

## 🌐 Smart QR & Wear OS Web Share

* **Web / QR Share on Wear OS:** Moved `LocalWebServer` into `:core` so your **watch can now host local Web / QR sessions directly** via the new `WearQrScreen` and QR FAB, complete with Wi-Fi keep-alive.
* **Built-In QR Scanner & Smart Routing:** Phone now includes a native **CameraX QR scanner** and `JoinQrSession` intent handling—scanning a K-Share QR code opens natively in the app when installed, or falls back seamlessly to the browser.
* **Redesigned Material 3 Expressive Web UI:** Extracted and rebuilt the local browser interface (`WebShareUi`) with expressive cookie-badge branding, cleaner layouts, and improved `WebShareSheet` animations and SHA-256 fingerprint presentation.

---

## 📊 Transfer Statistics & Phone UI Polish

* **Transfer Statistics (Optional):** Enable in Settings to track total data volume, transfer counts, live speed, ETA, and success charts (`TransferStats`).
* **Expressive Home & Navigation Polish:**
  * Added **Pull-to-Refresh** on the home screen.
  * Rebuilt `HomeBottomDock` with expressive spring/motion animations and modularized home UI components (`TransferListUi`, `HomeSheets`, `HomeGlyphs`).
  * Upgraded top/bottom edge transitions with progressive frosted glass blur (`Fades.kt`) and smoother `SheetScrollFadeBox` easing.
  * Reorganized **Settings** into 5 clear groups (*Appearance, Transfer & Performance, Security & Web Sharing, Device Identity, Updates & About*).

---

## 🚀 Performance, APK Size & Fixes

* **R8 Minification & Resource Shrinking:** Enabled code and resource shrinking with tailored ProGuard rules on both Phone and Watch release builds, drastically reducing APK size.
* **Baseline Profiles (`baseline-prof.txt`):** Added Profile Installer and baseline profiles to both `:phone` and `:wear` for faster cold starts and smoother scrolling right after install.
* **Faster Startup:** Lazy-initialized `KShareEngine`, `LocalWebServer`, and cached `DeviceIdentity` key lookups; moved shortcut registration and Wear version sync to background threads.
* **Watch Updater & State Fixes:** `WearVersionSync` now publishes sanitized watch device names alongside version info (fixing garbled names in the Dual-Card Updater), and Wear OS transfer completion states are handled more reliably.
* **CI Improvements:** Updated build workflows to upload Phone and Watch APKs separately.

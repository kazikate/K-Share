## 🎉 K-Share v3.0.0 — Android TV, Expressive UI & Wear OS Upgrades

K-Share v3.0.0 introduces a dedicated **Android TV / Google TV** experience built right into the main Android app — **one single APK** now works seamlessly across Android phones, tablets, and Android TV / Google TV devices.

---

### 📺 New: Dedicated Android TV / Google TV Interface (Single Unified APK)
* **One APK for Phone & TV:** No separate TV build required — install `K-Share-3.0.0.apk` on Android TV or Google TV and K-Share automatically launches its native TV interface with a dedicated TV launcher banner.
* **Native D-Pad Experience:** Material 3 Expressive TV layout with collapsible navigation rail, dynamic device grid, animated connecting stage with pairing code, and per-item transfer queue controls (pause/resume & per-file cancel).
* **Built-in TV File Explorer:** Browse K-Share, Downloads, and internal storage with sorting (Name / Date / Size), filtering (All / Media / APK), batch selection, and direct APK installation.
* **Built-in TV Media Viewer & System-Wide "Open With" (TV-Only):** Full-screen photo viewer with **rotate-to-fit** and zoom, plus a video player with frame-preview seeking and playback speed controls. On Android TV, K-Share also registers **K-Share Media** in the system **"Open with"** menu for images and videos from any third-party file manager (automatically disabled on phones).
* **TV Web QR, Stats & Auto-Updates:** Host a local HTTP/HTTPS Web QR server directly from your TV, inspect transfer stats, and receive D-pad-friendly in-app update prompts.


### ⌚ Wear OS Improvements
* **Unified Send Flow:** Tapping **Send** now opens the watch file browser directly in selection mode with responsive, round-screen-safe **Select All** and **Send** M3 Expressive action buttons.
* **Large APK Installation Fix:** Resolved stalls when installing larger APKs (10–60 MB+) on Wear OS by keeping the screen awake during installation, launching confirmation prompts from the active activity context, and tracking real-time `PackageInstaller.SessionCallback` progress.

### 📱 Android, Core & Installer Upgrades
* **Redesigned Expressive Device Badges:** Unified Material 3 Expressive vector glyphs for **Phone**, **Wear OS Watch**, and **Smart TV** across all screens.
* **First-Use Hint:** Added a clean, one-time **"Tap the device to send"** hint on the discovery stage (thanks to community feedback on r/WearOS!).
* **In-App Updater & Package Installer:** Added automatic 24-hour update checks on Phone & TV and upgraded `ApkBundleInstaller` (`.apk`, `.apks`, `.xapk`, `.apkm`) for smoother installs.

---

### 📦 Downloads
* **Android (Phones, Tablets & Android TV / Google TV — Single APK):** `K-Share-3.0.0.apk`
* **Wear OS Watch:** `K-Share-watch-3.0.0.apk`
* **Checksums:** `SHA256SUMS.txt`

> **Note on Google Play Protect:** Because K-Share is distributed outside Google Play and uses local file access and package-installer permissions, Play Protect may show an "Unrecognized app" or scan prompt on first install. You can safely choose **Scan app** or **More details → Install anyway**.

## 🎉 K-Share v3.0.0 — Android TV, Expressive UI & Wear OS Upgrades

K-Share v3.0.0 brings a dedicated **Android TV / Google TV** experience, a revamped **Wear OS** file-sending flow, and major **APK / Bundle installer** and **in-app updater** improvements.

---

### 📺 New: Dedicated Android TV / Google TV Interface
* **Native D-Pad Experience:** Material 3 Expressive TV layout with collapsible navigation rail, dynamic device grid, animated connecting stage with pairing code, and per-item transfer queue controls (pause/resume & per-file cancel).
* **Built-in TV File Explorer:** Browse K-Share, Downloads, and internal storage with sorting (Name / Date / Size), filtering (All / Media / APK), batch selection, and direct APK installation.
* **Built-in TV Media Viewer:** Full-screen photo viewer with **rotate-to-fit** and zoom, plus a video player with frame-preview seeking and playback speed controls.
* **TV Web QR & Stats:** Host a local HTTP/HTTPS Web QR server directly from your TV, inspect transfer statistics, and manage settings with full remote control support.
* **TV Launcher Banner:** Added native Android TV home screen banner and TV preview mode toggle.

### ⌚ Wear OS Improvements
* **Unified Send Flow:** Tapping **Send** now opens the watch file browser directly in selection mode with responsive, round-screen-safe **Select All** and **Send** M3 Expressive action buttons.
* **Large APK Installation Fix:** Resolved stalls when installing larger APKs (10–60 MB+) on Wear OS by keeping the screen awake during installation, launching confirmation prompts from the active activity context, and tracking real-time `PackageInstaller.SessionCallback` progress.

### 📱 Android, Core & Installer Upgrades
* **Redesigned Expressive Device Badges:** Unified Material 3 Expressive vector glyphs for **Phone**, **Wear OS Watch**, and **Smart TV** across all screens.
* **First-Use Hint:** Added a clean, one-time **"Tap the device to send"** hint on the discovery stage (thanks to community feedback on r/WearOS!).
* **In-App Updater & Package Installer:** Major upgrades to `AppUpdater` and `ApkBundleInstaller` (`.apk`, `.apks`, `.xapk`, `.apkm`) for smoother updates and package installs.

---

### 📦 Downloads
* **Android (Phone & TV):** `K-Share-3.0.0.apk`
* **Wear OS Watch:** `K-Share-watch-3.0.0.apk`

> **Note on Google Play Protect:** Because K-Share is distributed outside Google Play and uses local file access and package-installer permissions, Play Protect may show an "Unrecognized app" or scan prompt on first install. You can safely choose **Scan app** or **More details → Install anyway**.

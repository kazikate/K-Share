# K-Share v2.0.0

> **The biggest K-Share release yet** — featuring a rebuilt parallel TCP engine, a zero-dependency Web/QR server with in-browser media playback, a system-wide APK/XAPK package installer, an AMOLED text viewer, live Wear OS version sync, and a complete Material 3 Expressive overhaul.

---

## 🚀 Highlights & New Features

### ⚡ Transfer Engine & Live Queue
* **Adaptive Parallel TCP (V2):** Multi-file Wi-Fi transfers between phones now stream across up to **3 parallel TCP connections** (automatically adjusting to **2 streams** for 100 MB+ files to prevent storage bottlenecks). Automatically falls back to single-stream on Wear OS / Bluetooth and remains backward-compatible with V1 devices.
* **Live Transfer Queue & Per-Item Cancellation:** Track every queued, active, and completed file in real time while sending. Cancel any individual file mid-transfer via a direct in-stream TCP cancel signal without interrupting the rest of the batch.
* **Background Service & Android 16 Live Updates:** Dedicated foreground transfer service with live speed, percentage, progress bar, one-tap notification cancel, and Android 16 Now Bar / Live Updates support.
* **Trusted Devices:** Toggle *"Trust this device"* on incoming transfer prompts to auto-accept future transfers without confirmation, with full management in Settings.
* **Transfer History:** Stores your last 60 completed transfers (sent, received, and Web uploads) with drag-to-select, batch delete, one-tap resend, and direct open/install.

### 🌐 Web / QR Share (Zero-Dependency Local Server)
* **Cross-Platform Browser Sharing:** Share files and text bidirectionally with any PC, iPhone, or browser on the same Wi-Fi via a styled QR code, complete with **Download All (ZIP)**, live download status, and a 10-minute auto-shutdown timer.
* **In-Browser Media Preview & Streaming:** Full `HEAD` and `Range (206)` support lets browsers preview photos (with fullscreen lightbox), stream and seek video/audio without downloading, and read/copy shared text notes.
* **Security Controls:** Optional **4-digit PIN protection** and **One-Time Share** mode (automatically shuts down the server after the first completed download).

### 📦 System-Wide Package Installer & App Sharing
* **K-Share Package Installer:** Native M3 Expressive bottom sheet installer supporting `.apk`, `.apks`, `.xapk`, and `.apkm` bundles with Downgrade and Legacy API warning badges.
* **Multiple Installer Backends:** Choose between **Default**, **System**, **K-Share**, **Root (`su`)**, **Shizuku** (silent install + `-r -d` downgrade support), **Dhizuku**, and **InstallerX Revived**.
* **System-Wide "Open With" (Phone & Watch):** Open `.apk` / `.xapk` / `.apks` / `.apkm` files from any file manager or browser directly in K-Share's translucent installer sheet without launching the main app.
* **Installed App Picker:** Browse installed apps in a searchable 3-column grid with drag-to-select and automatic `.apks` bundling for Split APK apps.

### 📝 Text / Clipboard Sharing & AMOLED Text Viewer
* **Quick Text & Clipboard Sharing:** Compose notes or paste from clipboard to send as `.txt`, or use *Share → K-Share* from other apps. Received notes display inline previews with **Read**, **Copy**, and **Open Link** actions.
* **AMOLED Text Viewer (Phone & Watch):** Pure `#000000` viewer with pinch-to-zoom, text selection, Copy All, Open Link, and system-wide *"Open with"* support for `.txt`, `.log`, `.json`, `.md`, and `.xml`.

### 📂 Overhauled File Manager & Maintenance
* **Modern File Manager:** Drag-to-select with edge auto-scroll, automatic ZIP archiving when sending folders, built-in Zip-Slip-safe **Extract here (ZIP)**, file-type filters, persistent sort preferences, and an external app picker sheet.
* **EXIF Orientation Fix:** Image thumbnails now decode with proper EXIF rotation via `ImageDecoder` (+ `ExifInterface` fallback), fixing sideways portrait photos.
* **Cache Manager:** View cache size and clear temporary files in one tap from Settings, plus automatic 24-hour startup cleanup.

### ⌚ Wear OS & Dual-Card Updater
* **Live Watch Version Sync:** Uses the Wearable Data Layer API so the phone checks your connected watch's exact installed K-Share version in real time.
* **Dual-Card GitHub Updater:** Check and update **K-Share Phone** and **K-Share Watch** separately from Settings; download the Watch APK and hand it straight to the Send screen in one tap.
* **Send Notes from Watch:** Write or dictate notes directly on Wear OS and send them to your phone as `.txt`.

### 🎨 Material 3 Expressive & Quick Access
* **Quick Settings Tile & Launcher Shortcuts:** Start receiving from your Quick Settings panel, or long-press the K-Share icon for **Send**, **Receive**, and **QR Share** shortcuts.
* **Visual Polish:** Real frosted glass (`Haze`) bars, dithered 16-step `SmoothVerticalScrim` (zero AMOLED banding), soft scroll edge fades (`SheetScrollFadeBox`) across Home and all scrollable sheets, `HorizontalFloatingToolbar`, morphing `ExtendedActionFab` + FAB Menu, `PredictiveBackHandler`, `Cookie9Sided` empty state cards, and `CONFIRM`/`REJECT` haptics.

---

> [!IMPORTANT]
> **Upgrading on Wear OS:** The watch app's package ID has been unified to `com.kshare.app` to enable live Wearable Data Layer version sync with the phone app. If you are upgrading from `v1.6.0` or earlier on your watch, uninstall the previous watch build first before installing `v2.0.0`.

---

**Full Changelog:** https://github.com/kazikate/K-Share/compare/v1.6.0...v2.0.0

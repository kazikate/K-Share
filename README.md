<div align="center">

<img src="docs/icon.png" alt="K-Share Logo" width="100" />

# K-Share

**Fast, offline, encrypted file transfer between Android phones, Android TV, Wear OS watches, and any browser.**

[![Latest Release](https://img.shields.io/github/v/release/kazikate/K-Share?style=for-the-badge&logo=github&label=Release&color=7c5cff)](https://github.com/kazikate/K-Share/releases/latest)
[![License](https://img.shields.io/badge/License-GPLv3-7c5cff?style=for-the-badge)](LICENSE)
![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Android TV](https://img.shields.io/badge/Android%20TV-10%2B-00ACC1?style=for-the-badge&logo=android&logoColor=white)
![Wear OS](https://img.shields.io/badge/Wear%20OS-3%2B-4285F4?style=for-the-badge&logo=wearos&logoColor=white)

[Download](https://github.com/kazikate/K-Share/releases/latest) •
[Screenshots](#screenshots) •
[Features](#features) •
[Installation](#installation) •
[Usage](#usage) •
[Developers](#developers)

</div>

---

> [!WARNING]
> **Security Advisory for Earlier Versions (`v2.0.x` and below)**
> Versions prior to **`v2.1.0`** lacked end-to-end encrypted local Wi-Fi transfers, cryptographic trusted device authentication, web share access approval, and mandatory update integrity checks. All users are strongly advised to update to **`v3.0.0`** or later.
>
> *Note: Due to the new security and signature verification architecture, a clean install may be required when upgrading from `v2.0.x` or earlier.*

---

**K-Share** is the shortest path to sending files, apps, and notes between your devices—whether **phone-to-phone**, **phone-to-watch**, **phone/watch-to-Android TV**, or **to any PC & iPhone** over a local QR web server. Open the app, pick your device, and send. No cloud, no accounts, no internet required—files stream directly over your local network.

Built with **Material 3 Expressive**, **one unified Android APK** adapts natively to phones, tablets, and **Android TV / Google TV** (complete with D-pad navigation, TV File Explorer, Media Viewer, and a native TV launcher banner), paired with a round-screen Wear OS layout, expressive action buttons, custom Material splash branding, and Ambient (AOD) support on your watch.

---

<a id="screenshots"></a>
## 📸 Screenshots

### 📱 Phone

<div align="center">
  <img src="docs/phone-home.png" width="23%" alt="Phone Home" />
  <img src="docs/phone-fab-menu.png" width="23%" alt="Quick Share Menu" />
  <img src="docs/phone-transfer.png" width="23%" alt="Live Transfer Queue" />
  <img src="docs/phone-web-qr.png" width="23%" alt="Web / QR Share" />
</div>
<br>
<div align="center">
  <img src="docs/phone-installer.png" width="23%" alt="File Manager & Package Installer" />
  <img src="docs/phone-apps.png" width="23%" alt="Share Apps" />
  <img src="docs/phone-history.png" width="23%" alt="Transfer History" />
  <img src="docs/phone-updater.png" width="23%" alt="Dual-Card Updater" />
</div>

### 📺 Android TV

<div align="center">
  <img src="docs/tv-send.png" width="48%" alt="TV Send" />
  <img src="docs/tv-receive.png" width="48%" alt="TV Receive" />
</div>
<br>
<div align="center">
  <img src="docs/tv-files.png" width="48%" alt="TV File Explorer" />
  <img src="docs/tv-stats.png" width="48%" alt="TV Transfer Statistics" />
</div>
<br>
<div align="center">
  <img src="docs/tv-settings.png" width="48%" alt="TV Settings" />
  <img src="docs/tv-web-qr.png" width="48%" alt="TV Web / QR Share" />
</div>

### ⌚ Wear OS

<div align="center">
  <img src="docs/watch-home.png" width="24%" alt="Watch Home" />
  <img src="docs/watch-receive.png" width="24%" alt="Watch Visible" />
  <img src="docs/watch-transfer.png" width="24%" alt="Watch Transfer" />
</div>
<br>
<div align="center">
  <img src="docs/watch-installer.png" width="24%" alt="Watch Package Installer" />
  <img src="docs/watch-files.png" width="24%" alt="Watch Files" />
  <img src="docs/watch-note.png" width="24%" alt="Watch Send Note" />
</div>

---

<a id="features"></a>
## ✨ Features

### ⚡ Encrypted Parallel Transfer (V3E), Pause/Resume & KSL2 LAN Handshake
* **• Encrypted Parallel TCP (V3E):** Multi-file Wi-Fi transfers between phones and TVs stream across up to **3 parallel TCP connections** (automatically adjusting to **2 streams** for 100 MB+ files) using **AES-256-GCM** encrypted chunks (per-session random keys, strict salt & truncated-frame validation) and per-chunk + full-file **SHA-256** verification. Falls back automatically to single-stream on Wear OS / Bluetooth.
* **• KSL2 Mutually Authenticated LAN Discovery:** Discovers devices directly over local Wi-Fi via **mDNS/DNS-SD + UDP Broadcast** (for routers that block multicast). Both sender and receiver authenticate over the **`KSL2`** handshake by signing a length-prefixed **SHA-256 transcript** binding ephemeral **ECDH (P-256)** keys, device IDs, and nonces, deriving a **6-digit verification code** and session key. Legacy `KSL1` downgrade attempts are rejected on LAN, with automatic Google Nearby Connections fallback for older builds or cross-network transfers.
* **• Pause & Resume (`ResumeStore`):** Pause and resume active transfers on demand. Interrupted transfers are tracked with session fingerprints and chunk-aligned checkpoints so large files pick up where they left off instead of restarting from scratch.
* **• Cryptographic Trusted Devices & Two-Way Verification:** Trusted devices use `AndroidKeyStore`-backed **EC (P-256)** public key pinning and mutual transcript / challenge-response verification on every connection. Initial pairing displays the verification code on both sender and receiver (Phone, TV & Wear OS).
* **• Protocol & Header Safety (`TransferProtocol`):** Incoming file headers are validated before writing to disk—enforcing a **2,000-file session cap**, **64 GB per-file limit**, **255-character filename limit**, and path traversal sanitization.
* **• Live Queue, Speed/ETA & Per-Item Cancellation:** Track every queued, active, and completed file in real time with live speed and ETA, pause/resume, or cancel any individual file mid-transfer via a direct in-stream TCP cancel signal without interrupting the rest of the batch.
* **• Background Service & Live Updates:** Foreground transfer service with live speed, percentage, notification cancel, and **Android 16 Now Bar / Live Updates** support.
* **• Atomic Saves & Safety:** Incomplete or canceled transfers are automatically cleaned up—no corrupted partial files left behind.

### 📺 Dedicated Android TV / Google TV Interface (Single Unified APK)
* **• One APK for Phone, Tablet & TV:** No separate TV build required—install `K-Share-<version>.apk` on Android TV or Google TV and K-Share automatically launches its dedicated TV UI with a native TV launcher banner (`tv_banner.xml`).
* **• Native D-Pad Material 3 Expressive UI:** Collapsible navigation rail, dynamic device grid with Expressive device badges (**Phone**, **Watch**, and **Smart TV**), animated connecting stage with pairing code, and per-item transfer queue controls (pause/resume & per-file cancel).
* **• Built-In TV File Explorer (`TvFileExplorer`):** Browse `Download/K-Share`, Downloads, and internal storage with sorting (Name / Date / Size), filtering (All / Media / APK), batch selection, and direct APK installation.
* **• Built-In TV Media Viewer & System-Wide "Open With" (`TvMediaViewer`):** Full-screen photo viewer with **rotate-to-fit** and zoom, plus a video player with frame-preview seeking and playback speed controls (`0.5x`–`2x`). On Android TV, K-Share also registers **K-Share Media** in the system **"Open with"** menu so you can open photos and videos from any third-party TV file manager directly in K-Share *(automatically disabled on phones)*.
* **• TV Web QR, Stats & Auto-Updates:** Host a local HTTP/HTTPS Web QR server directly from your TV, inspect transfer statistics, and receive D-pad-friendly in-app update prompts.

### 🌐 Web / QR Share (Phone, Android TV & Wear OS)
* **• Cross-Platform Browser Sharing:** Host a zero-dependency local web server from **your Phone, Android TV, or Wear OS Watch** to share files and text bidirectionally with any PC, iPhone, or browser on the same Wi-Fi, including **Download All (ZIP)** and a 10-minute auto-shutdown timer.
* **• Built-In QR Scanner & Native Session Client:** Scan any K-Share QR code directly inside the phone app (**CameraX**) or with your system camera—automatically opens in K-Share's native QR session client (`QrSessionUi` / `QrSessionClient`) with TLS fingerprint pinning when installed, or falls back seamlessly to the browser.
* **• Access Approval Gate (`LocalWebSecurity`):** Incoming browser sessions send an approval request showing the client's device/browser and IP to your device before exposing files (can be toggled off for direct access), backed by per-IP rate limiting (`HTTP 429`), bounded TTL records, and strict HTTP header/URI size limits.
* **• Material 3 Expressive Web UI & Streaming:** Local browser UI (`WebShareUi`) with full `HEAD` and `Range (206)` support so browsers can preview photos (fullscreen lightbox), stream and seek video/audio without downloading, and read/copy shared notes.
* **• Security Controls:** Optional **Local HTTPS (TLS 1.2/1.3)** with visible SHA-256 certificate fingerprint, **POST-only 6-digit PIN protection** with per-IP lockout (5 failed attempts), and **One-Time Share** mode (auto-stops after the first completed download).

### 📦 System-Wide Package Installer & App Sharing
* **• K-Share Package Installer:** Native M3 Expressive bottom sheet supporting `.apk`, `.apks`, `.xapk`, and `.apkm` bundles with Downgrade and Legacy API badges, plus Android 12+/14+ `PackageInstaller` update-ownership and streamlined user-action support.
* **• Reliable Large APK Installs on Wear OS:** Keeps the watch screen awake during installation (`FLAG_KEEP_SCREEN_ON`), launches confirmation prompts from the active activity context, and tracks real-time `PackageInstaller.SessionCallback` progress so 10–60 MB+ APKs install without stalling.
* **• Archive & Bundle Safety (`ZipSafety`):** Built-in Zip Slip (path traversal) protection, zip bomb detection, and parameterized entry count / byte-copy limits for all ZIP and APK bundle extractions.
* **• Flexible Backends:** Choose between **Default**, **System**, **K-Share**, **Root (`su`)**, **Shizuku** (silent install + `-r -d` downgrade), **Dhizuku**, and **InstallerX Revived**.
* **• System-Wide "Open With":** Open APK/XAPK/APKS/APKM packages or text files from any file manager or browser directly in K-Share on **Phone**, **TV**, and **Watch**—plus **K-Share Media** for photos and videos on **Android TV**.
* **• Installed App Picker:** Searchable 3-column grid with drag-to-select and automatic `.apks` bundling for Split APK apps.

### 📱 Phone, 📺 TV & ⌚ Watch Experience
| Phone & Tablet (`phone`) | Android TV (`phone` — Unified APK) | Watch (`wear`) |
| :--- | :--- | :--- |
| LAN (`KSL2`) & Nearby transfer, **Web / QR Share**, built-in **QR Scanner**, Pull-to-Refresh, Quick Settings Tile, Launcher Shortcuts (**Send / Receive / QR**), and first-use *"Tap the device to send"* hint | Native D-pad M3 Expressive UI with collapsible rail, dynamic peer grid, animated connecting stage, and native TV launcher banner | **Unified Send Flow:** tapping **Send** opens the watch file browser directly in selection mode with round-screen-safe **Select All** & **Send** M3 Expressive buttons |
| Modular File Manager (drag-to-select, auto-ZIP folders, built-in **ZIP extract** with Zip-Slip & zip-bomb protection, filters, persistent sort, EXIF thumbnails, cache manager) | Built-in **TV File Explorer** (sort, filter, batch select, APK install) and **TV Media Viewer** (photo rotate-to-fit & zoom, video frame-preview seek & speed, plus TV-only **"Open with → K-Share Media"**) | Host **Web / QR Share** sessions directly from your wrist (`WearQrScreen`), compose/dictate **Notes** to send as `.txt`, and install `.apk`/`.apks`/`.xapk`/`.apkm` reliably (even large APKs) |
| **Transfer Statistics**, **Transfer History** (last 60 transfers with batch resend/delete), **Cryptographic Trusted Devices**, and **AMOLED Text Viewer** | **TV Web QR**, **Transfer Statistics**, and remote-friendly **Settings** | Built-in **Text Viewer** with pinch-to-zoom, copy, and link actions |
| Automatic 24-hour & manual dual-card **GitHub Updater** with mandatory **SHA-256 & signing certificate verification** (`UpdateVerifier`), live Watch sync, Dynamic Color, **Pure Black (AMOLED)**, progressive frosted glass bars, **R8 + Baseline Profiles**, and **Predictive Back** | D-pad-friendly automatic 24-hour & manual **In-App Updater** with **SHA-256 & signing certificate verification**, Dynamic Color, and **R8 + Baseline Profiles** | **Ambient (AOD) & Ongoing Activity:** keeps transfers alive with live progress when your wrist drops, Material splash icon, optimized with **R8 + Baseline Profiles** |

---

## 📋 Requirements

| Component | Phone / Tablet | Android TV / Google TV | Watch |
| :--- | :--- | :--- | :--- |
| **OS** | Android 10 (API 29)+ | Android TV 10 (API 29)+ | Wear OS 3 (API 30)+ |
| **Services** | Google Play Services *(Nearby Connections & Wearable)* | Google Play Services *(optional; LAN works standalone)* | Google Play Services |
| **Connectivity** | Bluetooth & Wi-Fi enabled | Wi-Fi / Ethernet enabled | Bluetooth & Wi-Fi enabled |
| **Tested On** | Galaxy S23 Ultra | Google TV | Galaxy Watch 7 |

> [!TIP]
> For maximum speed and instant LAN discovery, connect your devices to the **same Wi-Fi / local network**. Transfers between phones/watches still work on different networks, but they will fall back to Bluetooth and run significantly slower.

---

<a id="installation"></a>
## 📥 Installation

<p align="center">
  <a href="https://rookieenough.github.io/Orion-Data/app/?id=k-share"><img src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png" alt="Get it on Orion Store" height="66"></a>
  <br>
  <a href="https://fdroid.link/#https://kazikate.github.io/K-Share/fdroid/repo?fingerprint=6A54411F4CDE015EE79A38605B632ECF51588ABA279B1F03261ABB36CB43E783"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="68" align="middle"></a>
  &nbsp;&nbsp;
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/kazikate/K-Share"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="68" align="middle"></a>
</p>

<p align="center">
  Or download the APKs directly from <a href="https://github.com/kazikate/K-Share/releases/latest">GitHub Releases</a>.
</p>

> [!NOTE]
> **Google Play Protect:** Because K-Share is distributed outside Google Play and uses local file access and package-installer permissions, Play Protect may show an *"Unrecognized app"* or scan prompt on first install. You can safely choose **Scan app** or **More details → Install anyway**.

> [!IMPORTANT]
> **Upgrading Wear OS from v1.6.0 or earlier:** Starting with `v2.0.0`, the watch app uses the unified package ID `com.kshare.app` to enable live Wearable Data Layer version sync with the phone app. Uninstall any older watch build (`com.kshare.watch`) before installing `v2.0.0` or later.

### 📱 Installing on Phone, Tablet & Android TV (Single Unified APK)
1. Download and open `K-Share-<version>.apk` *(the same APK works on Android phones, tablets, and Android TV / Google TV—no separate TV build required)*.
2. Allow **Install unknown apps** for your browser or file manager if prompted.
3. Open K-Share and grant the requested permissions. On Android TV / Google TV, the native TV interface, launcher banner, and **K-Share Media** "Open with" handler activate automatically.

### ⌚ Installing on Watch (Wireless ADB)
1. On your watch, go to **Settings → About watch → Software** and tap **Software version** 5 times to enable Developer Options.
2. Open **Settings → Developer options** and enable **ADB debugging** and **Wireless debugging**.
3. Ensure your watch and the device running ADB are on the same Wi-Fi network.
4. Open **Wireless debugging → Pair new device**, then pair, connect, and install:

```bash
adb pair <watch-ip>:<pairing-port>      # enter the pairing code shown on watch
adb connect <watch-ip>:<connect-port>
adb install K-Share-watch-<version>.apk
```

> [!NOTE]
> No PC? You can also sideload the watch APK directly from your phone using any third-party wireless ADB installer app.

#### 🔓 Optional: Grant All Files Access on Watch
Wear OS does not include Android's *"All files access"* settings screen. The **`Download/K-Share`** folder works out of the box without this step, but if you want to browse, delete, and send **any file** on your watch's storage from the **Files** tab, run this command while connected via ADB:

```bash
adb shell appops set com.kshare.app MANAGE_EXTERNAL_STORAGE allow
```

*(If K-Share is already open on the watch, reopen the **Files** screen or restart the app for full storage access to appear.)*

---

<a id="usage"></a>
## 🚀 Usage

* **• Phone to Phone:** Open K-Share on both phones—keep the sender on the **Send** tab and the receiver on the **Receive** tab (or tap the Quick Settings tile). Tap the receiving phone on the sender, pick your files, verify the 6-digit code on both devices, and accept on the receiver.
* **• Phone / Watch ↔ Android TV:** Open K-Share on your TV (it starts on **Receive** by default, or switch to **Send** / **Files** via the left navigation rail). Select your TV from your phone or watch to send files, APKs, or media—or pick files in the TV File Explorer and send them back.
* **• Phone to Watch:** Open K-Share on your watch (it waits on the *"Visible"* screen). On your phone, tap your watch in the **Send** tab, pick your files, and accept on the watch.
* **• Watch to Phone / TV:** Open **Receive** on your phone or TV. On your watch, tap **Send** to browse and pick files directly (or **Send Note** to type/dictate text), tap the bottom **Send** button, and pick your target device.
* **• Phone / TV / Watch to PC or iPhone (Web / QR):** Open **Web / QR Share** from your phone's FAB menu / launcher shortcut, your TV's Web QR button, or your watch's QR button. Scan the QR code (with any camera or K-Share's built-in QR scanner) or open the local URL in any browser on the same Wi-Fi, approve the incoming request, and download, stream media, or upload files back.
* **• Install Apps & View Media / Text:** Open `.apk`, `.apks`, `.xapk`, `.apkm`, or `.txt`/`.log`/`.json`/`.md` files directly from K-Share or from any other app via **Open with**—and on **Android TV**, open photos and videos from any file manager via **Open with → K-Share Media**.
* **• From Other Apps:** Select files, images, or text in any app and choose **Share → K-Share**.

All received files are saved to **`Downloads/K-Share`**.

---

## ⚙️ How It Works & Privacy

1. **Discovery & KSL2 Identity:** Devices discover each other over local Wi-Fi via **mDNS/DNS-SD + UDP Broadcast** as well as Bluetooth/BLE via Google **Nearby Connections**. On LAN, both sides complete the **`KSL2`** mutually authenticated ECDH (P-256) handshake with length-prefixed SHA-256 transcript signing backed by `AndroidKeyStore` EC (P-256) key pinning for Trusted Devices.
2. **Encrypted Resumable Transfer (V3E):** The receiver opens a temporary local TCP server and validates all incoming file headers (`TransferProtocol`). On the same Wi-Fi network, files stream directly over **AES-256-GCM encrypted parallel TCP** with 512 KB SHA-256 verified resumable chunks (`ResumeStore`); otherwise, transfer falls back to Bluetooth.
3. **Web / QR Mode:** Runs a shared zero-dependency local HTTP/HTTPS server strictly bound to your active Wi-Fi/Hotspot IP with a randomized URL token, browser access approval gate, per-IP rate limiting (`LocalWebSecurity`), optional POST-only 6-digit PIN with lockout, and automatic shutdown.
4. **Atomic Saves, Scoped Networking & Verified Updates:** Incoming files are written with Android's `IS_PENDING` flag and verified against `Content-Length`; canceled or incomplete transfers are cleaned up automatically (or preserved securely in `ResumeStore` for resumption). A domain-scoped `network_security_config.xml` blocks cleartext HTTP to GitHub domains, and in-app updates enforce both `SHA256SUMS.txt` and developer signing certificate verification (`UpdateVerifier`) before installation.
5. **Privacy:** K-Share has **no accounts, no ads, no analytics, and no tracking.** Files never leave your local network. The only optional internet request is checking GitHub Releases over HTTPS (automatically every 24 hours—can be disabled in Settings—or when you check manually).

<details>
<summary><b>🔒 Permissions Explained</b></summary>
<br>

| Permission | Purpose |
| :--- | :--- |
| **Bluetooth, Nearby Devices, Location** | Required by Android to scan for nearby devices. Your location is never logged or shared. |
| **Network State, Wi-Fi State / Change Wi-Fi / Multicast** | Detects local IP address, enables mDNS/UDP LAN discovery, and keeps Wi-Fi active during transfers. |
| **Internet** | Used for local TCP / Web Share sockets and optional GitHub update checks. |
| **Camera** | Used exclusively by the built-in QR scanner to join K-Share QR sessions. |
| **Media / All Files** | Enables the file picker and built-in file manager *(on Wear OS, full storage access can be granted via ADB)*. |
| **Install Unknown Apps / Update Packages** | Allows installing `.apk`, `.apks`, `.xapk`, and `.apkm` packages directly from K-Share with smoother Android 12+/14+ updates. |
| **Notifications, Foreground Service & Live Updates** | Keeps background transfers alive, shows live progress (including Android 16 Now Bar / Live Updates), and supports Wear OS Ambient (AOD) / Ongoing Activity. |

</details>

<details>
<summary><b>🛠️ Troubleshooting</b></summary>
<br>

* **• Devices can't find each other:** Make sure Bluetooth, Wi-Fi, and K-Share are open on both devices (the receiving device must be on **Receive** or the watch's *"Visible"* screen). Pull to refresh on the phone home screen (or press **Refresh** on TV), check *Nearby devices* and *Location* permissions, and disable battery saver.
* **• Transfer is very slow:** The connection likely fell back to Bluetooth. Connect both devices to the same Wi-Fi network (you can use the *Wi-Fi Settings* button on the watch).
* **• Watch storage looks empty in Files:** Grant full storage access via ADB (`adb shell appops set com.kshare.app MANAGE_EXTERNAL_STORAGE allow`). The `Download/K-Share` folder works even without this permission.
* **• Watch app closes when lowering wrist:** Ambient (AOD) mode and Ongoing Activity keep active sessions alive—make sure you're on the latest release and allow notifications on the watch.
* **• Watch updater shows "Version unknown" or duplicate app:** Uninstall any pre-v2.0.0 watch build (`com.kshare.watch`) and install the latest release (`com.kshare.app`) cleanly.

</details>

---

<a id="developers"></a>
## 👨‍💻 For Developers

**Requirements:** JDK 17 *(Gradle Wrapper `9.3.1` is included in the repository)*

### Project Structure

```text
K-Share/
├── core/                  # Shared engine: KShareEngine, LanHandshake (KSL2), TransferProtocol, WifiTransferTransport (V3E), TransferCrypto, ResumeStore, LocalWebServer, LocalWebSecurity, WebShareUi, DeviceIdentity, ApkInstaller, EXIF thumbs & 5 JVM unit test suites
├── phone/                 # Unified Phone, Tablet & Android TV app: Compose M3 Expressive UI, TvApp, TvTransferScreens, TvFileExplorer, TvMediaViewer, TvSettingsAndStats, tv_banner.xml, modular FileManager*, Settings*, QrScannerOverlay & QrSessionClient, AppUpdater & UpdateVerifier, ApkBundleInstaller & ZipSafety, Baseline Profiles, R8 & 2 JVM unit test suites
├── wear/                  # Watch app: Wear Compose M3, modular WearApp (WearGlyphs, WearCommonUi, WearTextAndNote, WearTransferScreens, WearFilesScreen), WearQrScreen, Package Installer, Version Sync, Baseline Profiles & R8
├── gradlew / gradlew.bat  # Bundled Gradle 9.3.1 wrapper
└── .github/workflows/
    ├── build.yml          # Runs JVM unit tests on push/PR and builds signed unified Android (Phone/TV) + Watch APKs on main
    ├── release.yml        # Runs JVM unit tests, builds signed release APKs (K-Share-<ver>.apk & K-Share-watch-<ver>.apk) + SHA256SUMS.txt, and publishes GitHub Release on v* tags
    └── generate-wrapper.yml
```

### Building & Testing from Source

```bash
# Run all 7 JVM unit test suites (no emulator required)
./gradlew :core:testDebugUnitTest :phone:testDebugUnitTest

# Build Debug APKs
./gradlew :phone:assembleDebug :wear:assembleDebug

# Build Release APKs (minified + resource-shrunk, requires signing key)
./gradlew :phone:assembleRelease :wear:assembleRelease
```

> [!NOTE]
> No local setup? Fork the repo and run **Actions → Build Release → Run workflow** to run tests and build in the cloud, then download APKs from **Artifacts**.

---

## 🤝 Contributing & License

Found a bug or have a feature request? Open an issue on the [Issues](https://github.com/kazikate/K-Share/issues) page *(include your device models, Android / Android TV / Wear OS versions, and K-Share version)*.

* **Developer:** [@kazikate](https://github.com/kazikate)
* **Built with:** [Google Nearby Connections](https://developers.google.com/nearby/connections/overview) · [Jetpack Compose](https://developer.android.com/jetpack/compose) · [Material 3](https://m3.material.io/) · [Wear Compose](https://developer.android.com/training/wearables/compose) · [CameraX](https://developer.android.com/training/camerax) · [Haze](https://github.com/chrisbanes/haze) · [ZXing](https://github.com/zxing/zxing) · [Shizuku](https://github.com/RikkaApps/Shizuku-API) · [AndroidX Graphics Shapes](https://developer.android.com/jetpack/androidx/releases/graphics)
* **License:** [GNU GPLv3](LICENSE) © 2026 kazikate

<div align="center">

<img src="docs/icon.png" alt="K-Share Logo" width="100" />

# K-Share

**Fast, offline, encrypted file transfer between Android phones, Android TV, Wear OS watches, Windows, Linux, and any browser.**

[![Latest Release](https://img.shields.io/github/v/release/kazikate/K-Share?style=for-the-badge&logo=github&label=Release&color=7c5cff)](https://github.com/kazikate/K-Share/releases/latest)
[![License](https://img.shields.io/badge/License-GPLv3-7c5cff?style=for-the-badge)](LICENSE)
<br>
![Windows](https://img.shields.io/badge/Windows-Store%20%2F%20EXE%20%2F%20Portable-0078D6?style=for-the-badge&logo=windows&logoColor=white)
![Linux](https://img.shields.io/badge/Linux-DEB%20%2F%20AppImage%20%2F%20Snap-FCC624?style=for-the-badge&logo=linux&logoColor=black)
<br>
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
> Versions prior to **`v2.1.0`** lacked end-to-end encrypted local Wi-Fi transfers, cryptographic trusted device authentication, web share access approval, and mandatory update integrity checks. All users are strongly advised to update to **`v4.0.0`** or later.
>
> *Note: Due to the new security and signature verification architecture, a clean install may be required when upgrading from `v2.0.x` or earlier.*

---

**K-Share** is the shortest path to sending files, apps, and notes across all your devices—whether **phone-to-phone**, **phone-to-watch**, **phone/watch-to-Android TV**, **native Windows & Linux PC**, or **to any iPhone & browser** over a local QR web server. Open the app, pick your device, and send. No cloud, no accounts, no internet required—files stream directly over your local network.

Built with **Material 3 Expressive**, **one unified Android APK** adapts natively to phones, tablets, and **Android TV / Google TV** (complete with D-pad navigation, TV File Explorer, Media Viewer, and a native TV launcher banner), paired with a native **Compose Multiplatform Desktop app for Windows & Linux** and a round-screen **Wear OS** companion with Ambient (AOD) support.

---

<a id="screenshots"></a>
## 📸 Screenshots

### 🖥️ Desktop (Windows & Linux)

<div align="center">
  <img src="docs/desktop-receive.png" width="48%" alt="Desktop Receive" />
  <img src="docs/desktop-send.png" width="48%" alt="Desktop Send" />
</div>
<br>
<div align="center">
  <img src="docs/desktop-transfer.png" width="48%" alt="Desktop Live Transfer" />
  <img src="docs/desktop-web-qr.png" width="48%" alt="Desktop Web / QR Share" />
</div>
<br>
<div align="center">
  <img src="docs/desktop-stats.png" width="48%" alt="Desktop Transfer Statistics" />
  <img src="docs/desktop-settings.png" width="48%" alt="Desktop Settings" />
</div>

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

### 🖥️ Native Desktop App (Windows & Linux)
* **• First-Class Windows & Linux Support:** Built with **Compose Multiplatform (JVM 17)** using the same **KSL2 + V3E** encrypted LAN protocol as Android, Android TV, and Wear OS. Available on the **[Microsoft Store](https://apps.microsoft.com/detail/9ntldpxp4wl2)**, as a branded **Windows `.exe` Installer**, **Windows Portable `.zip`**, **Linux `.deb`**, **Snap Store**, and universal **Linux `.AppImage` (`x86_64`)**.
* **• Material 3 Expressive Desktop UI:** Floating expandable pill navigation rail, animated wavy progress indicators, unified device badges (**Phone**, **Watch**, **TV**, and **Desktop PC**), image thumbnails in queues and recent files, and **System / Light / Dark / AMOLED Black** themes.
* **• Instant Multilingual UI (System / Türkçe / English):** Automatically matches your operating system language and lets you switch languages live in **Settings → Appearance**.
* **• Drag & Drop, Keyboard Shortcuts & System Tray:** Drag and drop files anywhere in the window, paste files, screenshots, or text notes with **`Ctrl+V`**, press **`Enter`** to send selected files or accept incoming requests, press **`Esc`** to decline, cancel, or dismiss dialogs, and minimize K-Share to the **System Tray** so your PC remains discoverable on LAN in the background.
* **• Built-In Desktop Web QR Server & Transfer Stats:** Share files and text notes with any phone or browser over HTTP or self-signed **HTTPS (TLS + SHA-256 fingerprint)** with PIN and approval controls, and inspect all-time / 7-day transfer statistics and device breakdowns.

### ⚡ Encrypted Parallel Transfer (V3E), Pause/Resume & KSL2 LAN Handshake
* **• Encrypted Parallel TCP (V3E):** Multi-file Wi-Fi / Ethernet transfers stream across up to **3 parallel TCP connections** (automatically adjusting to **2 streams** for 100 MB+ files) using **AES-256-GCM** encrypted chunks (per-session random keys, strict salt & truncated-frame validation) and per-chunk + full-file **SHA-256** verification. Falls back automatically to single-stream on Wear OS / Bluetooth.
* **• KSL2 Mutually Authenticated LAN Discovery:** Discovers devices directly over local Wi-Fi / Ethernet via **mDNS/DNS-SD + UDP Broadcast & Active Probe (`KSLAN2_PROBE`)** (even on routers that block multicast). Both sender and receiver authenticate over the **`KSL2`** handshake by signing a length-prefixed **SHA-256 transcript** binding ephemeral **ECDH (P-256)** keys, device IDs, and nonces, deriving a **6-digit verification code** and session key. Legacy `KSL1` downgrade attempts are rejected on LAN, with automatic Google Nearby Connections fallback on Android builds.
* **• Pause & Resume (`ResumeStore` / `DesktopResumeStore`):** Pause and resume active transfers on demand. Interrupted transfers are tracked with session fingerprints and chunk-aligned checkpoints so large files pick up where they left off instead of restarting from scratch.
* **• Cryptographic Trusted Devices & Two-Way Verification:** Trusted devices use `AndroidKeyStore` / local EC (P-256) public key pinning and mutual transcript verification on every connection. Initial pairing displays the 6-digit verification code on both sender and receiver across Phone, TV, Watch, and Desktop.
* **• Protocol & Header Safety (`TransferProtocol`):** Incoming file headers are validated before writing to disk—enforcing a **2,000-file session cap**, **64 GB per-file limit**, **255-character filename limit**, and path traversal sanitization.
* **• Live Queue, Speed/ETA & Per-Item Cancellation:** Track every queued, active, and completed file in real time with live speed and ETA, pause/resume, or cancel any individual file mid-transfer via a direct in-stream TCP cancel signal without interrupting the rest of the batch.
* **• Background Service & Live Updates:** Foreground transfer service with live speed, percentage, notification cancel, and **Android 16 Now Bar / Live Updates** support.
* **• Atomic Saves & Safety:** Incomplete or canceled transfers are automatically cleaned up—no corrupted partial files left behind.

### 📺 Dedicated Android TV / Google TV Interface (Single Unified APK)
* **• One APK for Phone, Tablet & TV:** No separate TV build required—install `K-Share-<version>.apk` (or the 100% FOSS variant) on Android TV or Google TV and K-Share automatically launches its dedicated TV UI with a native TV launcher banner (`tv_banner.xml`).
* **• Native D-Pad Material 3 Expressive UI:** Collapsible navigation rail, dynamic device grid with Expressive device badges (**Phone**, **Watch**, **Smart TV**, and **Desktop PC**), animated connecting stage with pairing code, and per-item transfer queue controls.
* **• Built-In TV File Explorer (`TvFileExplorer`):** Browse `Download/K-Share`, Downloads, and internal storage with sorting (Name / Date / Size), filtering (All / Media / APK), batch selection, and direct APK installation.
* **• Built-In TV Media Viewer & Isolated "Open With" (`ExternalMediaViewerActivity`):** Full-screen photo viewer with **rotate-to-fit** and zoom, plus a video player with frame-preview seeking and playback speed controls (`0.5x`–`2x`). On Android TV, **K-Share Media** opens photos and videos from any third-party TV file manager in an isolated window without launching the main app *(automatically disabled on phones)*.
* **• TV Web QR, Stats & Auto-Updates:** Host a local HTTP/HTTPS Web QR server directly from your TV, inspect transfer statistics, and receive D-pad-friendly in-app update prompts.

### 🌐 Web / QR Share (Desktop, Phone, Android TV & Wear OS)
* **• Cross-Platform Browser Sharing:** Host a zero-dependency local web server from **your PC, Phone, Android TV, or Wear OS Watch** to share files and text bidirectionally with any browser or iPhone on the same Wi-Fi, including a 10-minute auto-shutdown timer.
* **• Built-In QR Scanner & Native Session Client:** Scan any K-Share QR code directly inside the phone app (**CameraX**) or with your system camera—automatically opens in K-Share's native QR session client (`QrSessionUi` / `QrSessionClient`) with TLS fingerprint pinning when installed, or falls back seamlessly to the browser.
* **• Access Approval Gate (`LocalWebSecurity`):** Incoming browser sessions send an approval request showing the client's device/browser and IP before exposing files (can be toggled off for direct access), backed by per-IP rate limiting (`HTTP 429`), bounded TTL records, and strict HTTP header/URI size limits.
* **• Security Controls:** Optional **Local HTTPS (TLS 1.2/1.3)** with visible SHA-256 certificate fingerprint, **6-digit PIN protection**, and **One-Time Share** mode (auto-stops after the first completed download).

### 📦 System-Wide Package Installer & App Sharing
* **• K-Share Package Installer:** Native M3 Expressive bottom sheet on phones and smooth full-screen overlay pop-up on Android 14+ TVs, supporting `.apk`, `.apks`, `.xapk`, and `.apkm` bundles with Downgrade and Legacy API badges.
* **• Reliable Large APK Installs on Wear OS:** Keeps the watch screen awake during installation (`FLAG_KEEP_SCREEN_ON`), launches confirmation prompts from the active activity context, and tracks real-time `PackageInstaller.SessionCallback` progress so 10–60 MB+ APKs install without stalling.
* **• Archive & Bundle Safety (`ZipSafety`):** Built-in Zip Slip (path traversal) protection, zip bomb detection, and parameterized entry count / byte-copy limits for all ZIP and APK bundle extractions.
* **• Flexible Backends:** Choose between **Default**, **System**, **K-Share**, **Root (`su`)**, **Shizuku** (silent install + `-r -d` downgrade), **Dhizuku**, and **InstallerX Revived**.
* **• Isolated System-Wide "Open With":** Open APK/XAPK/APKS/APKM packages, text files, or (on Android TV) photos and videos from any external file manager directly in K-Share without bringing the main K-Share app into the foreground.
* **• Installed App Picker:** Searchable 3-column grid with drag-to-select and automatic `.apks` bundling for Split APK apps.

### 📱 Phone, 📺 TV, ⌚ Watch & 🖥️ Desktop Experience
| Phone & Tablet (`phone`) | Android TV (`phone` — Unified APK) | Watch (`wear`) | Desktop (`desktop`) |
| :--- | :--- | :--- | :--- |
| LAN (`KSL2`) & Nearby transfer, **100% FOSS variant**, **Web / QR Share**, built-in **QR Scanner**, Pull-to-Refresh, Quick Settings Tile & Launcher Shortcuts | Native D-pad M3 Expressive UI with collapsible rail, dynamic peer grid, smooth Android 14+ TV Package Installer & native TV launcher banner | **Unified Send Flow** with round-screen-safe **Select All** & **Send** buttons, plus dual-mode Wi-Fi wakeup (`WifiKeeper`) for fast LAN discovery | Native **Windows (Microsoft Store / `.exe` / Portable)** & **Linux (`.deb` / `.AppImage` / Snap)** Compose Multiplatform app with **KSL2 + V3E** encrypted parallel LAN |
| Modular File Manager (drag-to-select, auto-ZIP folders, safe ZIP extract, filters, persistent sort, EXIF thumbnails, cache manager) | Built-in **TV File Explorer** & **TV Media Viewer** (photo rotate-to-fit & zoom, video frame-preview seek & speed, isolated **"Open with → K-Share Media"**) | Host **Web / QR Share** from your wrist (`WearQrScreen`), send **Notes** as `.txt`, and reliably install large APKs | **Drag & Drop**, keyboard shortcuts (**`Ctrl+V`**, **`Enter`** to send/accept, **`Esc`** to decline/cancel), **System Tray** mode & built-in **Web QR** |
| **Transfer Statistics**, **Transfer History**, **Cryptographic Trusted Devices**, and isolated **AMOLED Text Viewer** | **TV Web QR**, **Transfer Statistics**, and remote-friendly **Settings** | Built-in **Text Viewer** with pinch-to-zoom, copy, and link actions | **Transfer Statistics** (7-day chart & device breakdown), **Trusted Devices**, and **System / Türkçe / English** live language selector |
| Dual-card **GitHub Updater** with mandatory **SHA-256 & signing certificate verification**, live Watch sync, Dynamic Color, **AMOLED Black**, **R8 + Baseline Profiles** | D-pad-friendly **In-App Updater** with **SHA-256 & signing certificate verification**, Dynamic Color, and **R8 + Baseline Profiles** | **Ambient (AOD) & Ongoing Activity**, Material splash icon, optimized with **R8 + Baseline Profiles** | Custom download folder, **GitHub Releases** update check, **AMOLED Black** / Light / Dark themes |

---

## 📋 Requirements

| Component | Phone / Tablet | Android TV / Google TV | Watch | Desktop (PC) |
| :--- | :--- | :--- | :--- | :--- |
| **OS** | Android 10 (API 29)+ | Android TV 10 (API 29)+ | Wear OS 3 (API 30)+ | Windows 10/11 (x64) · Linux (x86_64) |
| **Services / Runtime** | Standard: Google Play Services · FOSS: None | Google Play Services optional *(LAN works standalone)* | Google Play Services | Self-contained bundled JRE *(no Java install needed)* |
| **Connectivity** | Bluetooth & Wi-Fi enabled | Wi-Fi / Ethernet enabled | Bluetooth & Wi-Fi enabled | Wi-Fi / Ethernet on the same local network |
| **Tested On** | Galaxy S25 FE / S23 Ultra | Google TV (Android 11–14) | Galaxy Watch 7 | Windows 11 & Ubuntu Linux |

> [!TIP]
> For maximum speed and instant LAN discovery across PC, TV, Phone, and Watch, connect your devices to the **same Wi-Fi / local network**. Android-to-Android/Watch transfers still work across different networks via Bluetooth fallback, while Desktop transfers run purely over your local Wi-Fi / Ethernet LAN.

---

<a id="installation"></a>
## 📥 Installation

<p align="center">
  <a href="https://rookieenough.github.io/Orion-Data/app/?id=k-share"><img src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png" alt="Get it on Orion Store" height="46" align="middle"></a>
  &nbsp;&nbsp;&nbsp;
  <a href="https://snapcraft.io/k-share"><img src="https://raw.githubusercontent.com/kazikate/K-Share/main/docs/badge-snap.svg?v=2" alt="Get it from the Snap Store" height="46" align="middle"></a>
  <br>
  <a href="https://fdroid.link/#https://kazikate.github.io/K-Share/fdroid/repo?fingerprint=6A54411F4CDE015EE79A38605B632ECF51588ABA279B1F03261ABB36CB43E783"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="68" align="middle"></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/kazikate/K-Share"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="68" align="middle"></a>
  <br>
  <a href="https://apps.microsoft.com/detail/9ntldpxp4wl2"><img src="https://raw.githubusercontent.com/kazikate/K-Share/main/docs/badge-microsoft.svg" alt="Get it from Microsoft Store" height="54" align="middle"></a>
</p>

### 🖥️ Installing on Windows & Linux
* **Microsoft Store (Recommended for Windows):** Install directly from the [Microsoft Store](https://apps.microsoft.com/detail/9ntldpxp4wl2) for automatic updates and no SmartScreen prompts.
* **Windows Installer (Standalone):** Download and run `K-Share-<version>.exe` from [GitHub Releases](https://github.com/kazikate/K-Share/releases/latest). *(If Windows SmartScreen shows "Windows protected your PC", click **More info → Run anyway**—see [Code Signing Policy](CODE_SIGNING_POLICY.md) and verify with `SHA256SUMS.txt`.)*
* **Windows Portable:** Download `K-Share-<version>-Windows-Portable.zip`, extract it anywhere, and launch `K-Share.exe`.
* **Linux (Snap Store):**
  ```bash
  sudo snap install k-share
  ```
* **Linux (Debian / Ubuntu / Mint — `.deb`):**
  ```bash
  sudo apt install ./k-share_<version>_amd64.deb
  ```
* **Linux (Universal — `.AppImage`):**
  ```bash
  chmod +x K-Share-<version>-Linux-x86_64.AppImage
  ./K-Share-<version>-Linux-x86_64.AppImage
  ```

> [!NOTE]
> **Local Firewall on Desktop:** Allow K-Share on your **Private / Local network** when prompted by Windows Defender Firewall (or allow UDP port `45871` + local TCP on Linux `ufw` / `firewalld`) so devices on your LAN can discover your PC automatically.

### 📱 Installing on Phone, Tablet & Android TV (Single Unified APK)
1. Download and open `K-Share-<version>.apk` *(or `K-Share-foss-<version>.apk` for the 100% FOSS build without Google Play Services — the same APK works on phones, tablets, and Android TV / Google TV)*.
2. Allow **Install unknown apps** for your browser or file manager if prompted.
3. Open K-Share and grant the requested permissions. On Android TV / Google TV, the native TV interface, launcher banner, and **K-Share Media** "Open with" handler activate automatically.

> [!NOTE]
> **Google Play Protect:** Because K-Share is distributed outside Google Play and uses local file access and package-installer permissions, Play Protect may show an *"Unrecognized app"* or scan prompt on first install. You can safely choose **Scan app** or **More details → Install anyway**.

### ⌚ Installing on Watch (Wireless ADB)
> [!IMPORTANT]
> **Upgrading Wear OS from v1.6.0 or earlier:** Starting with `v2.0.0`, the watch app uses the unified package ID `com.kshare.app` to enable live Wearable Data Layer version sync with the phone app. Uninstall any older watch build (`com.kshare.watch`) before installing `v2.0.0` or later.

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

* **• PC (Windows / Linux) ↔ Phone / TV / Watch:** Open K-Share on your PC and your other device on the same local Wi-Fi / Ethernet network. To send from PC, drag & drop files (or press `Ctrl+V` / **Pick Files**), select your Phone, Watch, TV, or another PC from the bottom bar, and click **Send Now** (or press **`Enter`**). To receive on PC, keep K-Share on the **Receive** tab (or minimized to the System Tray) and press **`Enter`** to accept incoming requests (**`Esc`** to decline).
* **• Phone to Phone:** Open K-Share on both phones—keep the sender on the **Send** tab and the receiver on the **Receive** tab (or tap the Quick Settings tile). Tap the receiving phone on the sender, pick your files, verify the 6-digit code on both devices, and accept on the receiver.
* **• Phone / Watch ↔ Android TV:** Open K-Share on your TV (it starts on **Receive** by default, or switch to **Send** / **Files** via the left navigation rail). Select your TV from your phone or watch to send files, APKs, or media—or pick files in the TV File Explorer and send them back.
* **• Phone to Watch / Watch to Phone:** Open K-Share on your watch and phone. On your watch, tap **Send** to pick files (or **Send Note** for text) and pick your target device.
* **• Any Device to Browser / iPhone (Web / QR):** Open **Web / QR Share** from Desktop, Phone, TV, or Watch. Scan the QR code or open the local URL in any browser on the same Wi-Fi, approve the incoming request, and download or upload files & notes bidirectionally.
* **• Install Apps & View Media / Text:** Open `.apk`, `.apks`, `.xapk`, `.apkm`, or `.txt`/`.log`/`.json`/`.md` files directly from K-Share or from any other app via **Open with**—and on **Android TV**, open photos and videos from any file manager via **Open with → K-Share Media**.
* **• From Other Apps:** Select files, images, or text in any Android app and choose **Share → K-Share**.

All received files are saved to **`Downloads/K-Share`** *(configurable on Desktop under Settings → Transfer)*.

---

## ⚙️ How It Works & Privacy

1. **Discovery & KSL2 Identity:** Devices discover each other over local Wi-Fi / Ethernet via **mDNS/DNS-SD + UDP Broadcast & Active Probe** (plus Bluetooth/BLE via Google **Nearby Connections** on standard Android builds). On LAN, both sides complete the **`KSL2`** mutually authenticated ECDH (P-256) handshake with length-prefixed SHA-256 transcript signing backed by EC (P-256) key pinning for Trusted Devices.
2. **Encrypted Resumable Transfer (V3E):** The receiver opens a temporary local TCP server and validates all incoming file headers (`TransferProtocol`). On the same LAN, files stream directly over **AES-256-GCM encrypted parallel TCP** with 512 KB SHA-256 verified resumable chunks (`ResumeStore` / `DesktopResumeStore`); on Android, cross-network transfers fall back to Bluetooth.
3. **Web / QR Mode:** Runs a zero-dependency local HTTP/HTTPS server bound to your local network with a randomized URL token, browser access approval gate, optional 6-digit PIN, and automatic 10-minute shutdown.
4. **Atomic Saves, Scoped Networking & Verified Updates:** Incoming files are written atomically and verified before finalization. On Android, a domain-scoped `network_security_config.xml` blocks cleartext HTTP to GitHub domains, and in-app updates enforce both `SHA256SUMS.txt` and developer signing certificate verification (`UpdateVerifier`).
5. **Privacy:** K-Share has **no accounts, no ads, no analytics, and no tracking.** Files never leave your local network. The only optional internet request is checking GitHub Releases over HTTPS (can be disabled in Settings). See [PRIVACY.md](PRIVACY.md) for full details.

<details>
<summary><b>🔒 Permissions Explained</b></summary>
<br>

| Permission | Purpose |
| :--- | :--- |
| **Bluetooth, Nearby Devices, Location** | Required by Android to scan for nearby devices. Your location is never logged or shared. |
| **Network State, Wi-Fi State / Change Wi-Fi / Multicast** | Detects local IP address, enables mDNS/UDP LAN discovery, and keeps Wi-Fi active during transfers (including Wear OS Wi-Fi wakeup). |
| **Internet** | Used for local TCP / Web Share sockets and optional GitHub update checks. |
| **Camera** | Used exclusively by the built-in QR scanner to join K-Share QR sessions. |
| **Media / All Files** | Enables the file picker and built-in file manager *(on Wear OS, full storage access can be granted via ADB)*. |
| **Install Unknown Apps / Update Packages** | Allows installing `.apk`, `.apks`, `.xapk`, and `.apkm` packages directly from K-Share with smoother Android 12+/14+ updates. |
| **Notifications, Foreground Service & Live Updates** | Keeps background transfers alive, shows live progress (including Android 16 Now Bar / Live Updates), and supports Wear OS Ambient (AOD) / Ongoing Activity. |

</details>

<details>
<summary><b>🛠️ Troubleshooting</b></summary>
<br>

* **• Devices can't find PC (or PC can't find devices):** Ensure both devices are on the same Wi-Fi / Ethernet subnet (not isolated guest Wi-Fi) and allow K-Share through Windows Defender Firewall or Linux firewall (`UDP 45871` + local TCP).
* **• Devices can't find each other on Android/Watch:** Make sure Bluetooth, Wi-Fi, and K-Share are open on both devices (the receiving device must be on **Receive** or the watch's *"Visible"* screen). Pull to refresh on the phone home screen (or press **Refresh** on TV/PC), check *Nearby devices* and *Location* permissions, and disable battery saver.
* **• Transfer is very slow:** The connection likely fell back to Bluetooth. Connect both devices to the same Wi-Fi network (you can use the *Wi-Fi Settings* button on the watch).
* **• Watch storage looks empty in Files:** Grant full storage access via ADB (`adb shell appops set com.kshare.app MANAGE_EXTERNAL_STORAGE allow`). The `Download/K-Share` folder works even without this permission.
* **• Watch app closes when lowering wrist:** Ambient (AOD) mode and Ongoing Activity keep active sessions alive—make sure you're on the latest release and allow notifications on the watch.
* **• Watch updater shows "Version unknown" or duplicate app:** Uninstall any pre-v2.0.0 watch build (`com.kshare.watch`) and install the latest release (`com.kshare.app`) cleanly.

</details>

---

<a id="developers"></a>
## 👨‍💻 For Developers

**Requirements:** JDK 17 *(Gradle Wrapper `9.3.1` with SHA-256 verification is included in the repository)*

### Project Structure

```text
K-Share/
├── core/                  # Shared Android engine (GMS & FOSS flavors): KShareEngine, LanHandshake (KSL2), LanDiscovery, WifiKeeper, TransferProtocol, WifiTransferTransport (V3E), TransferCrypto, ResumeStore, LocalWebServer, LocalWebSecurity, WebShareUi, DeviceIdentity, ApkInstaller, EXIF thumbs & 5 JVM unit test suites
├── phone/                 # Unified Phone, Tablet & Android TV app: Compose M3 Expressive UI, TvApp, TvTransferScreens, TvFileExplorer, TvMediaViewer, TvSettingsAndStats, ExternalHandlers (isolated Package Installer / Text Viewer / TV Media Viewer), modular FileManager*, Settings*, QrScannerOverlay & QrSessionClient, AppUpdater & UpdateVerifier, ApkBundleInstaller & ZipSafety, Baseline Profiles, R8 & 2 JVM unit test suites
├── wear/                  # Watch app: Wear Compose M3, modular WearApp (WearGlyphs, WearCommonUi, WearTextAndNote, WearTransferScreens, WearFilesScreen), WearQrScreen, Package Installer, Version Sync, Baseline Profiles & R8
├── desktop/               # Native Windows & Linux Desktop app (Compose Multiplatform / JVM 17): DesktopApp, DesktopI18n, DesktopEngine, DesktopHandshake (KSL2), DesktopV3Transport (V3E), DesktopCrypto, DesktopLanDiscovery, DesktopResumeStore, DesktopWebServer (HTTP/HTTPS), DesktopStatsStore, DesktopSettings, custom WiX EXE / DEB / AppImage packaging
├── gradlew / gradlew.bat  # Bundled Gradle 9.3.1 wrapper
└── .github/workflows/
    ├── build.yml          # Runs JVM unit tests on push/PR and builds signed Android (GMS & FOSS) + Watch APKs on main
    ├── desktop-build.yml  # Builds Windows (EXE/Portable), Linux (DEB/AppImage), Termux ARM64 JAR & desktop screenshots on push
    ├── release.yml        # Unified release pipeline: tests & builds Android (GMS/FOSS), Wear OS, Windows & Linux packages + SHA256SUMS.txt and publishes GitHub Release on v* tags
    ├── fdroid.yml         # Automatically updates and deploys the GitHub Pages F-Droid repository on published releases
    ├── snap.yml           # Builds and publishes the Linux Snap package to the Snap Store
    └── generate-wrapper.yml
```

### Building & Testing from Source

```bash
# Run all 7 JVM unit test suites (GMS & FOSS, no emulator required)
./gradlew :core:testGmsDebugUnitTest :core:testFossDebugUnitTest :phone:testGmsDebugUnitTest :phone:testFossDebugUnitTest

# Build Debug APKs
./gradlew :phone:assembleGmsDebug :phone:assembleFossDebug :wear:assembleDebug

# Run K-Share Desktop locally
./gradlew :desktop:run

# Build Desktop Native Packages (Windows EXE / Linux DEB)
./gradlew :desktop:packageCustomExe   # Windows (requires WiX 3)
./gradlew :desktop:packageCustomDeb   # Linux

# Build Release APKs (minified + resource-shrunk, requires signing key)
./gradlew :phone:assembleGmsRelease :phone:assembleFossRelease :wear:assembleRelease
```

> [!NOTE]
> No local setup? Fork the repo and run **Actions → Build Release / Build Desktop → Run workflow** to run tests and build in the cloud, then download packages from **Artifacts**.

---

## 🔐 Code Signing Policy

Standalone Windows desktop binaries from GitHub Releases are currently unsigned (the [Microsoft Store](https://apps.microsoft.com/detail/9ntldpxp4wl2) build is Store-signed) while K-Share prepares its application to the [SignPath Foundation](https://signpath.org/) free open-source code-signing program; acceptance is not guaranteed. See [CODE_SIGNING_POLICY.md](CODE_SIGNING_POLICY.md) and [PRIVACY.md](PRIVACY.md) for current status, release integrity verification, team roles, and privacy details.

---

## 🤝 Contributing & License

Found a bug or have a feature request? Open an issue on the [Issues](https://github.com/kazikate/K-Share/issues) page *(include your device models, OS versions, and K-Share version)*.

* **Developer:** [@kazikate](https://github.com/kazikate)
* **Built with:** [Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/) · [Jetpack Compose](https://developer.android.com/jetpack/compose) · [Material 3](https://m3.material.io/) · [Wear Compose](https://developer.android.com/training/wearables/compose) · [Google Nearby Connections](https://developers.google.com/nearby/connections/overview) · [CameraX](https://developer.android.com/training/camerax) · [Haze](https://github.com/chrisbanes/haze) · [ZXing](https://github.com/zxing/zxing) · [Shizuku](https://github.com/RikkaApps/Shizuku-API) · [AndroidX Graphics Shapes](https://developer.android.com/jetpack/androidx/releases/graphics)
* **License:** [GNU GPLv3](LICENSE) © 2026 kazikate

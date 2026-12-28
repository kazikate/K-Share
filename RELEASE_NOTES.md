## 🚀 K-Share v4.0.0 — Windows & Linux Desktop, Unified Cross-Platform LAN & TV Upgrades

K-Share v4.0.0 brings K-Share to the desktop with a brand-new native **Windows & Linux** application built with **Compose Multiplatform** and **Material 3 Expressive** — turning K-Share into a complete offline sharing ecosystem across **Android Phones, Android TV, Wear OS Watches, Windows, and Linux**.

---

### 🖥️ New: K-Share Desktop (Windows & Linux)
* **Native Windows & Linux Packages:** Ships with a custom **Windows `.exe` Installer** (branded setup wizard, directory chooser, per-user install, Start Menu & Desktop shortcuts), **Windows Portable `.zip`**, **Linux `.deb`** (with vector icon, AppStream metadata & desktop integration), and universal **Linux `.AppImage` (`x86_64`)**.
* **Material 3 Expressive Desktop UI:** Floating expandable pill navigation rail, animated device badges, wavy progress rings, responsive layouts, **AMOLED Black**, and Light / Dark / System themes.
* **Built-In Multilingual Support (System / Türkçe / English):** Automatically detects your OS language and lets you switch languages instantly from **Settings → Appearance** without restarting.
* **KSL2 + V3E Encrypted Parallel LAN Engine:** Discovers Android phones, Android TVs, Wear OS watches, and other PCs over local Wi-Fi / Ethernet via UDP Broadcast + Active Probe, authenticates with the mutually signed **KSL2 (ECDH P-256)** handshake, and transfers files over **AES-256-GCM** encrypted parallel TCP with 512 KB **SHA-256** verified resumable chunks.
* **Drag & Drop, Keyboard Shortcuts & System Tray:** Drop files anywhere in the window, paste files/screenshots/text notes directly with **`Ctrl+V`**, press **`Enter`** to send selected files immediately or accept incoming transfer requests, press **`Esc`** to decline, cancel, or dismiss dialogs, preview image thumbnails in the queue and recent files grid, and keep K-Share running quietly in the **System Tray** so your PC stays discoverable on LAN.
* **Desktop Web / QR Share Server:** Host a local **HTTP / self-signed HTTPS (TLS with SHA-256 fingerprint)** server right from your PC with optional **6-digit PIN**, browser **Access Requests** approval gate, **One-Time Share**, and bidirectional file & text note uploads.
* **Transfer Statistics & Trusted Devices:** Track all-time and daily volume, speed, and success rate with an interactive 7-day bar chart and device breakdown, plus manage cryptographically pinned Trusted Devices and check GitHub Releases for updates.

### 📱 Android, 📺 Android TV & ⌚ Wear OS Upgrades
* **Cross-Platform Desktop Recognition:** Phones, Android TVs, and Wear OS watches now discover and display desktop PCs with a unified Material 3 Expressive **Desktop PC** badge across every platform.
* **Stronger LAN Discovery & Wear OS Wi-Fi Wakeup:** Added active UDP probing (`KSLAN2_PROBE`) with subnet-aware broadcast detection and dual Wi-Fi network requests (`WifiKeeper`) so Wear OS wakes its Wi-Fi radio reliably even while connected over Bluetooth. Increased Wear OS peer discovery timeout from 10s to 20s.
* **Android 14+ TV Package Installer Animation Fix:** Moved the TV package installer dialog to a fixed full-screen transparent overlay so card expansion and install progress animations run smoothly at 60 FPS on Android 14+ TVs without `WindowManager` resize glitches.
* **Isolated External "Open With" Handlers (Phone & TV):** Separated TV's **K-Share Media** handler into a dedicated `ExternalMediaViewerActivity` and isolated external Package Installer, Text Viewer, and Media Viewer activities (`taskAffinity=""`) so opening files from third-party file managers no longer launches or brings forward the main K-Share app.
* **Privacy & Supply Chain Hardening:** Added `PRIVACY.md`, `CODE_SIGNING_POLICY.md`, Gradle Wrapper SHA-256 verification, and unified `SHA256SUMS.txt` checksums covering all Android, Wear OS, Windows, and Linux release files.

---

### 📦 Downloads
* **Android (Phones, Tablets & Android TV / Google TV — Standard):** `K-Share-4.0.0.apk`
* **Android (Phones, Tablets & Android TV / Google TV — 100% FOSS):** `K-Share-foss-4.0.0.apk`
* **Wear OS Watch:** `K-Share-watch-4.0.0.apk`
* **Windows Installer (x64):** `K-Share-4.0.0.exe`
* **Windows Portable (x64):** `K-Share-4.0.0-Windows-Portable.zip`
* **Linux Debian / Ubuntu / Mint (amd64):** `k-share_4.0.0_amd64.deb`
* **Linux Universal (x86_64):** `K-Share-4.0.0-Linux-x86_64.AppImage`
* **Checksums:** `SHA256SUMS.txt`

> **Note on Windows SmartScreen:** Current Windows builds are unsigned while K-Share prepares its application for free open-source code signing via the SignPath Foundation (see `CODE_SIGNING_POLICY.md`). If Windows SmartScreen displays *"Windows protected your PC"*, click **More info → Run anyway**, and verify the file hash against `SHA256SUMS.txt`.

> **Note on Google Play Protect:** Because K-Share is distributed outside Google Play and uses local file access and package-installer permissions, Play Protect may show an *"Unrecognized app"* or scan prompt on first install. You can safely choose **Scan app** or **More details → Install anyway**.

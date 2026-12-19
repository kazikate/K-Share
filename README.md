<div align="center">

<!-- Uncomment below if you add an app icon to docs/icon.png -->
<!-- <img src="docs/icon.png" alt="K-Share Logo" width="100" /> -->

# K-Share

**Fast, offline file transfer between Android phones and Wear OS watches.**

[![Latest Release](https://img.shields.io/github/v/release/kazikate/K-Share?style=for-the-badge&logo=github&label=Release&color=7c5cff)](https://github.com/kazikate/K-Share/releases/latest)
[![License](https://img.shields.io/badge/License-GPLv3-7c5cff?style=for-the-badge)](LICENSE)
![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Wear OS](https://img.shields.io/badge/Wear%20OS-3%2B-4285F4?style=for-the-badge&logo=wearos&logoColor=white)

[Download](https://github.com/kazikate/K-Share/releases/latest) •
[Features](#features) •
[Installation](#installation) •
[Usage](#usage) •
[Developers](#developers)

</div>

---

**K-Share** is the shortest path to sending files between your Android devices—whether **phone-to-phone** or between your **phone and smartwatch**. Open the app, pick your device, and send. No cloud, no accounts, no internet required—files transfer directly between devices.

Built with **Material 3 Expressive**, it brings dynamic colors and pure AMOLED black to your phone, paired with a round-screen Wear OS layout, expressive edge buttons, and Ambient (AOD) support on your watch.

<!-- Uncomment when you add screenshots to the docs/ folder
## 📸 Screenshots

<div align="center">
  <img src="docs/phone-home.png" width="24%" alt="Phone Home" />
  <img src="docs/phone-files.png" width="24%" alt="File Manager" />
  <img src="docs/watch-home.png" width="20%" alt="Watch Home" />
  <img src="docs/watch-transfer.png" width="20%" alt="Watch Transfer" />
</div>
-->

---

<a id="features"></a>
## ✨ Features

### 🔄 Fast Two-Way Transfer
* **Phone & Watch Ready:** Works directly between **Android phones** as well as between **phone and Wear OS watch**.
* **Direct Wi-Fi Speed:** When both devices are on the same Wi-Fi network, files transfer directly over a local TCP socket. If not, K-Share automatically falls back to Bluetooth.
* **Smart Fallback Alerts:** Notifies you when falling back to Bluetooth and surfaces a quick **Wi-Fi Settings** shortcut directly on the watch.
* **Safe & Full Control:** Multi-file selection, live percentage progress, and instant transfer cancellation from either device—incomplete files are automatically deleted if a transfer is canceled or interrupted, leaving no corrupted partial files behind.

### 📱 Phone & ⌚ Watch Experience
| Phone (`phone`) | Watch (`wear`) |
| :--- | :--- |
| Transfer to nearby Android phones or watches, or send from any app via **Share → K-Share** | Built-in package installer for **`.apk`, `.apks`, `.xapk`, and `.apkm`** directly on the watch |
| Built-in file manager (browse, open, send, delete) | Browse watch storage and send files back to your phone |
| System / Light / Dark themes, Dynamic Color, **Pure Black (AMOLED)** | Multi-device picker with swipe and rotating bezel/crown support |
| Device name, auto-accept, keep-screen-on, and native **Predictive Back** support | **Ambient (AOD) & Ongoing Activity:** keeps transfers alive in the background with live progress when your wrist drops |

---

## 📋 Requirements

| Component | Phone | Watch |
| :--- | :--- | :--- |
| **OS** | Android 10 (API 29)+ | Wear OS 3 (API 30)+ |
| **Services** | Google Play Services *(Nearby Connections)* | Google Play Services |
| **Connectivity** | Bluetooth & Wi-Fi enabled | Bluetooth & Wi-Fi enabled |
| **Tested On** | Galaxy S23 Ultra | Galaxy Watch 7 |

> [!TIP]
> For maximum speed, connect both devices to the **same Wi-Fi network**. Transfers still work on different networks, but they will fall back to Bluetooth and run significantly slower.

---

<a id="installation"></a>
## 📥 Installation

Download the APKs you need from the [Releases](https://github.com/kazikate/K-Share/releases/latest) page:
* **Phone:** `K-Share-phone-<version>.apk` *(install on each phone for phone-to-phone transfers)*
* **Watch:** `K-Share-watch-<version>.apk`

> [!IMPORTANT]
> **Upgrading from pre-v1.0 builds:** Earlier development builds were signed with different keys. Uninstall any old dev build once before installing `v1.0.0`. Future updates will install cleanly over existing versions.

### 📱 Installing on Phone
1. Download and tap `K-Share-phone-<version>.apk`.
2. Allow **Install unknown apps** for your browser or file manager if prompted.
3. Open K-Share and grant the requested permissions.

### ⌚ Installing on Watch (Wireless ADB)
1. On your watch, go to **Settings → About watch → Software** and tap **Software version** 5 times to enable Developer Options.
2. Open **Settings → Developer options** and enable **ADB debugging** and **Wireless debugging**.
3. Ensure your watch and the device running ADB are on the same Wi-Fi network.
4. Open **Wireless debugging → Pair new device**, then pair, connect, and install:

```bash
adb pair <watch-ip>:<pairing-port>      # enter the pairing code shown on watch
adb connect <watch-ip>:<connect-port>
adb install K-Share-watch-<version>.apk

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
```

> [!NOTE]
> No PC? You can also sideload the watch APK directly from your phone using any third-party wireless ADB installer app.

#### 🔓 Optional: Grant All Files Access on Watch
Wear OS does not include Android's *"All files access"* settings screen. The **`Download/K-Share`** folder works out of the box without this step, but if you want to browse, delete, and send **any file** on your watch's storage from the **Files** tab, run this command while connected via ADB:

```bash
adb shell appops set com.kshare.watch MANAGE_EXTERNAL_STORAGE allow
```

*(If K-Share is already open on the watch, reopen the **Files** screen or restart the app for full storage access to appear.)*

---

<a id="usage"></a>
## 🚀 Usage

* **Phone to Phone:** Open K-Share on both phones—keep the sender on the **Send** tab and the receiver on the **Receive** tab. Tap the receiving phone on the sender, pick your files, and accept on the other device.
* **Phone to Watch:** Open K-Share on your watch (it waits on the *"Visible"* screen). On your phone, tap your watch in the **Send** tab, pick your files, and accept on the watch.
* **Watch to Phone:** Open the **Receive** tab on your phone. On your watch, tap **Send → Send to phone**, select your files, and pick your phone.
* **Install Apps on Watch:** Send an `.apk`, `.apks`, `.xapk`, or `.apkm` file to your watch and tap it when finished—or open it anytime from the watch's **Files** screen—to install it directly.
* **From Other Apps:** Select files in Gallery, Files, or any other app and choose **Share → K-Share**.

All received files are saved to **`Downloads/K-Share`**.

---

## ⚙️ How It Works & Privacy

1. **Discovery:** Devices discover and connect to each other over Bluetooth/BLE using Google **Nearby Connections**.
2. **Transfer:** The receiver opens a temporary local TCP socket and shares its local address over Nearby. If both devices share the same Wi-Fi network, files stream directly over Wi-Fi; otherwise, transfer falls back to Bluetooth.
3. **Atomic Saves:** Incoming files are written with Android's `IS_PENDING` flag and published only after every byte is received; canceled or interrupted transfers are cleaned up automatically.
4. **Privacy:** K-Share has **no accounts, no ads, no analytics, and no tracking.** Files never touch any external server—they go straight from one device to the other.

<details>
<summary><b>🔒 Permissions Explained</b></summary>
<br>

| Permission | Purpose |
| :--- | :--- |
| **Bluetooth, Nearby Devices, Location** | Required by Android to scan for nearby devices. Your location is never logged or shared. |
| **Wi-Fi State / Change Wi-Fi** | Detects local IP address and keeps Wi-Fi active during transfers. |
| **Internet** | Used strictly for local network TCP sockets; no data is sent to the internet. |
| **Media / All Files** | Enables the file picker and built-in file manager *(on Wear OS, full storage access can be granted via ADB)*. |
| **Install Unknown Apps** | Allows installing `.apk`, `.apks`, `.xapk`, and `.apkm` packages directly from K-Share. |
| **Notifications & Wake Lock (Watch)** | Keeps transfers alive via Foreground Service / Ongoing Activity and displays live status in Ambient (AOD) mode. |

</details>

<details>
<summary><b>🛠️ Troubleshooting</b></summary>
<br>

* **Devices can't find each other:** Make sure Bluetooth, Wi-Fi, and K-Share are open on both devices (the receiving device must be on the **Receive** tab or the watch's *"Visible"* screen). Check *Nearby devices* and *Location* permissions on your phone, and disable battery saver.
* **Transfer is very slow:** The connection likely fell back to Bluetooth. Connect both devices to the same Wi-Fi network (you can use the *Wi-Fi Settings* button on the watch).
* **Watch storage looks empty in Files:** Grant full storage access via ADB (`adb shell appops set com.kshare.watch MANAGE_EXTERNAL_STORAGE allow`). The `Download/K-Share` folder works even without this permission.
* **Watch app closes when lowering wrist:** Ambient (AOD) mode and Ongoing Activity keep active sessions alive—make sure you're on the latest release and allow notifications on the watch.
* **"App not installed" / signature mismatch:** Uninstall any older pre-v1.0 dev build first, then install cleanly.

</details>

---

<a id="developers"></a>
## 👨‍💻 For Developers

**Requirements:** JDK 17 and Gradle 9.3.1

### Project Structure

```text
K-Share/
├── core/                  # Shared engine: Nearby, TCP transfer, file ops, package installer, ViewModel
├── phone/                 # Phone app (Jetpack Compose, Material 3 Expressive)
├── wear/                  # Watch app (Wear Compose Material 3)
└── .github/workflows/
    ├── build.yml          # Builds debug APKs on every push/PR
    └── release.yml        # Builds & publishes signed release APKs on v* tags
```

### Building from Source

```bash
# Build Debug APKs
gradle :phone:assembleDebug :wear:assembleDebug

# Build Release APKs (requires signing key)
gradle :phone:assembleRelease :wear:assembleRelease
```

> [!NOTE]
> No local setup? Fork the repo and run **Actions → Build K-Share → Run workflow** to build in the cloud and download APKs from **Artifacts**.

---

## 🤝 Contributing & License

Found a bug or have a feature request? Open an issue on the [Issues](https://github.com/kazikate/K-Share/issues) page *(include your device models, Android/Wear OS versions, and K-Share version)*.

* **Developer:** [@kazikate](https://github.com/kazikate)
* **Built with:** [Google Nearby Connections](https://developers.google.com/nearby/connections/overview) · [Jetpack Compose](https://developer.android.com/jetpack/compose) · [Material 3](https://m3.material.io/) · [Wear Compose](https://developer.android.com/training/wearables/compose) · [AndroidX Graphics Shapes](https://developer.android.com/jetpack/androidx/releases/graphics)
* **License:** [GNU GPLv3](LICENSE) © 2026 kazikate

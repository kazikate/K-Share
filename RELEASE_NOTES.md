## K-Share v1.0

Fast, offline, account-free file transfer between Android phones and Galaxy Watch. First stable release.

### What's New
- **Two-way transfer:** Send multiple files from phone to watch and watch to phone.
- **Fast transfer:** Uses direct local Wi-Fi when both devices share the same network, with automatic fallback to Bluetooth.
- **Bluetooth fallback alert:** Notifies you when speeds drop and automatically surfaces a **Wi-Fi Settings** button on the watch.
- **Cancel anytime:** Cancel active transfers from either your phone or watch.
- **Phone:** Share menu support, full-source file picker, tap-to-send on detected devices, and a built-in file manager.
- **New Settings screen:** Theme, dynamic color, pure black (AMOLED), device name, auto-accept, keep screen on, and About.
- **Watch:** Material 3 Expressive UI, smooth transitions, clear error alerts, and **Ambient (AOD) support** so the app stays active when your wrist drops.
- **Consistent signing:** All future releases will be signed with the same key, allowing seamless updates over existing installs.

### Installation
| File | Target |
| :--- | :--- |
| `K-Share-phone-1.0.0.apk` | Phone (Android 10+) |
| `K-Share-watch-1.0.0.apk` | Watch (Wear OS 3+, via ADB) |

See the [README](https://github.com/kazikate/K-Share#-installation) for step-by-step installation instructions.

> [!IMPORTANT]
> **Upgrading from an older dev build?** Uninstall it first. Earlier development builds were signed with different keys, so `v1.0.0` cannot be installed over them. This is a one-time step.

You can verify the integrity of the downloaded APKs using `SHA256SUMS.txt`.

# K-Share v2.6.0 — Security, Testing & Modular Architecture

K-Share **v2.6.0** hardens the local transfer stack with mutual cryptographic authentication and 6-digit verification codes, closes archive/web attack vectors, introduces automated JVM unit & socket tests with Gradle Wrapper, fixes Wear OS package installation regressions, and modularizes the largest core and UI files across all modules.

---

## 🔒 Security & Protocol Hardening

- **KSL2 Mutually Authenticated LAN Handshake (`LanHandshake`):** Upgraded the direct LAN control channel to `KSL2`. Both sender and receiver sign a **length-prefixed SHA-256 transcript** (preventing delimiter collisions) binding ephemeral ECDH (P-256) keys, device IDs, and session nonces using their Android Keystore-backed `DeviceIdentity`. Pinned (trusted) peers enforce strict public key matching.
  - *Backward Compatibility:* Legacy `KSL1` requests are rejected on LAN to prevent protocol downgrade attacks; connections with older app versions automatically fall back to Nearby Connections.
- **6-Digit Verification Codes & Web PINs:** Upgraded both LAN pairing verification codes and Web / QR Share PINs from 4 digits to **6 digits** (1,000,000 combinations) across Phone, Watch, and the local Web UI (`LanHandshake`, `LocalWebSecurity`, `WebShareUi`, `WebShareSheet`, `QrSessionUi`).
- **Incoming File Header Limits (`TransferProtocol`):** V1, V2/V2E, and V3E transfers now validate incoming file metadata before writing to disk—enforcing a maximum of **2,000 files per session**, **64 GB per file**, **255-character filename cap**, and path traversal sanitization.
- **AES-256-GCM Stream Integrity (`TransferCrypto`):** Added strict salt-length validation and separated truncated 4-byte frame headers from clean stream EOF so cut or corrupted ciphertext frames always fail fast instead of terminating silently.
- **ZIP & APK Bundle Safety (`ZipSafety` & `ApkBundleInstaller`):** Hardened `.zip`, `.apks`, `.xapk`, and `.apkm` extraction against Zip Slip and ZIP bombs with entry count caps (`2,048`), max bundle APK limits (`64`), live compressed-byte counting, compression ratio checks, and extraction timeouts. Non-APK files and directory entries are safely drained without writing to disk so `closeEntry()` cannot bypass resource limits.
- **Scoped Network Security (`network_security_config.xml`):** Replaced global `usesCleartextTraffic="true"` with a domain-scoped policy that keeps local Wi-Fi/Hotspot QR sessions working while strictly blocking cleartext HTTP for `github.com` and `githubusercontent.com`.
- **Local Web Server Guard (`LocalWebSecurity`):** Isolated and hardened IP-based PIN lockout (5 failed attempts, 30s lockout), access request rate limiting (`HTTP 429`), TTL-bound approval/denial records, and strict HTTP header/URI size limits (`414` / `431`).

---

## 🛠️ Fixes & Platform Improvements

- **Wear OS "Done" Screen APK Fix (`WearTransferScreens`):** Resolved `MediaStore` URIs to actual files on disk before launching installation, fixing the *"Invalid package"* error when tapping received APKs directly from the completion screen.
- **Wear OS Splash Icon (`ic_splash_icon.xml`):** Restored the 9-lobe expressive star-badge splash vector with dynamic system accent colors (`system_accent1`).
- **Silent App Updates (Android 12+):** Added `UPDATE_PACKAGES_WITHOUT_USER_ACTION` and configured `USER_ACTION_NOT_REQUIRED` / update ownership (`API 34+`) in `ApkBundleInstaller` so K-Share-installed apps can update without extra system confirmation prompts.
- **Manifest Permissions:** Added missing `ACCESS_NETWORK_STATE`, `CHANGE_NETWORK_STATE`, and `CHANGE_WIFI_MULTICAST_STATE` permissions for reliable LAN discovery on both Phone and Watch.

---

## ✅ Automated Tests, Gradle Wrapper & CI/CD

- **7 Emulator-Free JVM Test Suites:** Wired directly into GitHub Actions (`build.yml` and `release.yml`) before APK assembly—including loopback TCP/HTTP socket integration tests, ZIP-bomb & directory-entry payload tests, and length-prefixed transcript collision/tamper tests:
  - **`:core`:** `TransferCryptoTest`, `LanHandshakeTest`, `TransferProtocolTest`, `LocalWebServerTest`, `ResumeStoreTest`
  - **`:phone`:** `ZipSafetyTest`, `AppUpdaterTest`
- **Gradle Wrapper (`9.3.1`):** Added `gradlew`, `gradlew.bat`, and `gradle/wrapper/` for reproducible, zero-setup builds on any machine and in CI.
- **PR-Ready CI (`build.yml`):** Enabled `pull_request` triggers on `main` to run all unit tests automatically on PRs while keeping signed APK assembly gated to `push` and manual runs.

---

## 🧱 Modular Architecture

Refactored the largest monolithic files into focused, responsibility-based components without breaking existing APIs or UX:

- **`:core`:** `KShareEngine` (`TransferProtocol`, `LanHandshake`, `WifiTransferTransport`), `LocalWebServer` (`LocalWebSecurity`), `ResumeStore` (pure JVM-compatible metadata storage)
- **`:phone`:** `FileManager` (`FileManagerModels`, `FileManagerComponents`, `FileManagerSheets`), `SettingsScreen` (`SettingsComponents`, `SettingsSheets`), `QrSessionUi` (`QrScannerOverlay`, `QrSessionClient`), `AppUpdater` (`UpdateVerifier`)
- **`:wear`:** `WearApp` (`WearGlyphs`, `WearCommonUi`, `WearTextAndNote`, `WearTransferScreens`, `WearFilesScreen`)

---

## 📦 Downloads & Verification

- **Phone:** `K-Share-phone-2.6.0.apk`
- **Wear OS Watch:** `K-Share-watch-2.6.0.apk`
- **Checksums:** `SHA256SUMS.txt` (automatically verified by the in-app updater)

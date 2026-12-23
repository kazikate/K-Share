# K-Share v2.6.0 — Security, Testing & Modular Architecture

K-Share **v2.6.0** focuses on hardening the local transfer stack with mutual cryptographic authentication, covering critical security paths with automated JVM unit tests, and modularizing the largest core and UI files across all modules.

---

## 🔒 Security & Protocol Hardening

- **KSL2 Mutually Authenticated LAN Handshake:** Upgraded the direct LAN control channel to `KSL2`. Both sender and receiver sign a SHA-256 transcript binding ephemeral ECDH (P-256) keys, device IDs, and session nonces using their Android Keystore-backed `DeviceIdentity`. Pinned (trusted) peers enforce strict public key matching.
  - *Backward Compatibility:* Legacy `KSL1` requests are rejected on LAN to prevent protocol downgrade attacks; connections with older app versions automatically fall back to Nearby Connections.
- **Incoming File Header Limits (`TransferProtocol`):** V1, V2/V2E, and V3E transfers now validate incoming file metadata before writing to disk—enforcing a maximum of **2,000 files per session**, **64 GB per file**, **255-character filename cap**, and path traversal sanitization.
- **AES-256-GCM Stream Integrity (`TransferCrypto`):** Separated truncated 4-byte frame headers from clean stream EOF so cut or corrupted ciphertext frames always fail fast instead of terminating silently.
- **ZIP & APK Bundle Safety (`ZipSafety` & `ApkBundleInstaller`):** Added Zip Slip (path traversal) protection, entry count caps, and byte-copy limits when extracting `.zip`, `.apks`, `.xapk`, and `.apkm` archives.
- **Scoped Network Security (`network_security_config.xml`):** Replaced global `usesCleartextTraffic="true"` with a domain-scoped policy that keeps local Wi-Fi/Hotspot QR sessions working while strictly blocking cleartext HTTP for `github.com` and `githubusercontent.com`.
- **Local Web Server Guard (`LocalWebSecurity`):** Isolated and hardened IP-based PIN lockout (5 failed attempts), access request rate limiting (`HTTP 429`), TTL-bound approval/denial records, and strict HTTP header/URI size limits.

---

## ✅ Automated Unit Tests & CI/CD

Added **7 emulator-free JVM unit test suites** wired directly into GitHub Actions (`build.yml` and `release.yml`) before APK assembly. Any security or protocol regression automatically blocks the build and release pipeline:

- **`:core`:** `TransferCryptoTest`, `LanHandshakeTest`, `TransferProtocolTest`, `LocalWebServerTest`, `ResumeStoreTest`
- **`:phone`:** `ZipSafetyTest`, `AppUpdaterTest`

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

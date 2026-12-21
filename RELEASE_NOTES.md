# K-Share v2.1.0 — Security & Web Access Update

**v2.1.0** is a major security-focused release introducing end-to-end encrypted local Wi-Fi transfers, cryptographic trusted device verification, a browser access approval gate, and mandatory update integrity checks.

> [!WARNING]
> **Security Advisory for Earlier Versions (`v2.0.x` and below)**
> Versions prior to `v2.1.0` lacked encrypted local Wi-Fi transfers, cryptographic trusted device authentication, web share access approval, and mandatory update integrity checks. All users are strongly advised to update to **v2.1.0**.
>
> *Note: Due to the new security and signature verification architecture, a clean install may be required when upgrading from earlier versions.*

---

## 🔒 Security & Encryption

### Device-to-Device Transfer & Authentication
* **End-to-End Encrypted Wi-Fi Transfers (AES-256-GCM):** Direct TCP transfers over the local network are now encrypted using a random per-session AES-256 key and unique per-chunk nonces, with GCM authentication tags ensuring data integrity in transit.
* **Cryptographic Trusted Devices:** Trusted devices are no longer identified solely by device name or UID. Devices now use `AndroidKeyStore`-backed EC (P-256) public key pinning and perform cryptographic `challenge-response` verification on every connection.
* **Two-Way Verification Code:** During initial pairing, the verification code is now displayed on both the receiver and the sender (Phone and Wear OS).

### Web / QR Share Security & Access Control
* **Access Approval Gate (New):** Shared files are no longer immediately exposed when opened in a browser. Incoming browser sessions now send an approval request showing the client's device/browser info and IP address to the QR screen; downloads and uploads remain blocked until accepted. You can optionally disable *"Require approval"* for direct access.
* **Access Records & Rate Limiting:**
  * Approved clients are capped at **100 entries / 30-minute TTL**, and denied clients at **100 entries / 5-minute TTL**, with automatic cleanup of expired records.
  * Web access requests are rate-limited to **5 requests per minute per IP**, returning `HTTP 429` when exceeded.
  * The rate-limit IP tracking table is capped at **256 entries** with an eviction policy that preserves active lockouts.
* **Local HTTPS (TLS 1.2 / TLS 1.3):** Key pairs are generated inside `AndroidKeyStore`, and the certificate's SHA-256 fingerprint is displayed on the QR screen. If HTTPS fails to start, the server no longer falls back silently to unencrypted HTTP and explicitly alerts the user.
* **PIN Protection Hardening:** Removed PIN authentication via URL query parameters (`?pin=`). PINs are now verified exclusively via `POST` using constant-time comparison and stored in `HttpOnly` cookies (with `Secure` enabled under HTTPS). Five failed attempts lock out the offending IP for **30 seconds**.
* **Server Resource & Upload Safeguards:**
  * The local web server now binds strictly to the active local Wi-Fi/Hotspot IP address instead of all network interfaces.
  * Added strict limits for concurrent clients, thread pool size, HTTP header size/line count, maximum upload size, and socket timeouts.
  * Uploaded files now verify actual received bytes against `Content-Length`; incomplete uploads are rejected and automatically removed from `MediaStore`.

### Updater & Package Security
* **Mandatory SHA-256 & Signature Verification:** The in-app updater now requires both `SHA256SUMS.txt` (or GitHub asset digest) verification and an exact developer signing certificate match against the installed app before installing Phone or Wear OS APKs.
* **ZIP Extraction Hardening:** Added ZIP-Slip (canonical path) protection, limits on file count, extracted size, and compression ratio, plus automatic temporary folder cleanup after failed extractions.

---

## ✨ UI & Performance
* **Wear OS Send Screen:** Updated the verification code display to match the clean, integrated transition used in Receive mode.

---

## 📝 Notes
* Because Local HTTPS uses a self-signed certificate generated on your device, browsers will display a security warning on first visit. You can verify the connection using the SHA-256 fingerprint shown on the QR screen.

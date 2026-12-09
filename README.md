# K-Share

Galaxy Watch (Wear OS) ↔ Android telefon arasında Quick Share tarzı dosya aktarımı.
Nearby Connections: keşif BLE ile, asıl aktarım Wi-Fi'ye yükseltilerek (P2P_POINT_TO_POINT).

- `core/`  – aktarım motoru + ortak ViewModel
- `phone/` – telefon uygulaması (Material 3 Expressive, Paylaş menüsüne entegre)
- `wear/`  – saat uygulaması (Wear Compose Material 3)

## Derleme
GitHub'a push et → Actions → "Build K-Share" → Artifacts'tan `K-Share-phone-debug` ve `K-Share-wear-debug` APK'larını indir.

## Kurulum
- Telefon: APK'yı yükle.
- Saat: Geliştirici seçenekleri → Kablosuz hata ayıklama, sonra `adb connect <saat-ip>:<port>` ve `adb install K-Share-wear-debug.apk`.

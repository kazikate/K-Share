## K-Share v1.6.0

A major feature and reliability update for both Phone and Wear OS, introducing a built-in package installer on the watch, safe transfer cancellation, AOD support, and a full Material 3 Expressive refresh.

### ✨ New Features
- **Built-in Package Installer (Wear OS):** Install `.apk`, `.apks`, `.xapk`, and `.apkm` packages directly on your watch right after receiving them or from the built-in file manager.
- **Safe Transfer Cancellation:** Files are now written with Android's `IS_PENDING` state and automatically deleted if a transfer is canceled mid-way or the connection drops—no more leftover corrupted partial files.
- **Always-On Display (AOD) & Ongoing Activity (Wear OS):** Active transfers and receive/search states stay alive via a Foreground Service and display live progress and status directly in ambient mode.
- **Multi-Device Pager with Rotary Support (Wear OS):** When multiple nearby devices are detected, browse and pick them smoothly using swipe gestures or the watch's rotating bezel/crown.
- **Predictive Back Gesture (Phone):** Added native Android Predictive Back support for smooth gesture navigation.
- **New Settings & Controls (Phone):** Auto-accept incoming transfers, keep screen awake during transfers, and customize appearance (System/Light/Dark theme, Dynamic Color, and true AMOLED Black).
- **Dynamic Splash Screen:** Integrated Android's SplashScreen API with Material You color synchronization across Phone and Wear OS.

### 🎨 UI & Experience
- Refreshed Phone and Wear OS interfaces with Material 3 Expressive components (segmented cards, expressive modal bottom sheets, wavy progress indicators, and custom vector glyphs).

### 🐛 Bug Fixes & Reliability
- Fixed leftover partial/corrupted files in `Downloads/K-Share` when canceling large transfers.
- Added automatic silent retry for transient `STATUS_ENDPOINT_UNKNOWN (8011)` connection errors during peer discovery refresh.
- Improved Wear OS navigation stability and splash screen color consistency on API 31/34+.

## ✨ What's New in v1.5.0 — Expressive & Always-On

K-Share **v1.5.0** is a major upgrade focused on Wear OS Always-On Display reliability, smoother multi-device discovery, and fluid **Material 3 Expressive** animations across both phone and watch.

---

### ⌚ Upgraded Wear OS Always-On Display & Background Reliability
* **Always-On Across Every Active Mode:** Removed forced screen-on locks so your watch smoothly enters AOD while **Receiving (Visible)**, **Searching**, **Connecting**, handling **Incoming requests**, or **Transferring**—instead of staying bright.
* **Foreground Service & Ongoing Activity:** Added a dedicated background service (`dataSync`) and **Wear OS Ongoing Activity** support. The system will no longer kill K-Share or drop active transfers after the AOD timeout; a live K-Share icon stays pinned to your watch face so you can jump right back in.
* **Material You Badge & Larger Clock:** Redesigned the ambient screen with a larger dynamic-color K-Share badge above a bigger clock that automatically follows your watch's 12/24-hour format.
* **Live Status & Burn-In Protection:** Idle AOD shows only the icon and time. Active modes display live status beneath the clock—with percentage and a minimal progress bar during transfers—while subtly shifting position every minute to protect OLED screens.

---

### ⌚ Swipeable Multi-Device Picker & Bezel Support
* **Animated Icon Pager:** Discovering multiple nearby devices on the watch now smoothly animates into a centered, icon-based horizontal pager with spinning Material You device badges instead of jumping into a plain text list.
* **Fixed Header & Curved Edge Indicator:** The *"Select device"* title stays anchored at the top while you swipe, paired with a right-edge curved indicator (dots for up to 6 devices, curved scrollbar beyond 6).
* **Rotary / Touch Bezel Support:** Browse discovered devices using the watch bezel with subtle `CLOCK_TICK` haptic feedback.
* **Back Button Fix:** Fixed an issue where pressing the hardware back button did not exit the multi-device picker screen.

---

### 📱 Material 3 Expressive Grid & Fluid Transitions (Phone)
* **Centered 2-Column Grid:** Replaced the horizontal peer row with a centered 2-column grid powered by Material 3 Expressive spring animations—staying centered up to 6 devices and expanding downward cleanly beyond 6.
* **Seamless Focus & Return Animations:** Tapping a device smoothly scales and moves it to the center while other devices softly fade out. If a connection is declined or fails, the device animates right back into its grid slot after displaying the error.
* **Clearer Error Placement:** Moved connection error messages directly beneath the device name so they are never hidden behind the selected files bar.

---

### 🛠️ Discovery & Connection Fixes
* **No More Duplicate Devices:** Assigned each installation a persistent short identifier so exiting and re-entering Receive mode never lists the same device twice.
* **Automatic Stale Device Cleanup:** Properly stops advertising/discovery on exit and silently refreshes discovery in the background so devices that leave Receive mode disappear automatically instead of lingering in the list.
* **Silent `8011` Error Recovery:** Automatically refreshes and retries once in the background if a device tap collides with a discovery refresh cycle (`STATUS_ENDPOINT_UNKNOWN`).
* **Clean Error Auto-Dismissal:** Declined or failed connection errors now display for 5 seconds on both phone and watch before clearing cleanly, preventing old errors from reappearing when switching back to single- or multi-device views.

---

## 📦 Downloads
* **Phone:** `K-Share-phone-1.5.0.apk` *(Android 10+ — works for both phone ↔ watch and phone ↔ phone transfers)*
* **Watch:** `K-Share-watch-1.5.0.apk` *(Wear OS 3+)*
* **Checksums:** `SHA256SUMS.txt`

> [!NOTE]
> * Signed with the same release key as `v1.0.0`—you can install this update directly over your existing version without uninstalling.
> * On Wear OS, allow the one-time **notification permission** prompt so Ongoing Activity and background transfer protection can stay active in AOD mode.

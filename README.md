# PadLink

A minimal, matte-graphite Android Bluetooth HID trackpad, keyboard, and shortcut remote for Windows, macOS, Linux, and smart TVs. **No companion PC software, no USB cable, no cloud, and no account required.**

[![Download Latest APK](https://img.shields.io/github/v/release/Pranava19/PadLink?label=Download%20APK&color=38BDF8)](https://github.com/Pranava19/PadLink/releases/latest)

## Features

- **Unified Trackpad + Keyboard Screen:**
  - Responsive multi-touch trackpad with pointer acceleration, unbuffered touch dispatch, tap-to-click visual ripple, and left-handed layout mirroring.
  - Vertical right-edge scroll rail + two-finger vertical/horizontal scrolling (`AC Pan`) with smooth inertia and pinch-to-zoom (`Ctrl+Scroll` on Win/Linux, `Cmd+=/−` on macOS).
  - Compact `Left / Drag / Right` buttons and `1x / 1.5x / 2x` speed selector.
  - Equal-width latched modifier strip (**`Win` / `Shift` / `Ctrl` / `Alt`**) adapting automatically to `Windows`, `macOS`, and `Linux` presets.
  - Native phone keyboard auto-opens on launch with full word suggestions and autocorrect (**Live** diffing or **Draft** send mode).
- **One-Tap Paste & Share:** Types clipboard text over Bluetooth HID; detects copied images and prompts Android's share sheet (Quick Share / Bluetooth File Transfer).
- **Quick Host Switcher & Macro Pad (inside Devices sheet):**
  - One-tap switching between multiple paired hosts, plus cold-launch auto-reconnect to the last connected device.
  - Customizable **3×2 Macro Pad** (long-press any tile to edit label, modifiers, and key; persisted in DataStore).
- **Native Bluetooth HID Composite Profile:**
  - 6-key rollover keyboard (Report ID `1`)
  - 5-byte mouse with `AC Pan` horizontal scroll (Report ID `2`)
  - Consumer Control media keys: Play/Pause, Next, Prev, Vol+, Vol−, Mute (Report ID `3`)
- **Clean Lifecycle & Privacy:**
  - Stops cleanly when swiped away from recents (`onTaskRemoved` / `onDestroy`) — no lingering background notification.
  - Local-only input, optional GitHub Releases update check (`INTERNET` used solely for checking `releases/latest`), signed release APKs, zero telemetry.
- **OLED / Dim Mode & Tactile Haptics:** Pure `#000000` dim theme for dark rooms plus separate tap and scroll-tick haptic toggles.

## Install

1. Open [**Releases → Latest**](https://github.com/Pranava19/PadLink/releases/latest) on your Android 9+ phone.
2. Download and install **`app-release.apk`**.
3. Follow the 2-step pairing prompt inside PadLink:
   - Tap **Make Discoverable** and pair the phone from your PC/Mac/Linux Bluetooth settings.
   - Tap the **BT** status pill inside PadLink and select your host *(don't tap the host inside Android Bluetooth settings)*.

Future releases signed with the same key notify you inside PadLink (**Update available**) and install directly over the previous version.

## Build & Test

Requires JDK 21:

```powershell
$env:JAVA_HOME = "C:\Users\prana\.jdks\jbr-21.0.13.1"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

Signed release APKs are built automatically in GitHub Actions (`.github/workflows/release.yml`) on every `v*` tag using repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).

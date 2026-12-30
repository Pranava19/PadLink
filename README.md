# PadLink

Offline dual-mode Android trackpad and keyboard for Windows 11. Uses native **Bluetooth HID** as the primary transport (no laptop software required) and falls back to a wired **USB TCP** bridge over `adb reverse` with a zero-dependency Python 3 Win32 listener.

## Features

- **Fused single-screen UI**: Live-sync text box, full trackpad, Left/Right click pads, modifiers, and arrows all on one screen without tab switching.
- **Live-sync `TextFieldValue` composer**:
  - Auto-focuses on launch so the phone's default soft keyboard opens immediately (`Hide KB` / `Show KB` toggle synced to `WindowInsets.ime`).
  - Uses `visualTransformation = VisualTransformation.None` with `KeyboardType.Password` and `autoCorrectEnabled = false` to suppress IME word-composition loops while keeping plain text visible.
  - Common-prefix + common-suffix diffing tracks `laptopCursorPos` directly (no cursor bounce to the end of the sentence).
  - Flushes keystrokes through a FIFO `Channel` (`15 ms` spacing for characters, `25 ms` for `KEY_LEFT` / `KEY_RIGHT` / `KEY_BACKSPACE`).
  - Local `×` button clears the composer without sending backspaces to the laptop.
- **Multi-touch trackpad**:
  - Single-finger drag with fractional remainder accumulation and configurable sensitivity (`0.5x–3.0x`).
  - Single-finger tap to left-click, two-finger tap to right-click.
  - Two-finger vertical drag and a `42 dp` right-edge vertical scroll strip (natural scrolling).
  - Long-press and move to drag with haptic feedback and guaranteed button-up release.
- **Modifiers & Extra Keys**:
  - Always-visible row with toggleable single-shot `Shift`, `Alt`, `Win`, `Ctrl` plus `←`, `↑`, `↓`, `→`.
  - Collapsible drawer (`▾`) with `Esc`, `Tab`, `Del`, `Home`, `End`, `PgUp`, `PgDn`, and `F1`–`F12`.
- **Dual-mode persistence & foreground service**:
  - `PadLinkService` (`connectedDevice` foreground service) keeps the active connection alive across backgrounding.
  - DataStore Preferences persists transport mode (`AUTO` / `BLUETOOTH` / `USB`), sensitivity, custom quick keys, and default typing mode.

## Architecture

```text
TrackpadScreen (Jetpack Compose)
  │  ├─ Live-sync TextFieldValue + laptopCursorPos
  │  ├─ FIFO Channel (15 ms typing / 25 ms cursor & backspace)
  │  └─ Multi-touch trackpad, scroll strip, modifiers & extra keys
  ▼
TransportManager  (AUTO / BLUETOOTH / USB, 2 s hysteresis, releaseAll on switch)
  ├─ BtHidTransport  ──► BluetoothHidDevice (composite Report ID 1 kbd + ID 2 mouse)
  └─ UsbTcpTransport ──► TCP 127.0.0.1:5555 (5-byte BE frames via adb reverse)
                             ▼
                         tools/windows_listener/padlink_listener.py (Win32 SendInput)
```

## Setup

### Option 1: Bluetooth HID mode (recommended, no laptop script)

1. Install PadLink on a real Android phone (Android 9+ / API 28+, `BLUETOOTH_CONNECT` granted on Android 12+).
2. Open **Devices** → **Make discoverable** (120 s).
3. On Windows: **Settings → Bluetooth & devices → Add device → Bluetooth**, pair with your phone.
4. Select your laptop from **Paired devices** inside PadLink's **Devices** dialog. The status banner turns green (`[BT] <laptop name>`) once connected.

### Option 2: USB fallback mode (`adb reverse`)

Connect the phone via USB with USB debugging enabled, then run on Windows:

```powershell
adb devices
adb -s <phone-serial> reverse tcp:5555 tcp:5555
python tools/windows_listener/padlink_listener.py
```

`padlink_listener.py` uses pure `ctypes` Win32 `SendInput` (stock Python 3, no `pip install` needed).

> **Port `5555` / `WinError 10013` note:** An Android emulator instance or stale process may already occupy TCP port `5555` on Windows, causing `WinError 10013` (permission/socket conflict) or connecting to the wrong device. Always pass `-s <phone-serial>` to `adb reverse`, and close any running emulator or check `netstat -ano | findstr :5555` before starting `padlink_listener.py`.

## Known OEM / Android Notes

- **`BluetoothHidDevice` availability:** Some Android ROMs or emulators do not expose the HID Device profile (`getProfileProxy` returns `false` or times out), or reject `registerApp` while the app is not in the foreground. `BtHidTransport` retries with `unregisterApp()` and a best-effort outgoing QoS fallback and logs full diagnostics under Logcat tag `PadLinkBT`. If a device does not support Bluetooth HID, PadLink automatically falls back to USB mode.
- **API 31+ / 33+ permissions:** `BLUETOOTH_CONNECT` is required for Bluetooth HID; `BLUETOOTH_ADVERTISE` is requested when making the phone discoverable; `POST_NOTIFICATIONS` is optional for the foreground service status notification.

## Build & Test

JDK 21 (`jbr-21`) is used for CLI builds:

```powershell
$env:JAVA_HOME = "C:\Users\prana\.jdks\jbr-21.0.13.1"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

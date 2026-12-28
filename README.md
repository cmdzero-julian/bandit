# Bandit

Local-first, subscription-free Android companion app for the Kmart Anko Smart Ring (JRing `0x56ff` BLE protocol), built with Kotlin, Jetpack Compose, **Geist** typography, and a Bevel-inspired dark/light interface.

## Features
- **Google Health Connect Sync:** Writes Heart Rate, Blood Oxygen (SpO₂), Sleep Sessions (Deep/Light/Awake stages), Steps, Distance, and optional Active Calories directly to Android Health Connect (feeding Google Fit and Samsung Health automatically).
- **Anko / JRing BLE Controls:** Live BLE scanner & pairing, battery readout, Auto Heart Rate interval (`Off` / `15m` / `30m` / `60m`), Find My Ring LED blink (`0x04`), Wave-to-Shutter toggle (`0x07`), and automatic ring clock sync (`0x01`).
- **Live BLE Packet Inspector:** View and copy raw 20-byte TX/RX GATT frames directly in the app.
- **Adaptive Fold UI:** Single-column cover layout and two-column unfolded layout with Dark & Light themes.

## CI Builds
Every push to `main` builds a persistently signed debug APK via `.github/workflows/build_main.yml` and uploads `Bandit-debug-apk` under GitHub Actions artifacts.

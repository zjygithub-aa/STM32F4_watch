# OV Watch Android App (SPP MVP)

This is a native Android Kotlin MVP app for OV-Watch classic Bluetooth SPP.

## Features in this version

- Connect/disconnect to paired SPP device
- Send key commands:
  - `OV+GET`
  - `OV+SUB=1`
  - `OV+SUB=0`
  - `OV+ACKFALL`
  - `OV+FALLEN=1`
  - `OV+FALLEN=0`
  - `OV+ST=YYYYMMDDHHMMSS`
- Parse and display:
  - `OV+DATA=...`
  - `OV+FALL=...`
- Simulation mode for development without hardware power

## If you do NOT have Android Studio

Use GitHub Actions to get APK:

1. Push this repository to GitHub.
2. Open `Actions` tab.
3. Run workflow: `Build OV Watch Android APK`.
4. Download artifact: `ov-watch-android-debug-apk`.
5. Install `app-debug.apk` on Android phone.

## Runtime permissions

- Android 12+:
  - `BLUETOOTH_SCAN`
  - `BLUETOOTH_CONNECT`
- Android 11 and below:
  - `BLUETOOTH`
  - `BLUETOOTH_ADMIN`
  - `ACCESS_FINE_LOCATION`

## Device search behavior

The app first tries paired device names containing:

- `KT6368A`
- `KT6368`
- `KT6328`
- `TD5322A`
- `SPP`

You can also enter a custom name hint in the input box before clicking `Connect`.

## Notes

- Phone should use classic Bluetooth pairing first.
- This app is for Android only in current phase.

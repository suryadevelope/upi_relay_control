# FunHub Admin (Android)

Android admin app for the **ESP32 Smart Gateway / FunHub Arcade** payment device.
It mirrors the desktop app in `../desktop_app` and talks to the same local device
API; the device firmware is unchanged.

## What it does

- Local app login with a PBKDF2-SHA256 account (first run creates the account,
  5 failed attempts trigger a 60-second lockout).
- Finds Smart Gateway devices on the local network with UDP discovery on port
  4210, or connects directly by IP address.
- Per-device challenge-response login. The admin password is never sent over
  the network; the app sends `HMAC-SHA256(password, "user:nonce")` and keeps the
  returned bearer token in memory.
- Overview: service enable/stop, active payment cancel, restart, relay test,
  relay OFF, live status polling, and the Mode 2 switch.
- Payment cards: add/edit/delete/reorder up to 10 cards, with timer, pulse +
  message, and pulse-count relay modes.
- Wi-Fi: scan and save credentials while connected to the device hotspot.
- Device settings: name, backend URL, backend device key, admin username and
  password, plus a warning when the device still uses factory credentials.
- Transaction history with success/failure and collected-total summary.

## Requirements

- Android Studio (or a command-line Android SDK) with **SDK 37** installed.
- **JDK 17** for the Gradle build.
- A phone on the same Wi-Fi network as the Smart Gateway. Android 17 asks for
  the **nearby devices / local network** permission the first time the app
  scans or connects; allow it.

## Build

From this folder (adjust the JDK path if yours differs):

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17.0.19"
.\gradlew.bat :app:assembleDebug `
  "-Dorg.gradle.java.home=C:\Program Files\Java\jdk-17.0.19" `
  --no-configuration-cache
```

The debug APK is written to:

```
app/build/outputs/apk/debug/app-debug.apk
```

Run the unit tests with:

```powershell
.\gradlew.bat :app:testDebugUnitTest `
  "-Dorg.gradle.java.home=C:\Program Files\Java\jdk-17.0.19" `
  --no-configuration-cache
```

## First use

1. Install and open **FunHub Admin**.
2. Create the local admin account (username + password of at least 8
   characters). This account only protects the app on this phone.
3. Allow the local-network permission if Android asks for it.
4. Tap **Scan network**. If discovery cannot see the device, use **Add by IP**
   with the device address (for example `192.168.4.1` on the device hotspot).
5. Tap a device and sign in with the **device** admin account. The factory
   default is `admin` / `admin123`; change it in **Device settings**.
6. The device hotspot is `SmartGateway-Setup` / `gateway1234` at
   `192.168.4.1`.

## Network / protocol

- UDP discovery: broadcast `SGW_DISCOVER` to port **4210**; devices reply with
  identity JSON.
- HTTP JSON API: port **8080**, paths under `/api/v1/`.
- The device only serves plain HTTP on the LAN, so the app enables cleartext
  traffic. No cloud service is involved.
- The app remembers the device list on the phone. Bearer tokens are kept in
  memory only and are cleared when the app process ends or you disconnect.

## Project layout

```
app/src/main/java/com/example/funhub_dev/
  MainActivity.java        navigation, local-network permission, API task runner
  LoginFragment.java       local app account login / creation
  DevicesFragment.java     discovery, add-by-IP, saved device list
  DeviceFragment.java      device header + five tabs
  OverviewFragment.java    status, service, relay, restart, Mode 2
  CardsFragment.java       payment card editor
  WifiFragment.java        hotspot-only Wi-Fi scan/save
  SettingsFragment.java    identity, backend, admin credentials
  TransactionsFragment.java
  SgwClient.java           device API client + HMAC login
  Discovery.java           UDP discovery
  AppAuth.java             local PBKDF2 account and lockout
  AppState.java            process-wide devices and sessions
  DeviceStore.java         saved device list
```

## Notes

- The firmware and the desktop app are separate; this project only adds the
  Android client.
- `targetSdk` is 37, so Android 17's local-network permission is required for
  discovery and device HTTP calls.
- The app does not change device firmware, certificates, or the backend.

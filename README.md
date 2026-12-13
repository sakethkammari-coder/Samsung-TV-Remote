# Samsung TV Remote (Android)

A small local-network remote for Samsung Tizen TVs. It uses Samsung's local remote WebSocket endpoint on port 8002 and asks for permission on the TV the first time.

## Build

Requires Android SDK, JDK 17, and Gradle 8.9:

```bash
gradle assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

A GitHub Actions workflow is included (`Actions` → `Build Samsung TV Remote APK` → `Run workflow`) to build and download the APK without installing Android Studio locally.

## Use

1. Connect the phone and TV to the same Wi-Fi network.
2. On the TV, find its IP under Settings → Network → Network Status.
3. Enter that IP in the app and tap Connect.
4. Approve the remote-access prompt on the TV with the original remote.
5. Use the buttons, including the 0–9 channel keypad to enter channel numbers directly. The app stores the pairing token on the phone.

## Notes

- This app is intended for Samsung Tizen TVs exposing the standard local remote WebSocket API. Some regional/model firmware may disable IP remote control.
- The TV must be awake for initial pairing. Power-on from standby is not implemented; power-off is sent as a normal remote key.
- Port 8002 uses a self-signed TV certificate. The app accepts that certificate for this local TV WebSocket connection; use it only on a trusted home Wi-Fi network.

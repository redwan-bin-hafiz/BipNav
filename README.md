# Bip Nav

Google Maps turn-by-turn navigation on the Amazfit Bip 6.

Bip Nav reads navigation updates from Android notifications and forwards them to a Zepp watch mini app over the phone's local loopback connection. It does not require root access, a paid server, or a Google Maps API key.

> **Unofficial project:** Bip Nav is a hobby project and is not affiliated with Google, Amazfit, or Zepp. Do not handle your phone or watch while driving. Follow road signs and traffic laws.

## Project status

An earlier version was confirmed on an iQOO Neo 10 running OriginOS 7 / Android 17: it read Google Maps notifications, showed test instructions on the watch, and updated while the phone was locked. This release's redesigned phone screens, ride modes, trip history, watch-face alerts, newer watch features, and watch sound have not all been confirmed. Device and OS behavior may vary.

## Features

- Turn arrow, next-turn distance, road name, ETA, and remaining trip details when Maps supplies them
- Vibration, optional sound, left/right buzz patterns, and approach warnings
- Glance mode, arrow colors, battery saver, and stale-data / disconnect warnings
- Optional watch-face alerts when the watch app is closed
- Walk, bike, and car modes; setup check; trip history

## How it works

```text
Google Maps notification
        ↓
Android app (NavReader)
        ↓  HTTP on 127.0.0.1:8787
Zepp side service
        ↓  Bluetooth
Amazfit Bip 6 mini app (NavWatch)
```

The Android app hosts the local endpoint on the phone only. The watch-side service polls it through Zepp's side-service bridge; trip data is not sent to a remote server by this project.

## Requirements

- Android 11 or newer, Google Maps, and the Zepp app
- Amazfit Bip 6 paired with the phone in Zepp
- Android Studio with Android SDK / JDK 17 support
- Node.js LTS and npm
- A free Zepp developer account for previewing the watch app

## Setup

### 1. Install the Android phone app

1. Open `NavReader` in Android Studio.
2. Allow Gradle sync to finish. If Android Studio asks, install the required Android SDK.
3. On the phone, enable **Developer options** and **USB debugging**, connect it to the computer, and accept the debugging prompt.
4. Select the phone in Android Studio and press **Run**.
5. Open **Bip Nav** on the phone and open **Check**. Follow the listed steps, including granting notification access and any background-running permissions your phone requires.

### 2. Preview the Zepp watch app

From a terminal, run:

```sh
cd NavWatch
npm install --global @zeppos/zeus-cli
npm install
zeus login
zeus preview
```

In the Zepp app, enable Developer Mode. Scan the preview QR code using the watch's Developer Mode page. Keep the phone app available while previewing.

If Zepp rejects the app ID, create an app in the Zepp developer console and replace `app.appId` in `NavWatch/app.json` with your own ID. You may also need to update the app name and vendor fields there.

### 3. Start navigation

1. Start a route in Google Maps on the phone.
2. Open **Nav Watch** on the watch. Keep it open to see the full navigation screen.
3. To receive watch-face alerts while the mini app is closed, enable **Bip Nav** in Zepp's app alerts and disable **Google Maps** there to avoid duplicate alerts.

## Troubleshooting

| Symptom | Try this |
| --- | --- |
| Maps reader is not connected | Toggle notification access off and on, then reopen Bip Nav. Restart the phone if needed. |
| Watch says “Open Bip Nav” | Open the phone app and allow it to run in the background. Check your phone maker's battery restrictions. |
| `zeus` reports the wrong directory | Run the command from inside `NavWatch`. |
| `invalid property name` during Zepp preview | Keep `@zeppos/zml` at version `0.0.43` as pinned in `NavWatch/package.json`. |
| No turn distance appears | Google Maps does not always include the next-turn distance in its notification. |

## Privacy and security

Bip Nav does not upload trip data. Trip history and a temporary debug log stay on the phone. The local endpoint listens only on `127.0.0.1` and uses a shared key between the phone and watch-side code. The shipped key is visible in this public source, so it is not a strong security boundary against other apps on the phone. For a personal build, change the same key in `NavReader/app/src/main/java/com/example/navreader/LocalServer.kt` and `NavWatch/app-side/index.js`. Remove street names and other personal details from logs before sharing them.

## Known limitations

- The custom navigation screen cannot be displayed directly on the watch face.
- Google Maps notification formatting is undocumented and may change.
- Some navigation details are omitted when Maps does not provide them.
- Bengali support is partial and has not been verified.
- Features listed above may vary by watch firmware, phone, Android version, and Zepp version.

## Contributing and licensing

Bug reports and device compatibility notes are welcome. Please avoid posting logs that contain street names or other personal information.

No license is included yet. Until a license is added, GitHub's default copyright rules apply and reuse or redistribution is not granted. Please contact the author before reusing project code or assets.


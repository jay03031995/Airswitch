# Permissions

AirSwitch asks for each sensitive permission only when you tap its button on the Permissions screen,
and explains it first. It never requests location, microphone, contacts, call logs, SMS or storage.

## Android

| Permission | Required? | Why | What it is never used for |
|---|---|---|---|
| `BLUETOOTH_CONNECT` (Nearby devices) | Required | Read paired headphones, which profiles are connected (media / call audio), names, and talk to the iPhone companion | Changing Bluetooth settings, connecting or disconnecting devices (Android offers no public API for that) |
| `BLUETOOTH_SCAN` (Nearby devices, `neverForLocation`) | Required for the companion | Find the iPhone companion once, during pairing | Location. The manifest flag forbids deriving location from scans |
| Notification access (`NotificationListenerService`) | Required for media control | Android only lets apps with this access list and control other apps' media sessions (Spotify, YouTube, YouTube Music) | Reading notifications. `onNotificationPosted` is empty; no notification content is read, stored or sent |
| `POST_NOTIFICATIONS` | Recommended | Call, switching and resume prompts; status notification | – |
| `READ_PHONE_STATE` | Optional | Exact cellular ringing / off-hook state. Without it, calls are still detected from the audio mode | Phone numbers, call history, SIM or device identifiers. The app never calls APIs that return them |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Normal (no prompt) | Optional persistent status notification and keeping the iPhone BLE link alive | – |
| `RECEIVE_BOOT_COMPLETED` | Normal (no prompt) | Restart the status notification after reboot | – |

Manifest `<queries>` for launcher apps (no prompt): lets AirSwitch show media app names (Spotify,
YouTube) and open them on Android 11+. It does not use `QUERY_ALL_PACKAGES`.

Not requested on purpose: `RECORD_AUDIO`, `READ_CALL_LOG`, `READ_CONTACTS`, `ANSWER_PHONE_CALLS`,
`MODIFY_AUDIO_SETTINGS`, `BLUETOOTH_PRIVILEGED`, location, `QUERY_ALL_PACKAGES`,
`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (the app opens the battery settings list instead).

### Sideloaded APK on Android 13+ ("restricted settings")

If you install the APK yourself, Android may grey out AirSwitch under Notification access. Fix:
**Settings → Apps → AirSwitch → ⋮ (top right) → Allow restricted settings**, then turn on Notification
access again. The Permissions screen has a shortcut to the App info page.

## iPhone companion

| Item | Why |
|---|---|
| Bluetooth (`NSBluetoothAlwaysUsageDescription`) | Advertise to and talk with AirSwitch on Android |
| Background mode `bluetooth-peripheral` | Let iOS keep the Bluetooth link serving while the app is in the background |
| CallKit `CXCallObserver` | No permission needed. Gives call state only (incoming/outgoing/connected/ended), never the number or contact |
| `AVAudioSession.currentRoute` | No permission needed. Reads the current output (AirPods, speaker, ...) |

No microphone, contacts, notifications permission, network access or private APIs.

## Privacy summary

- Local-first: no account, no server, no analytics, no internet permission use (the app works in
  airplane mode with Bluetooth on).
- No call recording, no microphone monitoring.
- No contact lists, call history or phone numbers are read or uploaded.
- The only data that leaves a phone is the small status message over the encrypted Bluetooth LE link
  between your own two phones: call state, audio route name, media app name, play/pause, whether the
  AirPods are on Android.
- The diagnostics log (last 300 events) stays on the Android phone; you can clear it, and "Copy
  diagnostics" only copies to your clipboard.

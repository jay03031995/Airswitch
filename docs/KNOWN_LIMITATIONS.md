# Known limitations

AirSwitch is built around what Android and iOS actually allow. These are the limits, and what the
app does about each.

## Bluetooth and AirPods

| Limitation | Why | What AirSwitch does |
|---|---|---|
| No multipoint between Android and iPhone | AirPods' automatic switching works only between Apple devices on the same Apple ID. With Android they keep one connection at a time | Never claims both are active. Shows where the audio is only when Android (or the companion) confirms it |
| An Android app can't connect or disconnect the AirPods | `BluetoothA2dp.connect/disconnect` are hidden system APIs | "Connect to Android" opens Bluetooth settings: one tap on the AirPods |
| An Android app can't move audio to the iPhone or change iOS routing | Cross-device routing is controlled by iOS | Pauses music and tells you exactly where to tap on the iPhone |
| Apps can't turn Bluetooth on/off on Android 13+ | `BluetoothAdapter.enable/disable` are no-ops for apps targeting API 33+ | Shows the state and links to settings |
| AirPods battery may not show | Android only exposes headset battery through an undocumented system broadcast, and Nothing OS may not send it for AirPods | Shows the % only when reported; otherwise says "Not reported to Android". Never estimates |
| AirPods features (ANC modes, ear detection, per-bud battery) | Apple-only protocol | Not offered |
| Taking AirPods to the iPhone may need a second tap | When AirPods are busy with Android, iOS can be slow to grab them | The prompt says to choose them in Control Center or on the call screen; if it fails, put them in the case for 2 seconds and try again |

## Calls

| Limitation | Why | What AirSwitch does |
|---|---|---|
| Android can't see iPhone calls | Different phones; no shared signal | Uses the optional companion over Bluetooth LE, or your manual tile / Back Tap |
| iOS reports calls to the companion reliably only while it is open | `CXCallObserver` callbacks are delivered only while the app runs. Background Bluetooth mode lets iOS wake the app for Bluetooth events, not for calls | Documented; the companion has a big "Request AirPods" button and a Back Tap shortcut as the reliable path |
| No phone numbers or caller names | Not needed, and CallKit's observer doesn't expose them | – |
| Android call detection without Phone permission uses the audio mode | Some dialers switch modes a moment after ringing starts | Optional precise telephony state (READ_PHONE_STATE) |
| VoIP calls (WhatsApp, Meet) on Android are detected; on iPhone only CallKit-integrated VoIP apps appear | Platform behaviour | – |

## Media

| Limitation | Why | What AirSwitch does |
|---|---|---|
| Needs Notification access | Android grants `MediaSessionManager.getActiveSessions` only to notification listeners | Explains it; never reads notifications |
| Sideloaded APK may have Notification access greyed out (Android 13+ restricted settings) | Android protection against sideloaded apps | Shortcut to App info → "Allow restricted settings" |
| Apps without a media session can't be paused/resumed | Nothing to control | They still pause themselves on calls and when headphones disconnect |
| Can't watch other apps' audio focus | Audio focus is private to each app | Uses the audio mode and `AudioPlaybackCallback` (which kinds of audio are playing) |
| Resume after an app was closed fails | Its media session is gone | Logged as "couldn't resume"; you start it yourself |

## Background and reliability

- Nothing OS battery optimisation can delay background events. Set AirSwitch to "Don't optimise"
  (Permissions screen).
- Apps don't run before the first unlock after a reboot.
- iOS: the companion must have been opened at least once after each iPhone reboot for Android to
  reconnect. iOS background advertising is limited; Android reconnects to the already-paired iPhone
  directly.
- Free Apple ID builds of the companion expire after 7 days (re-run from Xcode).

## Not built (by design)

- No private APIs, reflection into hidden Android Bluetooth APIs, root, jailbreak, or accessibility
  automation.
- No cloud relay between the phones (local Bluetooth LE only).

## Build status of this delivery

- All non-UI Android code (monitors, automation, companion link, notifications, services) was
  compiled against the Android 15 (API 35) framework, and the 18 JVM unit tests pass.
- The Compose UI, DataStore/Room layer and the full APK could not be built in the environment that
  produced this code (Google's Maven repository was not reachable there). Build them in Android
  Studio as described in SETUP.md and fix any small compile issues the IDE flags.
- The iPhone companion was written but not compiled (no Mac/Xcode in that environment).
- Nothing was run on real devices yet; use TESTING_CHECKLIST.md.

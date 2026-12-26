# Architecture

## Android app (`android/`)

Single-module app, package `app.airswitch`, minSdk 31 (Android 12), target/compile SDK 35.

```
UI (Jetpack Compose, Material 3)          ui/
  Dashboard · Devices · Audio · Rules · Settings · Notifications · Permissions & Diagnostics
        │  collects StateFlow<AppState>, calls controller actions
        ▼
AirSwitchViewModel ──► AirSwitchController (automation/)          ◄── ActionReceiver (notification buttons)
                          │ combines monitor flows into AppState      ◄── HandoffTileService (Quick Settings)
                          │ runs the automation rules                 ◄── MonitorService (persistent notification)
                          ▼                                           ◄── AirSwitchNotificationListener / BootReceiver
   ┌───────────────┬───────────────┬──────────────┬──────────────┬──────────────────┐
BluetoothMonitor  AudioMonitor     MediaMonitor   CallMonitor    CompanionLink
(paired devices,  (outputs, audio  (MediaSession  (audio mode +  (BLE central ⇄
 A2DP/HFP/LE      mode, playback   list & play/   optional        iPhone companion)
 profiles,        activity,        pause/skip)    Telephony-
 battery*)        comm device)                    Callback)
   └───────────────┴───────────────┴──────────────┴──────────────┴──────────────────┘
        │
   Notifier (4 channels)     SettingsStore (DataStore)     EventLog (Room, local diagnostics)
```

### Monitors (each exposes a `StateFlow`)

| Class | Android APIs | Permission |
|---|---|---|
| `BluetoothMonitor` | `BluetoothManager`, `BluetoothProfile` proxies (A2DP, HEADSET, LE_AUDIO), connection broadcasts, bonded devices | `BLUETOOTH_CONNECT` |
| `AudioMonitor` | `AudioManager`: `AudioDeviceCallback`, `OnModeChangedListener`, `OnCommunicationDeviceChangedListener`, `AudioPlaybackCallback` | none |
| `MediaMonitor` | `MediaSessionManager.getActiveSessions`, `MediaController` callbacks and transport controls | Notification access |
| `CallMonitor` | audio mode (default) + `TelephonyCallback.CallStateListener` (optional) | `READ_PHONE_STATE` only for the optional source |
| `CompanionLink` | `BluetoothLeScanner`, `BluetoothGatt` (central) | `BLUETOOTH_SCAN` (neverForLocation), `BLUETOOTH_CONNECT` |

\* Headset battery comes from an undocumented system broadcast (`android.bluetooth.device.action.BATTERY_LEVEL_CHANGED`).
It is shown only when the Bluetooth stack actually reports a level; otherwise the UI says "Not reported".

### AppState and "active audio device"

`AirSwitchController.state` combines all monitors, settings and the resume memory. The "active audio
device" (`ResumePolicy.activeAudio`) is stated only from confirmed sources:

1. **This phone**: the earbuds are connected to Android *and* a Bluetooth media output exists.
2. **iPhone**: the companion reported its route as AirPods within the last 3 minutes over a live link.
3. Otherwise **Unknown**, with the reason ("not connected to this phone, may be on the iPhone or in the case").

### Automation rules (`AirSwitchController`)

| Event (reported by the OS) | Rule | Action |
|---|---|---|
| Android call starts (audio mode RINGTONE/IN_CALL/IN_COMMUNICATION, or telephony RINGING/OFFHOOK) | Pause music when an Android call starts | Pause playing sessions, remember the app |
| Android call ends | Resume music after a call | Wait the resume delay, then `ResumePolicy.decide` |
| Earbuds disconnect from Android | Keep Nothing as preferred media device | Remember what was playing (players pause themselves on "audio becoming noisy") |
| Earbuds reconnect to Android | Keep Nothing as preferred media device + Resume after a call | Wait ≥2.5 s for A2DP, then decide |
| Companion: iPhone ringing/calling/in call, or "Request AirPods" | Keep iPhone as preferred call device; Notify when iPhone call priority is needed; Show switching notification | Pause + remember, call notification, switching prompt |
| Companion: iPhone call finished | Resume after a call | Resume if the AirPods are already back, else "Reconnect & resume" notification |
| User taps hand-off (tile, notification, dashboard) | user action | Pause + remember + switching prompt |

`ResumePolicy.decide` (unit-tested) only auto-resumes when: auto resume is on, the memory is inside
the resume window, no call is active on either phone, nothing is already playing, and headphones are
an output on this phone (so music never starts on the loudspeaker). Otherwise it offers a Resume
button or does nothing.

### Background behaviour

- When Notification access is on, Android keeps `AirSwitchNotificationListener` bound, which keeps
  the monitors alive in the background and after reboots.
- The optional `MonitorService` (foreground service, type `connectedDevice`) shows the persistent
  status notification and keeps the BLE link to the iPhone alive with the screen off. `BootReceiver`
  restarts it after a reboot.

### Storage

- Settings: Jetpack DataStore (Preferences), local only.
- Diagnostics log: Room table `events`, last 300 entries, local only. Entries never contain phone
  numbers, contacts or call history.

## iPhone companion (`ios/AirSwitchCompanion/`)

SwiftUI app, iOS 16+.

| File | Role |
|---|---|
| `CallObserver.swift` | `CXCallObserver` (CallKit): call exists / ringing / outgoing / connected. No number, no contact. |
| `AudioRouteObserver.swift` | `AVAudioSession.currentRoute` + route-change notifications: is the output the AirPods? |
| `PeripheralService.swift` | `CBPeripheralManager`: advertises the AirSwitch service, serves status (read/notify), receives Android status (write). Encryption required on both characteristics. State restoration enabled. |
| `CompanionModel.swift` | Combines the above, handles "Request AirPods for iPhone" (2-minute call-priority flag). |
| `RequestAirPodsIntent.swift` | App Intent for Shortcuts / Back Tap / Siri. |
| `ContentView.swift` | Dark UI matching the Android app. |

## Companion protocol

GATT service `7a1f0001-4c1d-4b5e-9c2e-5a1b0c0d0e01`:

| Characteristic | UUID | Direction | Properties |
|---|---|---|---|
| Status | `7a1f0002-…` | iPhone → Android | read, notify, encryption required |
| Command | `7a1f0003-…` | Android → iPhone | write, encryption required |

Payloads are compact JSON (see `CompanionProtocol.kt` and `AirSwitchProtocol.swift`), well under one
notification at the negotiated MTU (Android requests 185).

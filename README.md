# AirSwitch

**One pair of AirPods, two phones.** AirSwitch makes it easier to use AirPods Pro 3 with a
Nothing Phone (music, YouTube, Spotify) and an iPhone 14 (calls).

It is honest about what the phones allow:

- AirPods do **not** do Bluetooth multipoint between Android and iPhone. They are connected to one
  phone at a time. No app can keep them active on both, and no Android app can change iOS audio routing.
- AirSwitch never says the AirPods switched unless Android itself reports the connection.
- What it does: watches the AirPods connection, music and calls on the Nothing Phone, pauses music
  when a call needs the AirPods, prompts you to move them to the iPhone, and resumes music when they
  come back (automatically if you turn that on).

## What's in this folder

| Path | What it is |
|---|---|
| `android/` | The AirSwitch Android app (Kotlin, Jetpack Compose, Material 3, Hilt, Coroutines/Flow, DataStore, Room) |
| `ios/AirSwitchCompanion/` | Optional iPhone companion (SwiftUI, CallKit call observer, Bluetooth LE) |
| `docs/ARCHITECTURE.md` | How the pieces fit together |
| `docs/PERMISSIONS.md` | Every permission, why it is needed, and what is never collected |
| `docs/SETUP.md` | Setup, build and install for both phones |
| `docs/TESTING_CHECKLIST.md` | Real-device test plan (Nothing Phone + iPhone 14 + AirPods Pro 3) |
| `docs/KNOWN_LIMITATIONS.md` | What Android and iOS do not allow, and how AirSwitch works around it |

## The workflow

1. Music plays on the Nothing Phone through the AirPods.
2. A call event happens:
   - a call on the Nothing Phone (always detected), or
   - an iPhone call reported by the companion app, or
   - you tap **AirPods to iPhone** (Quick Settings tile, notification button, dashboard, or the
     iPhone's Back Tap shortcut).
3. AirSwitch pauses the music and remembers it.
4. You get a clear prompt: on the iPhone, open Control Center and choose the AirPods. iOS moves them.
5. You take the call on the iPhone.
6. You reconnect the AirPods to the Nothing Phone (one tap in Bluetooth settings or the AirPods
   entry in quick settings).
7. AirSwitch sees the AirPods come back and resumes the music, or offers a Resume button.

Start with `docs/SETUP.md`.

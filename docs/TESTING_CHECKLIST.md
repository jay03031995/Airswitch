# Real-device testing checklist

Hardware: Nothing Phone (Nothing OS, Android 12+), iPhone 14 (iOS 16+), AirPods Pro 3.
Before starting: all permissions granted, AirPods paired with both phones, companion linked (for the
iPhone rows), Rules at defaults, then turn on **Resume music after a call**.

Open **Settings → Permissions & diagnostics** during testing: the event log shows every detected
event with a timestamp. Use **Copy diagnostics** to share results.

Legend for "Manual": steps a person must do because the OS does not let apps do them.

| # | Scenario | Steps | Expected | Manual steps (OS limits) | Pass |
|---|---|---|---|---|---|
| 1 | Music on Nothing | Play Spotify on Nothing with AirPods connected | Dashboard: AirPods "Connected to this phone", Active audio = This phone, media card shows track + Playing; status notification shows it | Start the music yourself | ☐ |
| 1b | YouTube | Play a YouTube video | Audio screen lists YouTube's session; play/pause works | – | ☐ |
| 2 | Incoming call on Nothing | Call the Nothing Phone while music plays | Music pauses at ringing; "Call on this phone" notification; after hang-up and the resume delay, music resumes on the AirPods | Make and end the call | ☐ |
| 2b | Same, auto resume off | Turn off "Resume music after a call", repeat | After the call: "Resume music?" notification; tapping Resume plays | Tap Resume | ☐ |
| 3 | Incoming call on iPhone (companion open) | Companion on screen; call the iPhone while music plays on Nothing | Within ~1 s: music pauses on Nothing, "iPhone is ringing" + "Move AirPods to the iPhone" notifications | Choose AirPods on the iPhone (call screen audio button or Control Center) | ☐ |
| 3b | Incoming call on iPhone (companion in background) | Same with companion in the background | May or may not be detected (iOS limit). If not: use the tile / Back Tap; behaviour then matches 3 | Tap tile or Back Tap | ☐ |
| 3c | Incoming call on iPhone (no companion) | Companion not installed | Nothing automatic (expected). Tile "AirPods to iPhone" pauses music and shows the prompt | Tap tile, choose AirPods on iPhone | ☐ |
| 4 | Outgoing call on iPhone | Start a call from the iPhone while music plays on Nothing | With companion open: pause + prompt ("Calling"). Otherwise use tile/Back Tap | Choose AirPods on iPhone | ☐ |
| 5 | AirPods disconnected | Put AirPods in the case during music | Earbuds state → Disconnected; Active audio → Unknown; player pauses itself; resume memory = "AirPods handed to iPhone" | – | ☐ |
| 5b | AirPods return | Take them out again (they reconnect to Nothing) | State → Connected; music auto-resumes within the window (or Resume notification) | – | ☐ |
| 5c | Full iPhone round-trip | Music on Nothing → choose AirPods on iPhone → call → hang up → reconnect AirPods to Nothing | Music pauses when they leave; "Call ended / reconnect" notification after the iPhone call (companion); music resumes when they come back | Choose AirPods on iPhone; reconnect on Nothing via Bluetooth settings | ☐ |
| 6 | Bluetooth disabled | Turn Bluetooth off on Nothing | Phone card: Bluetooth off; earbuds: "Bluetooth is off"; companion: Unavailable; no crash; no auto resume on speaker | Toggle Bluetooth (apps can't since Android 13) | ☐ |
| 7 | App backgrounded | Swipe AirSwitch away, repeat test 2 | Still works (Notification access keeps it bound; status service running) | – | ☐ |
| 8 | Phone reboot | Reboot Nothing, unlock, repeat test 2 without opening the app | Status notification returns after boot; call pause works | Unlock once after boot | ☐ |
| 9 | Media interruption | Play music, then start a voice note / navigation prompt / VoIP call (WhatsApp) | VoIP call is detected as a call (audio mode IN_COMMUNICATION) and handled like test 2; short prompts don't trigger rules | Start the interruption | ☐ |
| 10 | Call ends → music resumes | Covered by 2, 3, 5c | Music never starts on the phone speaker; it resumes only with headphones connected and no call active | – | ☐ |
| 11 | Permission revoked | Turn off Notification access | Media card: "Media control off"; dashboard notice; rules that need media skip; no crash | – | ☐ |
| 12 | Precise telephony | Grant Phone state, enable toggle, repeat 2 | Diagnostics: "Android telephony + precise"; same behaviour | – | ☐ |
| 13 | Companion link loss | Walk the iPhone out of range | Companion → Disconnected; no "call ended" conclusions from silence; reconnects automatically in range | – | ☐ |
| 14 | Battery level | AirPods connected to Nothing | Battery % shown if Nothing OS reports it; otherwise "Not reported to Android" | – | ☐ |

## Tests that always need a person

- Starting/ending calls and music (no app can place or answer calls for you here).
- Moving the AirPods to the iPhone (iOS only; Control Center or call screen).
- Reconnecting the AirPods to the Nothing Phone (Android has no public API to connect a headset).
- Turning Bluetooth on/off (Android 13+ blocks apps from doing it).
- The one-time Bluetooth pairing between the phones and every permission prompt.
- Unlocking after reboot (apps don't run before the first unlock).

## Automated tests

`./gradlew testDebugUnitTest` runs the JVM tests:
- `CompanionProtocolTest`: message parsing/encoding, size limit, bad input.
- `ResumePolicyTest`: never resume during a call, never on the speaker, resume window, and the
  "active audio device" honesty rules.

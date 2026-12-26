# Setup, build and install

## 1. Build the Android app

Requirements: Android Studio (Ladybug 2024.2 or newer) with Android SDK 35, JDK 17+ (Android Studio
ships one). Internet access to Google Maven and Maven Central for the first sync.

1. Open Android Studio → **Open** → choose the `android/` folder.
2. Let Gradle sync. It uses the wrapper (Gradle 8.11.1), AGP 8.7.3, Kotlin 2.0.21.
3. Build: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**, or from a terminal:
   ```
   cd android
   ./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
   ./gradlew testDebugUnitTest      # protocol and resume-policy unit tests
   ```
   `assembleRelease` also works; it is signed with the debug key so it installs on your own phone.
   Use your own keystore before sharing the APK with anyone.

## 2. Install on the Nothing Phone

Option A, USB (recommended):
1. On the phone: Settings → About phone → tap **Build number** 7 times → Developer options → turn on
   **USB debugging**.
2. Connect the phone, press **Run** in Android Studio, or run `adb install -r app-debug.apk`.

Option B, APK file: copy `app-debug.apk` to the phone and open it; allow "Install unknown apps" for
the file manager when asked.

## 3. First launch on the Nothing Phone

The welcome screen explains every permission.

1. **Nearby devices** → Allow.
2. **Notification access** → turn on AirSwitch. If the switch is greyed out (sideloaded APK on
   Android 13+): App info → ⋮ → **Allow restricted settings**, then try again.
3. **Notifications** → Allow.
4. Optional: **Phone state** (precise cellular call state).
5. Optional: **Unrestricted battery**: in the list, set AirSwitch to "Don't optimise" so Nothing OS
   doesn't stop it in the background.
6. Tap **Continue**.
7. Make sure the AirPods are paired with the Nothing Phone (case open, hold the case button until the
   light flashes white, pick them in Bluetooth settings). AirSwitch detects them by name. If it
   picks the wrong device, open **Devices** and tap your AirPods.
8. Optional: add the **AirPods to iPhone** tile: pull down quick settings → edit (pencil) → drag the
   tile in.

## 4. iPhone companion (optional)

Requirements: a Mac with Xcode 15+, a free or paid Apple ID, the iPhone 14 on iOS 16 or newer.

1. Install XcodeGen: `brew install xcodegen`.
2. `cd ios/AirSwitchCompanion && xcodegen generate`, then open `AirSwitchCompanion.xcodeproj`.
3. Select the target → **Signing & Capabilities** → choose your Team (your Apple ID). Change the
   bundle identifier if Xcode says it is taken (for example `app.airswitch.companion.yourname`).
4. Connect the iPhone, enable **Developer Mode** on it (Settings → Privacy & Security → Developer Mode),
   select it as the run destination and press **Run**.
5. First time with a free Apple ID: on the iPhone, Settings → General → VPN & Device Management →
   trust your developer certificate. Apps signed with a free Apple ID stop opening after 7 days;
   press Run again in Xcode to refresh. A paid developer account lasts a year.

Without a Mac: the companion can't be installed (Apple allows no sideloading without Xcode or a
developer account). AirSwitch still works fully with the manual hand-off tile.

### Link the two phones

1. Open AirSwitch Companion on the iPhone and allow Bluetooth. Keep it on screen.
2. On the Nothing Phone: AirSwitch → **Devices** → **Find iPhone companion**.
3. Both phones show a Bluetooth pairing request. Accept on both (this encrypts the link).
4. The Devices screen shows **Connected** and the iPhone's audio route. From now on Android
   reconnects automatically when the iPhone is in range and the companion has been opened.

### Back Tap shortcut (iPhone 14 has no Action button)

Settings → Accessibility → Touch → **Back Tap** → Double Tap → choose **Request AirPods for iPhone**.
Double-tapping the back of the iPhone then tells AirSwitch on Android to pause music and prompt the
hand-off.

## 5. Daily use

- Calls on the Nothing Phone: nothing to do; music pauses and resumes (or offers Resume).
- Call on the iPhone: tap **AirPods to iPhone** (tile, notification button, or Back Tap), then on the
  iPhone choose the AirPods in Control Center (AirPlay icon on the music card) or on the call screen.
  After the call, reconnect the AirPods to the Nothing Phone (quick settings Bluetooth tile or the
  AirPods entry in Bluetooth settings). Music resumes, or you get a Resume button.

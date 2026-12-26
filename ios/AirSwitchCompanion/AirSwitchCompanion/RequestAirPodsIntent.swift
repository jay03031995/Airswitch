import AppIntents

/// Shortcuts / Back Tap action: "Request AirPods for iPhone".
/// Opens the companion (iOS only guarantees the Bluetooth link while it runs) and
/// sends the call-priority request to AirSwitch on Android.
struct RequestAirPodsIntent: AppIntent {
    static var title: LocalizedStringResource = "Request AirPods for iPhone"
    static var description = IntentDescription("Asks AirSwitch on your Android phone to pause music so you can move the AirPods to this iPhone.")
    static var openAppWhenRun: Bool = true

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        CompanionModel.shared.requestAirPods()
        return .result(dialog: "Sent. Now pick your AirPods in Control Center.")
    }
}

struct AirSwitchShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: RequestAirPodsIntent(),
            phrases: ["Request AirPods with \(.applicationName)", "Bring AirPods to iPhone with \(.applicationName)"]
        )
    }
}

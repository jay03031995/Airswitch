import SwiftUI

@main
struct AirSwitchCompanionApp: App {
    @StateObject private var model = CompanionModel.shared

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(model)
                .preferredColorScheme(.dark)
        }
    }
}

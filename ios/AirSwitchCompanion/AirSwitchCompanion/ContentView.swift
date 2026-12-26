import SwiftUI

private enum Palette {
    static let background = Color(red: 0.039, green: 0.047, blue: 0.059)
    static let surface = Color(red: 0.075, green: 0.086, blue: 0.106)
    static let outline = Color(red: 0.149, green: 0.169, blue: 0.204)
    static let blue = Color(red: 0.18, green: 0.49, blue: 1.0)
    static let cyan = Color(red: 0.133, green: 0.827, blue: 0.933)
    static let secondary = Color(red: 0.604, green: 0.639, blue: 0.698)
    static let warning = Color(red: 0.961, green: 0.647, blue: 0.141)
}

struct ContentView: View {
    @EnvironmentObject var model: CompanionModel

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("AirSwitch").font(.system(size: 30, weight: .semibold))
                    Text("iPhone companion").foregroundStyle(Palette.secondary)
                }
                .padding(.bottom, 4)

                airPodsCard
                callCard
                androidCard
                requestCard
                limitsCard
            }
            .padding(18)
        }
        .background(Palette.background.ignoresSafeArea())
        .foregroundStyle(.white)
    }

    private var airPodsCard: some View {
        Card(highlighted: model.airPodsHere) {
            HStack(spacing: 14) {
                Badge(system: "airpodspro", tint: model.airPodsHere ? Palette.cyan : Palette.secondary)
                VStack(alignment: .leading, spacing: 4) {
                    Text(model.airPodsHere ? (model.routeName ?? "AirPods") : "AirPods not on this iPhone")
                        .font(.headline)
                    Text("Audio output: \(model.routeName ?? "Unknown")")
                        .font(.subheadline).foregroundStyle(Palette.secondary)
                }
                Spacer()
                Pill(text: model.airPodsHere ? "Connected" : "Elsewhere", color: model.airPodsHere ? Palette.cyan : Palette.secondary)
            }
        }
    }

    private var callCard: some View {
        Card(highlighted: model.call != .idle) {
            HStack(spacing: 14) {
                Badge(system: "phone.fill", tint: model.call == .idle ? Palette.blue : Palette.warning)
                VStack(alignment: .leading, spacing: 4) {
                    Text(model.call.label).font(.headline)
                    Text("From CallKit's call observer. Phone numbers are never read.")
                        .font(.footnote).foregroundStyle(Palette.secondary)
                }
            }
        }
    }

    private var androidCard: some View {
        Card(highlighted: linkConnected) {
            HStack(spacing: 14) {
                Badge(system: "iphone.gen1", tint: Palette.blue)
                VStack(alignment: .leading, spacing: 4) {
                    Text("Android phone").font(.headline)
                    Text(linkText).font(.subheadline).foregroundStyle(Palette.secondary)
                }
                Spacer()
                Pill(text: linkConnected ? "Linked" : "Not linked", color: linkConnected ? Palette.cyan : Palette.secondary)
            }
            if let a = model.android {
                Divider().overlay(Palette.outline)
                Row(label: "AirPods on Android", value: a.earbudsOnAndroid ? "Yes" : "No")
                Row(label: "Music", value: a.mediaPresent ? "\(a.appLabel ?? "Media") · \(a.mediaPlaying ? "Playing" : "Paused")" : "Nothing playing")
                Row(label: "Android call", value: a.androidCall == "i" ? "No call" : (a.androidCall == "r" ? "Ringing" : "In call"))
                if a.handoffPending {
                    Text("Android started a hand-off. Pick your AirPods below.")
                        .font(.footnote).foregroundStyle(Palette.cyan)
                }
                if let at = model.androidReceivedAt {
                    Text("Updated \(at.formatted(date: .omitted, time: .standard))").font(.caption).foregroundStyle(Palette.secondary)
                }
            }
        }
    }

    private var requestCard: some View {
        Card(highlighted: model.priorityRequested) {
            Text("Take the AirPods for a call").font(.headline)
            Text("Tap below so AirSwitch pauses music on the Android phone. Then open Control Center, tap the AirPlay icon on the music card and choose your AirPods. iOS makes the switch; no app can do it for you.")
                .font(.subheadline).foregroundStyle(Palette.secondary)
            Button {
                if model.priorityRequested { model.clearPriority() } else { model.requestAirPods() }
            } label: {
                Text(model.priorityRequested ? "Request sent · tap to cancel" : "Request AirPods for iPhone")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .background(model.priorityRequested ? Palette.surface : Palette.blue)
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(Palette.blue, lineWidth: model.priorityRequested ? 1 : 0))
                    .clipShape(RoundedRectangle(cornerRadius: 16))
            }
            .buttonStyle(.plain)
            .disabled(!linkConnected)
            if !linkConnected {
                Text("Link the phones first: in AirSwitch on Android, open Devices → Find iPhone companion while this app is open.")
                    .font(.footnote).foregroundStyle(Palette.warning)
            }
        }
    }

    private var limitsCard: some View {
        Card(highlighted: false) {
            Text("Good to know").font(.headline)
            Text("• iOS tells this app about calls reliably only while it is open. In the background it may miss a call, so keep using the Android tile or this button as a backup.\n• The link is local Bluetooth, encrypted after the one-time pairing. Nothing goes to the internet.\n• Back Tap: Settings → Accessibility → Touch → Back Tap → choose \"Request AirPods for iPhone\".")
                .font(.footnote).foregroundStyle(Palette.secondary)
        }
    }

    private var linkConnected: Bool {
        if case .connected = model.link { return true }
        return false
    }

    private var linkText: String {
        switch model.link {
        case .off: return "Bluetooth is off"
        case .unauthorized: return "Allow Bluetooth in Settings → AirSwitch"
        case .unsupported: return "Bluetooth LE not supported"
        case .advertising: return "Waiting for AirSwitch on Android"
        case .connected: return "Connected over Bluetooth LE"
        }
    }
}

private struct Card<Content: View>: View {
    let highlighted: Bool
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 10) { content }
            .padding(18)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Palette.surface)
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(highlighted ? Palette.blue.opacity(0.55) : Palette.outline, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 24))
            .animation(.easeInOut(duration: 0.25), value: highlighted)
    }
}

private struct Badge: View {
    let system: String
    let tint: Color
    var body: some View {
        Image(systemName: system)
            .font(.system(size: 20, weight: .medium))
            .foregroundStyle(tint)
            .frame(width: 42, height: 42)
            .background(tint.opacity(0.12))
            .clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

private struct Pill: View {
    let text: String
    let color: Color
    var body: some View {
        HStack(spacing: 6) {
            Circle().fill(color).frame(width: 7, height: 7)
            Text(text).font(.caption.weight(.medium)).foregroundStyle(color)
        }
        .padding(.horizontal, 10).padding(.vertical, 5)
        .background(color.opacity(0.12))
        .clipShape(Capsule())
    }
}

private struct Row: View {
    let label: String
    let value: String
    var body: some View {
        HStack {
            Text(label).foregroundStyle(Palette.secondary)
            Spacer()
            Text(value)
        }
        .font(.subheadline)
    }
}

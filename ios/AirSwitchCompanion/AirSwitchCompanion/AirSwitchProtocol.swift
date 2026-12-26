import CoreBluetooth
import Foundation

/// Must match app/airswitch/companion/CompanionProtocol.kt on Android.
enum AirSwitchProtocol {
    static let version = 1
    static let serviceUUID = CBUUID(string: "7A1F0001-4C1D-4B5E-9C2E-5A1B0C0D0E01")
    static let statusUUID = CBUUID(string: "7A1F0002-4C1D-4B5E-9C2E-5A1B0C0D0E01")
    static let commandUUID = CBUUID(string: "7A1F0003-4C1D-4B5E-9C2E-5A1B0C0D0E01")
}

enum IphoneCallState: String {
    case idle = "i", ringing = "r", outgoing = "o", active = "a"

    var label: String {
        switch self {
        case .idle: return "No call"
        case .ringing: return "Ringing"
        case .outgoing: return "Calling"
        case .active: return "In call"
        }
    }
}

enum RouteCode: String {
    case airpods = "ap", bluetooth = "bt", speaker = "sp", receiver = "rc", wired = "wd", carplay = "ca", other = "ot", unknown = "un"
}

/// What this iPhone sends to Android. Compact keys keep it inside one BLE notification.
struct IphoneStatusMessage {
    var call: IphoneCallState
    var route: RouteCode
    var routeName: String?
    var priorityRequested: Bool
    var foreground: Bool

    func encoded() -> Data {
        var dict: [String: Any] = [
            "v": AirSwitchProtocol.version,
            "c": call.rawValue,
            "r": route.rawValue,
            "q": priorityRequested ? 1 : 0,
            "a": foreground ? "f" : "b",
            "t": Int(Date().timeIntervalSince1970),
        ]
        if let name = routeName { dict["n"] = String(name.prefix(24)) }
        return (try? JSONSerialization.data(withJSONObject: dict, options: [.sortedKeys])) ?? Data()
    }
}

/// What Android writes to this iPhone.
struct AndroidStatusMessage: Equatable {
    var mediaPlaying: Bool
    var mediaPresent: Bool
    var appLabel: String?
    var earbudsOnAndroid: Bool
    var androidCall: String
    var handoffPending: Bool
    var sentAt: Date

    static func decode(_ data: Data) -> AndroidStatusMessage? {
        guard let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              (obj["v"] as? Int) == AirSwitchProtocol.version else { return nil }
        let media = obj["m"] as? String ?? "n"
        return AndroidStatusMessage(
            mediaPlaying: media == "p",
            mediaPresent: media != "n",
            appLabel: obj["app"] as? String,
            earbudsOnAndroid: (obj["e"] as? Int) == 1,
            androidCall: obj["c"] as? String ?? "i",
            handoffPending: (obj["h"] as? Int) == 1,
            sentAt: Date(timeIntervalSince1970: TimeInterval(obj["t"] as? Int ?? 0))
        )
    }
}

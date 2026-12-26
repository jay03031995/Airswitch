import AVFoundation
import Foundation

/// Reads this iPhone's current audio output route with AVAudioSession.
/// It only observes; it never changes routing (iOS gives apps no way to pick
/// a Bluetooth device for the system).
final class AudioRouteObserver {
    var onChange: ((RouteCode, String?) -> Void)?
    private var token: NSObjectProtocol?

    init() {
        token = NotificationCenter.default.addObserver(
            forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main
        ) { [weak self] _ in
            guard let self else { return }
            let r = self.current
            self.onChange?(r.0, r.1)
        }
    }

    deinit {
        if let token { NotificationCenter.default.removeObserver(token) }
    }

    var current: (RouteCode, String?) {
        guard let output = AVAudioSession.sharedInstance().currentRoute.outputs.first else { return (.unknown, nil) }
        let name = output.portName
        switch output.portType {
        case .bluetoothA2DP, .bluetoothHFP, .bluetoothLE:
            return (name.localizedCaseInsensitiveContains("airpods") ? .airpods : .bluetooth, name)
        case .builtInSpeaker: return (.speaker, name)
        case .builtInReceiver: return (.receiver, name)
        case .headphones, .usbAudio: return (.wired, name)
        case .carAudio: return (.carplay, name)
        default: return (.other, name)
        }
    }
}

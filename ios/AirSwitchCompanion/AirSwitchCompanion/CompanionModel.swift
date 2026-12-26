import Combine
import Foundation
import UIKit

/// App state for the companion. Everything shown comes from iOS APIs or from
/// what AirSwitch on Android sent over the local link.
@MainActor
final class CompanionModel: ObservableObject {
    static let shared = CompanionModel()

    @Published private(set) var call: IphoneCallState = .idle
    @Published private(set) var route: RouteCode = .unknown
    @Published private(set) var routeName: String?
    @Published private(set) var link: PeripheralService.LinkState = .off
    @Published private(set) var android: AndroidStatusMessage?
    @Published private(set) var androidReceivedAt: Date?
    @Published private(set) var priorityRequested = false
    @Published private(set) var foreground = true

    private let callObserver = CallObserver()
    private let routeObserver = AudioRouteObserver()
    private let peripheral = PeripheralService()
    private var priorityTimer: Timer?
    private var observers: [NSObjectProtocol] = []

    private init() {
        call = callObserver.current
        (route, routeName) = routeObserver.current

        callObserver.onChange = { [weak self] state in
            Task { @MainActor in self?.update { $0.call = state } }
        }
        routeObserver.onChange = { [weak self] code, name in
            Task { @MainActor in
                self?.update { $0.route = code; $0.routeName = name }
                // AirPods arrived on the iPhone: the hand-off request is done.
                if code == .airpods { self?.clearPriority() }
            }
        }
        peripheral.onLinkChange = { [weak self] state in
            Task { @MainActor in self?.link = state }
        }
        peripheral.onAndroidStatus = { [weak self] msg in
            Task { @MainActor in
                self?.android = msg
                self?.androidReceivedAt = Date()
            }
        }
        peripheral.latestStatus = message().encoded()

        let nc = NotificationCenter.default
        observers.append(nc.addObserver(forName: UIApplication.didBecomeActiveNotification, object: nil, queue: .main) { [weak self] _ in
            Task { @MainActor in self?.becameActive() }
        })
        observers.append(nc.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { [weak self] _ in
            Task { @MainActor in self?.update { $0.foreground = false } }
        })
    }

    private func becameActive() {
        // Refresh from iOS in case anything changed while suspended.
        update {
            $0.foreground = true
            $0.call = $0.callObserver.current
            ($0.route, $0.routeName) = $0.routeObserver.current
        }
    }

    private func message() -> IphoneStatusMessage {
        IphoneStatusMessage(call: call, route: route, routeName: routeName, priorityRequested: priorityRequested, foreground: foreground)
    }

    private func update(_ change: (CompanionModel) -> Void) {
        change(self)
        peripheral.latestStatus = message().encoded()
        peripheral.pushStatus()
    }

    /// User-operated call priority: tells Android to pause music and prompt the hand-off.
    /// It does not move the AirPods: the user picks them in Control Center.
    func requestAirPods() {
        priorityTimer?.invalidate()
        update { $0.priorityRequested = true }
        priorityTimer = Timer.scheduledTimer(withTimeInterval: 120, repeats: false) { [weak self] _ in
            Task { @MainActor in self?.clearPriority() }
        }
    }

    func clearPriority() {
        priorityTimer?.invalidate()
        priorityTimer = nil
        if priorityRequested { update { $0.priorityRequested = false } }
    }

    var airPodsHere: Bool { route == .airpods }
}

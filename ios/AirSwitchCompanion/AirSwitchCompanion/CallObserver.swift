import CallKit
import Foundation

/// Observes calls on this iPhone with CXCallObserver.
///
/// CXCallObserver is public and needs no permission. It reports that a call exists
/// and its phase (incoming/outgoing, connected, on hold, ended), never the number
/// or contact. iOS only delivers these callbacks while this app is running, so in
/// the background the signal is best effort.
final class CallObserver: NSObject, CXCallObserverDelegate {
    private let observer = CXCallObserver()
    var onChange: ((IphoneCallState) -> Void)?

    override init() {
        super.init()
        observer.setDelegate(self, queue: .main)
    }

    var current: IphoneCallState { Self.state(of: observer.calls) }

    func callObserver(_ callObserver: CXCallObserver, callChanged call: CXCall) {
        onChange?(Self.state(of: callObserver.calls))
    }

    static func state(of calls: [CXCall]) -> IphoneCallState {
        let live = calls.filter { !$0.hasEnded }
        if live.isEmpty { return .idle }
        if live.contains(where: { $0.hasConnected }) { return .active }
        if live.contains(where: { $0.isOutgoing }) { return .outgoing }
        return .ringing
    }
}

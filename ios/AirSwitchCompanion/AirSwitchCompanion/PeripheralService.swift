import CoreBluetooth
import Foundation

/// Bluetooth LE peripheral that AirSwitch on Android connects to.
///
/// Both characteristics require encryption, so iOS asks the user to pair the two
/// phones once; after that nothing is readable by other nearby devices. The
/// `bluetooth-peripheral` background mode lets iOS keep serving reads and
/// subscriptions while the app is in the background, but iOS decides when the app
/// actually runs, so updates from the background are not guaranteed.
final class PeripheralService: NSObject, CBPeripheralManagerDelegate {
    enum LinkState: Equatable { case off, unauthorized, unsupported, advertising, connected(Int) }

    var onLinkChange: ((LinkState) -> Void)?
    var onAndroidStatus: ((AndroidStatusMessage) -> Void)?
    /// Latest encoded status, served on reads and sent as notifications. Set on the main queue.
    var latestStatus = Data()

    private var manager: CBPeripheralManager!
    private var statusChar: CBMutableCharacteristic?
    private var serviceAdded = false
    private var subscribers: [CBCentral] = []
    private var pendingUpdate = false

    override init() {
        super.init()
        manager = CBPeripheralManager(
            delegate: self, queue: .main,
            options: [CBPeripheralManagerOptionRestoreIdentifierKey: "app.airswitch.companion.peripheral"]
        )
    }

    // MARK: Publishing

    func pushStatus() {
        guard let char = statusChar, !subscribers.isEmpty, !latestStatus.isEmpty else { return }
        let data = latestStatus
        if !manager.updateValue(data, for: char, onSubscribedCentrals: nil) {
            pendingUpdate = true // queue full; retried in peripheralManagerIsReady
        }
    }

    // MARK: Setup

    private func setUpService() {
        guard !serviceAdded else { startAdvertising(); return }
        let status = CBMutableCharacteristic(
            type: AirSwitchProtocol.statusUUID,
            properties: [.read, .notify],
            value: nil,
            permissions: [.readEncryptionRequired]
        )
        let command = CBMutableCharacteristic(
            type: AirSwitchProtocol.commandUUID,
            properties: [.write],
            value: nil,
            permissions: [.writeEncryptionRequired]
        )
        let service = CBMutableService(type: AirSwitchProtocol.serviceUUID, primary: true)
        service.characteristics = [status, command]
        statusChar = status
        manager.add(service)
    }

    private func startAdvertising() {
        guard !manager.isAdvertising else { return }
        manager.startAdvertising([
            CBAdvertisementDataServiceUUIDsKey: [AirSwitchProtocol.serviceUUID],
            CBAdvertisementDataLocalNameKey: "AirSwitch",
        ])
        onLinkChange?(subscribers.isEmpty ? .advertising : .connected(subscribers.count))
    }

    // MARK: CBPeripheralManagerDelegate

    func peripheralManagerDidUpdateState(_ peripheral: CBPeripheralManager) {
        switch peripheral.state {
        case .poweredOn: setUpService()
        case .unauthorized: onLinkChange?(.unauthorized)
        case .unsupported: onLinkChange?(.unsupported)
        default:
            subscribers.removeAll()
            onLinkChange?(.off)
        }
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, willRestoreState dict: [String: Any]) {
        // Relaunched by iOS for a Bluetooth event: re-attach to the restored service.
        if let services = dict[CBPeripheralManagerRestoredStateServicesKey] as? [CBMutableService],
           let service = services.first(where: { $0.uuid == AirSwitchProtocol.serviceUUID }) {
            serviceAdded = true
            statusChar = service.characteristics?.first(where: { $0.uuid == AirSwitchProtocol.statusUUID }) as? CBMutableCharacteristic
        }
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, didAdd service: CBService, error: Error?) {
        guard error == nil else { return }
        serviceAdded = true
        startAdvertising()
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, central: CBCentral, didSubscribeTo characteristic: CBCharacteristic) {
        if !subscribers.contains(where: { $0.identifier == central.identifier }) { subscribers.append(central) }
        onLinkChange?(.connected(subscribers.count))
        pushStatus()
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, central: CBCentral, didUnsubscribeFrom characteristic: CBCharacteristic) {
        subscribers.removeAll { $0.identifier == central.identifier }
        onLinkChange?(subscribers.isEmpty ? .advertising : .connected(subscribers.count))
    }

    func peripheralManagerIsReady(toUpdateSubscribers peripheral: CBPeripheralManager) {
        if pendingUpdate {
            pendingUpdate = false
            pushStatus()
        }
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, didReceiveRead request: CBATTRequest) {
        let data = latestStatus
        guard request.characteristic.uuid == AirSwitchProtocol.statusUUID, !data.isEmpty else {
            peripheral.respond(to: request, withResult: .attributeNotFound)
            return
        }
        guard request.offset <= data.count else {
            peripheral.respond(to: request, withResult: .invalidOffset)
            return
        }
        request.value = data.subdata(in: request.offset..<data.count)
        peripheral.respond(to: request, withResult: .success)
    }

    func peripheralManager(_ peripheral: CBPeripheralManager, didReceiveWrite requests: [CBATTRequest]) {
        var assembled = Data()
        for r in requests where r.characteristic.uuid == AirSwitchProtocol.commandUUID {
            if let v = r.value { assembled.append(v) }
        }
        if let msg = AndroidStatusMessage.decode(assembled) { onAndroidStatus?(msg) }
        if let first = requests.first { peripheral.respond(to: first, withResult: .success) }
    }
}

package app.airswitch.companion

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import app.airswitch.core.ApplicationScope
import app.airswitch.core.CompanionSnapshot
import app.airswitch.core.LinkState
import app.airswitch.core.Permissions
import app.airswitch.core.parcelable
import app.airswitch.core.registerSystemReceiver
import app.airswitch.data.EventCategory
import app.airswitch.data.EventLog
import app.airswitch.data.SettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional Bluetooth LE link to the AirSwitch Companion app on the iPhone.
 *
 * The iPhone app is a BLE peripheral; this phone is the central. The link only
 * carries small status messages (iPhone call state and audio route, Android media
 * state). It does not and cannot move the AirPods' audio connection: that is
 * always done by the user in iOS or Android Bluetooth settings.
 *
 * All GATT work runs on the main thread, one operation at a time.
 */
@Singleton
@SuppressLint("MissingPermission")
class CompanionLink @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsStore,
    private val log: EventLog,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val main = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(CompanionSnapshot())
    val state: StateFlow<CompanionSnapshot> = _state.asStateFlow()

    private var savedAddress: String? = null
    private var savedName: String? = null
    private var enabled = true
    private var started = false

    private var gatt: BluetoothGatt? = null
    private var statusChar: BluetoothGattCharacteristic? = null
    private var commandChar: BluetoothGattCharacteristic? = null
    private var subscribed = false
    private var pairingDevice: BluetoothDevice? = null

    private val ops = ArrayDeque<Op>()
    private var opInFlight = false
    private var pendingAndroidStatus: ByteArray? = null
    private var scanCallback: ScanCallback? = null

    private sealed interface Op {
        data class EnableNotify(val c: BluetoothGattCharacteristic) : Op
        data class Read(val c: BluetoothGattCharacteristic) : Op
        data class Write(val c: BluetoothGattCharacteristic, val bytes: ByteArray) : Op
    }

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val device = intent.parcelable<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
            val target = gatt?.device?.address ?: pairingDevice?.address ?: savedAddress
            if (device.address != target) return
            val bond = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
            if (bond == BluetoothDevice.BOND_BONDED) {
                log.log(EventCategory.COMPANION, "Paired securely with the iPhone companion")
                // Retry the setup now that the link can be encrypted.
                gatt?.let { g -> resetOps(); g.discoverServices() }
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        context.registerSystemReceiver(bondReceiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED))
        scope.launch {
            settings.settings
                .map { Triple(it.companionAddress, it.companionName, it.companionEnabled) }
                .distinctUntilChanged()
                .collect { (addr, name, en) ->
                    val changed = addr != savedAddress
                    savedAddress = addr
                    savedName = name
                    enabled = en
                    if (changed) disconnect()
                    ensureConnection()
                }
        }
    }

    fun onPermissionsChanged() = ui { ensureConnection() }

    /** Called when Bluetooth turns on/off or the app returns to the foreground. */
    fun ensureConnection() {
        val addr = savedAddress
        val adapter = this.adapter
        when {
            adapter == null -> publish(LinkState.UNAVAILABLE, "This phone has no Bluetooth LE")
            !Permissions.hasConnect(context) -> publish(LinkState.PERMISSION_REQUIRED, "Allow Nearby devices")
            !adapter.isEnabled -> { disconnect(); publish(LinkState.UNAVAILABLE, "Bluetooth is off") }
            addr == null -> if (_state.value.scanning) Unit else publish(LinkState.UNAVAILABLE, "Not set up")
            !enabled -> { disconnect(); publish(LinkState.DISCONNECTED, "Turned off in Settings") }
            gatt == null -> {
                val device = runCatching { adapter.getRemoteDevice(addr) }.getOrNull()
                if (device == null) {
                    publish(LinkState.UNAVAILABLE, "Saved iPhone address is invalid")
                } else {
                    // autoConnect = true: Android reconnects whenever the iPhone is in range.
                    connect(device, autoConnect = true)
                    publish(LinkState.PAIRED, "Waiting for the iPhone companion")
                }
            }
        }
    }

    // --- Pairing scan --------------------------------------------------------

    fun startPairingScan() {
        val a = adapter ?: return publish(LinkState.UNAVAILABLE, "This phone has no Bluetooth LE")
        if (!Permissions.hasScan(context) || !Permissions.hasConnect(context)) {
            return publish(LinkState.PERMISSION_REQUIRED, "Allow Nearby devices to find the iPhone")
        }
        if (!a.isEnabled) return publish(LinkState.UNAVAILABLE, "Turn Bluetooth on first")
        val scanner = a.bluetoothLeScanner ?: return publish(LinkState.UNAVAILABLE, "Bluetooth LE scanner unavailable")
        stopScan()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                main.post { onCompanionFound(result.device, result.scanRecord?.deviceName) }
            }

            override fun onScanFailed(errorCode: Int) {
                main.post {
                    scanCallback = null
                    _state.value = _state.value.copy(scanning = false, message = "Scan failed (code $errorCode)")
                }
            }
        }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(CompanionProtocol.SERVICE_UUID)).build()
        val scanSettings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(listOf(filter), scanSettings, cb)
            scanCallback = cb
            _state.value = _state.value.copy(scanning = true, message = "Open AirSwitch Companion on the iPhone and keep it on screen")
            main.postDelayed({
                if (scanCallback === cb) {
                    stopScan()
                    _state.value = _state.value.copy(message = "iPhone companion not found. Keep the app open on the iPhone and try again.")
                }
            }, SCAN_TIMEOUT_MS)
        } catch (e: SecurityException) {
            publish(LinkState.PERMISSION_REQUIRED, "Allow Nearby devices to find the iPhone")
        }
    }

    fun stopScan() {
        val cb = scanCallback ?: return
        scanCallback = null
        runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) }
        _state.value = _state.value.copy(scanning = false)
    }

    private fun onCompanionFound(device: BluetoothDevice, name: String?) {
        if (scanCallback == null) return
        stopScan()
        log.log(EventCategory.COMPANION, "Found iPhone companion nearby")
        disconnect()
        pairingDevice = device
        savedName = name ?: "iPhone"
        connect(device, autoConnect = false)
        _state.value = _state.value.copy(message = "Connecting. Accept the pairing request on both phones.")
    }

    fun forget() {
        stopScan()
        disconnect()
        scope.launch { settings.update { it.copy(companionAddress = null, companionName = null) } }
        log.log(EventCategory.COMPANION, "iPhone companion removed")
        _state.value = CompanionSnapshot(linkState = LinkState.UNAVAILABLE, message = "Not set up")
    }

    // --- Outgoing status -----------------------------------------------------

    fun publishAndroidStatus(bytes: ByteArray) = ui {
        pendingAndroidStatus = bytes
        val c = commandChar
        if (gatt != null && subscribed && c != null) {
            ops.removeAll { it is Op.Write }
            enqueue(Op.Write(c, bytes))
        }
    }

    // --- GATT ----------------------------------------------------------------

    private fun connect(device: BluetoothDevice, autoConnect: Boolean) {
        gatt = device.connectGatt(context, autoConnect, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    private fun disconnect() {
        resetOps()
        subscribed = false
        statusChar = null
        commandChar = null
        gatt?.let { runCatching { it.disconnect(); it.close() } }
        gatt = null
    }

    private fun resetOps() {
        ops.clear()
        opInFlight = false
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) = ui {
            if (g !== gatt) return@ui
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                log.log(EventCategory.COMPANION, "Bluetooth LE link to iPhone up")
                // Bigger MTU so one notification carries the whole status message.
                if (!g.requestMtu(DESIRED_MTU)) g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val wasUp = subscribed
                resetOps()
                subscribed = false
                statusChar = null
                commandChar = null
                if (wasUp) log.log(EventCategory.COMPANION, "Link to iPhone companion lost")
                if (pairingDevice != null && savedAddress != pairingDevice?.address) {
                    // A pairing attempt failed before it was saved.
                    pairingDevice = null
                    runCatching { g.close() }
                    gatt = null
                    publish(LinkState.UNAVAILABLE, "Couldn't connect. Keep the companion open on the iPhone and try again.")
                } else {
                    // autoConnect gatt keeps waiting for the iPhone to come back.
                    publish(LinkState.DISCONNECTED, "iPhone companion out of range or closed")
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) = ui {
            if (g === gatt) g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = ui {
            if (g !== gatt) return@ui
            val service = g.getService(CompanionProtocol.SERVICE_UUID)
            if (status != BluetoothGatt.GATT_SUCCESS || service == null) {
                publish(LinkState.DISCONNECTED, "The device found isn't running AirSwitch Companion")
                return@ui
            }
            statusChar = service.getCharacteristic(CompanionProtocol.STATUS_UUID)
            commandChar = service.getCharacteristic(CompanionProtocol.COMMAND_UUID)
            val s = statusChar ?: return@ui publish(LinkState.DISCONNECTED, "Companion app is out of date")
            resetOps()
            enqueue(Op.EnableNotify(s))
            enqueue(Op.Read(s))
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) = ui {
            if (g !== gatt) return@ui
            if (handleAuthFailure(g, status)) return@ui
            if (status == BluetoothGatt.GATT_SUCCESS) onSubscribed(g)
            opDone()
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            @Suppress("DEPRECATION") val value = c.value
            onRead(g, c, value, status)
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) =
            onRead(g, c, value, status)

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION") val value = c.value
            onStatusBytes(g, c, value)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) =
            onStatusBytes(g, c, value)

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = ui {
            if (g !== gatt) return@ui
            handleAuthFailure(g, status)
            opDone()
        }
    }

    private fun onRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray?, status: Int) = ui {
        if (g !== gatt) return@ui
        if (handleAuthFailure(g, status)) return@ui
        if (status == BluetoothGatt.GATT_SUCCESS && c.uuid == CompanionProtocol.STATUS_UUID) applyStatus(value)
        opDone()
    }

    private fun onStatusBytes(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray?) = ui {
        if (g === gatt && c.uuid == CompanionProtocol.STATUS_UUID) applyStatus(value)
    }

    private fun onSubscribed(g: BluetoothGatt) {
        subscribed = true
        val device = g.device
        if (savedAddress != device.address) {
            val name = savedName ?: "iPhone"
            scope.launch { settings.update { it.copy(companionAddress = device.address, companionName = name, companionEnabled = true) } }
            savedAddress = device.address
            log.log(EventCategory.COMPANION, "iPhone companion saved")
        }
        pairingDevice = null
        publish(LinkState.CONNECTED, null)
        val c = commandChar
        val pending = pendingAndroidStatus
        if (c != null && pending != null) enqueue(Op.Write(c, pending))
    }

    /** Encrypted characteristics fail until the phones are paired; start pairing once. */
    private fun handleAuthFailure(g: BluetoothGatt, status: Int): Boolean {
        if (status != GATT_INSUFFICIENT_AUTHENTICATION && status != GATT_INSUFFICIENT_ENCRYPTION) return false
        resetOps()
        if (g.device.bondState == BluetoothDevice.BOND_NONE) {
            g.device.createBond()
            publish(LinkState.PAIRED, "Confirm the Bluetooth pairing request on both phones")
        }
        return true
    }

    private fun applyStatus(bytes: ByteArray?) {
        val parsed = CompanionProtocol.parseIphoneStatus(bytes) ?: return
        val previous = _state.value.iphone
        if (previous?.call != parsed.call) log.log(EventCategory.COMPANION, "iPhone reports: ${parsed.call.label}")
        _state.value = _state.value.copy(iphone = parsed, lastSyncMs = System.currentTimeMillis(), linkState = LinkState.CONNECTED)
    }

    private fun publish(link: LinkState, message: String?) {
        _state.value = _state.value.copy(
            configured = savedAddress != null,
            deviceName = savedName,
            linkState = link,
            message = message,
        )
    }

    private fun enqueue(op: Op) {
        ops.addLast(op)
        if (!opInFlight) runNext()
    }

    private fun opDone() {
        opInFlight = false
        runNext()
    }

    private fun runNext() {
        val g = gatt ?: return resetOps()
        val op = ops.removeFirstOrNull() ?: return
        opInFlight = true
        val started = when (op) {
            is Op.EnableNotify -> {
                g.setCharacteristicNotification(op.c, true)
                val d = op.c.getDescriptor(CompanionProtocol.CCCD_UUID)
                when {
                    d == null -> false
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                        g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothGatt.GATT_SUCCESS
                    else -> {
                        @Suppress("DEPRECATION")
                        d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        g.writeDescriptor(d)
                    }
                }
            }
            is Op.Read -> g.readCharacteristic(op.c)
            is Op.Write -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(op.c, op.bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                op.c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                @Suppress("DEPRECATION")
                op.c.value = op.bytes
                @Suppress("DEPRECATION")
                g.writeCharacteristic(op.c)
            }
        }
        if (!started) {
            opInFlight = false
            main.post { runNext() }
        }
    }

    private fun ui(block: () -> Unit) {
        main.post(block)
    }

    private companion object {
        const val SCAN_TIMEOUT_MS = 20_000L
        const val DESIRED_MTU = 185
        const val GATT_INSUFFICIENT_AUTHENTICATION = 5
        const val GATT_INSUFFICIENT_ENCRYPTION = 15
    }
}

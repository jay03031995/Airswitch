package app.airswitch.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import app.airswitch.core.BluetoothSnapshot
import app.airswitch.core.BtAudioDevice
import app.airswitch.core.LinkState
import app.airswitch.core.Permissions
import app.airswitch.core.parcelable
import app.airswitch.core.registerSystemReceiver
import app.airswitch.data.EventCategory
import app.airswitch.data.EventLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads Bluetooth state from the Android stack: adapter on/off, paired audio
 * devices, and which profiles (A2DP media, HFP calls, LE Audio) are connected.
 * It cannot connect or disconnect devices: Android offers no public API for that.
 */
@Singleton
class BluetoothMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val log: EventLog,
) {
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    private val _state = MutableStateFlow(BluetoothSnapshot(adapterAvailable = adapter != null))
    val state: StateFlow<BluetoothSnapshot> = _state.asStateFlow()

    private var a2dp: BluetoothProfile? = null
    private var headset: BluetoothProfile? = null
    private var leAudio: BluetoothProfile? = null
    private val requestedProfiles = mutableSetOf<Int>()
    private val batteryLevels = mutableMapOf<String, Int>()
    private var preferredAddress: String? = null
    private var started = false

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dp = proxy
                BluetoothProfile.HEADSET -> headset = proxy
                LE_AUDIO_PROFILE -> leAudio = proxy
            }
            refresh()
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dp = null
                BluetoothProfile.HEADSET -> headset = null
                LE_AUDIO_PROFILE -> leAudio = null
            }
            requestedProfiles.remove(profile)
            refresh()
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                ACTION_BATTERY_LEVEL_CHANGED -> {
                    val device = intent.parcelable<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val level = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
                    if (device != null) {
                        if (level in 0..100) batteryLevels[device.address] = level else batteryLevels.remove(device.address)
                    }
                }
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val s = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    if (s == BluetoothAdapter.STATE_ON) requestProxies()
                    if (s == BluetoothAdapter.STATE_OFF) log.log(EventCategory.BLUETOOTH, "Bluetooth turned off")
                    if (s == BluetoothAdapter.STATE_ON) log.log(EventCategory.BLUETOOTH, "Bluetooth turned on")
                }
            }
            refresh()
        }
    }

    fun start() {
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED)
            // Undocumented system broadcast that carries headset battery levels
            // (AirPods report theirs over the hands-free link). Best effort only.
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
        }
        context.registerSystemReceiver(receiver, filter)
        requestProxies()
        refresh()
    }

    fun setPreferredAddress(address: String?) {
        if (preferredAddress == address) return
        preferredAddress = address
        refresh()
    }

    fun onPermissionsChanged() {
        requestProxies()
        refresh()
    }

    private fun requestProxies() {
        val a = adapter ?: return
        if (!Permissions.hasConnect(context)) return
        val wanted = buildList {
            add(BluetoothProfile.A2DP)
            add(BluetoothProfile.HEADSET)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(LE_AUDIO_PROFILE)
        }
        for (profile in wanted) {
            if (profile in requestedProfiles) continue
            if (runCatching { a.getProfileProxy(context, profileListener, profile) }.getOrDefault(false)) {
                requestedProfiles += profile
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun refresh() {
        val a = adapter
        if (a == null) {
            _state.value = BluetoothSnapshot(adapterAvailable = false, earbudsState = LinkState.UNAVAILABLE)
            return
        }
        val enabled = runCatching { a.isEnabled }.getOrDefault(false)
        if (!Permissions.hasConnect(context)) {
            _state.value = BluetoothSnapshot(
                adapterAvailable = true, enabled = enabled, permissionGranted = false,
                earbudsState = LinkState.PERMISSION_REQUIRED,
            )
            return
        }
        if (!enabled) {
            _state.value = BluetoothSnapshot(
                adapterAvailable = true, enabled = false, permissionGranted = true,
                earbudsState = LinkState.UNAVAILABLE,
            )
            return
        }
        val a2dpSet = connectedAddresses(a2dp)
        val hfpSet = connectedAddresses(headset)
        val leSet = connectedAddresses(leAudio)
        val bonded = runCatching { a.bondedDevices.orEmpty() }.getOrDefault(emptySet())

        val devices = bonded
            .filter { d -> isAudioDevice(d) || d.address in a2dpSet || d.address in hfpSet || d.address in leSet }
            .map { d ->
                val name = runCatching { d.alias ?: d.name }.getOrNull() ?: d.address
                BtAudioDevice(
                    address = d.address,
                    name = name,
                    a2dpConnected = d.address in a2dpSet,
                    headsetConnected = d.address in hfpSet,
                    leAudioConnected = d.address in leSet,
                    batteryPercent = batteryLevels[d.address],
                    looksLikeAirPods = name.contains("airpods", ignoreCase = true),
                )
            }
            .sortedWith(compareByDescending<BtAudioDevice> { it.connected }.thenByDescending { it.looksLikeAirPods }.thenBy { it.name })

        val chosen = preferredAddress?.let { addr -> devices.firstOrNull { it.address == addr } }
        val earbuds = chosen
            ?: devices.firstOrNull { it.looksLikeAirPods && it.connected }
            ?: devices.firstOrNull { it.looksLikeAirPods }

        val previous = _state.value.earbuds
        val earbudsState = when {
            earbuds == null -> LinkState.UNAVAILABLE
            earbuds.connected -> LinkState.CONNECTED
            previous?.address == earbuds.address && previous.connected -> LinkState.DISCONNECTED
            _state.value.earbudsState == LinkState.DISCONNECTED && previous?.address == earbuds.address -> LinkState.DISCONNECTED
            else -> LinkState.PAIRED
        }
        if (previous != null && earbuds != null && previous.address == earbuds.address && previous.connected != earbuds.connected) {
            log.log(
                EventCategory.BLUETOOTH,
                if (earbuds.connected) "${earbuds.name} connected to this phone" else "${earbuds.name} disconnected from this phone",
            )
        }
        _state.value = BluetoothSnapshot(
            adapterAvailable = true,
            enabled = true,
            permissionGranted = true,
            devices = devices,
            earbuds = earbuds,
            earbudsState = earbudsState,
            earbudsUserSelected = chosen != null,
        )
    }

    @SuppressLint("MissingPermission")
    private fun connectedAddresses(proxy: BluetoothProfile?): Set<String> =
        runCatching { proxy?.connectedDevices?.map { it.address }?.toSet() }.getOrNull() ?: emptySet()

    @SuppressLint("MissingPermission")
    private fun isAudioDevice(d: BluetoothDevice): Boolean {
        val cls = runCatching { d.bluetoothClass }.getOrNull() ?: return false
        return cls.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
            cls.hasService(BluetoothClass.Service.AUDIO) ||
            cls.hasService(BluetoothClass.Service.RENDER)
    }

    companion object {
        /** BluetoothProfile.LE_AUDIO (public since API 33). */
        const val LE_AUDIO_PROFILE = 22
        const val ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED =
            "android.bluetooth.action.LE_AUDIO_CONNECTION_STATE_CHANGED"
        const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
    }
}

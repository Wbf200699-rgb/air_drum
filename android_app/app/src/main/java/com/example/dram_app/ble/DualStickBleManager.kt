package com.example.dram_app.ble

import android.Manifest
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
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.dram_app.model.BatteryTier
import com.example.dram_app.model.BleProtocolType
import com.example.dram_app.model.DiscoveredBleDevice
import com.example.dram_app.model.DrumPadId
import com.example.dram_app.model.StickConnectionState
import com.example.dram_app.model.StickHand
import com.example.dram_app.model.StickSensitivity
import com.example.dram_app.model.StickState
import com.example.dram_app.model.VelocityGainConfig
import com.example.dram_app.model.VelocityLevel
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

/**
 * Dual-Peripheral BLE Central Manager for vivo Pad3 / Android tablets.
 * Supports simultaneous connection to Left + Right drumsticks using either:
 *  - Group 6 Custom BLE GATT Service (6-byte Drum Event, Battery, Configuration Write)
 *  - Standard BLE-MIDI Service (5-byte MIDI Note On packets, compatible with Teacher's ESP32 sticks)
 */
class DualStickBleManager(
    private val context: Context,
    private val onGroup6Packet: (StickHand, ByteArray, Long, Boolean) -> Unit,
    private val onBleMidiPacket: (StickHand, ByteArray, Long) -> Unit,
    private val onBatteryUpdated: (StickHand, Int, BatteryTier) -> Unit,
    private val onStickStateChanged: (StickHand, (StickState) -> StickState) -> Unit,
    private val onScanListChanged: (List<DiscoveredBleDevice>) -> Unit,
    private val onScanningChanged: (Boolean) -> Unit,
    private val onStatusToast: (String) -> Unit
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val discoveredMap = ConcurrentHashMap<String, DiscoveredBleDevice>()
    private val sessions = ConcurrentHashMap<StickHand, StickGattSession>()
    private var isScanning = false
    private var autoReconnectEnabled = true

    private sealed class GattOp {
        data class EnableNotify(val characteristic: BluetoothGattCharacteristic) : GattOp()
        data class ReadChar(val characteristic: BluetoothGattCharacteristic) : GattOp()
        data class WriteChar(val characteristic: BluetoothGattCharacteristic, val value: ByteArray) : GattOp()
    }

    private inner class StickGattSession(
        val hand: StickHand,
        val address: String,
        var gatt: BluetoothGatt? = null,
        var configChar: BluetoothGattCharacteristic? = null,
        var usesFirmwareConfigFormat: Boolean = true,
        var manualDisconnect: Boolean = false,
        var opInFlight: Boolean = false,
        val opQueue: ArrayDeque<GattOp> = ArrayDeque(),
        var reconnectRunnable: Runnable? = null
    )

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    fun loadPersistedStick(hand: StickHand): StickState {
        val prefix = hand.name.lowercase()
        val address = prefs.getString("${prefix}_addr", null)
        val name = prefs.getString("${prefix}_name", null)
        val padName = prefs.getString("${prefix}_pad", null)
        val parsedPad = padName?.let { runCatching { DrumPadId.valueOf(it) }.getOrNull() }
        val pad = parsedPad?.takeIf { hand.ownsPad(it) }
            ?: if (hand == StickHand.LEFT) DrumPadId.SNARE else DrumPadId.KICK
        val sensName = prefs.getString("${prefix}_sens", null)
        val sens = sensName?.let { runCatching { StickSensitivity.valueOf(it) }.getOrNull() }
            ?: StickSensitivity.MEDIUM

        return StickState(
            hand = hand,
            deviceAddress = address,
            deviceName = name,
            connectionState = if (address != null) StickConnectionState.DISCONNECTED else StickConnectionState.UNBOUND,
            assignedPadId = pad,
            sensitivity = sens
        )
    }

    fun loadVelocityGainConfig(): VelocityGainConfig {
        val version = prefs.getInt("gain_cfg_ver", 1)
        if (version < 2) {
            val fresh = VelocityGainConfig()
            saveVelocityGainConfig(fresh)
            return fresh
        }
        return VelocityGainConfig(
            lightGain = prefs.getFloat("gain_light", VelocityLevel.LIGHT.defaultGain),
            mediumGain = prefs.getFloat("gain_medium", VelocityLevel.MEDIUM.defaultGain),
            heavyGain = prefs.getFloat("gain_heavy", VelocityLevel.HEAVY.defaultGain)
        )
    }

    fun saveVelocityGainConfig(config: VelocityGainConfig) {
        prefs.edit()
            .putInt("gain_cfg_ver", 2)
            .putFloat("gain_light", config.lightGain)
            .putFloat("gain_medium", config.mediumGain)
            .putFloat("gain_heavy", config.heavyGain)
            .apply()
    }

    fun saveAssignedPad(hand: StickHand, padId: DrumPadId) {
        prefs.edit().putString("${hand.name.lowercase()}_pad", padId.name).apply()
    }

    fun saveSensitivity(hand: StickHand, sensitivity: StickSensitivity) {
        prefs.edit().putString("${hand.name.lowercase()}_sens", sensitivity.name).apply()
    }

    private fun saveBinding(hand: StickHand, address: String?, name: String?) {
        val prefix = hand.name.lowercase()
        prefs.edit().apply {
            if (address == null) {
                remove("${prefix}_addr")
                remove("${prefix}_name")
            } else {
                putString("${prefix}_addr", address)
                putString("${prefix}_name", name ?: address)
            }
        }.apply()
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!hasBlePermissions()) {
            onStatusToast("请先授予蓝牙扫描与连接权限")
            return
        }
        val bleAdapter = adapter
        if (bleAdapter == null || !bleAdapter.isEnabled) {
            onStatusToast("请先开启平板蓝牙")
            return
        }
        val scanner = bleAdapter.bluetoothLeScanner
        if (scanner == null) {
            onStatusToast("当前设备不支持低功耗蓝牙扫描")
            return
        }
        if (isScanning) return

        discoveredMap.clear()
        onScanListChanged(emptyList())

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        runCatching {
            scanner.startScan(null, settings, scanCallback)
            isScanning = true
            onScanningChanged(true)
            // Auto-stop scan after 18s to save battery and keep BLE radio responsive
            mainHandler.removeCallbacks(stopScanTimeoutRunnable)
            mainHandler.postDelayed(stopScanTimeoutRunnable, 18_000L)
        }.onFailure {
            onStatusToast("蓝牙扫描启动失败: ${it.message}")
        }
    }

    private val stopScanTimeoutRunnable = Runnable { stopScan() }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!isScanning) return
        isScanning = false
        onScanningChanged(false)
        mainHandler.removeCallbacks(stopScanTimeoutRunnable)
        if (hasBlePermissions()) {
            runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val record = result.scanRecord
            val rawName = record?.deviceName ?: runCatching { device.name }.getOrNull()
            val serviceUuids = record?.serviceUuids?.map { it.uuid }.orEmpty()

            val protocolHint = when {
                serviceUuids.contains(DrumProtocol.GROUP6_SERVICE_UUID) ||
                    serviceUuids.contains(DrumProtocol.LEGACY_GROUP6_SERVICE_UUID) -> BleProtocolType.GROUP6_GATT
                serviceUuids.contains(DrumProtocol.BLE_MIDI_SERVICE_UUID) -> BleProtocolType.BLE_MIDI
                rawName?.contains("MIDI", ignoreCase = true) == true -> BleProtocolType.BLE_MIDI
                rawName?.contains("Drum", ignoreCase = true) == true ||
                    rawName?.contains("AirDrum", ignoreCase = true) == true ||
                    rawName?.contains("Mark", ignoreCase = true) == true ||
                    rawName?.contains("ESP32", ignoreCase = true) == true -> BleProtocolType.GROUP6_GATT
                else -> BleProtocolType.UNKNOWN
            }

            // Filter out completely unnamed devices unless they advertise a known Drum/MIDI service
            if (rawName.isNullOrBlank() && protocolHint == BleProtocolType.UNKNOWN) return

            val displayName = rawName?.takeIf { it.isNotBlank() } ?: "BLE 设备 (${address.takeLast(5)})"
            val now = System.currentTimeMillis()
            discoveredMap[address] = DiscoveredBleDevice(
                address = address,
                name = displayName,
                rssi = result.rssi,
                protocolHint = protocolHint,
                lastSeenMs = now
            )

            // Mark bound-but-disconnected sticks as DISCOVERED (开机已发现 per F7!)
            for (hand in StickHand.entries) {
                val boundAddr = prefs.getString("${hand.name.lowercase()}_addr", null)
                if (boundAddr == address) {
                    onStickStateChanged(hand) { st ->
                        if (st.connectionState == StickConnectionState.DISCONNECTED) {
                            st.copy(connectionState = StickConnectionState.DISCOVERED, rssi = result.rssi)
                        } else {
                            st.copy(rssi = result.rssi)
                        }
                    }
                }
            }

            val sorted = discoveredMap.values.sortedWith(
                compareByDescending<DiscoveredBleDevice> { it.protocolHint != BleProtocolType.UNKNOWN }
                    .thenByDescending { it.rssi }
            )
            onScanListChanged(sorted)
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            onScanningChanged(false)
            onStatusToast("蓝牙扫描失败 (code=$errorCode)")
        }
    }

    @SuppressLint("MissingPermission")
    fun bindAndConnect(hand: StickHand, address: String, name: String) {
        if (!hasBlePermissions()) {
            onStatusToast("缺少蓝牙连接权限")
            return
        }
        val bleAdapter = adapter ?: return
        if (!bleAdapter.isEnabled) {
            onStatusToast("请先开启蓝牙")
            return
        }

        // If this MAC was bound to the opposite hand, unbind it there first
        val otherHand = if (hand == StickHand.LEFT) StickHand.RIGHT else StickHand.LEFT
        if (sessions[otherHand]?.address == address || prefs.getString("${otherHand.name.lowercase()}_addr", null) == address) {
            unbindStick(otherHand)
        }

        disconnectStickInternal(hand, manual = true)
        saveBinding(hand, address, name)

        onStickStateChanged(hand) {
            it.copy(
                deviceAddress = address,
                deviceName = name,
                connectionState = StickConnectionState.CONNECTING,
                isSimulated = false
            )
        }

        val device = runCatching { bleAdapter.getRemoteDevice(address) }.getOrNull()
        if (device == null) {
            onStatusToast("无效的蓝牙设备地址: $address")
            return
        }

        val session = StickGattSession(hand = hand, address = address)
        sessions[hand] = session
        connectSession(session, device)
    }

    @SuppressLint("MissingPermission")
    fun reconnectBoundStick(hand: StickHand) {
        val address = prefs.getString("${hand.name.lowercase()}_addr", null) ?: return
        val name = prefs.getString("${hand.name.lowercase()}_name", null) ?: address
        bindAndConnect(hand, address, name)
    }

    fun unbindStick(hand: StickHand) {
        disconnectStickInternal(hand, manual = true)
        saveBinding(hand, null, null)
        onStickStateChanged(hand) {
            it.copy(
                deviceAddress = null,
                deviceName = null,
                connectionState = StickConnectionState.UNBOUND,
                protocolType = BleProtocolType.UNKNOWN,
                batteryPercent = null,
                batteryTier = BatteryTier.UNKNOWN,
                rssi = null,
                isSimulated = false
            )
        }
    }

    fun disconnectStick(hand: StickHand) {
        disconnectStickInternal(hand, manual = true)
        onStickStateChanged(hand) {
            it.copy(
                connectionState = if (it.deviceAddress != null) StickConnectionState.DISCONNECTED else StickConnectionState.UNBOUND
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun disconnectStickInternal(hand: StickHand, manual: Boolean) {
        val session = sessions.remove(hand) ?: return
        session.manualDisconnect = manual
        session.reconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        session.opQueue.clear()
        if (hasBlePermissions()) {
            runCatching {
                session.gatt?.disconnect()
                session.gatt?.close()
            }
        }
        session.gatt = null
    }

    @SuppressLint("MissingPermission")
    fun writeSensitivityConfig(hand: StickHand, sensitivity: StickSensitivity) {
        saveSensitivity(hand, sensitivity)
        val session = sessions[hand] ?: return
        val cfgChar = session.configChar ?: return
        val payload = DrumProtocol.buildConfigPacket(sensitivity, hand, session.usesFirmwareConfigFormat)
        enqueueOp(session, GattOp.WriteChar(cfgChar, payload))
    }

    @SuppressLint("MissingPermission")
    fun writeRecenterGyro(hand: StickHand) {
        val session = sessions[hand] ?: return
        val cfgChar = session.configChar ?: return
        val payload = byteArrayOf(DrumProtocol.CMD_RECENTER_GYRO, hand.roleByte)
        enqueueOp(session, GattOp.WriteChar(cfgChar, payload))
    }

    @SuppressLint("MissingPermission")
    private fun connectSession(session: StickGattSession, device: BluetoothDevice) {
        val callback = createGattCallback(session)
        session.gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context, false, callback)
        }
    }

    @SuppressLint("MissingPermission")
    private fun createGattCallback(session: StickGattSession): BluetoothGattCallback {
        return object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    // Request 7.5–15ms high-priority BLE connection interval (per Section 5.5 & 6.6)
                    runCatching { gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) }
                    onStickStateChanged(session.hand) {
                        it.copy(connectionState = StickConnectionState.CONNECTED)
                    }
                    runCatching { gatt.discoverServices() }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    session.opQueue.clear()
                    session.opInFlight = false
                    session.configChar = null
                    runCatching { gatt.close() }
                    session.gatt = null

                    if (sessions[session.hand] === session) {
                        onStickStateChanged(session.hand) {
                            it.copy(connectionState = StickConnectionState.DISCONNECTED)
                        }
                        if (!session.manualDisconnect && autoReconnectEnabled && hasBlePermissions()) {
                            scheduleReconnect(session)
                        }
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) return

                var detectedProtocol = BleProtocolType.UNKNOWN

                // 1) Check Group 6 Custom Drum Service (MicroPython firmware 12345678-... or legacy 4D524400-...)
                val group6Service = gatt.getService(DrumProtocol.GROUP6_SERVICE_UUID)
                val legacyGroup6Service = gatt.getService(DrumProtocol.LEGACY_GROUP6_SERVICE_UUID)
                if (group6Service != null) {
                    detectedProtocol = BleProtocolType.GROUP6_GATT
                    session.usesFirmwareConfigFormat = true
                    group6Service.getCharacteristic(DrumProtocol.GROUP6_DRUM_EVENT_UUID)?.let {
                        enqueueOp(session, GattOp.EnableNotify(it))
                    }
                    group6Service.getCharacteristic(DrumProtocol.GROUP6_BATTERY_UUID)?.let {
                        enqueueOp(session, GattOp.EnableNotify(it))
                        enqueueOp(session, GattOp.ReadChar(it))
                    }
                    session.configChar = group6Service.getCharacteristic(DrumProtocol.GROUP6_CONFIG_UUID)
                } else if (legacyGroup6Service != null) {
                    detectedProtocol = BleProtocolType.GROUP6_GATT
                    session.usesFirmwareConfigFormat = false
                    legacyGroup6Service.getCharacteristic(DrumProtocol.LEGACY_GROUP6_DRUM_EVENT_UUID)?.let {
                        enqueueOp(session, GattOp.EnableNotify(it))
                    }
                    legacyGroup6Service.getCharacteristic(DrumProtocol.LEGACY_GROUP6_BATTERY_UUID)?.let {
                        enqueueOp(session, GattOp.EnableNotify(it))
                        enqueueOp(session, GattOp.ReadChar(it))
                    }
                    session.configChar = legacyGroup6Service.getCharacteristic(DrumProtocol.LEGACY_GROUP6_CONFIG_UUID)
                }

                // 2) Check Standard BLE-MIDI Service (Teacher's ESP32 compatibility)
                val midiService = gatt.getService(DrumProtocol.BLE_MIDI_SERVICE_UUID)
                if (midiService != null) {
                    if (detectedProtocol == BleProtocolType.UNKNOWN) {
                        detectedProtocol = BleProtocolType.BLE_MIDI
                    }
                    midiService.getCharacteristic(DrumProtocol.BLE_MIDI_CHAR_UUID)?.let {
                        enqueueOp(session, GattOp.EnableNotify(it))
                    }
                }

                // 3) Check Standard BLE Battery Service (0x180F / 0x2A19)
                val stdBatService = gatt.getService(DrumProtocol.STANDARD_BATTERY_SERVICE_UUID)
                stdBatService?.getCharacteristic(DrumProtocol.STANDARD_BATTERY_LEVEL_UUID)?.let {
                    enqueueOp(session, GattOp.EnableNotify(it))
                    enqueueOp(session, GattOp.ReadChar(it))
                }

                onStickStateChanged(session.hand) {
                    it.copy(protocolType = detectedProtocol)
                }
                // Sync saved sensitivity to Group 6 drumstick upon connect
                if (session.configChar != null) {
                    val savedSens = loadPersistedStick(session.hand).sensitivity
                    val cfgPayload = DrumProtocol.buildConfigPacket(savedSens, session.hand, session.usesFirmwareConfigFormat)
                    enqueueOp(session, GattOp.WriteChar(session.configChar!!, cfgPayload))
                }
            }

            override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                onOpCompleted(session)
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                onOpCompleted(session)
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    handleCharacteristicPayload(session.hand, characteristic.uuid, value)
                }
                onOpCompleted(session)
            }

            @Deprecated("Deprecated in Android 13, retained for API 24-32 compatibility")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && status == BluetoothGatt.GATT_SUCCESS) {
                    characteristic.value?.let { handleCharacteristicPayload(session.hand, characteristic.uuid, it) }
                }
                onOpCompleted(session)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleCharacteristicPayload(session.hand, characteristic.uuid, value)
            }

            @Deprecated("Deprecated in Android 13, retained for API 24-32 compatibility")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    characteristic.value?.let { handleCharacteristicPayload(session.hand, characteristic.uuid, it) }
                }
            }
        }
    }

    private fun handleCharacteristicPayload(hand: StickHand, uuid: java.util.UUID, data: ByteArray) {
        val receiveNs = System.nanoTime()
        when (uuid) {
            DrumProtocol.GROUP6_DRUM_EVENT_UUID -> onGroup6Packet(hand, data, receiveNs, true)
            DrumProtocol.LEGACY_GROUP6_DRUM_EVENT_UUID -> onGroup6Packet(hand, data, receiveNs, false)
            DrumProtocol.BLE_MIDI_CHAR_UUID -> onBleMidiPacket(hand, data, receiveNs)
            DrumProtocol.GROUP6_BATTERY_UUID,
            DrumProtocol.LEGACY_GROUP6_BATTERY_UUID,
            DrumProtocol.STANDARD_BATTERY_LEVEL_UUID -> {
                DrumProtocol.parseBatteryPayload(data)?.let { reading ->
                    onBatteryUpdated(hand, reading.percent, reading.tier)
                }
            }
        }
    }

    @Synchronized
    private fun enqueueOp(session: StickGattSession, op: GattOp) {
        session.opQueue.addLast(op)
        if (!session.opInFlight) {
            pumpNextOp(session)
        }
    }

    @Synchronized
    private fun onOpCompleted(session: StickGattSession) {
        session.opInFlight = false
        pumpNextOp(session)
    }

    @SuppressLint("MissingPermission")
    private fun pumpNextOp(session: StickGattSession) {
        val gatt = session.gatt ?: return
        val op = session.opQueue.pollFirst() ?: return
        session.opInFlight = true

        val initiated = when (op) {
            is GattOp.EnableNotify -> {
                gatt.setCharacteristicNotification(op.characteristic, true)
                val cccd = op.characteristic.getDescriptor(DrumProtocol.CCCD_UUID)
                if (cccd != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                            BluetoothGatt.GATT_SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(cccd)
                    }
                } else {
                    false
                }
            }

            is GattOp.ReadChar -> gatt.readCharacteristic(op.characteristic)

            is GattOp.WriteChar -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeCharacteristic(
                        op.characteristic,
                        op.value,
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    ) == BluetoothGatt.GATT_SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    op.characteristic.value = op.value
                    @Suppress("DEPRECATION")
                    gatt.writeCharacteristic(op.characteristic)
                }
            }
        }

        if (!initiated) {
            session.opInFlight = false
            pumpNextOp(session)
        }
    }

    @SuppressLint("MissingPermission")
    private fun scheduleReconnect(session: StickGattSession) {
        session.reconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (sessions[session.hand] !== session || session.manualDisconnect) return@Runnable
            val bleAdapter = adapter ?: return@Runnable
            if (!bleAdapter.isEnabled || !hasBlePermissions()) return@Runnable
            val device = runCatching { bleAdapter.getRemoteDevice(session.address) }.getOrNull() ?: return@Runnable
            onStickStateChanged(session.hand) {
                it.copy(connectionState = StickConnectionState.CONNECTING)
            }
            connectSession(session, device)
        }
        session.reconnectRunnable = r
        mainHandler.postDelayed(r, 2500L)
    }

    fun release() {
        autoReconnectEnabled = false
        stopScan()
        disconnectStickInternal(StickHand.LEFT, manual = true)
        disconnectStickInternal(StickHand.RIGHT, manual = true)
    }

    companion object {
        private const val PREFS_NAME = "airdrum_ble_prefs"
    }
}

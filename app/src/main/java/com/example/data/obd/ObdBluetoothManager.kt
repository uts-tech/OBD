package com.example.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.BluetoothDeviceItem
import com.example.data.model.ConnectionState
import com.example.data.model.DtcCode
import com.example.data.model.EngineTelemetry
import com.example.data.model.TerminalEntry
import com.example.data.model.TransportType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sin

class ObdBluetoothManager(private val context: Context) {

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        // Common BLE UART service UUIDs used by ELM327 / Vgate / Veepeak / OBDLink adapters
        private val BLE_OBD_SERVICES: Set<UUID> = setOf(
            UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("000018f0-0000-1000-8000-00805f9b34fb"),
            UUID.fromString("e7810a71-73ae-499d-8c15-faa9aef0c3f2"),
        )
        private const val COMMAND_TIMEOUT_MS = 2800L
        private const val MAX_TERMINAL_LINES = 80
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val commandMutex = Mutex()
    private val terminalSeq = AtomicLong(1L)

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _telemetry = MutableStateFlow(EngineTelemetry())
    val telemetry: StateFlow<EngineTelemetry> = _telemetry.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<BluetoothDeviceItem>>(emptyList())
    val pairedDevices: StateFlow<List<BluetoothDeviceItem>> = _pairedDevices.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<BluetoothDeviceItem>>(emptyList())
    val discoveredDevices: StateFlow<List<BluetoothDeviceItem>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _terminalLog = MutableStateFlow<List<TerminalEntry>>(emptyList())
    val terminalLog: StateFlow<List<TerminalEntry>> = _terminalLog.asStateFlow()

    private val _detectedVin = MutableStateFlow<String?>(null)
    val detectedVin: StateFlow<String?> = _detectedVin.asStateFlow()

    private var classicSocket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null

    private var bluetoothGatt: BluetoothGatt? = null
    private var bleWriteChar: BluetoothGattCharacteristic? = null
    private val bleResponseBuffer = StringBuilder()
    private var bleResponseDeferred: CompletableDeferred<String>? = null
    private var bleReadyDeferred: CompletableDeferred<Boolean>? = null

    private var activeTransport: TransportType? = null
    private var pollingJob: Job? = null
    private var simulationJob: Job? = null
    private var scanTimeoutJob: Job? = null
    private var discoveryReceiverRegistered = false
    @Volatile private var isTwoWheelerSim: Boolean = false

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                android.Manifest.permission.BLUETOOTH_SCAN,
                android.Manifest.permission.BLUETOOTH_CONNECT,
            )
        } else {
            arrayOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
            )
        }
    }

    fun hasBluetoothPermissions(): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isBluetoothAvailable(): Boolean = bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = runCatching { bluetoothAdapter?.isEnabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun refreshPairedDevices() {
        if (!hasBluetoothPermissions() || !isBluetoothEnabled()) {
            _pairedDevices.value = emptyList()
            return
        }
        val bonded = runCatching { bluetoothAdapter?.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        _pairedDevices.value = bonded
            .map { dev ->
                val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Unknown Device"
                val transport = if (dev.type == BluetoothDevice.DEVICE_TYPE_LE) {
                    TransportType.BLE_GATT
                } else {
                    TransportType.CLASSIC_SPP
                }
                BluetoothDeviceItem(
                    name = name,
                    address = dev.address,
                    isPaired = true,
                    transport = transport,
                    isLikelyObd = ObdProtocol.isLikelyObdDevice(name),
                )
            }
            .sortedWith(compareByDescending<BluetoothDeviceItem> { it.isLikelyObd }.thenBy { it.name.lowercase() })
    }

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    device ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
                    val transport = if (device.type == BluetoothDevice.DEVICE_TYPE_LE) {
                        TransportType.BLE_GATT
                    } else {
                        TransportType.CLASSIC_SPP
                    }
                    upsertDiscovered(
                        BluetoothDeviceItem(
                            name = name,
                            address = device.address,
                            isPaired = device.bondState == BluetoothDevice.BOND_BONDED,
                            transport = transport,
                            rssi = rssi,
                            isLikelyObd = ObdProtocol.isLikelyObdDevice(name),
                        )
                    )
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    if (scanTimeoutJob?.isActive != true) {
                        _isScanning.value = false
                    }
                }
            }
        }
    }

    private val bleScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            result ?: return
            val device = result.device ?: return
            val name = runCatching { result.scanRecord?.deviceName ?: device.name }
                .getOrNull()?.takeIf { it.isNotBlank() } ?: return
            upsertDiscovered(
                BluetoothDeviceItem(
                    name = name,
                    address = device.address,
                    isPaired = device.bondState == BluetoothDevice.BOND_BONDED,
                    transport = TransportType.BLE_GATT,
                    rssi = result.rssi,
                    isLikelyObd = ObdProtocol.isLikelyObdDevice(name),
                )
            )
        }
    }

    private fun upsertDiscovered(item: BluetoothDeviceItem) {
        _discoveredDevices.update { current ->
            val filtered = current.filterNot { it.address == item.address }
            (filtered + item).sortedWith(
                compareByDescending<BluetoothDeviceItem> { it.isLikelyObd }
                    .thenByDescending { it.rssi ?: -120 }
                    .thenBy { it.name.lowercase() }
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        if (!hasBluetoothPermissions() || !isBluetoothEnabled()) return
        stopDiscovery()
        _discoveredDevices.value = emptyList()
        _isScanning.value = true

        if (!discoveryReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            ContextCompat.registerReceiver(
                context,
                discoveryReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            discoveryReceiverRegistered = true
        }

        runCatching { bluetoothAdapter?.startDiscovery() }
        runCatching { bluetoothAdapter?.bluetoothLeScanner?.startScan(bleScanCallback) }

        scanTimeoutJob = scope.launch {
            delay(12_000L)
            stopDiscovery()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        runCatching {
            if (hasBluetoothPermissions()) {
                bluetoothAdapter?.cancelDiscovery()
                bluetoothAdapter?.bluetoothLeScanner?.stopScan(bleScanCallback)
            }
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    fun connect(deviceItem: BluetoothDeviceItem) {
        stopSimulation()
        stopDiscovery()
        disconnectInternal()

        if (!hasBluetoothPermissions()) {
            _connectionState.value = ConnectionState.Error("Bluetooth permission not granted.", deviceItem.name)
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _connectionState.value = ConnectionState.Error("Bluetooth adapter is disabled.", deviceItem.name)
            return
        }

        _connectionState.value = ConnectionState.Connecting(deviceItem.name, deviceItem.address)

        scope.launch {
            val btDevice = runCatching { adapter.getRemoteDevice(deviceItem.address) }.getOrNull()
            if (btDevice == null) {
                _connectionState.value = ConnectionState.Error("Invalid Bluetooth address.", deviceItem.name)
                return@launch
            }

            val connected = if (deviceItem.transport == TransportType.BLE_GATT) {
                connectBle(btDevice, deviceItem.name)
            } else {
                connectClassicSpp(btDevice, deviceItem.name)
            }

            if (!connected) {
                // Retry alternative transport if Classic failed on a dual-mode dongle
                if (deviceItem.transport == TransportType.CLASSIC_SPP && btDevice.type != BluetoothDevice.DEVICE_TYPE_CLASSIC) {
                    val bleOk = connectBle(btDevice, deviceItem.name)
                    if (!bleOk) {
                        _connectionState.value = ConnectionState.Error(
                            "Could not connect to ${deviceItem.name}. Ensure the OBD2 dongle is plugged in with ignition ON.",
                            deviceItem.name,
                        )
                        return@launch
                    }
                } else {
                    _connectionState.value = ConnectionState.Error(
                        "Could not connect to ${deviceItem.name}. Ensure the OBD2 dongle is plugged in with ignition ON.",
                        deviceItem.name,
                    )
                    return@launch
                }
            }

            initializeElmAndStartPolling(deviceItem)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectClassicSpp(device: BluetoothDevice, name: String): Boolean = withContext(Dispatchers.IO) {
        val attempts = listOf(
            { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
        )
        for (factory in attempts) {
            val socket = runCatching { factory() }.getOrNull() ?: continue
            try {
                socket.connect()
                classicSocket = socket
                inputStream = socket.inputStream
                outputStream = socket.outputStream
                activeTransport = TransportType.CLASSIC_SPP
                return@withContext true
            } catch (e: IOException) {
                runCatching { socket.close() }
                appendTerminal("SPP", "Connect failed on $name: ${e.message ?: "IO error"}", isError = true)
            }
        }
        false
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectBle(device: BluetoothDevice, name: String): Boolean {
        val ready = CompletableDeferred<Boolean>()
        bleReadyDeferred = ready
        bleResponseBuffer.clear()

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    runCatching { gatt.discoverServices() }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    if (!ready.isCompleted) ready.complete(false)
                    if (_connectionState.value is ConnectionState.Connected) {
                        _connectionState.value = ConnectionState.Error("BLE scanner disconnected.", name)
                        disconnectInternal()
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    if (!ready.isCompleted) ready.complete(false)
                    return
                }
                val obdService = gatt.services.firstOrNull { it.uuid in BLE_OBD_SERVICES }
                    ?: gatt.services.firstOrNull { svc ->
                        svc.characteristics.any { ch ->
                            (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                                (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                        } && svc.characteristics.any { ch ->
                            (ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                        }
                    }

                if (obdService == null) {
                    appendTerminal("BLE", "No compatible OBD2 UART GATT service found on $name", isError = true)
                    if (!ready.isCompleted) ready.complete(false)
                    return
                }

                val writeChar = obdService.characteristics.firstOrNull {
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                        (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                }
                val notifyChar = obdService.characteristics.firstOrNull {
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                }

                if (writeChar == null || notifyChar == null) {
                    if (!ready.isCompleted) ready.complete(false)
                    return
                }

                bleWriteChar = writeChar
                gatt.setCharacteristicNotification(notifyChar, true)
                val descriptor = notifyChar.getDescriptor(CCCD_UUID)
                if (descriptor != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(descriptor)
                    }
                }
                activeTransport = TransportType.BLE_GATT
                if (!ready.isCompleted) ready.complete(true)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                handleBleChunk(value)
            }

            @Suppress("DEPRECATION")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
            ) {
                val bytes = characteristic.value ?: return
                handleBleChunk(bytes)
            }
        }

        bluetoothGatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        val ok = withTimeoutOrNull(10_000L) { ready.await() } ?: false
        if (!ok) {
            runCatching { bluetoothGatt?.disconnect() }
            runCatching { bluetoothGatt?.close() }
            bluetoothGatt = null
            bleWriteChar = null
        }
        return ok
    }

    private fun handleBleChunk(bytes: ByteArray) {
        val text = String(bytes, Charsets.US_ASCII)
        synchronized(bleResponseBuffer) {
            bleResponseBuffer.append(text)
            if (bleResponseBuffer.contains('>')) {
                val full = bleResponseBuffer.toString()
                bleResponseBuffer.clear()
                bleResponseDeferred?.complete(full)
            }
        }
    }

    private suspend fun initializeElmAndStartPolling(deviceItem: BluetoothDeviceItem) {
        val transport = activeTransport ?: TransportType.CLASSIC_SPP
        for (cmd in ObdProtocol.INIT_COMMANDS) {
            _connectionState.value = ConnectionState.Initializing(deviceItem.name, cmd)
            val response = sendCommand(cmd)
            if (cmd == "ATZ") delay(350L)
            if (response.isBlank() && cmd == "ATZ") {
                _connectionState.value = ConnectionState.Error(
                    "Adapter did not respond to ATZ reset.",
                    deviceItem.name,
                )
                disconnectInternal()
                return
            }
        }

        val protoRaw = sendCommand(ObdProtocol.CMD_PROTOCOL)
        val proto = protoRaw
            .replace("AUTO,", "", ignoreCase = true)
            .replace(">", "")
            .trim()
            .ifBlank { "AUTO" }

        // Automatically query vehicle VIN via OBD2 Mode 09 PID 02
        _connectionState.value = ConnectionState.Initializing(deviceItem.name, "VIN (0902)")
        val vinRaw = sendCommand(ObdProtocol.PID_VIN, logToTerminal = true)
        val vin = ObdProtocol.parseVinResponse(vinRaw)
        _detectedVin.value = vin

        _connectionState.value = ConnectionState.Connected(
            deviceName = deviceItem.name,
            address = deviceItem.address,
            transport = transport,
            protocol = proto,
        )

        startPollingLoop()
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = scope.launch {
            var slowIndex = 0
            var frames = 0
            var windowStart = System.currentTimeMillis()
            var currentHz = 0f

            while (isActive && _connectionState.value is ConnectionState.Connected) {
                for (pid in ObdProtocol.FAST_PIDS) {
                    if (!isActive || _connectionState.value !is ConnectionState.Connected) break
                    val resp = sendCommand(pid, logToTerminal = false)
                    if (resp.isNotEmpty()) {
                        _telemetry.update { prev ->
                            ObdProtocol.applyPidResponse(pid, resp, prev).copy(updateRateHz = currentHz)
                        }
                        frames++
                    }
                }

                // Poll one slower PID per fast cycle to keep tach/speed crisp
                val slowPid = ObdProtocol.SLOW_PIDS[slowIndex % ObdProtocol.SLOW_PIDS.size]
                slowIndex++
                val slowResp = sendCommand(slowPid, logToTerminal = false)
                if (slowResp.isNotEmpty()) {
                    _telemetry.update { prev ->
                        ObdProtocol.applyPidResponse(slowPid, slowResp, prev)
                    }
                }

                // Fallback voltage via ATRV if module voltage PID unsupported
                if (_telemetry.value.batteryVoltage == null) {
                    val vResp = sendCommand(ObdProtocol.CMD_VOLTAGE, logToTerminal = false)
                    if (vResp.isNotEmpty()) {
                        _telemetry.update { prev ->
                            ObdProtocol.applyPidResponse(ObdProtocol.CMD_VOLTAGE, vResp, prev)
                        }
                    }
                }

                val now = System.currentTimeMillis()
                val elapsed = now - windowStart
                if (elapsed >= 1000L) {
                    currentHz = (frames * 1000f) / elapsed
                    frames = 0
                    windowStart = now
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun sendCommand(command: String, logToTerminal: Boolean = true): String = commandMutex.withLock {
        if (_connectionState.value is ConnectionState.Simulation) {
            val simResp = simulateCommandResponse(command)
            appendTerminal(command, simResp, isError = false)
            return@withLock simResp
        }
        val transport = activeTransport ?: return@withLock ""
        val raw = withContext(Dispatchers.IO) {
            try {
                when (transport) {
                    TransportType.CLASSIC_SPP -> sendClassicCommand(command)
                    TransportType.BLE_GATT -> sendBleCommand(command)
                }
            } catch (e: IOException) {
                if (logToTerminal) {
                    appendTerminal(command, "IO Error: ${e.message ?: "Link lost"}", isError = true)
                }
                _connectionState.value = ConnectionState.Error("Lost connection to OBD2 scanner.")
                disconnectInternal()
                ""
            }
        }
        if (logToTerminal) {
            appendTerminal(command, raw.ifBlank { "(timeout)" }, isError = raw.isBlank() || ObdProtocol.isErrorResponse(raw))
        }
        raw
    }

    private suspend fun sendClassicCommand(command: String): String {
        val out = outputStream ?: return ""
        val input = inputStream ?: return ""
        // Drain any stale bytes
        while (input.available() > 0) {
            input.read()
        }
        out.write("$command\r".toByteArray(Charsets.US_ASCII))
        out.flush()

        val sb = StringBuilder()
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < COMMAND_TIMEOUT_MS) {
            if (input.available() > 0) {
                val b = input.read()
                if (b < 0) break
                val ch = b.toChar()
                if (ch == '>') break
                sb.append(ch)
            } else {
                delay(15L)
            }
        }
        return sb.toString().trim()
    }

    @SuppressLint("MissingPermission")
    private suspend fun sendBleCommand(command: String): String {
        val gatt = bluetoothGatt ?: return ""
        val writeChar = bleWriteChar ?: return ""
        val deferred = CompletableDeferred<String>()
        synchronized(bleResponseBuffer) {
            bleResponseBuffer.clear()
            bleResponseDeferred = deferred
        }
        val payload = "$command\r".toByteArray(Charsets.US_ASCII)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val writeType = if ((writeChar.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }
            gatt.writeCharacteristic(writeChar, payload, writeType)
        } else {
            @Suppress("DEPRECATION")
            writeChar.value = payload
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(writeChar)
        }
        return (withTimeoutOrNull(COMMAND_TIMEOUT_MS) { deferred.await() } ?: "").replace(">", "").trim()
    }

    suspend fun readDtcs(): List<DtcCode> {
        val resp = sendCommand(ObdProtocol.CMD_READ_DTC, logToTerminal = true)
        return ObdProtocol.parseDtcResponse(resp)
    }

    suspend fun clearDtcs(): Boolean {
        val resp = sendCommand(ObdProtocol.CMD_CLEAR_DTC, logToTerminal = true)
        val ok = resp.contains("44") || resp.contains("OK", ignoreCase = true)
        if (ok) {
            _telemetry.update { it.copy(milOn = false, dtcCount = 0) }
        }
        return ok
    }

    suspend fun readVin(): String? {
        val resp = sendCommand(ObdProtocol.PID_VIN, logToTerminal = true)
        val vin = ObdProtocol.parseVinResponse(resp)
        if (vin != null) {
            _detectedVin.value = vin
        }
        return vin
    }

    fun setTwoWheelerSimulation(enabled: Boolean) {
        isTwoWheelerSim = enabled
    }

    /**
     * Explicit Safety Simulation Mode for bench testing UI gauges without an attached vehicle.
     * Strictly OFF by default and visibly flagged across the entire app via [ConnectionState.Simulation].
     */
    fun startBenchSimulation(twoWheeler: Boolean = isTwoWheelerSim) {
        isTwoWheelerSim = twoWheeler
        stopDiscovery()
        disconnectInternal()
        val label = if (twoWheeler) "Safety Simulation Mode · Two-Wheeler" else "Safety Simulation Mode"
        _connectionState.value = ConnectionState.Simulation(label)
        appendTerminal(
            "SYS",
            if (twoWheeler) {
                "Safety Simulation Mode enabled (Two-Wheeler profile — not live data)"
            } else {
                "Safety Simulation Mode enabled (not live vehicle data)"
            }
        )

        simulationJob = scope.launch {
            val startTime = System.currentTimeMillis()
            while (isActive && _connectionState.value is ConnectionState.Simulation) {
                val t = (System.currentTimeMillis() - startTime) / 1000.0
                val cycle = t % 16.0
                val bike = isTwoWheelerSim
                val (speed, rpm, throttle, gearFactor) = if (bike) {
                    // Authentic motorcycle curve: ~1,320 RPM idle, brisk pulls to ~10,400 RPM
                    when {
                        cycle < 1.8 -> Quad(0f, 1320f + 110f * sin(t * 5.0).toFloat(), 5f, 0.22f)
                        cycle < 4.4 -> {
                            val p = ((cycle - 1.8) / 2.6).toFloat()
                            Quad(p * 44f, 2600f + p * 6800f, 64f + p * 22f, 0.72f)
                        }
                        cycle < 7.4 -> {
                            val p = ((cycle - 4.4) / 3.0).toFloat()
                            Quad(44f + p * 42f, 4800f + p * 5400f, 76f, 0.85f)
                        }
                        cycle < 10.6 -> {
                            val p = ((cycle - 7.4) / 3.2).toFloat()
                            Quad(86f + p * 28f, 5400f + p * 4100f, 62f, 0.74f)
                        }
                        cycle < 13.0 -> {
                            val p = ((cycle - 10.6) / 2.4).toFloat()
                            Quad(114f - p * 42f, 6800f - p * 2600f, 16f, 0.32f)
                        }
                        else -> {
                            val p = ((cycle - 13.0) / 3.0).toFloat()
                            Quad(72f * (1f - p), 4200f * (1f - p) + 1320f * p, 4f, 0.18f)
                        }
                    }
                } else {
                    // Smooth accelerating pull & gear shifts across a 16-second loop
                    when {
                        cycle < 1.8 -> Quad(0f, 820f + 90f * sin(t * 4.0).toFloat(), 6f, 0.25f)
                        cycle < 4.5 -> {
                            val p = ((cycle - 1.8) / 2.7).toFloat()
                            Quad(p * 42f, 1600f + p * 4300f, 68f + p * 16f, 0.7f)
                        }
                        cycle < 7.5 -> {
                            val p = ((cycle - 4.5) / 3.0).toFloat()
                            Quad(42f + p * 46f, 2900f + p * 3400f, 82f, 0.85f)
                        }
                        cycle < 10.5 -> {
                            val p = ((cycle - 7.5) / 3.0).toFloat()
                            Quad(88f + p * 40f, 3400f + p * 2700f, 74f, 0.78f)
                        }
                        cycle < 13.0 -> {
                            val p = ((cycle - 10.5) / 2.5).toFloat()
                            Quad(128f - p * 48f, 4400f - p * 1800f, 18f, 0.35f)
                        }
                        else -> {
                            val p = ((cycle - 13.0) / 3.0).toFloat()
                            Quad(80f * (1f - p), 2600f * (1f - p) + 840f * p, 4f, 0.2f)
                        }
                    }
                }
                val coolant = if (bike) (82 + 7 * sin(t * 0.18)).toInt() else (86 + 6 * sin(t * 0.15)).toInt()
                val intake = (30 + 4 * sin(t * 0.12 + 0.8)).toInt()
                val load = if (bike) {
                    ((throttle * 0.78f) + (rpm / 11500f) * 20f).toInt().coerceIn(8, 98)
                } else {
                    ((throttle * 0.82f) + (rpm / 7500f) * 22f).toInt().coerceIn(10, 99)
                }
                val map = if (bike) {
                    (34 + (throttle * 0.75f) * gearFactor).toInt().coerceIn(28, 106)
                } else {
                    (32 + (throttle * 1.15f) * gearFactor).toInt().coerceIn(28, 165)
                }
                // Smaller motorcycle airflow (~1.1–22 g/s) produces authentic ~28–50 km/L economy
                val maf = if (bike) {
                    ((rpm / 10500f) * (throttle / 100f) * 21f + 1.1f).coerceIn(0.9f, 28f)
                } else {
                    ((rpm / 6500f) * (throttle / 100f) * 145f + 3.2f).coerceIn(2.5f, 180f)
                }
                val timing = (12f + (rpm / if (bike) 1600f else 1000f) * 3.1f - (load / 35f)).coerceIn(4f, 38f)
                val voltage = (13.8f + 0.28f * sin(t * 1.3)).toFloat()
                val fuel = (68 - ((t / 60.0) % 4).toInt()).coerceIn(12, 100)

                _telemetry.value = EngineTelemetry(
                    rpm = rpm.toInt().coerceIn(0, 16000),
                    speedKmh = speed.toInt().coerceIn(0, 260),
                    coolantTempC = coolant,
                    engineLoadPct = load,
                    throttlePct = throttle.toInt().coerceIn(0, 100),
                    intakeTempC = intake,
                    mapKpa = map,
                    mafGramsPerSec = maf,
                    batteryVoltage = voltage,
                    timingAdvanceDeg = timing,
                    fuelLevelPct = fuel,
                    milOn = false,
                    dtcCount = 0,
                    updateRateHz = 12.0f,
                    lastUpdatedMs = System.currentTimeMillis(),
                )
                delay(80L)
            }
        }
    }

    fun stopSimulation() {
        simulationJob?.cancel()
        simulationJob = null
        if (_connectionState.value is ConnectionState.Simulation) {
            _connectionState.value = ConnectionState.Disconnected
            _telemetry.value = EngineTelemetry()
        }
    }

    private fun simulateCommandResponse(command: String): String {
        return when (command.uppercase()) {
            ObdProtocol.CMD_READ_DTC -> "43 00 00"
            ObdProtocol.CMD_CLEAR_DTC -> "44"
            ObdProtocol.CMD_VOLTAGE -> "14.1V"
            ObdProtocol.CMD_PROTOCOL -> "ISO 15765-4 (CAN 11/500) [SIM]"
            ObdProtocol.PID_MONITOR_STATUS -> "41 01 00 07 E5 00"
            // Standard CAN multi-frame hex for sample VIN "1HGCM82633A004352"
            ObdProtocol.PID_VIN -> "0: 49 02 01 31 48 47\r1: 43 4D 38 32 36 33 33\r2: 41 30 30 34 33 35 32"
            else -> "OK [SIM]"
        }
    }

    fun disconnect() {
        stopSimulation()
        disconnectInternal()
        _detectedVin.value = null
        _connectionState.value = ConnectionState.Disconnected
        _telemetry.value = EngineTelemetry()
    }

    private fun disconnectInternal() {
        pollingJob?.cancel()
        pollingJob = null
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { classicSocket?.close() }
        inputStream = null
        outputStream = null
        classicSocket = null
        runCatching { bluetoothGatt?.disconnect() }
        runCatching { bluetoothGatt?.close() }
        bluetoothGatt = null
        bleWriteChar = null
        activeTransport = null
    }

    private fun appendTerminal(command: String, response: String, isError: Boolean = false) {
        val entry = TerminalEntry(
            id = terminalSeq.getAndIncrement(),
            command = command,
            response = response.replace("\r", " ").replace("\n", " ").trim(),
            timestampMs = System.currentTimeMillis(),
            isError = isError,
        )
        _terminalLog.update { list -> (list + entry).takeLast(MAX_TERMINAL_LINES) }
    }

    fun clearTerminal() {
        _terminalLog.value = emptyList()
    }

    fun release() {
        stopDiscovery()
        disconnect()
        if (discoveryReceiverRegistered) {
            runCatching { context.unregisterReceiver(discoveryReceiver) }
            discoveryReceiverRegistered = false
        }
    }

    private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)
}

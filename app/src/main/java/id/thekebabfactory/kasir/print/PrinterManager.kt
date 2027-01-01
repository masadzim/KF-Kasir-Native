package id.thekebabfactory.kasir.print

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import id.thekebabfactory.kasir.data.StrukSettings
import id.thekebabfactory.kasir.data.MenuSalesSummary
import id.thekebabfactory.kasir.data.Transaction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

data class PrinterState(
    val connected: Boolean = false,
    val type: String = "", // "bt" (BLE), "spp" (Bluetooth klasik), "usb"
    val name: String = ""
)

/**
 * Manajer printer thermal native:
 * - BLE GATT (service UUID sama dengan Web Bluetooth PWA)
 * - Bluetooth Classic SPP (RFCOMM)
 * - USB bulk OUT
 * - Fallback: dialog Print Android (PDF struk 58mm)
 */
object PrinterManager {

    private val _state = MutableStateFlow(PrinterState())
    val state: StateFlow<PrinterState> = _state.asStateFlow()

    val BT_SERVICE_UUIDS: List<UUID> = listOf(
        UUID.fromString("000018f0-0000-1000-8000-00805f9b34fb"),
        UUID.fromString("e7810a71-73ae-499d-8c15-faa9aef0c3f2"),
        UUID.fromString("49535343-fe7d-4ae5-8fa9-9fafd205e455"),
        UUID.fromString("0000ff00-0000-1000-8000-00805f9b34fb")
    )

    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    val BT_NAME_PREFIXES = listOf(
        "RPP", "XP-", "MTP", "PT-", "iDPRT", "Rongta", "MUNBYN", "Printer", "POS"
    )

    val USB_VENDORS: Set<Int> = setOf(
        0x04b8, 0x0519, 0x1504, 0x0fe6, 0x0dd4, 0x6868, 0x2730, 0x28e9, 0x0483
    )

    private const val CHUNK = 512

    private lateinit var appContext: Context
    private val mutex = Mutex()

    private var bleGatt: BluetoothGatt? = null
    private var bleChar: BluetoothGattCharacteristic? = null
    private var sppSocket: BluetoothSocket? = null
    private var usbDevice: UsbDevice? = null
    private var usbEndpoint: UsbEndpoint? = null
    private var usbConnection: UsbDeviceConnection? = null

    @Volatile
    private var writeResult: CompletableDeferred<Boolean>? = null

    fun init(context: Context) {
        if (!::appContext.isInitialized) {
            appContext = context.applicationContext
        }
    }

    private fun bluetoothAdapter(): BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    @SuppressLint("MissingPermission")
    fun isBluetoothEnabled(): Boolean =
        runCatching { bluetoothAdapter()?.isEnabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun bondedDevices(): List<BluetoothDevice> =
        runCatching { bluetoothAdapter()?.bondedDevices?.toList() ?: emptyList() }
            .getOrDefault(emptyList())

    /**
     * Mulai scan BLE. Mengembalikan fungsi untuk menghentikan scan.
     * Filter mengikuti requestDevice di PWA: service UUID printer atau prefix nama.
     */
    @SuppressLint("MissingPermission")
    fun startBleScan(onFound: (BluetoothDevice, String) -> Unit): () -> Unit {
        val adapter = bluetoothAdapter() ?: return {}
        if (!adapter.isEnabled) return {}
        val scanner = adapter.bluetoothLeScanner ?: return {}
        val seen = HashSet<String>()
        val mainHandler = Handler(Looper.getMainLooper())
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val name = runCatching { device.name }.getOrNull()
                    ?: result.scanRecord?.deviceName ?: ""
                val services = result.scanRecord?.serviceUuids?.map { it.uuid } ?: emptyList()
                val matchService = services.any { it in BT_SERVICE_UUIDS }
                val matchName = name.isNotEmpty() && (
                    BT_NAME_PREFIXES.any { name.startsWith(it, ignoreCase = true) } ||
                        name.contains("print", ignoreCase = true)
                    )
                if ((matchService || matchName) && seen.add(device.address)) {
                    mainHandler.post { onFound(device, name) }
                }
            }

            override fun onScanFailed(errorCode: Int) {
                // diamkan; UI menampilkan perangkat yang ditemukan sejauh ini
            }
        }
        val started = runCatching {
            scanner.startScan(
                null,
                ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build(),
                cb
            )
        }.isSuccess
        if (!started) return {}
        return { runCatching { scanner.stopScan(cb) } }
    }

    @SuppressLint("MissingPermission")
    suspend fun connectBle(device: BluetoothDevice): Result<String> = mutex.withLock {
        disconnectInternal()
        val deferred = CompletableDeferred<BluetoothGatt?>()
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        runCatching { gatt.discoverServices() }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        if (!deferred.isCompleted) deferred.complete(null)
                        if (bleGatt === gatt) {
                            bleGatt = null
                            bleChar = null
                            _state.value = PrinterState()
                        }
                        runCatching { gatt.close() }
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                var chosen: BluetoothGattCharacteristic? = null
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    for (uuid in BT_SERVICE_UUIDS) {
                        val svc = runCatching { gatt.getService(uuid) }.getOrNull() ?: continue
                        val c = runCatching {
                            svc.characteristics.firstOrNull { it.isWritableChar() }
                        }.getOrNull()
                        if (c != null) {
                            chosen = c
                            break
                        }
                    }
                    if (chosen == null) {
                        outer@ for (svc in gatt.services) {
                            for (c in svc.characteristics) {
                                if (c.isWritableChar()) {
                                    chosen = c
                                    break@outer
                                }
                            }
                        }
                    }
                }
                if (chosen != null) {
                    bleChar = chosen
                    if (!deferred.isCompleted) deferred.complete(gatt)
                } else {
                    if (!deferred.isCompleted) deferred.complete(null)
                    runCatching { gatt.disconnect() }
                    runCatching { gatt.close() }
                }
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                writeResult?.complete(status == BluetoothGatt.GATT_SUCCESS)
            }
        }
        val gatt = runCatching {
            device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
        }.getOrNull()
            ?: return@withLock Result.failure(Exception("Gagal memulai koneksi Bluetooth."))

        val connected = withTimeoutOrNull(15000) { deferred.await() }
        if (connected == null) {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
            bleGatt = null
            bleChar = null
            Result.failure(Exception("Characteristic printer tidak ditemukan."))
        } else {
            bleGatt = connected
            val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "BT Printer"
            _state.value = PrinterState(connected = true, type = "bt", name = name)
            Result.success(name)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connectSpp(device: BluetoothDevice): Result<String> {
        return mutex.withLock {
            disconnectInternal()
            withContext(Dispatchers.IO) {
                runCatching {
                    val adapter = bluetoothAdapter()
                    runCatching { adapter?.cancelDiscovery() }
                    val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                    socket.connect()
                    sppSocket = socket
                    val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                        ?: "Printer Bluetooth"
                    _state.value = PrinterState(connected = true, type = "spp", name = name)
                    name
                }.recoverCatching { e ->
                    runCatching { sppSocket?.close() }
                    sppSocket = null
                    throw Exception("Gagal terhubung ke printer: ${e.message ?: "tidak diketahui"}")
                }
            }
        }
    }

    fun usbPrinters(context: Context): List<UsbDevice> {
        val mgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        return runCatching {
            mgr.deviceList.values.filter { it.vendorId in USB_VENDORS }
        }.getOrDefault(emptyList())
    }

    fun hasUsbPermission(context: Context, device: UsbDevice): Boolean {
        val mgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return false
        return runCatching { mgr.hasPermission(device) }.getOrDefault(false)
    }

    suspend fun connectUsb(context: Context, device: UsbDevice): Result<String> = mutex.withLock {
        disconnectInternal()
        val mgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: return@withLock Result.failure(Exception("USB tidak didukung."))
        if (!mgr.hasPermission(device)) {
            return@withLock Result.failure(Exception("Izin perangkat USB belum diberikan."))
        }
        val conn = runCatching { mgr.openDevice(device) }.getOrNull()
            ?: return@withLock Result.failure(Exception("Tidak bisa membuka perangkat USB."))

        var foundInterface: UsbInterface? = null
        var foundEndpoint: UsbEndpoint? = null
        outer@ for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            for (j in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(j)
                if (ep.direction == UsbConstants.USB_DIR_OUT &&
                    ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK
                ) {
                    foundInterface = intf
                    foundEndpoint = ep
                    break@outer
                }
            }
        }
        if (foundInterface == null || foundEndpoint == null) {
            runCatching { conn.close() }
            return@withLock Result.failure(Exception("Endpoint USB tidak ditemukan."))
        }
        runCatching { conn.claimInterface(foundInterface, true) }
        runCatching { conn.bulkTransfer(foundEndpoint, byteArrayOf(0x1B, 0x40), 2, 1000) }

        usbDevice = device
        usbEndpoint = foundEndpoint
        usbConnection = conn
        val name = runCatching { device.productName }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: "USB Printer"
        _state.value = PrinterState(connected = true, type = "usb", name = name)
        Result.success(name)
    }

    fun disconnect() {
        disconnectInternal()
        _state.value = PrinterState()
    }

    private fun disconnectInternal() {
        runCatching { bleGatt?.disconnect() }
        runCatching { bleGatt?.close() }
        bleGatt = null
        bleChar = null
        runCatching { sppSocket?.close() }
        sppSocket = null
        runCatching { usbConnection?.close() }
        usbConnection = null
        usbEndpoint = null
        usbDevice = null
    }

    @SuppressLint("MissingPermission")
    private suspend fun writeBle(buf: ByteArray): Boolean {
        val gatt = bleGatt ?: return false
        val ch = bleChar ?: return false
        val hasNoResp = (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
        val hasWrite = (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
        val writeType = if (hasNoResp && !hasWrite) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT

        var offset = 0
        while (offset < buf.size) {
            val end = minOf(offset + CHUNK, buf.size)
            val chunk = buf.copyOfRange(offset, end)
            val d = CompletableDeferred<Boolean>()
            writeResult = d
            val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(ch, chunk, writeType) == 0 // BluetoothStatusCodes.SUCCESS == 0
            } else {
                @Suppress("DEPRECATION")
                run {
                    ch.writeType = writeType
                    ch.value = chunk
                    gatt.writeCharacteristic(ch)
                }
            }
            if (!started) {
                writeResult = null
                return false
            }
            val done = withTimeoutOrNull(1500) { d.await() } ?: false
            writeResult = null
            if (!done) return false
            offset = end
            delay(30)
        }
        return true
    }

    private suspend fun writeSpp(buf: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val socket = sppSocket ?: return@withContext false
        try {
            val out = socket.outputStream
            var offset = 0
            while (offset < buf.size) {
                val n = minOf(CHUNK, buf.size - offset)
                out.write(buf, offset, n)
                out.flush()
                offset += n
                delay(30)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun writeUsb(buf: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val conn = usbConnection ?: return@withContext false
        val ep = usbEndpoint ?: return@withContext false
        try {
            var offset = 0
            while (offset < buf.size) {
                val n = minOf(4096, buf.size - offset)
                val chunk = if (offset == 0 && n == buf.size) buf else buf.copyOfRange(offset, offset + n)
                val sent = conn.bulkTransfer(ep, chunk, chunk.size, 3000)
                if (sent < 0) return@withContext false
                offset += sent.coerceAtLeast(1)
                delay(20)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Cetak struk fisik ESC/POS langsung ke printer terhubung.
     * Tidak memakai PrintManager dan tidak jatuh ke Share PDF:
     * membagikan PDF adalah aksi terpisah (ReceiptPdf.sharePdf).
     */
    suspend fun printReceipt(
        context: Context,
        tx: Transaction,
        settings: StrukSettings,
        customerName: String,
        customerWA: String
    ): Result<Unit> = printBytes(EscPos.build(tx, customerName, customerWA, settings))

    /**
     * Cetak laporan penjualan ringkas ke printer thermal.
     * Laporan A4 berkop surat adalah jalur Share (ReportPdf.shareReportPdf).
     */
    suspend fun printReport(
        periodLabel: String,
        lines: List<MenuSalesSummary>,
        totalOmset: Long,
        totalNota: Int,
        settings: StrukSettings
    ): Result<Unit> = printBytes(
        EscPos.buildReport(periodLabel, lines, totalOmset, totalNota, settings)
    )

    private suspend fun printBytes(buf: ByteArray): Result<Unit> {
        val st = _state.value
        if (st.connected) {
            val ok = mutex.withLock {
                when (st.type) {
                    "bt" -> writeBle(buf)
                    "spp" -> writeSpp(buf)
                    "usb" -> writeUsb(buf)
                    else -> false
                }
            }
            if (ok) return Result.success(Unit)
            disconnectInternal()
            _state.value = PrinterState()
            return Result.failure(
                IllegalStateException("Printer gagal mencetak. Periksa koneksi printer, atau pakai tombol Share untuk PDF.")
            )
        }
        return Result.failure(
            IllegalStateException("Printer belum terhubung. Hubungkan di Pengaturan, atau pakai tombol Share untuk PDF.")
        )
    }
}

private fun BluetoothGattCharacteristic.isWritableChar(): Boolean =
    (properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
        BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0

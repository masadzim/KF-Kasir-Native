package id.thekebabfactory.kasir.ui

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import id.thekebabfactory.kasir.KasirViewModel
import id.thekebabfactory.kasir.data.StrukSettings
import id.thekebabfactory.kasir.print.PrinterManager
import id.thekebabfactory.kasir.ui.theme.KfBorder
import id.thekebabfactory.kasir.ui.theme.KfMuted
import id.thekebabfactory.kasir.ui.theme.KfMutedLight
import id.thekebabfactory.kasir.ui.theme.KfOrange
import id.thekebabfactory.kasir.ui.theme.KfOrangeSoft
import id.thekebabfactory.kasir.ui.theme.KfText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val MAX_LOGO_BYTES = 2 * 1024 * 1024

private fun encodeLogoDataUrl(context: Context, uri: Uri): Result<String> {
    return runCatching {
        val mime = context.contentResolver.getType(uri) ?: "image/png"
        if (!mime.startsWith("image/")) throw Exception("File harus berupa gambar (PNG/JPG).")
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_LOGO_BYTES) throw Exception("Ukuran logo maksimal 2MB.")
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: throw Exception("Tidak bisa membaca file logo.")
        "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}

private fun hasBluetoothPermissions(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}

private fun bluetoothPermissionArray(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

@Composable
private fun SectionTitle(icon: @Composable () -> Unit, text: String, subtitle: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        icon()
        Spacer(Modifier.width(7.dp))
        Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = KfText)
    }
    if (subtitle != null) {
        Spacer(Modifier.height(3.dp))
        Text(subtitle, fontSize = 12.sp, color = KfMuted)
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = KfText)
    Spacer(Modifier.height(6.dp))
}

@Composable
fun SettingsScreen(vm: KasirViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val printerState by PrinterManager.state.collectAsState()

    var logoMethod by remember { mutableStateOf("upload") }
    var logoData by remember { mutableStateOf(vm.strukSettings.logo) }
    var logoLabel by remember {
        mutableStateOf(if (vm.strukSettings.logo.isNotBlank()) "(logo tersimpan)" else "(Logo bawaan)")
    }
    var logoUrlText by remember {
        mutableStateOf(
            vm.strukSettings.logo.takeIf {
                it.startsWith("http://", true) || it.startsWith("https://", true)
            } ?: ""
        )
    }
    var logoBusy by remember { mutableStateOf(false) }
    var namaToko by remember { mutableStateOf(vm.strukSettings.namaToko) }
    var alamat by remember { mutableStateOf(vm.strukSettings.alamat) }
    var wa by remember { mutableStateOf(vm.strukSettings.wa) }
    var footer by remember { mutableStateOf(vm.strukSettings.footer.replace("\n", "\\n")) }
    var baseUrlInput by remember { mutableStateOf(vm.baseUrl) }
    var showPrinterDialog by remember { mutableStateOf(false) }

    val logoBitmap = rememberLogoBitmap(logoData)
    val mascot = rememberAssetImage("mas_aladin_bw.png")
    val wordmark = rememberAssetImage("logo_wordmark_bw.png")

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        logoBusy = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { encodeLogoDataUrl(context, uri) }
            logoBusy = false
            res.onSuccess {
                logoData = it
                logoLabel = "(baru diupload, belum disimpan)"
            }.onFailure {
                vm.showToast(it.message ?: "Gagal membaca logo.")
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WhiteCard(padding = 20.dp) {
            Column {
                SectionTitle(
                    icon = {
                        Icon(
                            Icons.Rounded.Receipt,
                            contentDescription = null,
                            tint = KfOrange,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    text = "Pengaturan Struk",
                    subtitle = "Informasi ini akan tercetak di setiap struk transaksi."
                )
                Spacer(Modifier.height(16.dp))

                FieldLabel("Logo Toko")
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF1F5F9))
                        .padding(3.dp)
                ) {
                    MethodTab("Upload File", logoMethod == "upload") {
                        logoMethod = "upload"
                    }
                    MethodTab("Link URL", logoMethod == "url") {
                        logoMethod = "url"
                    }
                }
                Spacer(Modifier.height(10.dp))

                if (logoMethod == "upload") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF8FAFC))
                            .border(2.dp, KfBorder, RoundedCornerShape(12.dp))
                            .clickable(enabled = !logoBusy) { logoPicker.launch("image/*") }
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (logoBusy) {
                            CircularProgressIndicator(
                                color = KfOrange,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("Mengupload...", fontSize = 12.sp, color = KfMuted)
                        } else {
                            Icon(
                                Icons.Rounded.CloudUpload,
                                contentDescription = null,
                                tint = KfMutedLight,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text("Klik untuk upload logo", fontSize = 13.sp, color = Color(0xFF475569))
                            Spacer(Modifier.height(2.dp))
                            Text("PNG/JPG, maks 2MB", fontSize = 11.5.sp, color = KfMutedLight)
                        }
                    }
                } else {
                    KfTextField(
                        value = logoUrlText,
                        onValueChange = { v ->
                            logoUrlText = v
                            logoData = v.trim()
                            logoLabel = if (logoData.isNotEmpty()) "(dari URL, belum disimpan)" else "(Logo bawaan)"
                        },
                        placeholder = "https://contoh.com/logo.png",
                        keyboardType = KeyboardType.Uri
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Logo yang sedang dipakai ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = KfMuted)
                    Text(logoLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = KfMutedLight)
                }
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF8FAFC))
                        .border(1.dp, KfBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (logoBitmap != null) {
                        Image(
                            bitmap = logoBitmap,
                            contentDescription = "Preview Logo",
                            modifier = Modifier
                                .heightIn(max = 90.dp)
                                .width(130.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        if (logoData.isNotBlank()) {
                            Text(
                                "Preview belum tersedia",
                                fontSize = 11.sp,
                                color = KfMutedLight,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        } else {
                            if (mascot != null) {
                                Image(
                                    bitmap = mascot,
                                    contentDescription = "Mas Aladin",
                                    modifier = Modifier.width(56.dp).height(59.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            if (wordmark != null) {
                                Image(
                                    bitmap = wordmark,
                                    contentDescription = "Logo The Kebab Factory",
                                    modifier = Modifier.width(130.dp).height(40.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                DividerLine()
                Spacer(Modifier.height(16.dp))

                FieldLabel("Nama Toko")
                KfTextField(
                    value = namaToko,
                    onValueChange = { namaToko = it },
                    placeholder = "THE KEBAB FACTORY"
                )
                Spacer(Modifier.height(12.dp))
                FieldLabel("Tagline / Alamat Singkat")
                KfTextField(
                    value = alamat,
                    onValueChange = { alamat = it },
                    placeholder = "A Grilled Passion - Ponorogo"
                )
                Spacer(Modifier.height(12.dp))
                FieldLabel("No. WhatsApp Toko")
                KfTextField(
                    value = wa,
                    onValueChange = { wa = it },
                    placeholder = "0813-5768-3151",
                    keyboardType = KeyboardType.Phone
                )
                Spacer(Modifier.height(12.dp))
                FieldLabel("Catatan Footer Struk")
                KfTextField(
                    value = footer,
                    onValueChange = { footer = it },
                    placeholder = "Terima kasih sudah memesan! #KebabFactoryPonorogo"
                )
                Spacer(Modifier.height(16.dp))
                ThreeDButton(
                    text = "Simpan Pengaturan Struk",
                    onClick = {
                        val finalLogo = logoData.ifEmpty { vm.strukSettings.logo }
                        vm.saveStrukSettings(
                            StrukSettings(
                                logo = finalLogo,
                                namaToko = namaToko,
                                alamat = alamat,
                                wa = wa,
                                website = vm.strukSettings.website,
                                footer = footer.replace("\\n", "\n")
                            )
                        )
                        logoData = finalLogo
                        logoLabel = if (finalLogo.isNotBlank()) "(logo tersimpan)" else "(Logo bawaan)"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    fontSize = 14.sp
                )

                Spacer(Modifier.height(20.dp))
                DividerLine()
                Spacer(Modifier.height(18.dp))

                SectionTitle(
                    icon = {
                        Icon(
                            Icons.Rounded.Print,
                            contentDescription = null,
                            tint = KfOrange,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    text = "Printer Thermal"
                )
                Spacer(Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, KfBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Print,
                            contentDescription = null,
                            tint = if (printerState.connected) KfOrange else KfMutedLight,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (printerState.connected) printerState.name else "Belum terhubung",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = KfText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (printerState.connected) {
                                    val via = when (printerState.type) {
                                        "bt" -> "Bluetooth LE"
                                        "spp" -> "Bluetooth Klasik"
                                        "usb" -> "USB"
                                        else -> "Printer"
                                    }
                                    "Terhubung ($via) · struk dicetak langsung ke printer"
                                } else {
                                    "Struk akan dicetak via dialog print HP"
                                },
                                fontSize = 11.5.sp,
                                color = KfMuted
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThreeDButton(
                        text = "Hubungkan Printer",
                        onClick = { showPrinterDialog = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        fontSize = 13.5.sp,
                        icon = {
                            Icon(
                                Icons.Rounded.Bluetooth,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    if (printerState.connected) {
                        ThreeDButton(
                            text = "Putuskan",
                            onClick = {
                                PrinterManager.disconnect()
                                vm.showToast("Printer diputuskan")
                            },
                            style = White3D.copy(radius = 14.dp, depth = 3.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                DividerLine()
                Spacer(Modifier.height(18.dp))

                SectionTitle(
                    icon = {
                        Icon(
                            Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            tint = KfOrange,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    text = "Server",
                    subtitle = "Alamat server API & halaman login PWA."
                )
                Spacer(Modifier.height(12.dp))
                KfTextField(
                    value = baseUrlInput,
                    onValueChange = { baseUrlInput = it },
                    placeholder = "https://www.thekebabfactory.biz.id",
                    keyboardType = KeyboardType.Uri
                )
                Spacer(Modifier.height(12.dp))
                ThreeDButton(
                    text = "Simpan URL Server",
                    onClick = {
                        if (vm.saveBaseUrl(baseUrlInput)) {
                            baseUrlInput = vm.baseUrl
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    style = White3D.copy(radius = 14.dp, depth = 3.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    fontSize = 13.5.sp
                )
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    if (showPrinterDialog) {
        PrinterDialog(vm) { showPrinterDialog = false }
    }
}

@Composable
private fun MethodTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) KfOrange else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else Color(0xFF334155)
        )
    }
}

@Composable
private fun PrinterDialog(vm: KasirViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("ble") } // ble | classic | usb
    var connecting by remember { mutableStateOf<String?>(null) }

    fun connectBle(device: BluetoothDevice, label: String) {
        if (connecting != null) return
        connecting = label
        scope.launch {
            val res = PrinterManager.connectBle(device)
            connecting = null
            res.onSuccess {
                vm.showToast("Terhubung ke $it")
                onDismiss()
            }.onFailure {
                vm.showToast(it.message ?: "Gagal terhubung ke printer")
            }
        }
    }

    fun connectSpp(device: BluetoothDevice, label: String) {
        if (connecting != null) return
        connecting = label
        scope.launch {
            val res = PrinterManager.connectSpp(device)
            connecting = null
            res.onSuccess {
                vm.showToast("Terhubung ke $it")
                onDismiss()
            }.onFailure {
                vm.showToast(it.message ?: "Gagal terhubung ke printer")
            }
        }
    }

    fun connectUsb(device: UsbDevice) {
        if (connecting != null) return
        val label = runCatching { device.productName }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: "USB ${String.format("%04x:%04x", device.vendorId, device.productId)}"
        connecting = label
        scope.launch {
            val res = PrinterManager.connectUsb(context, device)
            connecting = null
            res.onSuccess {
                vm.showToast("Terhubung ke $it")
                onDismiss()
            }.onFailure {
                vm.showToast(it.message ?: "Gagal terhubung ke printer USB")
            }
        }
    }

    val found = remember { mutableStateListOf<Pair<BluetoothDevice, String>>() }
    var scanning by remember { mutableStateOf(false) }
    var stopScan by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingUsb by remember { mutableStateOf<UsbDevice?>(null) }

    val usbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val dev = pendingUsb
        pendingUsb = null
        if (res.resultCode == Activity.RESULT_OK && dev != null) {
            connectUsb(dev)
        } else {
            vm.showToast("Izin USB ditolak.")
        }
    }

    var afterPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.all { it }
        if (granted) {
            afterPermissionAction?.invoke()
        } else {
            vm.showToast("Izin Bluetooth diperlukan untuk mencari printer.")
        }
        afterPermissionAction = null
    }

    fun ensureBluetoothPermission(action: () -> Unit) {
        if (hasBluetoothPermissions(context)) {
            action()
        } else {
            afterPermissionAction = action
            permLauncher.launch(bluetoothPermissionArray())
        }
    }

    fun startScan() {
        if (!PrinterManager.isBluetoothEnabled()) {
            vm.showToast("Bluetooth belum aktif. Nyalakan Bluetooth terlebih dahulu.")
            return
        }
        found.clear()
        stopScan?.invoke()
        scanning = true
        stopScan = PrinterManager.startBleScan { device, name ->
            if (found.none { it.first.address == device.address }) {
                found.add(device to name.ifBlank { device.address })
            }
        }
        scope.launch {
            delay(12000)
            if (scanning) {
                stopScan?.invoke()
                stopScan = null
                scanning = false
            }
        }
    }

    fun stopScanning() {
        stopScan?.invoke()
        stopScan = null
        scanning = false
    }

    DisposableEffect(Unit) {
        onDispose {
            stopScan?.invoke()
            stopScan = null
        }
    }

    LaunchedEffect(tab) {
        if (tab == "ble" && !scanning) {
            ensureBluetoothPermission { startScan() }
        }
    }

    Dialog(
        onDismissRequest = { if (connecting == null) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hubungkan Printer", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = KfText)
                    Text(
                        "Tutup",
                        color = KfMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = connecting == null) { onDismiss() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF1F5F9))
                        .padding(3.dp)
                ) {
                    MethodTab("Bluetooth", tab == "ble") {
                        stopScanning(); tab = "ble"
                    }
                    MethodTab("Klasik", tab == "classic") {
                        stopScanning(); tab = "classic"
                    }
                    MethodTab("USB", tab == "usb") {
                        stopScanning(); tab = "usb"
                    }
                }
                Spacer(Modifier.height(14.dp))

                if (connecting != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(KfOrangeSoft)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = KfOrange,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Menghubungkan ke ${connecting}...",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KfText
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                Box(modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                    when (tab) {
                        "ble" -> Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                "Pilih printer thermal BLE yang terdeteksi (RPP, XP-, MTP, Printer, POS, dll).",
                                fontSize = 12.sp,
                                color = KfMuted,
                                lineHeight = 18.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ThreeDButton(
                                    text = "Scan Ulang",
                                    onClick = {
                                        ensureBluetoothPermission {
                                            startScan()
                                        }
                                    },
                                    style = White3D.copy(radius = 11.dp, depth = 2.5.dp),
                                    fontSize = 12.5.sp,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    enabled = connecting == null
                                )
                                if (scanning) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 4.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = KfOrange,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Memindai...", fontSize = 12.5.sp, color = KfMuted)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            if (found.isEmpty()) {
                                Text(
                                    if (scanning) "Mencari printer di sekitar..." else "Belum ada printer ditemukan. Pastikan printer menyala lalu tekan Scan Ulang.",
                                    fontSize = 12.5.sp,
                                    color = KfMutedLight,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for ((device, name) in found) {
                                        DeviceRow(
                                            title = name,
                                            subtitle = device.address,
                                            enabled = connecting == null,
                                            onClick = { connectBle(device, name) }
                                        )
                                    }
                                }
                            }
                        }

                        "classic" -> {
                            val paired = remember(tab) {
                                if (hasBluetoothPermissions(context)) PrinterManager.bondedDevices()
                                else emptyList()
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    "Pilih printer Bluetooth klasik (SPP) yang sudah dipasangkan (pair) di pengaturan Bluetooth HP.",
                                    fontSize = 12.sp,
                                    color = KfMuted,
                                    lineHeight = 18.sp
                                )
                                Spacer(Modifier.height(10.dp))
                                if (paired.isEmpty()) {
                                    Text(
                                        "Belum ada perangkat Bluetooth yang dipasangkan di HP ini.",
                                        fontSize = 12.5.sp,
                                        color = KfMutedLight,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (dev in paired) {
                                            val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() }
                                                ?: dev.address
                                            DeviceRow(
                                                title = name,
                                                subtitle = dev.address,
                                                enabled = connecting == null,
                                                onClick = {
                                                    ensureBluetoothPermission {
                                                        connectSpp(dev, name)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                ThreeDButton(
                                    text = "Minta Izin Bluetooth",
                                    onClick = {
                                        permLauncher.launch(bluetoothPermissionArray())
                                    },
                                    style = White3D.copy(radius = 11.dp, depth = 2.5.dp),
                                    fontSize = 12.5.sp,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }

                        else -> {
                            val usbDevices = remember(tab) { PrinterManager.usbPrinters(context) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    "Pilih printer thermal USB yang terhubung via OTG.",
                                    fontSize = 12.sp,
                                    color = KfMuted,
                                    lineHeight = 18.sp
                                )
                                Spacer(Modifier.height(10.dp))
                                if (usbDevices.isEmpty()) {
                                    Text(
                                        "Tidak ada printer USB terdeteksi. Cek kabel OTG lalu buka dialog ini lagi.",
                                        fontSize = 12.5.sp,
                                        color = KfMutedLight,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (dev in usbDevices) {
                                            val label = runCatching { dev.productName }.getOrNull()
                                                ?.takeIf { it.isNotBlank() }
                                                ?: "USB Printer"
                                            DeviceRow(
                                                title = label,
                                                subtitle = String.format(
                                                    "VID %04X · PID %04X",
                                                    dev.vendorId, dev.productId
                                                ),
                                                enabled = connecting == null,
                                                onClick = {
                                                    if (PrinterManager.hasUsbPermission(context, dev)) {
                                                        connectUsb(dev)
                                                    } else {
                                                        pendingUsb = dev
                                                        runCatching {
                                                            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                                                                    PendingIntent.FLAG_MUTABLE else 0
                                                            val pi = PendingIntent.getBroadcast(
                                                                context,
                                                                0,
                                                                Intent("id.thekebabfactory.kasir.USB_PERMISSION")
                                                                    .setPackage(context.packageName),
                                                                flags
                                                            )
                                                            usbLauncher.launch(
                                                                IntentSenderRequest.Builder(pi.intentSender).build()
                                                            )
                                                        }.onFailure {
                                                            pendingUsb = null
                                                            vm.showToast("Tidak bisa meminta izin USB.")
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, KfBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = KfText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(subtitle, fontSize = 11.sp, color = KfMuted)
            }
            Text(
                "Hubungkan",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = KfOrange,
                textAlign = TextAlign.End
            )
        }
    }
}

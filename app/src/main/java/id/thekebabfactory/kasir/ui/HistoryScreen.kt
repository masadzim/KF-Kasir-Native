package id.thekebabfactory.kasir.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.thekebabfactory.kasir.KasirViewModel
import id.thekebabfactory.kasir.data.TimeFilter
import id.thekebabfactory.kasir.data.PaymentMethodLabel
import id.thekebabfactory.kasir.data.Transaction
import id.thekebabfactory.kasir.ui.theme.KfBorder
import id.thekebabfactory.kasir.ui.theme.KfMuted
import id.thekebabfactory.kasir.ui.theme.KfOrange
import id.thekebabfactory.kasir.ui.theme.KfRed
import id.thekebabfactory.kasir.ui.theme.KfText
import id.thekebabfactory.kasir.util.aggregateMenuSales
import id.thekebabfactory.kasir.util.endOfDayMillis
import id.thekebabfactory.kasir.util.fmtR
import id.thekebabfactory.kasir.util.formatDate
import id.thekebabfactory.kasir.util.startOfDayMillis
import id.thekebabfactory.kasir.util.todayStart
import java.util.Calendar

/** Ambil awal hari lokal dari millis UTC hasil DatePicker Material3. */
private fun utcPickerToLocalDayStart(utcMillis: Long): Long {
    val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    cal.timeInMillis = utcMillis
    return startOfDayMillis(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    )
}

private fun localDayStartToUtcPicker(localStart: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = localStart
    val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utc.clear()
    utc.set(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH),
        0, 0, 0
    )
    return utc.timeInMillis
}

@Composable
private fun FilterDropdown(
    activeFilter: TimeFilter,
    onSelect: (TimeFilter) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White)
                .border(1.dp, KfBorder, RoundedCornerShape(10.dp))
                .clickable { expanded = true }
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                activeFilter.label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = KfText
            )
            Icon(
                Icons.Rounded.ArrowDropDown,
                contentDescription = "Pilih filter",
                tint = KfMuted,
                modifier = Modifier.size(22.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            for (f in TimeFilter.values()) {
                DropdownMenuItem(
                    text = {
                        Text(
                            f.label,
                            fontSize = 13.5.sp,
                            fontWeight = if (f == activeFilter) FontWeight.Bold else FontWeight.Normal,
                            color = if (f == activeFilter) KfOrange else KfText
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(f)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSection(
    vm: KasirViewModel,
    title: String
) {
    var pickerTarget by remember { mutableStateOf<String?>(null) } // "from" | "to"

    val from = vm.customFromMillis
    val to = vm.customToMillis

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = KfText)
            FilterDropdown(vm.activeFilter) { picked ->
                if (picked == TimeFilter.CUSTOM) {
                    if (from == null) pickerTarget = "from" else vm.setCustomRange(from, to)
                } else {
                    vm.setFilter(picked)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when {
                    vm.historyLoading -> "Memuat data server..."
                    vm.historyError != null -> vm.historyError!!
                    vm.historyLastSync.isNotEmpty() -> "Data server + lokal · sync ${vm.historyLastSync}"
                    else -> "Data server + lokal"
                },
                fontSize = 11.5.sp,
                color = if (vm.historyError != null) KfRed else KfMuted,
                modifier = Modifier.weight(1f)
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFFF1F5F9))
                    .clickable(enabled = !vm.historyLoading) { vm.fetchServerHistory() }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Refresh riwayat server",
                    tint = KfOrange,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Refresh", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = KfText)
            }
        }

        if (vm.activeFilter == TimeFilter.CUSTOM) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DateChip(
                    label = "Dari",
                    value = from?.let { formatDate(it) },
                    modifier = Modifier.weight(1f)
                ) { pickerTarget = "from" }
                DateChip(
                    label = "Sampai",
                    value = to?.let { formatDate(it) },
                    modifier = Modifier.weight(1f)
                ) { pickerTarget = "to" }
            }
            Spacer(Modifier.height(12.dp))
        } else {
            Spacer(Modifier.height(14.dp))
        }

    }

    pickerTarget?.let { target ->
        val initial = when (target) {
            "from" -> from?.let { localDayStartToUtcPicker(it) }
            else -> to?.let { localDayStartToUtcPicker(it) }
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { pickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    val picked = state.selectedDateMillis
                    if (picked != null) {
                        if (target == "from") {
                            vm.setCustomRange(
                                utcPickerToLocalDayStart(picked),
                                to ?: endOfDayMillis(
                                    Calendar.getInstance().get(Calendar.YEAR),
                                    Calendar.getInstance().get(Calendar.MONTH),
                                    Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
                                )
                            )
                        } else {
                            val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
                            cal.timeInMillis = picked
                            vm.setCustomRange(
                                from ?: startOfDayMillis(
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ),
                                endOfDayMillis(
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                )
                            )
                        }
                    }
                    pickerTarget = null
                }) {
                    Text("OK", color = KfOrange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pickerTarget = null }) {
                    Text("Batal", color = KfMuted)
                }
            },
            colors = androidx.compose.material3.DatePickerDefaults.colors(
                containerColor = Color.White
            )
        ) {
            DatePicker(
                state = state,
                colors = androidx.compose.material3.DatePickerDefaults.colors(
                    containerColor = Color.White
                )
            )
        }
    }
}

@Composable
private fun DateChip(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(modifier = modifier) {
        Text(label, fontSize = 11.sp, color = KfMuted, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White)
                .border(1.dp, KfBorder, RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 9.dp)
        ) {
            Text(
                value ?: "Pilih tanggal",
                fontSize = 13.sp,
                color = if (value != null) KfText else KfMuted,
                fontWeight = if (value != null) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: KasirViewModel, modifier: Modifier = Modifier) {
    LaunchedEffect(vm.session?.sessionToken) { vm.fetchServerHistory() }
    var pendingDelete by remember { mutableStateOf<Transaction?>(null) }
    var previewTx by remember { mutableStateOf<Transaction?>(null) }
    var credTx by remember { mutableStateOf<Transaction?>(null) }
    var adminUser by remember { mutableStateOf("") }
    var adminPass by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        WhiteCard(padding = 20.dp) {
            Column {
                FilterSection(vm, "Riwayat Transaksi")

                val filtered = vm.filteredTransactions()

                val belumMasuk = vm.trxBelumMasukServer()
                if (belumMasuk.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    val label = if (vm.recoveryRunning) "Mengirim... jangan tutup halaman"
                    else "Kirim Ulang Trx Belum Masuk Server (${belumMasuk.size})"
                    ThreeDButton(
                        text = label,
                        onClick = { vm.requestRecovery() },
                        modifier = Modifier.fillMaxWidth(),
                        style = ThreeDStyle(
                            top = Color(0xFFC2630F),
                            bottom = Color(0xFFB45309),
                            base = Color(0xFF7C3A06)
                        ),
                        enabled = !vm.recoveryRunning,
                        contentPadding = PaddingValues(vertical = 13.dp),
                        fontSize = 13.5.sp
                    )
                    Spacer(Modifier.height(14.dp))
                }

                if (filtered.isEmpty()) {
                    EmptyState("Belum ada transaksi")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        for (tx in filtered) {
                            HistoryCard(
                                tx = tx,
                                onClick = { previewTx = tx },
                                onPrint = { vm.reprint(tx) },
                                onShare = { vm.shareReceipt(tx) },
                                onDelete = { pendingDelete = tx }
                            )
                        }
                    }
                }
            }
        }
    }

    previewTx?.let { tx ->
        ReceiptPreviewDialog(
            vm = vm,
            tx = tx,
            onDismiss = { previewTx = null },
            onPrint = { vm.reprint(tx) },
            onShare = { vm.shareReceipt(tx) }
        )
    }

    pendingDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("Hapus Transaksi", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = KfText)
            },
            text = {
                Text(
                    "Hapus transaksi ${tx.orderId}? Tindakan ini butuh izin admin.",
                    fontSize = 14.sp,
                    color = Color(0xFF334155)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    if (vm.session?.role == "admin") {
                        vm.deleteTransaction(tx, "", "")
                    } else {
                        adminUser = ""
                        adminPass = ""
                        credTx = tx
                    }
                }) {
                    Text("Hapus", color = KfRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Batal", color = KfMuted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    credTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { credTx = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("Izin Admin", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = KfText)
            },
            text = {
                Column {
                    Text(
                        "Izin admin diperlukan untuk menghapus ${tx.orderId}.",
                        fontSize = 13.sp,
                        color = KfMuted
                    )
                    Spacer(Modifier.height(12.dp))
                    KfTextField(
                        value = adminUser,
                        onValueChange = { adminUser = it },
                        label = "Username admin",
                        placeholder = "Username admin"
                    )
                    Spacer(Modifier.height(9.dp))
                    KfTextField(
                        value = adminPass,
                        onValueChange = { adminPass = it },
                        label = "Password admin",
                        placeholder = "Password admin",
                        keyboardType = KeyboardType.Password,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val u = adminUser.trim()
                    val p = adminPass
                    if (u.isEmpty() || p.isEmpty()) {
                        vm.showToast("Username dan password admin wajib diisi.")
                        return@TextButton
                    }
                    vm.deleteTransaction(tx, u, p)
                    credTx = null
                }) {
                    Text("Verifikasi", color = KfOrange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { credTx = null }) {
                    Text("Batal", color = KfMuted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun HistoryCard(
    tx: Transaction,
    onClick: () -> Unit,
    onPrint: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, KfBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tx.orderId,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = KfText,
                    modifier = Modifier.weight(1f)
                )
                Text(" - ", fontSize = 13.sp, color = KfMuted)
                Text(
                    fmtR(tx.total),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp,
                    color = KfText
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${tx.date} ${tx.time}", fontSize = 11.5.sp, color = KfMuted)
                Spacer(Modifier.width(8.dp))
                val badgeText = when {
                    tx.status.equals("Batal", ignoreCase = true) -> "Batal"
                    tx.synced -> listOf("Server", tx.sumber).filter { it.isNotBlank() }.joinToString(" · ")
                    else -> "Belum masuk server"
                }
                val badgeBg = when {
                    tx.status.equals("Batal", ignoreCase = true) -> Color(0xFFFEE2E2)
                    tx.synced -> Color(0xFFDCFCE7)
                    else -> Color(0xFFFEF3C7)
                }
                val badgeFg = when {
                    tx.status.equals("Batal", ignoreCase = true) -> KfRed
                    tx.synced -> Color(0xFF15803D)
                    else -> Color(0xFFB45309)
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(badgeBg)
                        .padding(horizontal = 7.dp, vertical = 1.dp)
                ) {
                    Text(badgeText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = badgeFg)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Ketuk kartu untuk preview struk",
                fontSize = 10.5.sp,
                color = KfMuted
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThreeDButton(
                    text = "Cetak",
                    onClick = onPrint,
                    style = Orange3D.copy(radius = 10.dp, depth = 2.5.dp),
                    fontSize = 12.sp,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                    icon = {
                        Icon(
                            Icons.Rounded.Print,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
                ThreeDButton(
                    text = "Share",
                    onClick = onShare,
                    style = Orange3D.copy(radius = 10.dp, depth = 2.5.dp),
                    fontSize = 12.sp,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                    icon = {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Bagikan struk PDF",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
                if (!tx.synced) ThreeDButton(
                    text = "Hapus",
                    onClick = onDelete,
                    style = Red3D.copy(radius = 10.dp, depth = 2.5.dp),
                    fontSize = 12.sp,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                    icon = {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun ReportsScreen(vm: KasirViewModel, modifier: Modifier = Modifier) {
    LaunchedEffect(vm.session?.sessionToken) { vm.fetchServerHistory() }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        WhiteCard(padding = 20.dp) {
            Column {
                FilterSection(vm, "Ringkasan")
                val filtered = vm.reportTransactions()
                val total = filtered.sumOf { it.total }
                val lines = aggregateMenuSales(filtered)
                val totalPcs = lines.sumOf { it.qty }
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, KfBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "Total Omset: ${fmtR(total)}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            color = KfText
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Total Nota: ${filtered.size} · Terjual: $totalPcs pcs",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = KfMuted
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThreeDButton(
                        text = "Cetak",
                        onClick = { vm.printReport() },
                        style = Orange3D.copy(radius = 10.dp, depth = 2.5.dp),
                        fontSize = 12.sp,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                        icon = {
                            Icon(
                                Icons.Rounded.Print,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    )
                    ThreeDButton(
                        text = "Share",
                        onClick = { vm.shareReport() },
                        style = Orange3D.copy(radius = 10.dp, depth = 2.5.dp),
                        fontSize = 12.sp,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                        icon = {
                            Icon(
                                Icons.Rounded.Share,
                                contentDescription = "Bagikan laporan PDF A4",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Cetak: laporan ringkas ke printer thermal · Share: laporan PDF A4 berkop surat",
                    fontSize = 10.5.sp,
                    color = KfMuted
                )

                Spacer(Modifier.height(18.dp))
                Text(
                    "Rincian Terjual per Menu",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = KfText
                )
                Spacer(Modifier.height(10.dp))
                if (lines.isEmpty()) {
                    EmptyState("Belum ada penjualan pada periode ini")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (line in lines) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, KfBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            line.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = KfText
                                        )
                                        Text(
                                            "${line.qty} pcs terjual",
                                            fontSize = 11.5.sp,
                                            color = KfMuted
                                        )
                                    }
                                    Text(
                                        fmtR(line.revenue),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.5.sp,
                                        color = KfText
                                    )
                                }
                            }
                        }
                    }

                    val byPay = filtered.groupBy { PaymentMethodLabel(it.payMethod) }
                    if (byPay.isNotEmpty()) {
                        Spacer(Modifier.height(18.dp))
                        Text(
                            "Rincian Pembayaran",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = KfText
                        )
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((label, list) in byPay.entries.sortedByDescending {
                                it.value.sumOf { tx -> tx.total }
                            }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "$label (${list.size} nota)",
                                        fontSize = 13.sp,
                                        color = KfText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        fmtR(list.sumOf { it.total }),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = KfText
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

/** Preview struk 58mm dari kartu Riwayat; Cetak/Share sama seperti tombol di kartu. */
@Composable
private fun ReceiptPreviewDialog(
    vm: KasirViewModel,
    tx: Transaction,
    onDismiss: () -> Unit,
    onPrint: () -> Unit,
    onShare: () -> Unit
) {
    val s = vm.strukSettings
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Preview Struk",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = KfText,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Tutup preview struk",
                        tint = KfMuted
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFFFBEB))
                    .border(1.dp, KfBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    s.namaToko,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = KfText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    s.alamat,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    color = KfMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "${s.website.ifEmpty { "thekebabfactory.biz.id" }} · WA: ${s.wa}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    color = KfMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                DividerLine()
                Spacer(Modifier.height(8.dp))
                PreviewRow("No", tx.orderId)
                PreviewRow("Tanggal", "${tx.date} ${tx.time}")
                if (tx.customerName.isNotEmpty()) PreviewRow("Nama", tx.customerName)
                if (tx.customerWA.isNotEmpty()) PreviewRow("WA", tx.customerWA)
                PreviewRow("Bayar", PaymentMethodLabel(tx.payMethod))
                if (tx.status.isNotEmpty()) PreviewRow("Status", tx.status)
                Spacer(Modifier.height(8.dp))
                DividerLine()
                Spacer(Modifier.height(8.dp))
                if (tx.items.isEmpty()) {
                    Text(
                        "Detail item tidak tersedia untuk transaksi ini.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = KfMuted
                    )
                } else {
                    for (item in tx.items) {
                        Text(
                            item.name,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = KfText
                        )
                        if (item.daging.isNotEmpty() && item.daging != "Online" && item.daging != "-") {
                            Text(
                                "  ${item.daging}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = KfMuted
                            )
                        }
                        if (item.note.isNotEmpty()) {
                            Text(
                                "  Ket: ${item.note}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = KfMuted
                            )
                        }
                        PreviewRow(
                            "${item.qty} x ${fmtR(item.price)}",
                            fmtR(item.price * item.qty)
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
                Spacer(Modifier.height(4.dp))
                DividerLine()
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "TOTAL",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = KfText,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        fmtR(tx.total),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = KfText
                    )
                }
                Spacer(Modifier.height(10.dp))
                DividerLine()
                Spacer(Modifier.height(8.dp))
                for (line in s.footer.replace("\\n", "\n").split("\n")) {
                    Text(
                        line,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = KfMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThreeDButton(
                    text = "Cetak",
                    onClick = onPrint,
                    style = Orange3D.copy(radius = 10.dp, depth = 2.5.dp),
                    fontSize = 12.sp,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                    icon = {
                        Icon(
                            Icons.Rounded.Print,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
                ThreeDButton(
                    text = "Share",
                    onClick = onShare,
                    style = Orange3D.copy(radius = 10.dp, depth = 2.5.dp),
                    fontSize = 12.sp,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                    icon = {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Bagikan struk PDF",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
            }
        }
    )
}

@Composable
private fun PreviewRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            color = KfMuted,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            color = KfText
        )
    }
}

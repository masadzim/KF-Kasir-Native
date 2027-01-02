package id.thekebabfactory.kasir.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.thekebabfactory.kasir.KasirViewModel
import id.thekebabfactory.kasir.data.PaymentMethodLabel
import id.thekebabfactory.kasir.data.roleLabel
import id.thekebabfactory.kasir.ui.theme.KfBorder
import id.thekebabfactory.kasir.ui.theme.KfGreen
import id.thekebabfactory.kasir.ui.theme.KfMuted
import id.thekebabfactory.kasir.ui.theme.KfOrange
import id.thekebabfactory.kasir.ui.theme.KfRed
import id.thekebabfactory.kasir.ui.theme.KfText
import id.thekebabfactory.kasir.util.fmtR

/**
 * Tutup Shift tahap aman: ringkasan transaksi hari ini, hitung uang fisik
 * vs kas tunai menurut sistem, selisih dicatat lokal di perangkat.
 * Database tidak diubah; pengiriman audit ke server menyusul.
 */
@Composable
fun ShiftScreen(vm: KasirViewModel, modifier: Modifier = Modifier) {
    LaunchedEffect(vm.session?.sessionToken) { vm.fetchServerHistory() }
    val session = vm.session
    val list = vm.todayShiftTransactions()
    val totalOmset = list.sumOf { it.total }
    val cashExpected = list.filter { it.payMethod == "cash" }.sumOf { it.total }
    val byPay = list.groupBy { PaymentMethodLabel(it.payMethod) }

    var cashInput by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var confirmClose by remember { mutableStateOf(false) }
    val cashCounted = cashInput.filter { it.isDigit() }.toLongOrNull()
    val difference = cashCounted?.minus(cashExpected)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        WhiteCard(padding = 20.dp) {
            Column {
                Text(
                    "Tutup Shift",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = KfText
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    listOfNotNull(
                        session?.nama?.takeIf { it.isNotBlank() }
                            ?: session?.username?.takeIf { it.isNotBlank() },
                        session?.roleLabel,
                        "Cabang ${vm.cabangLabel.ifBlank { session?.idCabang?.takeIf { it.isNotBlank() } ?: "Bajang" }}"
                    ).joinToString(" · "),
                    fontSize = 12.sp,
                    color = KfMuted
                )
                Spacer(Modifier.height(14.dp))
                ShiftRow("Total nota hari ini", "${list.size} nota")
                ShiftRow("Total omset hari ini", fmtR(totalOmset), bold = true)
                for ((label, txs) in byPay.entries.sortedByDescending {
                    it.value.sumOf { tx -> tx.total }
                }) {
                    ShiftRow("$label (${txs.size} nota)", fmtR(txs.sumOf { it.total }))
                }
                Spacer(Modifier.height(8.dp))
                DividerLine()
                Spacer(Modifier.height(8.dp))
                ShiftRow("Kas tunai menurut sistem", fmtR(cashExpected), bold = true)
                Spacer(Modifier.height(14.dp))
                KfTextField(
                    value = cashInput,
                    onValueChange = { cashInput = it.filter { c -> c.isDigit() } },
                    label = "Uang fisik di laci (Rp)",
                    placeholder = "Contoh: 150000",
                    keyboardType = KeyboardType.Number
                )
                if (difference != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when {
                            difference == 0L -> "Selisih: pas, tidak ada selisih."
                            difference > 0L -> "Selisih: lebih ${fmtR(difference)} dari sistem."
                            else -> "Selisih: kurang ${fmtR(-difference)} dari sistem."
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (difference == 0L) KfGreen else KfRed
                    )
                }
                Spacer(Modifier.height(10.dp))
                KfTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = "Catatan (opsional)",
                    placeholder = "Mis. uang receh belum dihitung"
                )
                Spacer(Modifier.height(16.dp))
                ThreeDButton(
                    text = "Tutup Shift",
                    onClick = {
                        if (cashCounted == null) {
                            vm.showToast("Isi dulu uang fisik di laci.")
                        } else {
                            confirmClose = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Catatan tutup shift tersimpan di perangkat ini. " +
                        "Pengiriman audit ke server menyusul setelah akun kasir aktif.",
                    fontSize = 11.sp,
                    color = KfMuted
                )
            }
        }

        if (vm.shiftCloses.isNotEmpty()) {
            WhiteCard(padding = 20.dp) {
                Column {
                    Text(
                        "Riwayat Tutup Shift di Perangkat",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = KfText
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (record in vm.shiftCloses.take(10)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, KfBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            record.closedAt,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = KfText,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            fmtR(record.totalOmset),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            color = KfText
                                        )
                                    }
                                    Text(
                                        "${record.kasirName} · ${record.role} · Cabang ${record.cabang} · " +
                                            "${record.totalNota} nota",
                                        fontSize = 11.5.sp,
                                        color = KfMuted
                                    )
                                    Text(
                                        "Kas sistem ${fmtR(record.cashExpected)} · fisik " +
                                            "${fmtR(record.cashCounted)} · selisih " +
                                            (if (record.difference < 0) "-${fmtR(-record.difference)}"
                                            else fmtR(record.difference)),
                                        fontSize = 11.5.sp,
                                        color = if (record.difference == 0L) KfMuted else KfRed
                                    )
                                    if (record.note.isNotBlank()) {
                                        Text(
                                            "Catatan: ${record.note}",
                                            fontSize = 11.5.sp,
                                            color = KfMuted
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

    if (confirmClose && cashCounted != null) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    "Tutup shift sekarang?",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = KfText
                )
            },
            text = {
                Text(
                    "Omset hari ini ${fmtR(totalOmset)} (${list.size} nota). " +
                        "Kas tunai sistem ${fmtR(cashExpected)}, uang fisik ${fmtR(cashCounted)}, " +
                        "selisih ${if ((difference ?: 0L) < 0) "-${fmtR(-(difference ?: 0L))}" else fmtR(difference ?: 0L)}.\n\n" +
                        "Setelah ditutup, aplikasi keluar agar shift berikutnya login ulang.",
                    fontSize = 13.5.sp,
                    color = Color(0xFF334155)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClose = false
                    vm.closeShift(cashCounted, note, logoutAfter = true)
                }) {
                    Text("Tutup & Keluar", color = KfOrange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClose = false }) {
                    Text("Batal", color = KfMuted, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun ShiftRow(label: String, value: String, bold: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            fontSize = 13.sp,
            color = KfMuted,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            fontSize = 13.sp,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = KfText
        )
    }
}

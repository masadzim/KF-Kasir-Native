package id.thekebabfactory.kasir.ui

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.thekebabfactory.kasir.KasirViewModel
import id.thekebabfactory.kasir.data.CartItem
import id.thekebabfactory.kasir.ui.theme.KfBorder
import id.thekebabfactory.kasir.ui.theme.KfMuted
import id.thekebabfactory.kasir.ui.theme.KfOrange
import id.thekebabfactory.kasir.ui.theme.KfOrangeSoft
import id.thekebabfactory.kasir.ui.theme.KfText
import id.thekebabfactory.kasir.util.fmtR
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileCartSheet(vm: KasirViewModel, onDismiss: () -> Unit, onCheckout: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(KfBorder)
                )
            }
        }
    ) {
        CartContent(
            vm = vm,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.78f),
            title = "Keranjang Pesanan",
            onClose = onDismiss,
            onCheckout = onCheckout
        )
    }
}

@Composable
fun CartContent(
    vm: KasirViewModel,
    modifier: Modifier = Modifier,
    title: String = "Pesanan",
    onClose: (() -> Unit)? = null,
    onCheckout: () -> Unit
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                title,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                color = KfText,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ThreeDButton(
                    text = "Reset",
                    onClick = { vm.clearCart() },
                    style = Red3D.copy(radius = 10.dp, depth = 2.5.dp),
                    fontSize = 11.sp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                    icon = {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                )
                if (onClose != null) {
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = KfMuted)
                    }
                }
            }
        }
        DividerLine()
        if (vm.cart.isEmpty()) {
            EmptyState("Keranjang kosong", Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(vm.cart) { idx, item ->
                    CartItemRow(
                        item = item,
                        onMinus = { vm.changeCartQty(idx, -1) },
                        onPlus = { vm.changeCartQty(idx, 1) },
                        onRemove = { vm.removeCartItem(idx) }
                    )
                }
            }
        }
        DividerLine()
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Total", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = KfText)
                Text(
                    fmtR(vm.cartTotal),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 21.sp,
                    color = KfText
                )
            }
            Spacer(Modifier.height(12.dp))
            ThreeDButton(
                text = "Bayar Sekarang",
                onClick = onCheckout,
                modifier = Modifier.fillMaxWidth(),
                enabled = vm.cart.isNotEmpty(),
                contentPadding = PaddingValues(vertical = 13.dp),
                fontSize = 15.sp
            )
        }
    }
}

@Composable
private fun CartItemRow(
    item: CartItem,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF8FAFC),
        border = androidx.compose.foundation.BorderStroke(1.dp, KfBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(11.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    item.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = KfText,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    fmtR(item.subtotal),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = KfText
                )
            }
            val detail = listOf(item.varianLabel, item.note)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (detail.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(detail, fontSize = 10.5.sp, color = KfMuted)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ThreeDButton(
                        text = "-",
                        onClick = onMinus,
                        modifier = Modifier.width(32.dp),
                        style = White3D.copy(radius = 9.dp, depth = 2.dp),
                        fontSize = 15.sp,
                        contentPadding = PaddingValues(vertical = 4.dp)
                    )
                    Text(
                        item.qty.toString(),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = KfText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(30.dp)
                    )
                    ThreeDButton(
                        text = "+",
                        onClick = onPlus,
                        modifier = Modifier.width(32.dp),
                        style = White3D.copy(radius = 9.dp, depth = 2.dp),
                        fontSize = 15.sp,
                        contentPadding = PaddingValues(vertical = 4.dp)
                    )
                }
                ThreeDButton(
                    text = "Hapus",
                    onClick = onRemove,
                    style = Red3D.copy(radius = 11.dp, depth = 2.5.dp),
                    fontSize = 11.5.sp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    icon = {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun PaymentDialog(vm: KasirViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var method by remember { mutableStateOf("cash") }
    var cashText by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var customerWA by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

    val total = vm.cartTotal
    val cash = cashText.toLongOrNull() ?: 0L
    val change = cash - total
    val qris = rememberAssetImage("qrisbayar.jpg")

    Dialog(
        onDismissRequest = { if (!submitting) onDismiss() },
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
                    .widthIn(max = 440.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Pembayaran",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = KfText,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { if (!submitting) onDismiss() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = KfMuted)
                    }
                }
                Spacer(Modifier.height(4.dp))
                KfTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    placeholder = "Nama Pelanggan (opsional)"
                )
                Spacer(Modifier.height(9.dp))
                KfTextField(
                    value = customerWA,
                    onValueChange = { customerWA = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' || ch == ' ' } },
                    placeholder = "No. WhatsApp (opsional)",
                    keyboardType = KeyboardType.Phone
                )
                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PayMethodButton(
                        text = "Tunai",
                        selected = method == "cash",
                        modifier = Modifier.weight(1f),
                        onClick = { method = "cash" }
                    )
                    PayMethodButton(
                        text = "QRIS",
                        selected = method == "qris",
                        modifier = Modifier.weight(1f),
                        onClick = { method = "qris" }
                    )
                }
                Spacer(Modifier.height(14.dp))

                if (method == "cash") {
                    KfTextField(
                        value = cashText,
                        onValueChange = { v -> cashText = v.filter { it.isDigit() }.take(12) },
                        placeholder = "Jumlah Uang Tunai",
                        keyboardType = KeyboardType.Number
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0xFFF8FAFC))
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Kembalian", fontSize = 14.sp, color = KfText)
                        Text(
                            text = fmtR(if (change >= 0) change else 0) +
                                if (change < 0 && cashText.isNotEmpty()) " (kurang)" else "",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (change < 0 && cashText.isNotEmpty()) Color(0xFFB91C1C) else KfText
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFF8FAFC))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (qris != null) {
                            Image(
                                bitmap = qris,
                                contentDescription = "QRIS The Kebab Factory",
                                modifier = Modifier
                                    .width(230.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, KfBorder, RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        Text(
                            text = "Pelanggan scan QRIS ini, lalu masukkan nominal persis sebesar Total Bayar di bawah.\nKonfirmasi dari notifikasi Merchant BCA / NotifSpeaker, bukan screenshot pelanggan.",
                            fontSize = 11.5.sp,
                            color = KfMuted,
                            lineHeight = 18.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(KfOrangeSoft)
                                .padding(horizontal = 9.dp, vertical = 2.dp)
                        ) {
                            Text("QRIS Statis", fontSize = 10.5.sp, color = KfOrange)
                        }
                    }
                }

                Spacer(Modifier.height(11.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0xFFF0FDF4))
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total Bayar", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = KfText)
                    Text(
                        fmtR(total),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = KfOrange
                    )
                }
                Spacer(Modifier.height(14.dp))
                ThreeDButton(
                    text = "Proses & Cetak Struk",
                    onClick = {
                        if (submitting) return@ThreeDButton
                        submitting = true
                        scope.launch {
                            val done = vm.submitPayment(method, cash, customerName, customerWA)
                            submitting = false
                            if (done) onDismiss()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    style = Green3D,
                    enabled = !submitting,
                    contentPadding = PaddingValues(vertical = 14.dp),
                    fontSize = 15.sp,
                    icon = if (submitting) {
                        {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null
                )
            }
        }
    }
}

@Composable
private fun PayMethodButton(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) KfOrangeSoft else Color.White)
            .border(if (selected) 2.dp else 1.dp, if (selected) KfOrange else KfBorder, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = if (selected) KfOrange else KfText
        )
    }
}

package id.thekebabfactory.kasir.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.thekebabfactory.kasir.KasirViewModel
import id.thekebabfactory.kasir.data.OnlineOrder
import id.thekebabfactory.kasir.ui.theme.KfBorder
import id.thekebabfactory.kasir.ui.theme.KfGreen
import id.thekebabfactory.kasir.ui.theme.KfMuted
import id.thekebabfactory.kasir.ui.theme.KfOrange
import id.thekebabfactory.kasir.ui.theme.KfRed
import id.thekebabfactory.kasir.ui.theme.KfText
import id.thekebabfactory.kasir.util.parseIsoTimestamp
import id.thekebabfactory.kasir.util.todayStart

private fun statusColor(status: String): Color = when (status) {
    "Baru" -> KfRed
    "Diproses" -> KfOrange
    "Siap" -> KfGreen
    else -> KfMuted
}

@Composable
fun OnlineScreen(vm: KasirViewModel, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { vm.fetchOnlineOrders() }

    val online = vm.onlineOrders.filter { it.sumber.uppercase() != "KASIR" }
    val aktif = online.filter { it.status != "Selesai" && it.status != "Batal" }
    val dayStart = todayStart()
    val selesai = online.filter { o ->
        o.isDone && (parseIsoTimestamp(o.timestamp)?.let { it >= dayStart } == true)
    }.take(10)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        WhiteCard(padding = 20.dp) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.ShoppingCart,
                            contentDescription = null,
                            tint = KfOrange,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text("Pesanan Online", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = KfText)
                    }
                    ThreeDButton(
                        text = "Refresh",
                        onClick = { vm.fetchOnlineOrders() },
                        style = White3D.copy(radius = 10.dp, depth = 2.5.dp),
                        fontSize = 12.5.sp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        icon = {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = Color(0xFF334155),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    )
                }
                Spacer(Modifier.height(16.dp))

                when {
                    vm.onlineLoading && vm.onlineOrders.isEmpty() -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = KfOrange, strokeWidth = 3.dp)
                            Spacer(Modifier.height(10.dp))
                            Text("Memuat pesanan...", fontSize = 13.sp, color = KfMuted)
                        }
                    }

                    vm.onlineError != null && vm.onlineOrders.isEmpty() -> {
                        Text(
                            "Gagal memuat pesanan.",
                            color = KfRed,
                            fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }

                    online.isEmpty() -> EmptyState("Belum ada pesanan online")

                    else -> {
                        if (aktif.isEmpty()) {
                            EmptyState("Tidak ada pesanan online aktif")
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                for (order in aktif) {
                                    OnlineOrderCard(order) { vm.processOnlineOrder(order.orderId) }
                                }
                            }
                        }
                        if (selesai.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            ThreeDButton(
                                text = (if (vm.showSelesaiOnline) "Sembunyikan" else "Tampilkan") +
                                    " selesai/batal hari ini (${selesai.size})",
                                onClick = { vm.showSelesaiOnline = !vm.showSelesaiOnline },
                                modifier = Modifier.fillMaxWidth(),
                                style = White3D.copy(radius = 12.dp, depth = 2.5.dp),
                                fontSize = 13.sp,
                                contentPadding = PaddingValues(vertical = 11.dp)
                            )
                            if (vm.showSelesaiOnline) {
                                Spacer(Modifier.height(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    for (order in selesai) {
                                        OnlineOrderCard(order, onProcess = null)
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
private fun OnlineOrderCard(order: OnlineOrder, onProcess: (() -> Unit)?) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, KfBorder),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (order.isDone) 0.55f else 1f)
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            if (!order.isDone) {
                Box(
                    Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(statusColor(order.status))
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(order.orderId, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = KfText)
                    Text(
                        order.status,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = statusColor(order.status)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(order.nama, fontSize = 13.5.sp, color = KfText)
                if (order.items.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(order.items, fontSize = 12.sp, color = KfMuted, lineHeight = 18.sp)
                }
                if (onProcess != null) {
                    Spacer(Modifier.height(8.dp))
                    ThreeDButton(
                        text = "Proses",
                        onClick = onProcess,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 11.dp),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

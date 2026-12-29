package id.thekebabfactory.kasir.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.thekebabfactory.kasir.KasirViewModel
import id.thekebabfactory.kasir.data.Product
import id.thekebabfactory.kasir.data.VariantOption
import id.thekebabfactory.kasir.data.capitalizeCategory
import id.thekebabfactory.kasir.ui.theme.KfBorder
import id.thekebabfactory.kasir.ui.theme.KfMuted
import id.thekebabfactory.kasir.ui.theme.KfMutedLight
import id.thekebabfactory.kasir.ui.theme.KfOrange
import id.thekebabfactory.kasir.ui.theme.KfOrangeSoft
import id.thekebabfactory.kasir.ui.theme.KfText
import id.thekebabfactory.kasir.util.fmtR

@Composable
fun PosScreen(vm: KasirViewModel, compact: Boolean, modifier: Modifier = Modifier) {
    var selectedProduct by remember { mutableStateOf<Product?>(null) }

    val filtered = remember(vm.products, vm.selectedCategory) {
        if (vm.selectedCategory == "all") vm.products
        else vm.products.filter { it.category == vm.selectedCategory }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ViewToggle(
                    gridView = vm.gridView,
                    onGrid = { vm.gridView = true },
                    onList = { vm.gridView = false }
                )
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 14.dp)
            ) {
                item {
                    CategoryChip(
                        text = "Semua Menu",
                        selected = vm.selectedCategory == "all",
                        onClick = { vm.selectedCategory = "all" }
                    )
                }
                items(vm.categories) { cat ->
                    CategoryChip(
                        text = capitalizeCategory(cat),
                        selected = vm.selectedCategory == cat,
                        onClick = { vm.selectedCategory = cat }
                    )
                }
            }
        }
        when {
            vm.menuLoading && vm.products.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = KfOrange)
                }
            }

            vm.menuError != null && vm.products.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Gagal memuat menu dari server", color = KfMuted, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    ThreeDButton(
                        text = "Muat Ulang",
                        onClick = { vm.loadMenu() },
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                    )
                }
            }

            filtered.isEmpty() -> {
                EmptyState("Belum ada menu untuk kategori ini", Modifier.fillMaxSize())
            }

            vm.gridView -> {
                LazyVerticalGrid(
                    columns = if (compact) GridCells.Fixed(2) else GridCells.Adaptive(150.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id.ifEmpty { it.name + it.price } }) { product ->
                        ProductCard(product) { selectedProduct = product }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id.ifEmpty { it.name + it.price } }) { product ->
                        ProductListItem(product) { selectedProduct = product }
                    }
                }
            }
        }
    }

    selectedProduct?.let { product ->
        VariantDialog(
            product = product,
            onDismiss = { selectedProduct = null },
            onConfirm = { variants, note, qty ->
                vm.addToCart(product, variants, note, qty)
                selectedProduct = null
            }
        )
    }
}

@Composable
private fun ViewToggle(gridView: Boolean, onGrid: () -> Unit, onList: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(Color(0xFFF1F5F9))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TogglePart("Grid", selected = gridView, onClick = onGrid)
        TogglePart("List", selected = !gridView, onClick = onList)
    }
}

@Composable
private fun TogglePart(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) KfOrange else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else Color(0xFF334155)
        )
    }
}

@Composable
private fun ProductBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(KfOrangeSoft)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = KfOrange)
    }
}

@Composable
private fun ProductCard(product: Product, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, KfBorder),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(13.dp)) {
            if (product.badge.isNotEmpty()) {
                ProductBadge(capitalizeCategory(product.badge))
                Spacer(Modifier.height(6.dp))
            } else {
                Spacer(Modifier.height(24.dp))
            }
            Text(
                text = product.name,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = KfText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 36.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = fmtR(product.price),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                color = KfOrange
            )
            Spacer(Modifier.height(9.dp))
            ThreeDButton(
                text = "Pesan",
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 9.dp),
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun ProductListItem(product: Product, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, KfBorder),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = product.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = KfText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = fmtR(product.price),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = KfOrange
                )
            }
            Spacer(Modifier.width(10.dp))
            ThreeDButton(
                text = "Pesan",
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                fontSize = 13.sp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VariantDialog(
    product: Product,
    onDismiss: () -> Unit,
    onConfirm: (Map<String, VariantOption>, String, Int) -> Unit
) {
    var selected by remember(product.id, product.name) {
        mutableStateOf(product.varian.mapValues { (_, opts) -> opts.first() })
    }
    var qty by remember(product.id, product.name) { mutableStateOf(1) }
    var note by remember(product.id, product.name) { mutableStateOf("") }

    val tambah = selected.values.sumOf { it.hargaTambah }
    val unitPrice = product.price + tambah

    Dialog(
        onDismissRequest = onDismiss,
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
                        text = product.name,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = KfText,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = KfMuted)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pilihan Varian *",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = KfText
                )
                Spacer(Modifier.height(8.dp))

                if (product.varian.isEmpty()) {
                    Text("Tidak ada varian.", fontSize = 12.sp, color = KfMutedLight)
                } else {
                    for ((tipe, opts) in product.varian) {
                        Column(Modifier.padding(bottom = 12.dp)) {
                            Text(
                                "Pilih $tipe",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = KfText,
                                modifier = Modifier.padding(bottom = 7.dp)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (opt in opts) {
                                    Chip3D(
                                        text = opt.nama,
                                        selected = selected[tipe] == opt,
                                        onClick = { selected = selected + (tipe to opt) }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    "Catatan (opsional)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = KfText
                )
                Spacer(Modifier.height(8.dp))
                KfTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = "Contoh: tidak pakai bawang..."
                )
                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThreeDButton(
                        text = "-",
                        onClick = { if (qty > 1) qty-- },
                        modifier = Modifier.width(44.dp),
                        style = White3D.copy(radius = 11.dp, depth = 2.5.dp),
                        fontSize = 20.sp,
                        contentPadding = PaddingValues(vertical = 6.dp)
                    )
                    Text(
                        text = qty.toString(),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = KfText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(56.dp)
                    )
                    ThreeDButton(
                        text = "+",
                        onClick = { qty++ },
                        modifier = Modifier.width(44.dp),
                        style = White3D.copy(radius = 11.dp, depth = 2.5.dp),
                        fontSize = 20.sp,
                        contentPadding = PaddingValues(vertical = 6.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Total: ${fmtR(unitPrice * qty)}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = KfMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                ThreeDButton(
                    text = "Tambah ke Pesanan",
                    onClick = { onConfirm(selected, note, qty) },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 14.dp)
                )
            }
        }
    }
}

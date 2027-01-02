package id.thekebabfactory.kasir.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import id.thekebabfactory.kasir.KasirViewModel
import id.thekebabfactory.kasir.data.ReceiptAction
import id.thekebabfactory.kasir.data.canSeeReports
import id.thekebabfactory.kasir.data.roleLabel
import id.thekebabfactory.kasir.print.PrinterManager
import id.thekebabfactory.kasir.print.ReceiptPdf
import id.thekebabfactory.kasir.print.ReportPdf
import id.thekebabfactory.kasir.util.aggregateMenuSales
import id.thekebabfactory.kasir.ui.theme.KfBg
import id.thekebabfactory.kasir.ui.theme.KfBorder
import id.thekebabfactory.kasir.ui.theme.KfGreen
import id.thekebabfactory.kasir.ui.theme.KfMuted
import id.thekebabfactory.kasir.ui.theme.KfOrange
import id.thekebabfactory.kasir.ui.theme.KfOrangeSoft
import id.thekebabfactory.kasir.ui.theme.KfRed
import id.thekebabfactory.kasir.ui.theme.KfText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

enum class NavPage(val title: String, val subtitle: String) {
    POS("Ambil Pesanan", "Pilih menu favorit"),
    ONLINE("Pesanan Online", "Pesanan dari web & WhatsApp"),
    HISTORY("Riwayat Transaksi", "Transaksi tersimpan di perangkat"),
    REPORTS("Laporan", "Ringkasan penjualan"),
    SHIFT("Tutup Shift", "Hitung kas akhir shift"),
    SETTINGS("Pengaturan", "Struk, printer & server")
}

@Composable
fun WelcomeSplash() {
    var visible by remember { mutableStateOf(true) }
    var fading by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (fading) 0f else 1f,
        animationSpec = tween(durationMillis = 650),
        label = "welcomeFade"
    )
    LaunchedEffect(Unit) {
        delay(1600)
        fading = true
        delay(700)
        visible = false
    }
    if (visible) {
        val image = rememberAssetImage("kasir_welcome.jpg")
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(alpha)
                .background(Color(0xFFFEC598))
        ) {
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = "Selamat datang di KF Kasir",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
fun KFKasirRoot(vm: KasirViewModel = viewModel()) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        vm.printJobs.collect { job ->
            val res = when (job.action) {
                ReceiptAction.PRINT -> PrinterManager.printReceipt(
                    context = context,
                    tx = job.tx,
                    settings = job.settings,
                    customerName = job.customerName,
                    customerWA = job.customerWA
                )
                ReceiptAction.SHARE -> ReceiptPdf.sharePdf(
                    context = context,
                    tx = job.tx,
                    settings = job.settings,
                    customerName = job.customerName,
                    customerWA = job.customerWA
                )
            }
            res.onFailure {
                val aksi = if (job.action == ReceiptAction.PRINT) "mencetak" else "membagikan"
                vm.showToast("Gagal $aksi struk: ${it.message ?: "tidak diketahui"}")
            }
        }
    }

    LaunchedEffect(Unit) {
        vm.reportJobs.collect { job ->
            val res = when (job.action) {
                ReceiptAction.PRINT -> PrinterManager.printReport(
                    periodLabel = job.periodLabel,
                    lines = aggregateMenuSales(job.transactions),
                    totalOmset = job.transactions.sumOf { it.total },
                    totalNota = job.transactions.size,
                    settings = job.settings
                )
                ReceiptAction.SHARE -> ReportPdf.shareReportPdf(
                    context = context,
                    transactions = job.transactions,
                    periodLabel = job.periodLabel,
                    settings = job.settings,
                    kasirName = job.kasirName
                )
            }
            res.onFailure {
                val aksi = if (job.action == ReceiptAction.PRINT) "mencetak" else "membagikan"
                vm.showToast("Gagal $aksi laporan: ${it.message ?: "tidak diketahui"}")
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KfBg)
    ) {
        if (vm.session == null) {
            LoginScreen(vm)
        } else {
            MainShell(vm)
        }
        AppDialogHost(vm)
        UpdateChecker()
        ToastHost(vm.toast) { vm.clearToast(it) }
        WelcomeSplash()
    }
}

@Composable
private fun MainShell(vm: KasirViewModel) {
    var page by remember { mutableStateOf(NavPage.POS) }
    // Menu sesuai peran: kasir tidak membuka Laporan omset (administrator bebas).
    LaunchedEffect(page, vm.session?.canSeeReports) {
        if (page == NavPage.REPORTS && vm.session?.canSeeReports != true) page = NavPage.POS
    }
    var showCart by remember { mutableStateOf(false) }
    var showPayment by remember { mutableStateOf(false) }
    val printerState by PrinterManager.state.collectAsState()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 768.dp
        val sidebarWidth = if (maxWidth < 1200.dp) 220.dp else 260.dp
        val panelWidth = if (maxWidth < 1200.dp) 280.dp else 320.dp

        if (compact) {
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = drawerState.isOpen,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = Color.White,
                        modifier = Modifier.width(290.dp)
                    ) {
                        SidebarContent(
                            vm = vm,
                            page = page,
                            printerName = if (printerState.connected) printerState.name else null,
                            onNavigate = {
                                page = it
                                scope.launch { drawerState.close() }
                            },
                            onOpenPrinter = {
                                page = NavPage.SETTINGS
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.fillMaxHeight()
                        )
                    }
                }
            ) {
                Scaffold(
                    containerColor = KfBg,
                    bottomBar = {
                        BottomNavBar(
                            page = page,
                            canSeeReports = vm.session?.canSeeReports == true,
                            onlineBadge = vm.onlineBadge,
                            cartCount = vm.cartCount,
                            onSelect = { page = it },
                            onCart = { showCart = true }
                        )
                    }
                ) { inner ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(inner)
                    ) {
                        TopBar(
                            vm = vm,
                            title = page.title,
                            subtitle = page.subtitle,
                            showMenu = true,
                            onMenu = { scope.launch { drawerState.open() } }
                        )
                        PageContent(
                            vm = vm,
                            page = page,
                            compact = true,
                            onCheckout = { showPayment = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxSize()) {
                SidebarContent(
                    vm = vm,
                    page = page,
                    printerName = if (printerState.connected) printerState.name else null,
                    onNavigate = { page = it },
                    onOpenPrinter = { page = NavPage.SETTINGS },
                    modifier = Modifier
                        .width(sidebarWidth)
                        .fillMaxHeight()
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    TopBar(
                        vm = vm,
                        title = page.title,
                        subtitle = page.subtitle,
                        showMenu = false,
                        onMenu = {}
                    )
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        PageContent(
                            vm = vm,
                            page = page,
                            compact = false,
                            onCheckout = { showPayment = true },
                            modifier = Modifier.weight(1f)
                        )
                        Column(
                            modifier = Modifier
                                .width(panelWidth)
                                .fillMaxHeight()
                                .background(Color.White)
                                .border(width = 1.dp, color = KfBorder)
                        ) {
                            CartContent(
                                vm = vm,
                                modifier = Modifier.fillMaxSize(),
                                title = "Pesanan",
                                onClose = null,
                                onCheckout = {
                                    if (vm.cart.isNotEmpty()) showPayment = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCart) {
        MobileCartSheet(
            vm = vm,
            onDismiss = { showCart = false },
            onCheckout = {
                showCart = false
                if (vm.cart.isNotEmpty()) showPayment = true
            }
        )
    }

    if (showPayment) {
        PaymentDialog(vm) { showPayment = false }
    }
}

@Composable
private fun TopBar(
    vm: KasirViewModel,
    title: String,
    subtitle: String,
    showMenu: Boolean,
    onMenu: () -> Unit
) {
    Column(Modifier.fillMaxWidth().background(Color.White)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (showMenu) 6.dp else 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showMenu) {
                IconButton(onClick = onMenu) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Menu", tint = KfText)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = KfText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = KfMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFF1F5F9))
                    .clickable { vm.syncNow() }
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusDot(vm.isOnline)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (vm.isOnline) "Online" else "Offline",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (vm.isOnline) KfText else KfRed
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Sinkronkan",
                    tint = KfMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        DividerLine()
    }
}

@Composable
private fun PageContent(
    vm: KasirViewModel,
    page: NavPage,
    compact: Boolean,
    onCheckout: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (page) {
            NavPage.POS -> PosScreen(vm, compact, Modifier.fillMaxSize())
            NavPage.ONLINE -> OnlineScreen(vm, Modifier.fillMaxSize())
            NavPage.HISTORY -> HistoryScreen(vm, Modifier.fillMaxSize())
            NavPage.REPORTS -> ReportsScreen(vm, Modifier.fillMaxSize())
            NavPage.SHIFT -> ShiftScreen(vm, Modifier.fillMaxSize())
            NavPage.SETTINGS -> SettingsScreen(vm, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun SidebarContent(
    vm: KasirViewModel,
    page: NavPage,
    printerName: String?,
    onNavigate: (NavPage) -> Unit,
    onOpenPrinter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val logo = rememberAssetImage("kebab_bot.png")
    val session = vm.session ?: return
    val displayName = session.nama.ifBlank { session.username.ifBlank { "Kasir" } }
    val initial = displayName.take(1).uppercase(Locale.ROOT).ifBlank { "K" }
    val roleLabel = session.roleLabel
    val cabangDisplay = when {
        vm.cabangLabel.isNotBlank() -> vm.cabangLabel
        !session.idCabang.isNullOrBlank() -> session.idCabang
        else -> ""
    }
    val identity = listOf(
        if (session.username.isNotBlank()) "@${session.username}" else "",
        roleLabel,
        "Cabang ${cabangDisplay.ifBlank { "Bajang" }}"
    ).filter { it.isNotBlank() }.joinToString(" · ")

    Column(
        modifier = modifier
            .background(Color.White)
            .border(width = 1.dp, color = KfBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFFF3E0)),
                    contentAlignment = Alignment.Center
                ) {
                    if (logo != null) {
                        Image(
                            bitmap = logo,
                            contentDescription = "Mas Aladin",
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("The Kebab ", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, color = KfText)
                        Text("Factory", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, color = KfOrange)
                    }
                    Text("A Grilled Passion", fontSize = 9.5.sp, color = KfMuted, letterSpacing = 0.4.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(KfOrangeSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Storefront,
                    contentDescription = null,
                    tint = KfOrange,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text("Ponorogo", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = KfOrange)
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF8FAFC))
                    .border(1.dp, KfBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(KfOrange),
                    contentAlignment = Alignment.Center
                ) {
                    Text(initial, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = KfText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "$roleLabel · Cabang ${cabangDisplay.ifBlank { "Bajang" }}",
                        fontSize = 11.sp,
                        color = KfMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "MENU UTAMA",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = KfMuted,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SidebarItem(Icons.Rounded.Restaurant, "Point of Sale", page == NavPage.POS, null) {
                    onNavigate(NavPage.POS)
                }
                SidebarItem(Icons.Rounded.Public, "Pesanan Online", page == NavPage.ONLINE, vm.onlineBadge.takeIf { it > 0 }) {
                    onNavigate(NavPage.ONLINE)
                }
                SidebarItem(Icons.Rounded.History, "Riwayat", page == NavPage.HISTORY, null) {
                    onNavigate(NavPage.HISTORY)
                }
                if (session.canSeeReports) {
                    SidebarItem(Icons.Rounded.BarChart, "Laporan", page == NavPage.REPORTS, null) {
                        onNavigate(NavPage.REPORTS)
                    }
                }
                SidebarItem(
                    Icons.Rounded.AccountBalanceWallet,
                    "Tutup Shift",
                    page == NavPage.SHIFT,
                    null
                ) {
                    onNavigate(NavPage.SHIFT)
                }
                SidebarItem(Icons.Rounded.Settings, "Pengaturan", page == NavPage.SETTINGS, null) {
                    onNavigate(NavPage.SETTINGS)
                }
            }
            if (!session.canSeeReports) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = KfMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Laporan omset khusus administrator",
                        fontSize = 11.sp,
                        color = KfMuted
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            DividerLine()
            Spacer(Modifier.height(12.dp))
            Text(
                "STATUS",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = KfMuted,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (vm.isOnline) Color(0xFFECFDF5) else Color(0xFFFEF2F2))
                    .border(
                        1.dp,
                        if (vm.isOnline) Color(0xFFA7F3D0) else Color(0xFFFECACA),
                        RoundedCornerShape(11.dp)
                    )
                    .clickable { vm.syncNow() }
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (vm.isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = if (vm.isOnline) KfGreen else KfRed,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    if (vm.isOnline) "Server Online" else "Server Offline",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (vm.isOnline) Color(0xFF065F46) else KfRed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (printerName != null) Color(0xFFECFDF5) else Color(0xFFF8FAFC))
                    .border(
                        1.dp,
                        if (printerName != null) Color(0xFFA7F3D0) else KfBorder,
                        RoundedCornerShape(11.dp)
                    )
                    .clickable { onOpenPrinter() }
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Print,
                    contentDescription = null,
                    tint = if (printerName != null) KfGreen else KfMuted,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    if (printerName != null) "Printer: $printerName" else "Hubungkan Printer",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (printerName != null) Color(0xFF065F46) else KfMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0xFFFEE2E2))
                    .clickable { vm.requestLogout() }
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Logout,
                    contentDescription = null,
                    tint = KfRed,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "Keluar ($identity)",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KfRed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SidebarItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: Int?,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(11.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) KfOrangeSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) KfOrange else Color(0xFF475569),
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.5.sp,
            color = if (selected) KfOrange else Color(0xFF334155),
            modifier = Modifier.weight(1f)
        )
        if (badge != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(KfRed)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            ) {
                Text(badge.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BottomNavBar(
    page: NavPage,
    canSeeReports: Boolean,
    onlineBadge: Int,
    cartCount: Int,
    onSelect: (NavPage) -> Unit,
    onCart: () -> Unit
) {
    Column(Modifier.fillMaxWidth().background(Color.White)) {
        DividerLine()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomItem(Icons.Rounded.Restaurant, "POS", page == NavPage.POS, null, Modifier.weight(1f)) {
                onSelect(NavPage.POS)
            }
            BottomItem(Icons.Rounded.Public, "Online", page == NavPage.ONLINE, onlineBadge.takeIf { it > 0 }, Modifier.weight(1f)) {
                onSelect(NavPage.ONLINE)
            }
            BottomItem(Icons.Rounded.ShoppingBag, "Keranjang", false, cartCount.takeIf { it > 0 }, Modifier.weight(1f)) {
                onCart()
            }
            BottomItem(Icons.Rounded.History, "Riwayat", page == NavPage.HISTORY, null, Modifier.weight(1f)) {
                onSelect(NavPage.HISTORY)
            }
            if (canSeeReports) {
                BottomItem(Icons.Rounded.BarChart, "Laporan", page == NavPage.REPORTS, null, Modifier.weight(1f)) {
                    onSelect(NavPage.REPORTS)
                }
            } else {
                BottomItem(
                    Icons.Rounded.AccountBalanceWallet,
                    "Shift",
                    page == NavPage.SHIFT,
                    null,
                    Modifier.weight(1f)
                ) {
                    onSelect(NavPage.SHIFT)
                }
            }
            BottomItem(Icons.Rounded.Settings, "Atur", page == NavPage.SETTINGS, null, Modifier.weight(1f)) {
                onSelect(NavPage.SETTINGS)
            }
        }
    }
}

@Composable
private fun BottomItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (selected) KfOrange else KfMuted
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Icon(
                icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(start = 12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(KfRed)
                        .padding(horizontal = 4.dp, vertical = 0.5.dp)
                ) {
                    Text(
                        if (badge > 99) "99+" else badge.toString(),
                        color = Color.White,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1
        )
    }
}

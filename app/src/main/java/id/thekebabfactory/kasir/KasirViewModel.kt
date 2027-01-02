package id.thekebabfactory.kasir

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.thekebabfactory.kasir.data.Api
import id.thekebabfactory.kasir.data.Branch
import id.thekebabfactory.kasir.data.CartItem
import id.thekebabfactory.kasir.data.DialogSpec
import id.thekebabfactory.kasir.data.OnlineOrder
import id.thekebabfactory.kasir.data.Prefs
import id.thekebabfactory.kasir.data.PrintJob
import id.thekebabfactory.kasir.data.ReceiptAction
import id.thekebabfactory.kasir.data.ReportJob
import id.thekebabfactory.kasir.data.Product
import id.thekebabfactory.kasir.data.QueuedOrder
import id.thekebabfactory.kasir.data.Session
import id.thekebabfactory.kasir.data.ShiftCloseRecord
import id.thekebabfactory.kasir.data.roleLabel
import id.thekebabfactory.kasir.data.StrukSettings
import id.thekebabfactory.kasir.data.TimeFilter
import id.thekebabfactory.kasir.data.ToastMsg
import id.thekebabfactory.kasir.data.Transaction
import id.thekebabfactory.kasir.data.VariantOption
import id.thekebabfactory.kasir.print.PrinterManager
import id.thekebabfactory.kasir.util.arr
import id.thekebabfactory.kasir.util.bool
import id.thekebabfactory.kasir.util.filterTransactions
import id.thekebabfactory.kasir.util.fmtR
import id.thekebabfactory.kasir.util.formatDate
import id.thekebabfactory.kasir.util.formatTime
import id.thekebabfactory.kasir.util.generateOrderId
import id.thekebabfactory.kasir.util.mergeTransactions
import id.thekebabfactory.kasir.util.obj
import id.thekebabfactory.kasir.util.parseIdDate
import id.thekebabfactory.kasir.util.parseIsoTimestamp
import id.thekebabfactory.kasir.util.reportPeriodLabel
import id.thekebabfactory.kasir.util.str
import id.thekebabfactory.kasir.util.todayStart
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

class KasirViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs(app)
    private val api = Api(prefs)

    private val _printJobs = MutableSharedFlow<PrintJob>(extraBufferCapacity = 16)
    val printJobs = _printJobs.asSharedFlow()

    private val _reportJobs = MutableSharedFlow<ReportJob>(extraBufferCapacity = 16)
    val reportJobs = _reportJobs.asSharedFlow()

    // ── Sesi & koneksi ──────────────────────────────────────────
    var session by mutableStateOf<Session?>(null)
        private set
    var cabangLabel by mutableStateOf("")
        private set
    var isOnline by mutableStateOf(true)
        private set
    var branches by mutableStateOf<List<Branch>>(emptyList())
        private set

    // ── Menu / POS ──────────────────────────────────────────────
    var products by mutableStateOf<List<Product>>(emptyList())
        private set
    var categories by mutableStateOf<List<String>>(emptyList())
        private set
    var menuLoading by mutableStateOf(false)
        private set
    var menuError by mutableStateOf<String?>(null)
        private set
    var selectedCategory by mutableStateOf("all")
    var gridView by mutableStateOf(true)
    var cart by mutableStateOf<List<CartItem>>(emptyList())
        private set

    // ── Transaksi / laporan ─────────────────────────────────────
    /** Gabungan transaksi server + lokal belum sync (untuk Riwayat/Laporan). */
    var transactions by mutableStateOf<List<Transaction>>(emptyList())
        private set
    private var localTransactions: List<Transaction> = emptyList()
    private var serverTransactions: List<Transaction> = emptyList()
    var historyLoading by mutableStateOf(false)
        private set
    var historyError by mutableStateOf<String?>(null)
        private set
    var historyLastSync by mutableStateOf("")
        private set
    var activeFilter by mutableStateOf(TimeFilter.TODAY)
    var customFromMillis by mutableStateOf<Long?>(null)
    var customToMillis by mutableStateOf<Long?>(null)
    /** Catatan tutup shift lokal (terbaru di depan). */
    var shiftCloses by mutableStateOf(prefs.loadShiftCloses())
        private set
    var recoveryRunning by mutableStateOf(false)
        private set
    var savingPayment by mutableStateOf(false)
        private set

    // ── Pesanan online ──────────────────────────────────────────
    var onlineOrders by mutableStateOf<List<OnlineOrder>>(emptyList())
        private set
    var onlineLoading by mutableStateOf(false)
        private set
    var onlineError by mutableStateOf<String?>(null)
        private set
    var onlineBadge by mutableStateOf(0)
        private set
    var showSelesaiOnline by mutableStateOf(false)

    // ── Struk / UI global ───────────────────────────────────────
    var strukSettings by mutableStateOf(prefs.loadStrukSettings())
        private set
    var toast by mutableStateOf<ToastMsg?>(null)
        private set
    var dialog by mutableStateOf<DialogSpec?>(null)

    private val toastIds = AtomicLong(0)
    private var queueSending = false
    private var syncing = false

    private val connectivityManager =
        app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val mainHandler = Handler(Looper.getMainLooper())

    /** Callback ConnectivityManager berjalan di thread lain; state Compose wajib diubah di main thread. */
    private fun setOnlineOnMain(value: Boolean) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            isOnline = value
        } else {
            mainHandler.post { isOnline = value }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            setOnlineOnMain(true)
        }

        override fun onLost(network: Network) {
            val active = connectivityManager.activeNetwork
            val caps = active?.let { connectivityManager.getNetworkCapabilities(it) }
            setOnlineOnMain(caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true)
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            setOnlineOnMain(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        }
    }

    init {
        PrinterManager.init(app)
        localTransactions = prefs.loadTransactions()
        recomputeTransactions()
        val caps = connectivityManager.activeNetwork?.let {
            connectivityManager.getNetworkCapabilities(it)
        }
        isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        runCatching { connectivityManager.registerDefaultNetworkCallback(networkCallback) }

        val saved = prefs.loadSession()
        if (saved != null && saved.isValid) {
            session = saved
            bootstrapAfterLogin()
        } else if (saved != null) {
            prefs.saveSession(null)
        }
    }

    override fun onCleared() {
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        super.onCleared()
    }

    // ── Util UI ─────────────────────────────────────────────────
    fun showToast(text: String) {
        toast = ToastMsg(toastIds.incrementAndGet(), text)
    }

    fun clearToast(id: Long) {
        if (toast?.id == id) toast = null
    }

    fun showSimpleDialog(title: String, message: String) {
        dialog = DialogSpec(title = title, message = message)
    }

    private fun recomputeTransactions() {
        transactions = mergeTransactions(localTransactions, serverTransactions)
    }

    private fun saveLocalTransactions() {
        prefs.saveTransactions(localTransactions)
        recomputeTransactions()
    }

    /** Cabang sesi, atau cabang default Bajang/cabang pertama dari getCabang. */
    private suspend fun effectiveCabangId(): String? {
        session?.idCabang?.takeIf { it.isNotBlank() }?.let { return it }
        if (branches.isEmpty()) {
            api.get(mapOf("action" to "getCabang")).onSuccess { body ->
                branches = api.parseBranches(body)
            }
        }
        val fallback = branches.firstOrNull {
            it.namaCabang.contains("Bajang", ignoreCase = true)
        } ?: branches.firstOrNull()
        if (fallback != null && cabangLabel.isBlank()) cabangLabel = fallback.namaCabang
        return fallback?.idCabang?.takeIf { it.isNotBlank() }
    }

    // ── Login (dipakai LoginScreen) ─────────────────────────────
    fun baseUrl(): String = api.webBase()

    suspend fun apiLogin(username: String, password: String, recaptchaToken: String): Result<JsonObject> =
        api.postJson(buildJsonObject {
            put("action", "login")
            put("username", username)
            put("password", password)
            put("recaptchaToken", recaptchaToken)
        })

    suspend fun apiAdminRequestOtp(recaptchaToken: String): Result<JsonObject> =
        api.postJson(buildJsonObject {
            put("action", "adminRequestOTP")
            put("recaptchaToken", recaptchaToken)
        })

    suspend fun apiVerifyOtp(userId: String, otp: String): Result<JsonObject> =
        api.postJson(buildJsonObject {
            put("action", "verifyOTP")
            put("userId", userId)
            put("otp", otp)
        })

    suspend fun apiFetchBranches(): Result<List<Branch>> =
        api.get(mapOf("action" to "getCabang")).mapCatching { api.parseBranches(it) }

    fun completeLogin(
        sessionToken: String,
        userId: String,
        nama: String,
        role: String,
        idCabang: String?,
        username: String
    ) {
        val s = Session(
            sessionToken = sessionToken,
            userId = userId,
            nama = nama,
            role = role,
            idCabang = idCabang?.takeIf { it.isNotBlank() },
            loginAt = Instant.now().toString(),
            username = username
        )
        if (!s.isValid) {
            showToast("Akun tidak memiliki akses kasir.")
            return
        }
        session = s
        prefs.saveSession(s)
        cabangLabel = ""
        bootstrapAfterLogin()
    }

    fun completeLoginFromWeb(s: Session) {
        val cleaned = s.copy(role = s.role.trim().lowercase())
        if (!cleaned.isValid) {
            showToast("Sesi tidak valid atau bukan akun kasir.")
            return
        }
        session = cleaned
        prefs.saveSession(cleaned)
        cabangLabel = ""
        bootstrapAfterLogin()
    }

    fun requestLogout() {
        dialog = DialogSpec(
            title = "Keluar",
            message = "Yakin keluar?",
            confirmText = "Keluar",
            dismissText = "Batal",
            onConfirm = { logoutSilently() }
        )
    }

    fun logout() {
        logoutSilently()
    }

    private fun logoutSilently() {
        session = null
        prefs.saveSession(null)
        cart = emptyList()
        products = emptyList()
        categories = emptyList()
        selectedCategory = "all"
        menuError = null
        menuLoading = false
        onlineOrders = emptyList()
        serverTransactions = emptyList()
        recomputeTransactions()
        historyError = null
        historyLastSync = ""
        onlineBadge = 0
        onlineError = null
        cabangLabel = ""
        dialog = null
    }

    private fun bootstrapAfterLogin() {
        viewModelScope.launch { loadMenuSuspend() }
        viewModelScope.launch { fetchServerHistorySuspend() }
        viewModelScope.launch { sendQueueSuspend() }
        verifySessionAndRefreshIdentity()
    }

    private fun verifySessionAndRefreshIdentity() {
        val s = session ?: return
        viewModelScope.launch {
            val body = api.get(
                mapOf(
                    "action" to "verifySession",
                    "sessionToken" to s.sessionToken,
                    "nocache" to System.currentTimeMillis().toString()
                )
            ).getOrNull() ?: return@launch // offline: jangan tendang keluar

            if (!body.bool("success")) {
                dialog = DialogSpec(
                    title = "Sesi Berakhir",
                    message = "Sesi kasir sudah kedaluwarsa. Silakan login ulang. Order yang gagal terkirim tersimpan di antrean dan akan dikirim ulang setelah login.",
                    confirmText = "OK",
                    onConfirm = { logoutSilently() }
                )
                return@launch
            }

            var updated = session ?: s
            body.obj("user")?.let { u ->
                updated = updated.copy(
                    nama = u.str("nama").ifEmpty { updated.nama },
                    username = u.str("username").ifEmpty { updated.username },
                    role = u.str("role").ifEmpty { updated.role },
                    idCabang = u.str("idCabang").takeIf { it.isNotBlank() } ?: updated.idCabang
                )
            }

            val cabangBody = api.get(mapOf("action" to "getCabang")).getOrNull()
            if (cabangBody != null) branches = api.parseBranches(cabangBody)
            val cabangId = updated.idCabang?.takeIf { it.isNotBlank() }
                ?: (branches.firstOrNull {
                    it.namaCabang.contains("Bajang", ignoreCase = true)
                } ?: branches.firstOrNull())?.idCabang
            cabangLabel = branches.firstOrNull { it.idCabang == cabangId }?.namaCabang
                ?: cabangId.orEmpty()

            if (session != null) {
                session = updated
                prefs.saveSession(updated)
            }
            sendQueueSuspend()
        }
    }

    // ── Menu ────────────────────────────────────────────────────
    fun loadMenu() {
        viewModelScope.launch { loadMenuSuspend() }
    }

    private suspend fun loadMenuSuspend() {
        menuLoading = true
        menuError = null
        val res = api.get(mapOf("action" to "getMenu"))
        res.onSuccess { body ->
            val list = api.parseMenu(body)
            products = list
            categories = list.map { it.category }.distinct()
            if (selectedCategory != "all" && selectedCategory !in categories) selectedCategory = "all"
            menuError = null
        }.onFailure {
            if (products.isEmpty()) menuError = "Gagal memuat menu dari server"
            showToast("Gagal memuat menu dari server")
        }
        menuLoading = false
    }

    // ── Sinkronisasi manual ─────────────────────────────────────
    fun syncNow() {
        if (syncing) return
        syncing = true
        viewModelScope.launch {
            try {
                loadMenuSuspend()
                fetchServerHistorySuspend()
                sendQueueSuspend()
            } finally {
                syncing = false
            }
        }
    }

    // ── Keranjang ───────────────────────────────────────────────
    val cartCount: Int get() = cart.sumOf { it.qty }
    val cartTotal: Long get() = cart.sumOf { it.price * it.qty }

    fun addToCart(product: Product, variants: Map<String, VariantOption>, note: String, qty: Int) {
        val chosen = product.varian.keys.mapNotNull { variants[it] }
        val varianTambah = chosen.sumOf { it.hargaTambah }
        val varianLabel = chosen.joinToString(" / ") { it.nama }
        val finalPrice = product.price + varianTambah
        val idx = cart.indexOfFirst {
            it.id == product.id && it.varianLabel == varianLabel && it.note == note
        }
        cart = if (idx >= 0) {
            cart.toMutableList().also {
                it[idx] = it[idx].copy(qty = it[idx].qty + qty)
            }
        } else {
            cart + CartItem(
                id = product.id,
                name = product.name,
                price = finalPrice,
                varianLabel = varianLabel,
                qty = qty,
                note = note,
                daging = varianLabel.ifEmpty { "-" }
            )
        }
    }

    fun changeCartQty(index: Int, delta: Int) {
        if (index !in cart.indices) return
        val newQty = cart[index].qty + delta
        cart = if (newQty >= 1) {
            cart.toMutableList().also { it[index] = it[index].copy(qty = newQty) }
        } else {
            cart.filterIndexed { i, _ -> i != index }
        }
    }

    fun removeCartItem(index: Int) {
        if (index !in cart.indices) return
        cart = cart.filterIndexed { i, _ -> i != index }
    }

    fun clearCart() {
        cart = emptyList()
        showToast("Keranjang direset")
    }

    // ── Pembayaran ──────────────────────────────────────────────
    /**
     * Mengembalikan true bila transaksi selesai diproses (dialog pembayaran ditutup),
     * false bila uang kurang / masih diproses.
     */
    suspend fun submitPayment(method: String, cash: Long, cNameInput: String, cWAInput: String): Boolean {
        val items = cart
        if (items.isEmpty()) return true
        val total = items.sumOf { it.price * it.qty }
        if (method == "cash" && cash < total) {
            showToast("Uang tidak cukup!")
            return false
        }
        if (savingPayment) return false
        savingPayment = true
        try {
            val now = System.currentTimeMillis()
            val cName = cNameInput.trim()
            val cWA = cWAInput.trim()
            val localOrderId = generateOrderId(now)
            var tx = Transaction(
                orderId = localOrderId,
                date = formatDate(now),
                time = formatTime(now),
                items = items.toList(),
                total = total,
                payMethod = method,
                customerName = cName,
                customerWA = cWA,
                synced = false
            )

            val itemsStr = items.joinToString(", ") {
                "${it.name}(${it.varianLabel.ifEmpty { "-" }})x${it.qty}"
            }
            val orderData = buildJsonObject {
                put("nama", cName.ifEmpty { "Customer Kasir" })
                put("noWA", cWA)
                put("pengiriman", "Ambil di Tempat")
                put("alamat", "-")
                put("ongkir", "Gratis")
                put("pembayaran", if (method == "cash") "Cash" else "QRIS")
                put("items", itemsStr)
                put("total", fmtR(total))
                effectiveCabangId()?.let { put("idCabang", it) }
            }
            val dataStr = orderData.toString()

            var terkirim = false
            var pesanGagal = ""
            val res = api.postForm(
                mapOf(
                    "action" to "newOrderKasir",
                    "sessionToken" to (session?.sessionToken ?: ""),
                    "data" to dataStr
                )
            )
            res.onSuccess { body ->
                if (body.bool("success")) {
                    terkirim = true
                    val serverId = body.str("orderId")
                    if (serverId.isNotEmpty()) tx = tx.copy(orderId = serverId)
                } else {
                    pesanGagal = body.str("error").ifEmpty { "Server menolak pesanan." }
                }
            }.onFailure {
                pesanGagal = "Tidak ada koneksi ke server."
            }

            tx = tx.copy(
                synced = terkirim,
                serverOrderId = if (terkirim) tx.orderId else tx.serverOrderId,
                sumber = "KASIR",
                status = if (terkirim) "Selesai" else ""
            )
            localTransactions = listOf(tx) + localTransactions
            saveLocalTransactions()
            cart = emptyList()

            if (terkirim) {
                showToast("Transaksi sukses!")
                viewModelScope.launch { fetchServerHistorySuspend() }
            } else {
                val q = prefs.loadQueue().toMutableList()
                q.add(
                    QueuedOrder(
                        data = dataStr,
                        lokalOrderId = tx.orderId,
                        waktu = Instant.now().toString(),
                        total = total
                    )
                )
                prefs.saveQueue(q)
                val expired = Regex("sesi|expired|login", RegexOption.IGNORE_CASE)
                    .containsMatchIn(pesanGagal)
                dialog = DialogSpec(
                    title = "PESANAN BELUM TERKIRIM KE SERVER!",
                    message = "$pesanGagal\n\nStruk tetap dicetak dan pesanan disimpan di antrean HP ini. Login ulang lalu buka kasir lagi agar terkirim otomatis, atau hubungi admin.",
                    confirmText = "OK",
                    onConfirm = { if (expired) logoutSilently() }
                )
            }
            emitPrint(tx, cName, cWA)
        } finally {
            savingPayment = false
        }
        return true
    }

    private fun emitPrint(
        tx: Transaction,
        cName: String,
        cWA: String,
        action: ReceiptAction = ReceiptAction.PRINT
    ) {
        val job = PrintJob(
            tx = tx,
            customerName = cName,
            customerWA = cWA,
            settings = strukSettings,
            action = action
        )
        viewModelScope.launch { _printJobs.emit(job) }
    }

    /** Cetak fisik ESC/POS lewat PrinterManager. */
    fun reprint(tx: Transaction) {
        emitPrint(tx, tx.customerName, tx.customerWA, ReceiptAction.PRINT)
    }

    /** Bagikan/simpan PDF struk 58mm, tanpa PrintManager. */
    fun shareReceipt(tx: Transaction) {
        emitPrint(tx, tx.customerName, tx.customerWA, ReceiptAction.SHARE)
    }

    /** Cetak laporan penjualan ringkas ke printer thermal ESC/POS. */
    fun printReport() = emitReport(ReceiptAction.PRINT)

    /** Bagikan/simpan laporan penjualan PDF A4 berkop surat, tanpa PrintManager. */
    fun shareReport() = emitReport(ReceiptAction.SHARE)

    private fun emitReport(action: ReceiptAction) {
        val job = ReportJob(
            transactions = reportTransactions(),
            periodLabel = reportPeriodLabel(activeFilter, customFromMillis, customToMillis),
            settings = strukSettings,
            kasirName = session?.nama?.ifBlank { session?.username ?: "" } ?: "",
            action = action
        )
        viewModelScope.launch { _reportJobs.emit(job) }
    }

    // ── Antrean order gagal kirim ───────────────────────────────
    fun sendQueue() {
        viewModelScope.launch { sendQueueSuspend() }
    }

    private suspend fun sendQueueSuspend() {
        if (queueSending) return
        queueSending = true
        try {
            val q = prefs.loadQueue()
            if (q.isEmpty()) return
            val token = session?.sessionToken ?: ""
            val remaining = ArrayList<QueuedOrder>()
            var sent = 0
            val cabangId = effectiveCabangId()
            for ((index, item) in q.withIndex()) {
                val dataKirim = if (!cabangId.isNullOrBlank() &&
                    !item.data.contains("\"idCabang\"") && item.data.trimEnd().endsWith("}")
                ) {
                    item.data.trimEnd().dropLast(1) + ",\"idCabang\":\"$cabangId\"}"
                } else item.data
                val body = api.postForm(
                    mapOf("action" to "newOrderKasir", "sessionToken" to token, "data" to dataKirim)
                ).getOrNull()
                if (body != null && body.bool("success")) {
                    sent++
                    val serverId = body.str("orderId")
                    val txIdx = localTransactions.indexOfFirst { it.orderId == item.lokalOrderId }
                    if (txIdx >= 0) {
                        val old = localTransactions[txIdx]
                        val updated = old.copy(
                            synced = true,
                            serverOrderId = serverId.ifEmpty { old.serverOrderId },
                            sumber = old.sumber.ifEmpty { "KASIR" },
                            status = old.status.ifEmpty { "Selesai" }
                        )
                        localTransactions = localTransactions.toMutableList().also { it[txIdx] = updated }
                        saveLocalTransactions()
                    }
                } else {
                    remaining.add(item)
                }
                prefs.saveQueue(remaining + q.drop(index + 1))
            }
            prefs.saveQueue(remaining)
            if (sent > 0) {
                showToast("$sent order antrean berhasil terkirim ke server.")
                fetchServerHistorySuspend()
            }
            if (remaining.isNotEmpty()) showToast("${remaining.size} order masih gagal terkirim, tersimpan di antrean.")
        } finally {
            queueSending = false
        }
    }

    // ── Pemulihan transaksi lama belum masuk server ─────────────
    fun trxBelumMasukServer(now: Long = System.currentTimeMillis()): List<Transaction> =
        transactions.filter {
            it.synced != true && it.payMethod != "online" && parseIdDate(it.date) < todayStart(now)
        }

    fun requestRecovery() {
        val list = trxBelumMasukServer()
        if (list.isEmpty()) return
        val total = list.sumOf { it.total }
        dialog = DialogSpec(
            title = "Kirim Ulang Transaksi",
            message = "Kirim ulang ${list.size} transaksi lama ke server?\nTotal: ${fmtR(total)}\n\nPastikan transaksi ini memang belum ada di Sheet/dashboard agar tidak dobel.",
            confirmText = "Kirim",
            dismissText = "Batal",
            onConfirm = { runRecovery() }
        )
    }

    private fun runRecovery() {
        if (recoveryRunning) return
        recoveryRunning = true
        viewModelScope.launch {
            try {
                val list = trxBelumMasukServer()
                var sukses = 0
                var gagal = 0
                var berhentiSesi = false
                for (snapshot in list) {
                    val current = transactions.firstOrNull { it.orderId == snapshot.orderId } ?: snapshot
                    if (current.synced) continue
                    val itemsStr = current.items.joinToString(", ") {
                        "${it.name}(${it.varianLabel.ifEmpty { "-" }})x${it.qty}"
                    }.ifEmpty { "Kebab" }
                    val orderData = buildJsonObject {
                        put("nama", current.customerName.ifEmpty { "Customer Kasir" })
                        put("noWA", current.customerWA)
                        put("pengiriman", "Ambil di Tempat")
                        put("alamat", "-")
                        put("ongkir", "Gratis")
                        put("pembayaran", if (current.payMethod == "qris") "QRIS" else "Cash")
                        put("items", itemsStr)
                        put("total", fmtR(current.total))
                        put(
                            "catatan",
                            "Pemulihan transaksi kasir ${current.date} ${current.time} (${current.orderId}) yang belum masuk server"
                        )
                        effectiveCabangId()?.let { put("idCabang", it) }
                    }
                    val body = api.postForm(
                        mapOf(
                            "action" to "newOrderKasir",
                            "sessionToken" to (session?.sessionToken ?: ""),
                            "data" to orderData.toString()
                        )
                    ).getOrNull()
                    if (body != null && body.bool("success")) {
                        sukses++
                        val serverId = body.str("orderId")
                        localTransactions = localTransactions.map {
                            if (it.orderId == current.orderId)
                                it.copy(
                                    synced = true,
                                    serverOrderId = serverId.ifEmpty { it.serverOrderId },
                                    sumber = it.sumber.ifEmpty { "KASIR" },
                                    status = it.status.ifEmpty { "Selesai" }
                                )
                            else it
                        }
                    } else {
                        gagal++
                        val err = body?.str("error") ?: ""
                        if (Regex("sesi|expired|login", RegexOption.IGNORE_CASE).containsMatchIn(err)) {
                            berhentiSesi = true
                            break
                        }
                    }
                    saveLocalTransactions()
                }
                saveLocalTransactions()
                if (sukses > 0) fetchServerHistorySuspend()
                dialog = DialogSpec(
                    title = "Pemulihan Selesai",
                    message = "Berhasil terkirim: $sukses\nGagal: $gagal" +
                        if (berhentiSesi) "\n\nSesi kedaluwarsa, proses dihentikan. Login ulang lalu ulangi untuk sisanya." else "",
                    confirmText = "OK",
                    onConfirm = { if (berhentiSesi) logoutSilently() }
                )
            } finally {
                recoveryRunning = false
            }
        }
    }

    // ── Riwayat & laporan ───────────────────────────────────────
    fun filteredTransactions(now: Long = System.currentTimeMillis()): List<Transaction> =
        filterTransactions(transactions, activeFilter, customFromMillis, customToMillis, now)

    /** Laporan tidak menghitung order batal, selaras dashboard. */
    fun reportTransactions(now: Long = System.currentTimeMillis()): List<Transaction> =
        filteredTransactions(now).filter { !it.status.equals("Batal", ignoreCase = true) }

    fun fetchServerHistory() {
        viewModelScope.launch { fetchServerHistorySuspend() }
    }

    private suspend fun fetchServerHistorySuspend() {
        if (session == null) return
        historyLoading = true
        val res = api.get(
            mapOf(
                "action" to "getAllOrders",
                "sessionToken" to (session?.sessionToken ?: ""),
                "nocache" to System.currentTimeMillis().toString()
            )
        )
        res.onSuccess { body ->
            if (body.bool("success") || body.arr("orders") != null) {
                serverTransactions = api.parseServerTransactions(body)
                recomputeTransactions()
                val list = api.parseOnlineOrders(body)
                onlineOrders = list
                onlineBadge = list.count { it.sumber.uppercase() != "KASIR" && it.status == "Baru" }
                onlineError = null
                historyError = null
                historyLastSync = formatTime(System.currentTimeMillis())
            } else {
                historyError = body.str("error").ifEmpty { "Gagal memuat riwayat server." }
            }
        }.onFailure {
            historyError = "Gagal memuat riwayat server. Data lokal tetap ditampilkan."
            onlineError = "Gagal memuat pesanan."
        }
        historyLoading = false
        onlineLoading = false
    }

    /** Transaksi hari ini untuk tutup shift (order batal tidak dihitung). */
    fun todayShiftTransactions(now: Long = System.currentTimeMillis()): List<Transaction> =
        filterTransactions(transactions, TimeFilter.TODAY, null, null, now)
            .filter { !it.status.equals("Batal", ignoreCase = true) }

    /**
     * Tutup shift tahap aman: ringkasan hari ini + hitung uang fisik dicatat
     * lokal di perangkat, database tidak diubah. Administrator tidak dikunci;
     * keluar setelah tutup shift hanya bila dipilih pengguna.
     */
    fun closeShift(cashCounted: Long, note: String, logoutAfter: Boolean) {
        val s = session ?: return
        val list = todayShiftTransactions()
        val cashExpected = list.filter { it.payMethod == "cash" }.sumOf { it.total }
        val now = System.currentTimeMillis()
        val record = ShiftCloseRecord(
            id = "SHIFT-$now",
            closedAt = "${formatDate(now)} ${formatTime(now)}",
            kasirName = s.nama.ifBlank { s.username.ifBlank { "Kasir" } },
            username = s.username,
            role = s.roleLabel,
            cabang = cabangLabel.ifBlank { s.idCabang?.takeIf { it.isNotBlank() } ?: "Bajang" },
            totalNota = list.size,
            totalOmset = list.sumOf { it.total },
            cashExpected = cashExpected,
            cashCounted = cashCounted,
            difference = cashCounted - cashExpected,
            note = note.trim()
        )
        shiftCloses = listOf(record) + shiftCloses
        prefs.saveShiftCloses(shiftCloses)
        val selisihLabel = if (record.difference < 0) "-${fmtR(-record.difference)}"
            else fmtR(record.difference)
        showToast("Shift ditutup. Selisih kas $selisihLabel tercatat di perangkat.")
        if (logoutAfter) logoutSilently()
    }

    fun setFilter(filter: TimeFilter) {
        activeFilter = filter
    }

    fun setCustomRange(fromMillis: Long?, toMillis: Long?) {
        customFromMillis = fromMillis
        customToMillis = toMillis
        activeFilter = TimeFilter.CUSTOM
    }

    fun deleteTransaction(tx: Transaction, adminUsername: String, adminPassword: String) {
        viewModelScope.launch {
            val res = api.postForm(
                mapOf(
                    "action" to "verifyAdminApproval",
                    "sessionToken" to (session?.sessionToken ?: ""),
                    "adminUsername" to adminUsername,
                    "adminPassword" to adminPassword,
                    "purpose" to "deleteLocalTx",
                    "orderId" to tx.orderId
                )
            )
            val body = res.getOrNull()
            if (body == null) {
                showSimpleDialog(
                    "Gagal",
                    "Tidak bisa verifikasi izin admin (offline/server). Transaksi tidak dihapus."
                )
                return@launch
            }
            if (!body.bool("success")) {
                showSimpleDialog(
                    "Izin admin ditolak",
                    body.str("error").ifEmpty { "verifikasi gagal" }
                )
                return@launch
            }
            localTransactions = localTransactions.filterNot {
                it.orderId == tx.orderId || (tx.serverOrderId != null && it.serverOrderId == tx.serverOrderId)
            }
            saveLocalTransactions()
            showToast("Transaksi dihapus dengan izin admin")
        }
    }

    // ── Pesanan online ──────────────────────────────────────────
    fun fetchOnlineOrders() {
        viewModelScope.launch { fetchOnlineOrdersSuspend() }
    }

    private suspend fun fetchOnlineOrdersSuspend() {
        onlineLoading = true
        onlineError = null
        fetchServerHistorySuspend()
    }

    fun onlineSections(now: Long = System.currentTimeMillis()): Pair<List<OnlineOrder>, List<OnlineOrder>> {
        val online = onlineOrders.filter { it.sumber.uppercase() != "KASIR" }
        val aktif = online.filter { it.status != "Selesai" && it.status != "Batal" }
        val dayStart = todayStart(now)
        val selesai = online.filter { o ->
            o.isDone && (parseIsoTimestamp(o.timestamp)?.let { it >= dayStart } == true)
        }.take(10)
        return aktif to selesai
    }

    fun processOnlineOrder(orderId: String) {
        val o = onlineOrders.firstOrNull { it.orderId == orderId } ?: return
        val now = System.currentTimeMillis()
        val tx = Transaction(
            orderId = o.orderId,
            date = formatDate(now),
            time = formatTime(now),
            items = listOf(
                CartItem(
                    name = o.items.ifEmpty { "Online" },
                    price = o.total,
                    qty = 1,
                    daging = "-"
                )
            ),
            total = o.total,
            payMethod = "online",
            customerName = o.nama,
            synced = true,
            serverOrderId = o.orderId,
            sumber = o.sumber.uppercase(),
            status = o.status
        )
        if (localTransactions.none { it.orderId == o.orderId || it.serverOrderId == o.orderId }) {
            localTransactions = listOf(tx) + localTransactions
            saveLocalTransactions()
        }
        emitPrint(tx, o.nama, o.noWA)
        showToast("Pesanan ${o.orderId} diproses")
    }

    // ── Pengaturan ──────────────────────────────────────────────
    fun saveStrukSettings(settings: StrukSettings) {
        strukSettings = settings
        prefs.saveStrukSettings(settings)
        showToast("Pengaturan struk disimpan!")
    }

}

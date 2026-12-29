package id.thekebabfactory.kasir.data

import id.thekebabfactory.kasir.util.AppJson
import id.thekebabfactory.kasir.util.arr
import id.thekebabfactory.kasir.util.long
import id.thekebabfactory.kasir.util.obj
import id.thekebabfactory.kasir.util.formatDate
import id.thekebabfactory.kasir.util.formatTime
import id.thekebabfactory.kasir.util.parseIsoTimestamp
import id.thekebabfactory.kasir.util.parseRupiah
import id.thekebabfactory.kasir.util.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Klien API native untuk endpoint /api/proxy milik PWA.
 * - GET  ?action=... (getMenu, getCabang, getAllOrders, verifySession)
 * - POST form-urlencoded {action, sessionToken, ...} (newOrderKasir, verifyAdminApproval)
 * - POST JSON {action, ...} (login, verifyOTP, adminRequestOTP)
 */
class Api(private val prefs: Prefs) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun endpoint(): String = prefs.baseUrl.trimEnd('/') + "/api/proxy"

    fun webBase(): String = prefs.baseUrl.trimEnd('/')

    suspend fun get(params: Map<String, String>): Result<JsonObject> = withContext(Dispatchers.IO) {
        runCatching {
            val base = endpoint().toHttpUrlOrNull() ?: throw IOException("URL server tidak valid")
            val url = base.newBuilder().apply {
                params.forEach { (k, v) -> addQueryParameter(k, v) }
            }.build()
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { resp ->
                parseBody(resp.code, resp.body?.string().orEmpty())
            }
        }
    }

    suspend fun postForm(fields: Map<String, String>): Result<JsonObject> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder().apply {
                fields.forEach { (k, v) -> add(k, v) }
            }.build()
            val request = Request.Builder().url(endpoint()).post(form).build()
            client.newCall(request).execute().use { resp ->
                parseBody(resp.code, resp.body?.string().orEmpty())
            }
        }
    }

    suspend fun postJson(body: JsonObject): Result<JsonObject> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(endpoint())
                .post(body.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(request).execute().use { resp ->
                parseBody(resp.code, resp.body?.string().orEmpty())
            }
        }
    }

    private fun parseBody(code: Int, raw: String): JsonObject {
        val text = raw.trim()
        if (text.isEmpty()) throw IOException("Respons server kosong (HTTP $code)")
        val element = runCatching { AppJson.parseToJsonElement(text) }.getOrNull()
            ?: throw IOException(if (code in 200..299) "Respons server tidak valid" else "HTTP $code")
        val obj = element as? JsonObject
            ?: throw IOException(if (code in 200..299) "Respons server tidak valid" else "HTTP $code")
        // Respons non-2xx dengan JSON error tetap dikembalikan agar pesan server bisa ditampilkan.
        return obj
    }

    // ── Parser data API ─────────────────────────────────────────

    fun parseMenu(root: JsonObject): List<Product> {
        val arr = root.arr("menu") ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.str("idProduk").ifEmpty { o.str("id") }
            val name = o.str("nama").ifEmpty { o.str("name") }
            if (id.isEmpty() && name.isEmpty()) return@mapNotNull null
            val varian = LinkedHashMap<String, List<VariantOption>>()
            o.obj("varian")?.forEach { (tipe, v) ->
                val opts = (v as? kotlinx.serialization.json.JsonArray)?.mapNotNull { ve ->
                    val vo = ve as? JsonObject ?: return@mapNotNull null
                    VariantOption(
                        nama = vo.str("nama"),
                        hargaTambah = vo.long("hargaTambah")
                    )
                } ?: emptyList()
                if (opts.isNotEmpty()) varian[tipe] = opts
            }
            val kategori = o.str("kategori")
            Product(
                id = id,
                name = name,
                price = o.long("harga"),
                badge = kategori,
                category = kategori.ifEmpty { "lainnya" }.lowercase(),
                varian = varian
            )
        }
    }

    fun parseBranches(root: JsonObject): List<Branch> {
        val arr = root.arr("cabang") ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.str("idCabang")
            Branch(
                idCabang = id,
                namaCabang = o.str("namaCabang").ifEmpty { id },
                alamat = o.str("alamat")
            )
        }
    }

    fun parseOnlineOrders(root: JsonObject): List<OnlineOrder> {
        val arr = root.arr("orders") ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            OnlineOrder(
                orderId = o.str("orderId"),
                status = o.str("status"),
                nama = o.str("nama"),
                items = o.str("items"),
                total = parseRupiah(o.str("total")),
                sumber = o.str("sumber").ifEmpty { "WEB" },
                timestamp = o.str("timestamp"),
                noWA = o.str("noWA")
            )
        }
    }

    /** Ubah respons getAllOrders menjadi transaksi riwayat/laporan. */
    fun parseServerTransactions(root: JsonObject): List<Transaction> {
        val arr = root.arr("orders") ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val orderId = o.str("orderId").ifEmpty { o.str("id") }
            if (orderId.isEmpty()) return@mapNotNull null
            val tsRaw = o.str("timestamp").ifEmpty { o.str("createdAt") }
            val ts = parseIsoTimestamp(tsRaw)
            val tanggalRaw = o.str("tanggal").ifEmpty { o.str("date") }
            val date = when {
                ts != null -> formatDate(ts)
                tanggalRaw.matches(Regex("""\d{4}-\d{2}-\d{2}.*""")) ->
                    parseIsoTimestamp(tanggalRaw)?.let { formatDate(it) } ?: tanggalRaw
                else -> tanggalRaw
            }
            val time = when {
                ts != null -> formatTime(ts)
                else -> o.str("waktu").ifEmpty { o.str("time") }
            }
            val total = o.long("total").takeIf { it != 0L }
                ?: parseRupiah(o.str("totalBayar"))
            val sumber = o.str("sumber").ifEmpty { "WEB" }.uppercase()
            val pembayaran = o.str("pembayaran").ifEmpty { o.str("payMethod") }.lowercase()
            val payMethod = when {
                pembayaran.contains("qris") -> "qris"
                pembayaran.contains("cash") || pembayaran.contains("tunai") -> "cash"
                sumber == "KASIR" -> "cash"
                else -> "online"
            }
            val itemsText = o.arr("items")?.joinToString(", ") { itemEl ->
                val io = itemEl as? JsonObject
                if (io == null) itemEl.toString().trim('"')
                else {
                    val nama = io.str("nama").ifEmpty { io.str("name") }
                    val qty = io.long("qty").takeIf { it > 0 } ?: 1L
                    if (nama.isEmpty()) "" else "${nama}x$qty"
                }
            }?.takeIf { it.isNotBlank() } ?: o.str("items")
            Transaction(
                orderId = orderId,
                date = date,
                time = time,
                items = if (itemsText.isBlank()) emptyList() else listOf(
                    CartItem(name = itemsText, price = total, qty = 1, daging = "-")
                ),
                total = total,
                payMethod = payMethod,
                customerName = o.str("nama").ifEmpty { o.str("customerName") },
                customerWA = o.str("noWA").ifEmpty { o.str("customerWA") },
                synced = true,
                serverOrderId = orderId,
                sumber = sumber,
                status = o.str("status")
            )
        }
    }
}

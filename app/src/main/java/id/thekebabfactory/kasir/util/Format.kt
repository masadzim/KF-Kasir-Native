package id.thekebabfactory.kasir.util

import id.thekebabfactory.kasir.data.Transaction
import id.thekebabfactory.kasir.data.TimeFilter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.Random
import kotlin.math.abs

private val ID_LOCALE = Locale("id", "ID")

fun formatThousands(n: Long): String {
    val raw = abs(n).toString()
    val sb = StringBuilder()
    for ((i, ch) in raw.withIndex()) {
        if (i > 0 && (raw.length - i) % 3 == 0) sb.append('.')
        sb.append(ch)
    }
    return if (n < 0) "-$sb" else sb.toString()
}

/** fmtR di PWA: 'Rp ' + angka dengan pemisah ribuan titik. */
fun fmtR(n: Long): String = "Rp " + formatThousands(if (n < 0) 0 else n)

/** parseRupiah di PWA: ambil semua digit dari string. */
fun parseRupiah(s: String?): Long =
    s?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }?.toLongOrNull() ?: 0L

fun formatDate(ms: Long): String = SimpleDateFormat("dd/MM/yyyy", ID_LOCALE).format(Date(ms))

fun formatTime(ms: Long): String = SimpleDateFormat("HH.mm", ID_LOCALE).format(Date(ms))

fun generateOrderId(ms: Long = System.currentTimeMillis()): String {
    val cal = Calendar.getInstance()
    cal.timeInMillis = ms
    val yy = cal.get(Calendar.YEAR) % 100
    val mm = cal.get(Calendar.MONTH) + 1
    val dd = cal.get(Calendar.DAY_OF_MONTH)
    val rand = 1000 + Random().nextInt(9000)
    return "KF-" + String.format(Locale.US, "%02d%02d", yy, mm) +
        String.format(Locale.US, "%02d", dd) + "-$rand"
}

fun todayStart(ms: Long = System.currentTimeMillis()): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = ms
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

fun startOfDayMillis(year: Int, monthZeroBased: Int, day: Int): Long {
    val cal = Calendar.getInstance()
    cal.clear()
    cal.set(year, monthZeroBased, day, 0, 0, 0)
    return cal.timeInMillis
}

fun endOfDayMillis(year: Int, monthZeroBased: Int, day: Int): Long {
    val cal = Calendar.getInstance()
    cal.clear()
    cal.set(year, monthZeroBased, day, 23, 59, 59)
    cal.set(Calendar.MILLISECOND, 999)
    return cal.timeInMillis
}

fun parseIdDate(dateStr: String): Long {
    val parts = dateStr.split('/')
    return if (parts.size == 3) {
        val d = parts[0].toIntOrNull()
        val m = parts[1].toIntOrNull()
        val y = parts[2].toIntOrNull()
        if (d != null && m != null && y != null) {
            val cal = Calendar.getInstance()
            cal.clear()
            cal.set(y, m - 1, d)
            cal.timeInMillis
        } else System.currentTimeMillis()
    } else System.currentTimeMillis()
}

fun parseIsoTimestamp(raw: String): Long? {
    if (raw.isBlank()) return null
    // ISO-8601 dari server (mis. 2026-12-29T07:00:00.000Z)
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd"
    )
    for (p in patterns) {
        val res = runCatching {
            val fmt = SimpleDateFormat(p, Locale.US)
            fmt.isLenient = false
            fmt.parse(raw)?.time
        }.getOrNull()
        if (res != null) return res
    }
    return null
}

/**
 * Logika getFilteredTransactions() PWA.
 * fromMillis/toMillis dipakai hanya untuk filter CUSTOM (batas inklusif).
 */
fun filterTransactions(
    list: List<Transaction>,
    filter: TimeFilter,
    fromMillis: Long? = null,
    toMillis: Long? = null,
    now: Long = System.currentTimeMillis()
): List<Transaction> {
    val todayStr = formatDate(now)
    val yestCal = Calendar.getInstance().also {
        it.timeInMillis = now
        it.add(Calendar.DAY_OF_YEAR, -1)
    }
    val yesterdayStr = formatDate(yestCal.timeInMillis)
    val nowCal = Calendar.getInstance().also { it.timeInMillis = now }
    return list.filter { tx ->
        when (filter) {
            TimeFilter.ALL -> true
            TimeFilter.TODAY -> tx.date == todayStr
            TimeFilter.YESTERDAY -> tx.date == yesterdayStr
            TimeFilter.CUSTOM -> {
                val txDate = parseIdDate(tx.date)
                if (fromMillis != null && txDate < fromMillis) return@filter false
                if (toMillis != null && txDate > toMillis) return@filter false
                true
            }
            TimeFilter.WEEKLY -> {
                val txDate = parseIdDate(tx.date)
                val d = (now - txDate).toDouble() / 86400000.0
                d >= -1.0 && d <= 7.0
            }
            TimeFilter.MONTHLY -> {
                val txDate = parseIdDate(tx.date)
                val c = Calendar.getInstance().also { it.timeInMillis = txDate }
                c.get(Calendar.MONTH) == nowCal.get(Calendar.MONTH) &&
                    c.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
            }
        }
    }
}

val AppJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = true
    coerceInputValues = true
}

fun JsonObject.str(key: String): String {
    val el = this[key]
    return when (el) {
        null -> ""
        is JsonPrimitive -> el.contentOrNull ?: ""
        else -> el.toString()
    }
}

fun JsonObject.strOrNull(key: String): String? =
    if (this[key] == null || this[key] is kotlinx.serialization.json.JsonNull) null else str(key)

fun JsonObject.long(key: String): Long {
    val el = this[key] as? JsonPrimitive ?: return 0L
    return el.contentOrNull?.let { c ->
        c.toLongOrNull() ?: c.toDoubleOrNull()?.toLong() ?: parseRupiah(c)
    } ?: 0L
}

fun JsonObject.bool(key: String): Boolean {
    val el = this[key] as? JsonPrimitive ?: return false
    return el.booleanOrNull ?: (el.contentOrNull == "true" || el.contentOrNull == "1")
}

fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

fun JsonElement.primitiveText(): String = (this as? JsonPrimitive)?.contentOrNull ?: ""

package id.thekebabfactory.kasir.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Penyimpanan lokal native. Key & bentuk data mengikuti localStorage PWA:
 * kf_session, kf_transactions, kf_order_queue, kf_struk_settings.
 */
class Prefs(context: Context) {

    private val sp = context.applicationContext.getSharedPreferences("kf_kasir", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    /** Alamat server internal aplikasi; tidak ditampilkan/diedit dari UI kasir. */
    val baseUrl: String = DEFAULT_BASE_URL

    init {
        // Abaikan dan bersihkan alamat server lama yang pernah tersimpan dari UI.
        if (sp.contains(KEY_BASE_URL)) sp.edit().remove(KEY_BASE_URL).apply()
    }

    fun loadSession(): Session? {
        val raw = sp.getString(KEY_SESSION, null) ?: return null
        return runCatching { json.decodeFromString<Session>(raw) }.getOrNull()
    }

    fun saveSession(session: Session?) {
        if (session == null) sp.edit().remove(KEY_SESSION).apply()
        else sp.edit().putString(KEY_SESSION, json.encodeToString(session)).apply()
    }

    fun loadTransactions(): List<Transaction> {
        val raw = sp.getString(KEY_TRANSACTIONS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<Transaction>>(raw) }.getOrDefault(emptyList())
    }

    fun saveTransactions(list: List<Transaction>) {
        sp.edit().putString(KEY_TRANSACTIONS, json.encodeToString(list)).apply()
    }

    fun loadQueue(): List<QueuedOrder> {
        val raw = sp.getString(KEY_QUEUE, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<QueuedOrder>>(raw) }.getOrDefault(emptyList())
    }

    fun saveQueue(list: List<QueuedOrder>) {
        sp.edit().putString(KEY_QUEUE, json.encodeToString(list)).apply()
    }

    fun loadStrukSettings(): StrukSettings {
        val raw = sp.getString(KEY_STRUK, null)
        val saved = raw?.let { runCatching { json.decodeFromString<StrukSettings>(it) }.getOrNull() }
        val base = saved ?: StrukSettings()
        val def = StrukSettings()
        // Migrasi default lama ke identitas resmi (sama seperti getStrukSettings di PWA).
        var namaToko = base.namaToko
        var alamat = base.alamat
        var wa = base.wa
        if (namaToko.isNotEmpty() &&
            namaToko.uppercase().replace(Regex("\\s+"), " ").trim() == "KEBAB FACTORY"
        ) namaToko = def.namaToko
        if (alamat.lowercase().contains("grilled passion")) alamat = def.alamat
        if (wa == "0813-5768-3151") wa = def.wa
        return base.copy(namaToko = namaToko, alamat = alamat, wa = wa)
    }

    /** Riwayat tutup shift tersimpan lokal saja; database tidak diubah. */
    fun loadShiftCloses(): List<ShiftCloseRecord> {
        val raw = sp.getString(KEY_SHIFT_CLOSES, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<ShiftCloseRecord>>(raw) }
            .getOrDefault(emptyList())
    }

    fun saveShiftCloses(list: List<ShiftCloseRecord>) {
        sp.edit().putString(KEY_SHIFT_CLOSES, json.encodeToString(list)).apply()
    }

    fun saveStrukSettings(settings: StrukSettings) {
        sp.edit().putString(KEY_STRUK, json.encodeToString(settings)).apply()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://www.thekebabfactory.biz.id"
        private const val KEY_BASE_URL = "kf_base_url"
        private const val KEY_SESSION = "kf_session"
        private const val KEY_TRANSACTIONS = "kf_transactions"
        private const val KEY_QUEUE = "kf_order_queue"
        private const val KEY_STRUK = "kf_struk_settings"
        private const val KEY_SHIFT_CLOSES = "kf_shift_closes"
    }
}

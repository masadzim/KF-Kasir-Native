package id.thekebabfactory.kasir.data

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class Session(
    val sessionToken: String = "",
    val userId: String = "",
    val nama: String = "",
    val role: String = "",
    val idCabang: String? = null,
    val loginAt: String = "",
    val username: String = ""
) {
    val isValid: Boolean
        get() = sessionToken.isNotBlank() && (role == "kasir" || role == "admin")
}

/**
 * Fondasi peran kasir profesional (tahap aman): peran dibaca dari sesi yang
 * sudah ada, tanpa mengubah database. Administrator tidak dikunci apa pun;
 * kasir tidak melihat menu Laporan omset. Penyaringan data per cabang dan
 * audit trail server menyusul setelah akun kasir + OTP aktif.
 */
enum class KasirRole(val label: String) {
    ADMINISTRATOR("Administrator"),
    KASIR("Kasir")
}

val Session.kasirRole: KasirRole
    get() = if (role.equals("admin", ignoreCase = true) ||
        role.equals("administrator", ignoreCase = true)
    ) KasirRole.ADMINISTRATOR else KasirRole.KASIR

val Session.isAdministrator: Boolean get() = kasirRole == KasirRole.ADMINISTRATOR

/** Label peran untuk UI: role "admin" dari server tampil sebagai "Administrator". */
val Session.roleLabel: String get() = kasirRole.label

/** Laporan omset hanya untuk administrator; kasir memakai Tutup Shift. */
val Session.canSeeReports: Boolean get() = isAdministrator

/** Catatan tutup shift lokal di perangkat (belum dikirim ke database). */
@Serializable
data class ShiftCloseRecord(
    val id: String = "",
    val closedAt: String = "",
    val kasirName: String = "",
    val username: String = "",
    val role: String = "",
    val cabang: String = "",
    val totalNota: Int = 0,
    val totalOmset: Long = 0,
    val cashExpected: Long = 0,
    val cashCounted: Long = 0,
    val difference: Long = 0,
    val note: String = ""
)

@Serializable
data class VariantOption(
    val nama: String = "",
    val hargaTambah: Long = 0
)

@Serializable
data class Product(
    val id: String = "",
    val name: String = "",
    val price: Long = 0,
    val badge: String = "",
    val category: String = "lainnya",
    val varian: Map<String, List<VariantOption>> = emptyMap()
) {
    val varianTipes: List<String> get() = varian.keys.toList()
}

@Serializable
data class CartItem(
    val id: String = "",
    val name: String = "",
    val price: Long = 0,
    val varianLabel: String = "",
    val qty: Int = 1,
    val note: String = "",
    val daging: String = "-"
) {
    val subtotal: Long get() = price * qty
}

@Serializable
data class Transaction(
    val orderId: String = "",
    val date: String = "",
    val time: String = "",
    val items: List<CartItem> = emptyList(),
    val total: Long = 0,
    val payMethod: String = "cash",
    val customerName: String = "",
    val customerWA: String = "",
    val synced: Boolean = false,
    val serverOrderId: String? = null,
    val sumber: String = "",
    val status: String = ""
)

@Serializable
data class QueuedOrder(
    val data: String = "",
    val lokalOrderId: String = "",
    val waktu: String = "",
    val total: Long = 0
)

@Serializable
data class StrukSettings(
    val logo: String = "",
    val namaToko: String = "THE KEBAB FACTORY",
    val alamat: String = "Jl. Raya Bajang (Timur Qoni'), Bajang, Mlarak, Ponorogo 63472",
    val website: String = "thekebabfactory.biz.id",
    val wa: String = "0856-3099-912",
    val footer: String = "Terima kasih sudah memesan!\n#KebabFactoryPonorogo"
)

data class OnlineOrder(
    val orderId: String = "",
    val status: String = "",
    val nama: String = "",
    val items: String = "",
    val total: Long = 0,
    val sumber: String = "WEB",
    val timestamp: String = "",
    val noWA: String = ""
) {
    val isDone: Boolean get() = status == "Selesai" || status == "Batal"
}

data class Branch(
    val idCabang: String = "",
    val namaCabang: String = "",
    val alamat: String = ""
)

enum class TimeFilter(val label: String) {
    TODAY("Hari Ini"),
    YESTERDAY("Kemarin"),
    WEEKLY("Minggu Ini"),
    MONTHLY("Bulan Ini"),
    ALL("Semua"),
    CUSTOM("Tanggal Tertentu")
}

enum class ReceiptAction { PRINT, SHARE }

/** Rincian penjualan satu menu pada laporan (qty terjual + jumlah rupiah). */
data class MenuSalesSummary(
    val name: String,
    val qty: Int,
    val revenue: Long
)

/** Pekerjaan cetak/bagikan laporan penjualan A4 (thermal untuk Cetak, PDF A4 untuk Share). */
data class ReportJob(
    val transactions: List<Transaction>,
    val periodLabel: String,
    val settings: StrukSettings,
    val kasirName: String,
    val action: ReceiptAction = ReceiptAction.PRINT
)

data class PrintJob(
    val tx: Transaction,
    val customerName: String,
    val customerWA: String,
    val settings: StrukSettings,
    val action: ReceiptAction = ReceiptAction.PRINT
)

data class ToastMsg(val id: Long, val text: String)

data class DialogSpec(
    val title: String,
    val message: String,
    val confirmText: String = "OK",
    val dismissText: String? = null,
    val onConfirm: (() -> Unit)? = null,
    val onDismiss: (() -> Unit)? = null
)

fun PaymentMethodLabel(payMethod: String): String = when (payMethod) {
    "cash" -> "TUNAI"
    "qris" -> "QRIS"
    else -> "ONLINE"
}

fun capitalizeCategory(cat: String): String {
    val normalized = cat.trim().lowercase(Locale.ROOT)
        .removeSuffix(" bid").trim()
    if (normalized.isEmpty()) return cat
    return normalized.split(Regex("\\s+")).joinToString(" ") { word ->
        word.replaceFirstChar { it.uppercase(Locale.ROOT) }
    }
}

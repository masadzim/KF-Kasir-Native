package id.thekebabfactory.kasir.print

import id.thekebabfactory.kasir.data.PaymentMethodLabel
import id.thekebabfactory.kasir.data.StrukSettings
import id.thekebabfactory.kasir.data.Transaction
import java.io.ByteArrayOutputStream

/**
 * Generator perintah ESC/POS 58mm (32 kolom), port langsung dari buildEscPos() PWA.
 */
object EscPos {
    const val COLS = 32

    fun padLR(l: String, r: String, cols: Int = COLS): String {
        val g = cols - l.length - r.length
        return if (g > 0) l + " ".repeat(g) + r
        else l.substring(0, (cols - r.length - 1).coerceAtLeast(0)) + " " + r
    }

    fun feeLabel(amount: Long): String = "Rp" + (amount / 1000) + "rb"

    fun footerLines(footer: String): List<String> =
        footer.replace("\\n", "\n").split("\n")

    fun build(tx: Transaction, cName: String, cWA: String, s: StrukSettings): ByteArray {
        val out = ByteArrayOutputStream()

        fun cmd(vararg b: Int) {
            out.write(ByteArray(b.size) { b[it].toByte() })
        }

        fun txt(v: String) {
            out.write((v + "\n").toByteArray(Charsets.UTF_8))
        }

        fun sep() = txt("-".repeat(COLS))
        fun dsp() = txt("=".repeat(COLS))

        val met = PaymentMethodLabel(tx.payMethod)

        // Header
        cmd(0x1B, 0x40)
        cmd(0x1B, 0x61, 0x01)
        cmd(0x1B, 0x45, 0x01)
        cmd(0x1D, 0x21, 0x11)
        txt(s.namaToko)
        cmd(0x1D, 0x21, 0x00)
        txt("Jl. Raya Bajang (Timur Qoni')")
        txt("Bajang, Mlarak, Ponorogo 63472")
        txt(s.website.ifEmpty { "thekebabfactory.biz.id" })
        txt("WA: " + s.wa)
        cmd(0x1B, 0x45, 0x00)
        dsp()
        cmd(0x1B, 0x61, 0x00)

        txt("No  : " + tx.orderId.ifEmpty { "-" })
        txt("Tgl : " + tx.date + " " + tx.time)
        txt("Kasir: Kasir")
        if (cName.isNotEmpty()) txt("Nama : " + cName)
        if (cWA.isNotEmpty()) txt("WA   : " + cWA)
        txt("Bayar: " + met)
        sep()

        tx.items.forEach { item ->
            val nm = item.name.substring(0, minOf(item.name.length, COLS - 7))
            val hs = feeLabel(item.price)
            cmd(0x1B, 0x45, 0x01)
            txt(padLR("${item.qty}x $nm", hs))
            cmd(0x1B, 0x45, 0x00)
            if (item.daging.isNotEmpty() && item.daging != "Online" && item.daging != "-") {
                txt("  " + item.daging)
            }
            if (item.note.isNotEmpty()) txt("  Ket: " + item.note)
        }

        sep()
        cmd(0x1B, 0x45, 0x01)
        txt(padLR("TOTAL", feeLabel(tx.total)))
        cmd(0x1B, 0x45, 0x00)
        dsp()
        cmd(0x1B, 0x61, 0x01)
        footerLines(s.footer).forEach { txt(it) }
        cmd(0x0A)
        cmd(0x0A)
        cmd(0x0A)
        cmd(0x1D, 0x56, 0x41, 0x05)

        return out.toByteArray()
    }
}

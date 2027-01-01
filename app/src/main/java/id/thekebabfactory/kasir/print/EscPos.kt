package id.thekebabfactory.kasir.print

import id.thekebabfactory.kasir.data.PaymentMethodLabel
import id.thekebabfactory.kasir.data.StrukSettings
import id.thekebabfactory.kasir.data.MenuSalesSummary
import id.thekebabfactory.kasir.data.Transaction
import id.thekebabfactory.kasir.util.fmtR
import java.io.ByteArrayOutputStream

/**
 * Generator perintah ESC/POS full paper.
 * Default 58mm = 32 kolom Font A / area cetak 384 dot; 80mm = 48 kolom / 576 dot.
 * Margin kiri dan area cetak diatur eksplisit agar teks memenuhi lebar kertas.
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

    fun wrapText(text: String, cols: Int = COLS): List<String> {
        val out = ArrayList<String>()
        for (paragraph in text.replace("\\n", "\n").split("\n")) {
            if (paragraph.isEmpty()) { out.add(""); continue }
            var rest = paragraph.trim()
            while (rest.length > cols) {
                val cut = rest.lastIndexOf(' ', cols).takeIf { it > cols / 2 } ?: cols
                out.add(rest.substring(0, cut).trimEnd())
                rest = rest.substring(cut).trimStart()
            }
            out.add(rest)
        }
        return out
    }

    fun build(
        tx: Transaction,
        cName: String,
        cWA: String,
        s: StrukSettings,
        cols: Int = COLS
    ): ByteArray {
        val out = ByteArrayOutputStream()

        fun cmd(vararg b: Int) {
            out.write(ByteArray(b.size) { b[it].toByte() })
        }

        fun txt(v: String) {
            out.write((v + "\n").toByteArray(Charsets.UTF_8))
        }

        fun sep() = txt("-".repeat(cols))
        fun dsp() = txt("=".repeat(cols))

        val met = PaymentMethodLabel(tx.payMethod)

        // Header full paper: reset, margin kiri 0, area cetak selebar kertas.
        cmd(0x1B, 0x40)
        cmd(0x1D, 0x4C, 0x00, 0x00) // GS L: left margin 0
        val printWidthDots = if (cols >= 48) 576 else 384
        cmd(0x1D, 0x57, printWidthDots and 0xFF, (printWidthDots shr 8) and 0xFF) // GS W
        cmd(0x1B, 0x33, 28) // line spacing rapat terbaca
        cmd(0x1B, 0x61, 0x01)
        cmd(0x1B, 0x45, 0x01)
        cmd(0x1D, 0x21, 0x11)
        wrapText(s.namaToko, cols / 2).forEach { txt(it) }
        cmd(0x1D, 0x21, 0x00)
        wrapText(s.alamat, cols).forEach { txt(it) }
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
            val subtotal = fmtR(item.price * item.qty)
            cmd(0x1B, 0x45, 0x01)
            wrapText("${item.qty}x ${item.name}", cols).forEach { txt(it) }
            txt(padLR("  ${item.qty} x ${fmtR(item.price)}", subtotal, cols))
            cmd(0x1B, 0x45, 0x00)
            if (item.daging.isNotEmpty() && item.daging != "Online" && item.daging != "-") {
                txt("  " + item.daging)
            }
            if (item.note.isNotEmpty()) txt("  Ket: " + item.note)
        }

        sep()
        cmd(0x1B, 0x45, 0x01)
        txt(padLR("TOTAL", fmtR(tx.total), cols))
        cmd(0x1B, 0x45, 0x00)
        dsp()
        cmd(0x1B, 0x61, 0x01)
        footerLines(s.footer).flatMap { wrapText(it, cols) }.forEach { txt(it) }
        cmd(0x0A)
        cmd(0x0A)
        cmd(0x0A)
        cmd(0x1D, 0x56, 0x41, 0x05)

        return out.toByteArray()
    }

    /**
     * Laporan penjualan ringkas untuk printer thermal (tombol Cetak di Laporan).
     * Bentuk A4 berkop surat adalah jalur Share (ReportPdf), bukan jalur ini.
     */
    fun buildReport(
        periodLabel: String,
        lines: List<MenuSalesSummary>,
        totalOmset: Long,
        totalNota: Int,
        s: StrukSettings,
        cols: Int = COLS
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun cmd(vararg b: Int) { out.write(ByteArray(b.size) { b[it].toByte() }) }
        fun txt(v: String) { out.write((v + "\n").toByteArray(Charsets.UTF_8)) }
        fun sep() = txt("-".repeat(cols))
        fun dsp() = txt("=".repeat(cols))

        cmd(0x1B, 0x40)
        cmd(0x1D, 0x4C, 0x00, 0x00)
        val printWidthDots = if (cols >= 48) 576 else 384
        cmd(0x1D, 0x57, printWidthDots and 0xFF, (printWidthDots shr 8) and 0xFF)
        cmd(0x1B, 0x33, 28)
        cmd(0x1B, 0x61, 0x01)
        cmd(0x1B, 0x45, 0x01)
        cmd(0x1D, 0x21, 0x11)
        wrapText(s.namaToko, cols / 2).forEach { txt(it) }
        cmd(0x1D, 0x21, 0x00)
        wrapText(s.alamat, cols).forEach { txt(it) }
        txt(s.website.ifEmpty { "thekebabfactory.biz.id" })
        txt("WA: " + s.wa)
        dsp()
        txt("LAPORAN PENJUALAN")
        cmd(0x1B, 0x45, 0x00)
        wrapText(periodLabel, cols).forEach { txt(it) }
        cmd(0x1B, 0x61, 0x00)
        sep()
        if (lines.isEmpty()) {
            txt("Belum ada penjualan pada periode ini.")
        } else {
            lines.forEach { line ->
                cmd(0x1B, 0x45, 0x01)
                wrapText(line.name, cols).forEach { txt(it) }
                cmd(0x1B, 0x45, 0x00)
                txt(padLR("  ${line.qty} pcs", fmtR(line.revenue), cols))
            }
        }
        sep()
        txt(padLR("Total Nota", totalNota.toString(), cols))
        txt(padLR("Total Terjual", "${lines.sumOf { it.qty }} pcs", cols))
        cmd(0x1B, 0x45, 0x01)
        txt(padLR("TOTAL OMSET", fmtR(totalOmset), cols))
        cmd(0x1B, 0x45, 0x00)
        dsp()
        cmd(0x0A); cmd(0x0A); cmd(0x0A)
        cmd(0x1D, 0x56, 0x41, 0x05)
        return out.toByteArray()
    }
}

package id.thekebabfactory.kasir.print

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import id.thekebabfactory.kasir.data.MenuSalesSummary
import id.thekebabfactory.kasir.data.PaymentMethodLabel
import id.thekebabfactory.kasir.data.StrukSettings
import id.thekebabfactory.kasir.data.Transaction
import id.thekebabfactory.kasir.util.aggregateMenuSales
import id.thekebabfactory.kasir.util.fmtR
import id.thekebabfactory.kasir.util.formatDate
import id.thekebabfactory.kasir.util.formatTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Laporan penjualan A4 berkop surat standar industri, diekspor & dibagikan
 * langsung sebagai file PDF (tombol Share di Laporan).
 * Sengaja TIDAK lewat PrintManager agar ukuran halaman file persis A4
 * (595 x 842 pt) dan kop/tabel tidak diskalakan dialog cetak Android.
 * Tombol Cetak laporan tetap jalur thermal ESC/POS (PrinterManager.printReport).
 */
object ReportPdf {

    private const val PAGE_W = 595f // A4 portrait, point
    private const val PAGE_H = 842f
    private const val MARGIN = 48f
    private const val CONTENT_W = PAGE_W - MARGIN * 2
    private const val BOTTOM_LIMIT = PAGE_H - 56f

    private val ORANGE = Color.rgb(0xE8, 0x5D, 0x04)
    private val DARK = Color.rgb(0x1E, 0x29, 0x3B)
    private val MUTED = Color.rgb(0x64, 0x74, 0x8B)
    private val HEADER_BG = Color.rgb(0x1E, 0x29, 0x3B)
    private val ZEBRA = Color.rgb(0xF8, 0xFA, 0xFC)
    private val BORDER = Color.rgb(0xE2, 0xE8, 0xF0)

    suspend fun shareReportPdf(
        context: Context,
        transactions: List<Transaction>,
        periodLabel: String,
        settings: StrukSettings,
        kasirName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val wordmark = loadAssetBitmap(context, "logo_wordmark_bw.png")
            val mascot = loadAssetBitmap(context, "mas_aladin_bw.png")
            val bytes = buildPdf(transactions, periodLabel, settings, kasirName, wordmark, mascot)
            val stamp = formatDate(System.currentTimeMillis()).replace("/", "-")
            val dir = File(context.cacheDir, "laporan").apply { mkdirs() }
            val file = File(dir, "Laporan-Penjualan_$stamp.pdf")
            file.writeBytes(bytes)

            withContext(Dispatchers.Main) {
                val activity = context.findActivity() ?: context
                val uri = FileProvider.getUriForFile(
                    activity,
                    activity.packageName + ".fileprovider",
                    file
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Laporan Penjualan $periodLabel")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                activity.startActivity(Intent.createChooser(intent, "Bagikan / simpan laporan PDF A4"))
            }
            Unit
        }
    }

    private fun paint(size: Float, bold: Boolean, color: Int, align: Paint.Align = Paint.Align.LEFT): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            else Typeface.SANS_SERIF
            textAlign = align
        }

    private fun wrap(text: String, p: Paint, maxWidth: Float): List<String> {
        val out = ArrayList<String>()
        for (paragraph in text.replace("\\n", "\n").split("\n")) {
            if (paragraph.isEmpty()) {
                out.add("")
                continue
            }
            var rest = paragraph.trim()
            while (rest.isNotEmpty() && p.measureText(rest) > maxWidth) {
                val count = p.breakText(rest, 0, rest.length, true, maxWidth, null)
                    .coerceAtLeast(1)
                var cut = rest.lastIndexOf(' ', count)
                if (cut <= 0) cut = count
                out.add(rest.substring(0, cut).trimEnd())
                rest = rest.substring(cut).trimStart()
            }
            if (rest.isNotEmpty()) out.add(rest)
        }
        return out
    }

    private class Pager(private val doc: PdfDocument) {
        var pageNumber = 0
        lateinit var canvas: Canvas
        var y = MARGIN

        fun newPage() {
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(PAGE_W.toInt(), PAGE_H.toInt(), pageNumber).create()
            val page = doc.startPage(info)
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            y = MARGIN
            currentPage = page
        }

        private lateinit var currentPage: PdfDocument.Page

        fun finishPage(footerText: String) {
            val p = paint(8f, false, MUTED, Paint.Align.CENTER)
            canvas.drawText(footerText, PAGE_W / 2f, PAGE_H - 32f, p)
            val pn = paint(8f, false, MUTED, Paint.Align.RIGHT)
            canvas.drawText("Halaman $pageNumber", PAGE_W - MARGIN, PAGE_H - 32f, pn)
            doc.finishPage(currentPage)
        }
    }

    private fun buildPdf(
        transactions: List<Transaction>,
        periodLabel: String,
        s: StrukSettings,
        kasirName: String,
        wordmark: Bitmap?,
        mascot: Bitmap?
    ): ByteArray {
        val lines = aggregateMenuSales(transactions)
        val totalOmset = transactions.sumOf { it.total }
        val totalPcs = lines.sumOf { it.qty }
        val now = System.currentTimeMillis()
        val footerText = "${s.namaToko} · ${s.website.ifEmpty { "thekebabfactory.biz.id" }} · WA ${s.wa}"

        val doc = PdfDocument()
        val pager = Pager(doc)
        pager.newPage()

        fun ensureSpace(needed: Float, repeatTableHeader: Boolean = false) {
            if (pager.y + needed > BOTTOM_LIMIT) {
                pager.finishPage(footerText)
                pager.newPage()
                if (repeatTableHeader) drawTableHeader(pager)
            }
        }

        // ── Kop surat standar industri ─────────────────────────────
        var kopBottom = MARGIN
        val logo = wordmark ?: mascot
        var textX = MARGIN
        if (logo != null) {
            val logoW = 150f
            val logoH = logoW * logo.height.toFloat() / logo.width.toFloat()
            pager.canvas.drawBitmap(
                logo, null,
                RectF(MARGIN, MARGIN, MARGIN + logoW, MARGIN + logoH),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            kopBottom = maxOf(kopBottom, MARGIN + logoH)
            textX = MARGIN + logoW + 16f
        }
        var ty = MARGIN + 14f
        pager.canvas.drawText(s.namaToko, textX, ty, paint(17f, true, DARK))
        ty += 15f
        for (line in wrap(s.alamat, paint(9.5f, false, MUTED), PAGE_W - MARGIN - textX)) {
            pager.canvas.drawText(line, textX, ty, paint(9.5f, false, MUTED))
            ty += 12f
        }
        pager.canvas.drawText(
            "${s.website.ifEmpty { "thekebabfactory.biz.id" }}  ·  WA: ${s.wa}",
            textX, ty, paint(9.5f, false, MUTED)
        )
        ty += 12f
        kopBottom = maxOf(kopBottom, ty)
        pager.y = kopBottom + 8f
        // Garis kop ganda: tebal oranye + tipis gelap.
        pager.canvas.drawRect(
            MARGIN, pager.y, PAGE_W - MARGIN, pager.y + 2.6f,
            Paint().apply { color = ORANGE }
        )
        pager.canvas.drawRect(
            MARGIN, pager.y + 4.4f, PAGE_W - MARGIN, pager.y + 5.2f,
            Paint().apply { color = DARK }
        )
        pager.y += 26f

        // ── Judul & meta ───────────────────────────────────────────
        pager.canvas.drawText(
            "LAPORAN PENJUALAN", PAGE_W / 2f, pager.y,
            paint(15f, true, DARK, Paint.Align.CENTER)
        )
        pager.y += 18f
        pager.canvas.drawText(
            "Periode: $periodLabel", PAGE_W / 2f, pager.y,
            paint(10.5f, false, MUTED, Paint.Align.CENTER)
        )
        pager.y += 14f
        pager.canvas.drawText(
            "Dicetak: ${formatDate(now)} ${formatTime(now)} WIB" +
                if (kasirName.isNotBlank()) "  ·  Kasir: $kasirName" else "",
            PAGE_W / 2f, pager.y,
            paint(9.5f, false, MUTED, Paint.Align.CENTER)
        )
        pager.y += 22f

        // ── Ringkasan ──────────────────────────────────────────────
        val boxH = 52f
        pager.canvas.drawRoundRect(
            RectF(MARGIN, pager.y, PAGE_W - MARGIN, pager.y + boxH), 8f, 8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ZEBRA }
        )
        pager.canvas.drawRoundRect(
            RectF(MARGIN, pager.y, PAGE_W - MARGIN, pager.y + boxH), 8f, 8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = BORDER
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
        )
        val colW = CONTENT_W / 3f
        val summary = listOf(
            "Total Omset" to fmtR(totalOmset),
            "Total Nota" to transactions.size.toString(),
            "Total Terjual" to "$totalPcs pcs"
        )
        summary.forEachIndexed { i, (label, value) ->
            val cx = MARGIN + colW * i + colW / 2f
            pager.canvas.drawText(label, cx, pager.y + 20f, paint(9f, false, MUTED, Paint.Align.CENTER))
            pager.canvas.drawText(value, cx, pager.y + 40f, paint(14f, true, DARK, Paint.Align.CENTER))
        }
        pager.y += boxH + 20f

        // ── Tabel rincian terjual per menu ─────────────────────────
        pager.canvas.drawText("Rincian Terjual per Menu", MARGIN, pager.y, paint(12f, true, DARK))
        pager.y += 10f
        drawTableHeader(pager)

        if (lines.isEmpty()) {
            ensureSpace(28f)
            pager.canvas.drawText(
                "Belum ada penjualan pada periode ini.", PAGE_W / 2f, pager.y + 18f,
                paint(10.5f, false, MUTED, Paint.Align.CENTER)
            )
            pager.y += 28f
        } else {
            lines.forEachIndexed { index, line ->
                val nameLines = wrap(line.name, paint(10.5f, false, DARK), COL_MENU_W - 16f)
                val rowH = maxOf(24f, nameLines.size * 13f + 10f)
                ensureSpace(rowH, repeatTableHeader = true)
                drawTableRow(pager, index, line, nameLines, rowH)
            }
            // Baris total
            ensureSpace(28f, repeatTableHeader = true)
            val totalY = pager.y
            pager.canvas.drawRect(
                MARGIN, totalY, PAGE_W - MARGIN, totalY + 28f,
                Paint().apply { color = Color.rgb(0xFF, 0xF3, 0xE0) }
            )
            pager.canvas.drawText("TOTAL", MARGIN + COL_NO_W + 8f, totalY + 18f, paint(10.5f, true, DARK))
            pager.canvas.drawText(
                totalPcs.toString(), MARGIN + COL_NO_W + COL_MENU_W + COL_QTY_W - 10f,
                totalY + 18f, paint(10.5f, true, DARK, Paint.Align.RIGHT)
            )
            pager.canvas.drawText(
                fmtR(lines.sumOf { it.revenue }), PAGE_W - MARGIN - 10f,
                totalY + 18f, paint(10.5f, true, DARK, Paint.Align.RIGHT)
            )
            pager.y += 28f
        }
        pager.y += 18f

        // ── Rincian pembayaran ─────────────────────────────────────
        val byPay = transactions.groupBy { PaymentMethodLabel(it.payMethod) }
        if (byPay.isNotEmpty()) {
            ensureSpace(30f + byPay.size * 16f)
            pager.canvas.drawText("Rincian Pembayaran", MARGIN, pager.y, paint(12f, true, DARK))
            pager.y += 18f
            for ((label, list) in byPay.entries.sortedByDescending { it.value.sumOf { tx -> tx.total } }) {
                pager.canvas.drawText(
                    "$label (${list.size} nota)", MARGIN + 8f, pager.y,
                    paint(10.5f, false, DARK)
                )
                pager.canvas.drawText(
                    fmtR(list.sumOf { it.total }), PAGE_W - MARGIN - 10f, pager.y,
                    paint(10.5f, true, DARK, Paint.Align.RIGHT)
                )
                pager.y += 16f
            }
            pager.y += 10f
        }

        // ── Tanda tangan ───────────────────────────────────────────
        ensureSpace(96f)
        pager.y += 12f
        val signX = PAGE_W - MARGIN - 170f
        pager.canvas.drawText("Ponorogo, ${formatDate(now)}", signX, pager.y, paint(10.5f, false, DARK))
        pager.y += 15f
        pager.canvas.drawText("Dibuat oleh,", signX, pager.y, paint(10.5f, false, DARK))
        pager.y += 52f
        pager.canvas.drawLine(
            signX, pager.y, signX + 170f, pager.y,
            Paint().apply { color = DARK; strokeWidth = 0.8f }
        )
        pager.y += 14f
        pager.canvas.drawText(
            kasirName.ifBlank { "Kasir ${s.namaToko}" }, signX, pager.y,
            paint(10.5f, true, DARK)
        )

        pager.finishPage(footerText)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    private const val COL_NO_W = 36f
    private const val COL_QTY_W = 76f
    private const val COL_AMOUNT_W = 128f
    private val COL_MENU_W: Float get() = CONTENT_W - COL_NO_W - COL_QTY_W - COL_AMOUNT_W

    private fun drawTableHeader(pager: Pager) {
        val y = pager.y
        pager.canvas.drawRect(
            MARGIN, y, PAGE_W - MARGIN, y + 26f,
            Paint().apply { color = HEADER_BG }
        )
        val hp = paint(10f, true, Color.WHITE)
        val hpCenter = paint(10f, true, Color.WHITE, Paint.Align.CENTER)
        val hpRight = paint(10f, true, Color.WHITE, Paint.Align.RIGHT)
        pager.canvas.drawText("No", MARGIN + COL_NO_W / 2f, y + 17f, hpCenter)
        pager.canvas.drawText("Menu", MARGIN + COL_NO_W + 8f, y + 17f, hp)
        pager.canvas.drawText(
            "Qty", MARGIN + COL_NO_W + COL_MENU_W + COL_QTY_W - 10f, y + 17f, hpRight
        )
        pager.canvas.drawText("Jumlah", PAGE_W - MARGIN - 10f, y + 17f, hpRight)
        pager.y += 26f
    }

    private fun drawTableRow(
        pager: Pager,
        index: Int,
        line: MenuSalesSummary,
        nameLines: List<String>,
        rowH: Float
    ) {
        val y = pager.y
        if (index % 2 == 1) {
            pager.canvas.drawRect(
                MARGIN, y, PAGE_W - MARGIN, y + rowH,
                Paint().apply { color = ZEBRA }
            )
        }
        pager.canvas.drawLine(
            MARGIN, y + rowH, PAGE_W - MARGIN, y + rowH,
            Paint().apply { color = BORDER; strokeWidth = 0.6f }
        )
        pager.canvas.drawText(
            (index + 1).toString(), MARGIN + COL_NO_W / 2f, y + 16f,
            paint(10.5f, false, MUTED, Paint.Align.CENTER)
        )
        var ny = y + 16f
        for (nl in nameLines) {
            pager.canvas.drawText(nl, MARGIN + COL_NO_W + 8f, ny, paint(10.5f, false, DARK))
            ny += 13f
        }
        pager.canvas.drawText(
            line.qty.toString(), MARGIN + COL_NO_W + COL_MENU_W + COL_QTY_W - 10f,
            y + 16f, paint(10.5f, false, DARK, Paint.Align.RIGHT)
        )
        pager.canvas.drawText(
            fmtR(line.revenue), PAGE_W - MARGIN - 10f, y + 16f,
            paint(10.5f, false, DARK, Paint.Align.RIGHT)
        )
        pager.y += rowH
    }

    private fun loadAssetBitmap(context: Context, name: String): Bitmap? =
        runCatching { context.assets.open(name).use { BitmapFactory.decodeStream(it) } }.getOrNull()
}

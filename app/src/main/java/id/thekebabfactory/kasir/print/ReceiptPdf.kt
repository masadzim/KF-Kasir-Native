package id.thekebabfactory.kasir.print

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Base64
import id.thekebabfactory.kasir.data.PaymentMethodLabel
import id.thekebabfactory.kasir.data.StrukSettings
import id.thekebabfactory.kasir.data.Transaction
import id.thekebabfactory.kasir.util.fmtR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

fun Context.findActivity(): Context? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Fallback cetak struk lewat dialog Print Android (pengganti printViaPopup PWA).
 * Struk digambar ke PDF ukuran kertas thermal 58mm lalu dikirim ke PrintManager.
 */
object ReceiptPdf {

    private const val PAGE_W = 164f // 58mm dalam point (72dpi)
    private const val PAD_X = 2f // margin minimal: konten memenuhi lebar 58mm
    private const val PAD_TOP = 8f
    private const val PAD_BOTTOM = 10f
    private const val CONTENT_W = PAGE_W - PAD_X * 2

    private sealed interface Elem {
        data class Text(
            val text: String,
            val x: Float,
            val top: Float,
            val paint: Paint,
            val align: Paint.Align
        ) : Elem

        data class Line(val y: Float) : Elem

        data class Img(val bitmap: Bitmap, val left: Float, val top: Float, val width: Float, val height: Float) : Elem
    }

    private class Recorder {
        val elems = ArrayList<Elem>()
        var y = PAD_TOP

        private fun paintFor(size: Float, bold: Boolean, align: Paint.Align): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = size
                typeface = if (bold) Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                else Typeface.MONOSPACE
                textAlign = align
            }

        private fun lineHeight(paint: Paint): Float {
            val fm = paint.fontMetrics
            return (fm.descent - fm.ascent) + paint.textSize * 0.28f
        }

        private fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
            val out = ArrayList<String>()
            val paragraphs = text.replace("\\n", "\n").split("\n")
            for (p in paragraphs) {
                if (p.isEmpty()) {
                    out.add("")
                    continue
                }
                var start = 0
                while (start < p.length) {
                    val count = paint.breakText(p, start, p.length, true, maxWidth, null)
                        .coerceAtLeast(1)
                    out.add(p.substring(start, start + count).trimEnd())
                    start += count
                }
            }
            return out
        }

        fun textCentered(text: String, size: Float, bold: Boolean, gapAfter: Float = 0f) {
            val p = paintFor(size, bold, Paint.Align.CENTER)
            val lh = lineHeight(p)
            for (line in wrap(text, p, CONTENT_W)) {
                elems.add(Elem.Text(line, PAGE_W / 2f, y, p, Paint.Align.CENTER))
                y += lh
            }
            y += gapAfter
        }

        fun textLeft(text: String, size: Float, bold: Boolean, indent: Float = 0f, gapAfter: Float = 0f) {
            val p = paintFor(size, bold, Paint.Align.LEFT)
            val lh = lineHeight(p)
            for (line in wrap(text, p, CONTENT_W - indent)) {
                elems.add(Elem.Text(line, PAD_X + indent, y, p, Paint.Align.LEFT))
                y += lh
            }
            y += gapAfter
        }

        fun textRight(text: String, size: Float, bold: Boolean, indentRight: Float = 0f, gapAfter: Float = 0f) {
            val p = paintFor(size, bold, Paint.Align.RIGHT)
            val lh = lineHeight(p)
            for (line in wrap(text, p, CONTENT_W - indentRight)) {
                elems.add(Elem.Text(line, PAGE_W - PAD_X - indentRight, y, p, Paint.Align.RIGHT))
                y += lh
            }
            y += gapAfter
        }

        fun row(left: String, right: String, size: Float, bold: Boolean) {
            val pl = paintFor(size, bold, Paint.Align.LEFT)
            val pr = paintFor(size, bold, Paint.Align.RIGHT)
            val lw = pl.measureText(left)
            val rw = pr.measureText(right)
            val lh = lineHeight(pl)
            if (lw + rw + 6f <= CONTENT_W) {
                elems.add(Elem.Text(left, PAD_X, y, pl, Paint.Align.LEFT))
                elems.add(Elem.Text(right, PAGE_W - PAD_X, y, pr, Paint.Align.RIGHT))
                y += lh
            } else {
                for (line in wrap(left, pl, CONTENT_W)) {
                    elems.add(Elem.Text(line, PAD_X, y, pl, Paint.Align.LEFT))
                    y += lh
                }
                for (line in wrap(right, pr, CONTENT_W)) {
                    elems.add(Elem.Text(line, PAGE_W - PAD_X, y, pr, Paint.Align.RIGHT))
                    y += lh
                }
            }
        }

        fun separator(gapBefore: Float = 2.5f, gapAfter: Float = 2.5f) {
            y += gapBefore
            elems.add(Elem.Line(y))
            y += gapAfter + 1f
        }

        fun image(bitmap: Bitmap, targetWidth: Float, gapAfter: Float = 3f) {
            val bmp = if (bitmap.width > 600) {
                val h = (bitmap.height * (600f / bitmap.width)).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, 600, h, true)
            } else bitmap
            val ratio = bmp.height.toFloat() / bmp.width.toFloat()
            val h = targetWidth * ratio
            val left = (PAGE_W - targetWidth) / 2f
            elems.add(Elem.Img(bmp, left, y, targetWidth, h))
            y += h + gapAfter
        }

        fun render(canvas: Canvas) {
            for (e in elems) {
                when (e) {
                    is Elem.Text -> {
                        val baseline = e.top - e.paint.fontMetrics.ascent
                        canvas.drawText(e.text, e.x, baseline, e.paint)
                    }
                    is Elem.Line -> {
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.BLACK
                            strokeWidth = 0.6f
                        }
                        canvas.drawLine(PAD_X, e.y, PAGE_W - PAD_X, e.y, p)
                    }
                    is Elem.Img -> {
                        val dst = android.graphics.RectF(e.left, e.top, e.left + e.width, e.top + e.height)
                        canvas.drawBitmap(e.bitmap, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    }
                }
            }
        }
    }

    suspend fun printFallback(
        context: Context,
        tx: Transaction,
        customerName: String,
        customerWA: String,
        settings: StrukSettings
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val logo = loadLogoBitmap(context, settings.logo)
            val customLogo = logo != null
            val mascot = if (!customLogo) loadAssetBitmap(context, "mas_aladin_bw.png") else null
            val wordmark = if (!customLogo) loadAssetBitmap(context, "logo_wordmark_bw.png") else null
            val pdf = buildPdf(tx, customerName, customerWA, settings, logo, mascot, wordmark)
            val pdfBytes = pdf.bytes

            val pageHeightPt = pdf.heightPt
            val heightMils = (pageHeightPt / 72f * 1000f).toInt().coerceIn(2000, 14000)

            withContext(Dispatchers.Main) {
                val activity = context.findActivity() ?: context
                val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                    ?: error("Layanan cetak tidak tersedia")
                val adapter = object : PrintDocumentAdapter() {
                    override fun onLayout(
                        oldAttributes: PrintAttributes?,
                        newAttributes: PrintAttributes?,
                        cancellationSignal: CancellationSignal?,
                        callback: LayoutResultCallback?,
                        extras: Bundle?
                    ) {
                        if (cancellationSignal?.isCanceled == true) {
                            callback?.onLayoutCancelled()
                            return
                        }
                        val info = PrintDocumentInfo.Builder("struk_${tx.orderId.ifEmpty { "kasir" }}.pdf")
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(1)
                            .build()
                        callback?.onLayoutFinished(info, true)
                    }

                    override fun onWrite(
                        pages: Array<out PageRange>?,
                        destination: ParcelFileDescriptor?,
                        cancellationSignal: CancellationSignal?,
                        callback: WriteResultCallback?
                    ) {
                        try {
                            if (destination != null) {
                                val out = FileOutputStream(destination.fileDescriptor)
                                out.write(pdfBytes)
                                out.flush()
                            }
                            callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                        } catch (e: Exception) {
                            callback?.onWriteFailed(e.message)
                        } finally {
                            runCatching { destination?.close() }
                        }
                    }
                }
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(
                        PrintAttributes.MediaSize("thermal58", "Thermal 58mm", 2283, heightMils)
                    )
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                    .build()
                printManager.print("Struk ${tx.orderId}", adapter, attrs)
            }
            Unit
        }
    }

    private data class PdfResult(val bytes: ByteArray, val heightPt: Float)

    private fun buildPdf(
        tx: Transaction,
        customerName: String,
        customerWA: String,
        s: StrukSettings,
        customLogo: Bitmap?,
        mascot: Bitmap?,
        wordmark: Bitmap?
    ): PdfResult {
        val rec = Recorder()
        val met = PaymentMethodLabel(tx.payMethod)

        // Logo / maskot default
        if (customLogo != null) {
            rec.image(customLogo, CONTENT_W * 0.72f, 3f)
        } else {
            if (mascot != null) rec.image(mascot, 72f, 1f)
            if (wordmark != null) rec.image(wordmark, CONTENT_W, 3f)
        }

        rec.textCentered(s.namaToko, 13.5f, bold = true)
        rec.textCentered(s.alamat, 7.4f, bold = false)
        rec.textCentered(s.website.ifEmpty { "thekebabfactory.biz.id" }, 7.4f, bold = false)
        rec.textCentered("WA: ${s.wa}", 8.2f, bold = false, gapAfter = 1f)
        rec.separator()
        rec.row("No:", tx.orderId, 8.6f, bold = false)
        rec.row("Tgl:", "${tx.date} ${tx.time}", 8.6f, bold = false)
        if (customerName.isNotEmpty()) rec.row("Nama:", customerName, 8.6f, bold = false)
        if (customerWA.isNotEmpty()) rec.row("WA:", customerWA, 8.6f, bold = false)
        rec.row("Bayar:", met, 8.6f, bold = false)
        rec.separator()

        tx.items.forEach { item ->
            val sub = item.price * item.qty
            rec.textLeft(item.name, 9.2f, bold = true, gapAfter = 0.2f)
            if (item.daging.isNotEmpty() && item.daging != "Online" && item.daging != "-") {
                rec.textLeft("↳ ${item.daging}", 7.8f, bold = false, indent = 5f)
            }
            if (item.note.isNotEmpty()) {
                rec.textLeft("↳ Ket: ${item.note}", 7.8f, bold = false, indent = 5f)
            }
            rec.row("${item.qty} x ${fmtR(item.price)}", fmtR(sub), 8.2f, bold = false)
            rec.y += 1.6f
        }

        rec.separator()
        rec.row("TOTAL", fmtR(tx.total), 12f, bold = true)
        rec.separator()
        for (line in s.footer.replace("\\n", "\n").split("\n")) {
            rec.textCentered(line, 7.6f, bold = false)
        }
        rec.y += 4f
        val pageHeight = rec.y + PAD_BOTTOM

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(
            PAGE_W.toInt().coerceAtLeast(58),
            pageHeight.toInt().coerceAtLeast(80),
            1
        ).create()
        val page = doc.startPage(pageInfo)
        rec.render(page.canvas)
        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return PdfResult(out.toByteArray(), pageHeight)
    }

    private fun loadAssetBitmap(context: Context, name: String): Bitmap? =
        runCatching { context.assets.open(name).use { BitmapFactory.decodeStream(it) } }.getOrNull()

    fun decodeDataUrl(dataUrl: String): Bitmap? {
        if (!dataUrl.startsWith("data:image", ignoreCase = true)) return null
        val comma = dataUrl.indexOf(',')
        if (comma < 0) return null
        val b64 = dataUrl.substring(comma + 1)
        return runCatching {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun loadLogoBitmap(context: Context, logo: String): Bitmap? {
        if (logo.isBlank()) return null
        if (logo.startsWith("data:image", ignoreCase = true)) return decodeDataUrl(logo)
        if (logo.startsWith("http://", true) || logo.startsWith("https://", true)) {
            return runCatching {
                val client = OkHttpClient.Builder()
                    .connectTimeout(6, TimeUnit.SECONDS)
                    .readTimeout(8, TimeUnit.SECONDS)
                    .build()
                client.newCall(Request.Builder().url(logo).build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            }.getOrNull()
        }
        return null
    }
}

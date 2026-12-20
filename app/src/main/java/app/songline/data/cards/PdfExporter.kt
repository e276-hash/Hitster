package app.songline.data.cards

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import app.songline.data.db.CustomCardEntity
import java.io.File
import kotlin.math.ceil

/**
 * Print sheet on A4. Card size, colors and the back-side text layout come from the card designer.
 * Pages alternate front (QR) and back; back pages are mirrored (optional) so duplex printing
 * ("flip on long edge") lines up.
 */
object PdfExporter {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 28f

    fun export(context: Context, setName: String, cards: List<CustomCardEntity>, layout: CardLayout): File {
        val doc = PdfDocument()
        val cell = CardRenderer.cardPt(layout)
        val cols = ((PAGE_W - 2 * MARGIN) / cell).toInt().coerceAtLeast(1)
        val rows = ((PAGE_H - 2 * MARGIN) / cell).toInt().coerceAtLeast(1)
        val perPage = cols * rows
        val pages = ceil(cards.size / perPage.toDouble()).toInt().coerceAtLeast(1)
        val left = (PAGE_W - cols * cell) / 2f
        val top = (PAGE_H - rows * cell) / 2f
        val cut = Paint().apply { color = Color.LTGRAY; style = Paint.Style.STROKE; strokeWidth = 0.5f }
        var pageNo = 1
        for (p in 0 until pages) {
            val slice = cards.drop(p * perPage).take(perPage)
            for (back in listOf(false, true)) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo++).create())
                val c = page.canvas
                slice.forEachIndexed { idx, card ->
                    val row = idx / cols
                    var col = idx % cols
                    if (back && layout.mirrorBack) col = cols - 1 - col
                    val x = left + col * cell
                    val y = top + row * cell
                    val data = CardData(card.title, card.artist, card.year, setName, card.id, p * perPage + idx + 1)
                    if (back) {
                        CardRenderer.drawBack(c, x, y, cell, 1f, layout, data)
                    } else {
                        val bmp = QrCodes.bitmap(QrCodes.customContent(card.id), 360)
                        CardRenderer.drawFront(c, x, y, cell, 1f, layout, data, bmp)
                        bmp.recycle()
                    }
                    if (layout.cutLines) c.drawRect(x, y, x + cell, y + cell, cut)
                }
                doc.finishPage(page)
            }
        }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safe = setName.replace(Regex("[^A-Za-z0-9_-]"), "_").ifEmpty { "set" }
        val out = File(dir, "songline_$safe.pdf")
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
    }
}

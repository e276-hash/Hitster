package app.songline.data.cards

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import app.songline.data.db.CustomCardEntity
import java.io.File
import kotlin.math.ceil

/**
 * Print sheet: A4, 3 x 4 cards of 6 x 6 cm. Pages alternate front (QR) and back (text),
 * back pages are mirrored so duplex printing ("flip on long edge") lines up.
 */
object PdfExporter {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val COLS = 3
    private const val ROWS = 4
    private const val CELL = 170f

    fun export(context: Context, setName: String, cards: List<CustomCardEntity>): File {
        val doc = PdfDocument()
        val perPage = COLS * ROWS
        val pages = ceil(cards.size / perPage.toDouble()).toInt().coerceAtLeast(1)
        val left = (PAGE_W - COLS * CELL) / 2f
        val top = (PAGE_H - ROWS * CELL) / 2f
        val line = Paint().apply { color = Color.LTGRAY; style = Paint.Style.STROKE; strokeWidth = 0.6f }
        val titleP = Paint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true; textAlign = Paint.Align.CENTER }
        val artistP = Paint().apply { color = Color.DKGRAY; textSize = 10f; isAntiAlias = true; textAlign = Paint.Align.CENTER }
        val yearP = Paint().apply { color = Color.BLACK; textSize = 38f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true; textAlign = Paint.Align.CENTER }
        val idP = Paint().apply { color = Color.GRAY; textSize = 7f; isAntiAlias = true; textAlign = Paint.Align.CENTER }
        var pageNo = 1
        for (p in 0 until pages) {
            val slice = cards.drop(p * perPage).take(perPage)
            for (back in listOf(false, true)) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo++).create())
                val c = page.canvas
                slice.forEachIndexed { idx, card ->
                    val row = idx / COLS
                    var col = idx % COLS
                    if (back) col = COLS - 1 - col
                    val x = left + col * CELL
                    val y = top + row * CELL
                    c.drawRect(x, y, x + CELL, y + CELL, line)
                    if (!back) {
                        val bmp = QrCodes.bitmap(QrCodes.customContent(card.id), 360)
                        c.drawBitmap(bmp, null, RectF(x + 15f, y + 12f, x + CELL - 15f, y + CELL - 18f), null)
                        c.drawText(card.id, x + CELL / 2f, y + CELL - 6f, idP)
                        bmp.recycle()
                    } else {
                        val cx = x + CELL / 2f
                        var ty = y + 28f
                        for (l in wrap(card.title, titleP, CELL - 20f, 2)) {
                            c.drawText(l, cx, ty, titleP)
                            ty += 14f
                        }
                        ty += 3f
                        for (l in wrap(card.artist, artistP, CELL - 20f, 1)) {
                            c.drawText(l, cx, ty, artistP)
                            ty += 13f
                        }
                        // year: vertically centered on the card
                        c.drawText(card.year.toString(), cx, y + CELL / 2f + 14f, yearP)
                    }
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

    private fun wrap(text: String, paint: Paint, maxW: Float, maxLines: Int): List<String> {
        val lines = ArrayList<String>()
        var cur = ""
        for (w in text.split(' ').filter { it.isNotEmpty() }) {
            val tryLine = if (cur.isEmpty()) w else "$cur $w"
            if (paint.measureText(tryLine) <= maxW) {
                cur = tryLine
            } else {
                if (cur.isNotEmpty()) lines.add(cur)
                cur = w
            }
        }
        if (cur.isNotEmpty()) lines.add(cur)
        if (lines.size > maxLines) {
            val cut = lines.take(maxLines).toMutableList()
            cut[maxLines - 1] = cut[maxLines - 1].trimEnd() + "\u2026"
            return cut
        }
        return lines
    }
}

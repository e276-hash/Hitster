package app.songline.data.cards

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import java.text.DateFormat
import java.util.Date

data class CardData(
    val title: String,
    val artist: String,
    val year: Int,
    val setName: String,
    val id: String,
    val no: Int,
)

/**
 * Draws printed cards. The very same code renders the designer preview (bitmap) and the PDF,
 * so what you see in the designer is what gets printed. All sizes in the layout are in points (1/72 in)
 * for the real card size; [unit] converts points into canvas units.
 */
object CardRenderer {
    const val PT_PER_MM = 72f / 25.4f

    fun cardPt(l: CardLayout): Float = l.sizeMm * PT_PER_MM

    fun resolve(template: String, d: CardData): String = template
        .replace("{title}", d.title)
        .replace("{artist}", d.artist)
        .replace("{year}", d.year.toString())
        .replace("{decade}", "${d.year / 10 * 10}er")
        .replace("{set}", d.setName)
        .replace("{no}", d.no.toString())
        .replace("{id}", d.id)
        .replace("{date}", DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date()))

    private fun fill(color: Long) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toInt(); style = Paint.Style.FILL }

    private fun stroke(color: Long, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toInt(); style = Paint.Style.STROKE; strokeWidth = width
    }

    fun drawBack(c: Canvas, left: Float, top: Float, size: Float, unit: Float, l: CardLayout, d: CardData) {
        val rect = RectF(left, top, left + size, top + size)
        val r = l.cornerPt * unit
        c.drawRoundRect(rect, r, r, fill(l.backBackground))

        c.save()
        c.clipPath(Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) })
        when (l.decor) {
            CardDecor.STRIPE -> c.drawRect(left, top, left + size, top + size * 0.13f, fill(l.decorColor))
            CardDecor.FRAME -> {
                val inset = size * 0.05f
                val rr = maxOf(0f, r - inset)
                c.drawRoundRect(RectF(left + inset, top + inset, left + size - inset, top + size - inset), rr, rr, stroke(l.decorColor, 1.2f * unit))
            }
        }
        c.restore()

        if (l.borderWidth > 0f) {
            val half = l.borderWidth * unit / 2f
            c.drawRoundRect(RectF(left + half, top + half, left + size - half, top + size - half), r, r, stroke(l.borderColor, l.borderWidth * unit))
        }
        for (el in l.elements) drawElement(c, left, top, size, unit, el, d)
    }

    fun drawFront(c: Canvas, left: Float, top: Float, size: Float, unit: Float, l: CardLayout, d: CardData, qr: Bitmap) {
        val rect = RectF(left, top, left + size, top + size)
        val r = l.cornerPt * unit
        c.drawRoundRect(rect, r, r, fill(l.frontBackground))
        if (l.frontFrame && l.borderWidth > 0f) {
            val half = l.borderWidth * unit / 2f
            c.drawRoundRect(RectF(left + half, top + half, left + size - half, top + size - half), r, r, stroke(l.borderColor, l.borderWidth * unit))
        }
        val q = size * l.qrScale
        val ql = left + (size - q) / 2f
        val qt = top + (size - q) / 2f - (if (l.showIdOnFront) size * 0.02f else 0f)
        c.drawBitmap(qr, null, RectF(ql, qt, ql + q, qt + q), Paint(Paint.FILTER_BITMAP_FLAG))
        if (l.showIdOnFront) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF888888.toInt(); textSize = 6f * unit; textAlign = Paint.Align.CENTER }
            c.drawText(d.id, left + size / 2f, top + size - size * 0.035f, p)
        }
    }

    private fun drawElement(c: Canvas, left: Float, top: Float, size: Float, unit: Float, el: TextElement, d: CardData) {
        var txt = resolve(el.text, d)
        if (el.uppercase) txt = txt.uppercase()
        if (txt.isBlank()) return
        val style = when {
            el.bold && el.italic -> Typeface.BOLD_ITALIC
            el.bold -> Typeface.BOLD
            el.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val base = when (el.font) {
            1 -> Typeface.SERIF
            2 -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = el.color.toInt()
            textSize = el.sizePt * unit
            typeface = Typeface.create(base, style)
            textAlign = when (el.align) {
                0 -> Paint.Align.LEFT
                2 -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
        }
        val margin = size * 0.06f
        val avail = when (el.align) {
            0 -> (1f - el.x) * size - margin
            2 -> el.x * size - margin
            else -> 2f * minOf(el.x, 1f - el.x) * size - 2f * margin
        }.coerceAtLeast(size * 0.2f)
        val lines = wrap(txt, p, avail, el.maxLines.coerceIn(1, 6))
        val lh = p.textSize * 1.15f
        val blockTop = top + el.y * size - lines.size * lh / 2f
        val x = left + el.x * size
        lines.forEachIndexed { i, line -> c.drawText(line, x, blockTop + lh * 0.78f + i * lh, p) }
    }

    private fun wrap(text: String, p: Paint, maxW: Float, maxLines: Int): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = ArrayList<String>()
        var cur = ""
        for (w0 in words) {
            var w = w0
            while (p.measureText(w) > maxW && w.length > 1) {
                val n = p.breakText(w, true, maxW, null).coerceAtLeast(1)
                if (cur.isNotEmpty()) {
                    lines.add(cur)
                    cur = ""
                }
                lines.add(w.substring(0, n))
                w = w.substring(n)
            }
            val attempt = if (cur.isEmpty()) w else "$cur $w"
            if (p.measureText(attempt) <= maxW) {
                cur = attempt
            } else {
                if (cur.isNotEmpty()) lines.add(cur)
                cur = w
            }
        }
        if (cur.isNotEmpty()) lines.add(cur)
        if (lines.size > maxLines) {
            val cut = lines.take(maxLines).toMutableList()
            var last = cut[maxLines - 1]
            while (last.isNotEmpty() && p.measureText("$last\u2026") > maxW) last = last.dropLast(1)
            cut[maxLines - 1] = "$last\u2026"
            return cut
        }
        return lines
    }

    /** Square preview bitmap of one card side. */
    fun preview(l: CardLayout, d: CardData, back: Boolean, px: Int, qr: Bitmap?): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFD9D9E0.toInt())
        val pad = px * 0.04f
        val size = px - 2 * pad
        val unit = size / cardPt(l)
        if (back) drawBack(c, pad, pad, size, unit, l, d)
        else if (qr != null) drawFront(c, pad, pad, size, unit, l, d, qr)
        return bmp
    }
}

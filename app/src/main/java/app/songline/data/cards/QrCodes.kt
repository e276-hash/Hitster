package app.songline.data.cards

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

sealed interface QrPayload {
    data class Original(val sku: String?, val lang: String?, val number: Int) : QrPayload
    data class Custom(val id: String) : QrPayload
    object Unknown : QrPayload
}

object QrCodes {
    private val originalRegex = Regex(
        """hitster[\w.-]*\.[a-z]{2,}/(?:([a-z]{2}(?:[-_][a-z]{2})?)/)?(?:([a-z]{4}\d{4})/)?(\d{1,6})(?:[/?#]|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val customRegex = Regex("""^songline://c/([A-Za-z0-9]{4,32})$""")

    const val CUSTOM_PREFIX = "songline://c/"

    fun customContent(cardId: String) = CUSTOM_PREFIX + cardId

    fun parse(raw: String): QrPayload {
        val s = raw.trim()
        customRegex.find(s)?.let { return QrPayload.Custom(it.groupValues[1]) }
        originalRegex.find(s)?.let { m ->
            val number = m.groupValues[3].toIntOrNull() ?: return QrPayload.Unknown
            return QrPayload.Original(
                sku = m.groupValues[2].ifBlank { null },
                lang = m.groupValues[1].ifBlank { null },
                number = number,
            )
        }
        return QrPayload.Unknown
    }

    /** Always black on white: best contrast for scanners and printers. */
    fun bitmap(content: String, size: Int = 768): Bitmap {
        val hints = mapOf(
            EncodeHintType.MARGIN to 2,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val row = y * size
            for (x in 0 until size) pixels[row + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            it.setPixels(pixels, 0, size, 0, 0, size, size)
        }
    }
}

object SpotifyLinks {
    private val idRegex = Regex("""(?:track[/:])([A-Za-z0-9]{22})""")
    private val rawId = Regex("""^[A-Za-z0-9]{22}$""")

    private val playlistRegex = Regex("""playlist[/:]([A-Za-z0-9]{22})""")

    /** Accepts open.spotify.com/playlist/… (also with /intl-xx/ prefix and ?si=…) or spotify:playlist:… */
    fun extractPlaylistId(input: String): String? = playlistRegex.find(input.trim())?.groupValues?.get(1)

    /** Accepts open.spotify.com/track/…, spotify:track:… or a bare 22-char track id. */
    fun extractTrackId(input: String): String? {
        val s = input.trim()
        if (s.isEmpty()) return null
        idRegex.find(s)?.let { return it.groupValues[1] }
        return if (rawId.matches(s)) s else null
    }
}

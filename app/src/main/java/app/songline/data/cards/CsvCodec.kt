package app.songline.data.cards

data class CsvRow(val title: String, val artist: String, val year: Int, val spotifyId: String, val cover: String)
data class CsvParseResult(val rows: List<CsvRow>, val errors: List<String>)

object CsvCodec {
    const val HEADER = "title;artist;year;spotify;cover"

    fun export(cards: List<app.songline.data.db.CustomCardEntity>): String {
        val sb = StringBuilder("\uFEFF").append(HEADER).append('\n')
        for (c in cards) {
            sb.append(esc(c.title)).append(';')
                .append(esc(c.artist)).append(';')
                .append(c.year).append(';')
                .append(esc(if (c.spotifyId.isNotBlank()) "https://open.spotify.com/track/${c.spotifyId}" else "")).append(';')
                .append(esc(c.coverUrl)).append('\n')
        }
        return sb.toString()
    }

    private fun esc(v: String): String =
        if (v.any { it == ';' || it == '"' || it == '\n' || it == ',' }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    fun parse(textIn: String): CsvParseResult {
        val text = textIn.removePrefix("\uFEFF")
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return CsvParseResult(emptyList(), emptyList())
        val delim = listOf(';', ',', '\t').maxByOrNull { d -> firstLine.count { it == d } } ?: ';'
        val records = splitRecords(text, delim)
        val rows = ArrayList<CsvRow>()
        val errors = ArrayList<String>()
        var start = 0
        records.firstOrNull()?.let { first ->
            val h = first.firstOrNull()?.trim()?.lowercase().orEmpty()
            if (h in setOf("title", "titel", "songtitel", "song", "name")) start = 1
        }
        for (i in start until records.size) {
            val r = records[i]
            val line = i + 1
            if (r.all { it.isBlank() }) continue
            if (r.size < 3) {
                errors.add("Zeile $line: zu wenige Spalten")
                continue
            }
            val title = r[0].trim()
            val artist = r[1].trim()
            val year = r[2].trim().toIntOrNull()
            if (title.isEmpty()) {
                errors.add("Zeile $line: Titel fehlt")
                continue
            }
            if (year == null || year !in 1000..2100) {
                errors.add("Zeile $line: ungültiges Jahr '${r[2].trim()}'")
                continue
            }
            val sp = r.getOrNull(3)?.trim().orEmpty()
            val id = if (sp.isEmpty()) "" else SpotifyLinks.extractTrackId(sp).orEmpty()
            if (sp.isNotEmpty() && id.isEmpty()) {
                errors.add("Zeile $line: ungültiger Spotify-Link")
                continue
            }
            rows.add(CsvRow(title, artist, year, id, r.getOrNull(4)?.trim().orEmpty()))
        }
        return CsvParseResult(rows, errors)
    }

    private fun splitRecords(text: String, delim: Char): List<List<String>> {
        val records = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        fun endCell() {
            row.add(cell.toString())
            cell.setLength(0)
        }
        fun endRow() {
            endCell()
            records.add(row)
            row = ArrayList()
        }
        while (i < text.length) {
            val ch = text[i]
            when {
                inQuotes -> when {
                    ch == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                        cell.append('"')
                        i++
                    }
                    ch == '"' -> inQuotes = false
                    else -> cell.append(ch)
                }
                ch == '"' -> inQuotes = true
                ch == delim -> endCell()
                ch == '\r' -> Unit
                ch == '\n' -> endRow()
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return records
    }
}
